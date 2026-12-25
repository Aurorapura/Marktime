package com.marktime.core.engine

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import android.view.Surface
import androidx.camera.core.CameraEffect
import androidx.camera.core.ProcessingException
import androidx.camera.core.SurfaceOutput
import androidx.camera.core.SurfaceProcessor
import androidx.camera.core.SurfaceRequest
import androidx.core.util.Consumer
import com.marktime.core.model.FilterPreset
import java.util.IdentityHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

private const val PREVIEW_TAG = "MarktimePreview"

/**
 * CameraX 1.7.0 [SurfaceProcessor] that grades live camera frames.
 *
 * All EGL/GL work runs serially on one dedicated HandlerThread. CameraX invokes
 * [onInputSurface]/[onOutputSurface] through [cameraExecutor], which simply posts to that same
 * Handler. Camera input arrives via an external OES texture backed by SurfaceTexture; its
 * SurfaceTexture transform is combined with CameraX's viewport transform through
 * [SurfaceOutput.updateTransformMatrix]. Output frames are drawn as an ordinary full-screen
 * triangle strip into the CameraX-provided output Surface.
 *
 * The preset provider is read on every frame, so a @Volatile-backed provider changes grading
 * without rebuilding the CameraEffect. The preview LUT cache is lazy-loaded from assets through
 * the Context constructor/factory; the context-less convenience constructor has no asset source
 * and intentionally leaves bundled LUT lookup disabled while still grading all scalar controls.
 */
class PreviewSurfaceProcessor(
    private val presetProvider: () -> FilterPreset,
    private val lutSource: LutTextSource? = null
) : SurfaceProcessor, AutoCloseable {
    constructor(context: Context, presetProvider: () -> FilterPreset) :
        this(presetProvider, LutTextSource.fromContext(context))

    private class InputRecord(
        val request: SurfaceRequest,
        val surface: Surface,
        val surfaceTexture: SurfaceTexture,
        val textureId: Int
    ) {
        val rawMatrix = FloatArray(16)
        val renderMatrix = FloatArray(16)
        var released = false
    }

    private class OutputRecord(
        val surfaceOutput: SurfaceOutput,
        val surface: Surface,
        val eglSurface: EGLSurface,
        val width: Int,
        val height: Int
    )

    private val glThread = HandlerThread("Marktime-PreviewGL").also { it.start() }
    private val glHandler = Handler(glThread.looper)

    /** Call this from CameraEffect's executor: all processor callbacks stay on the GL thread. */
    internal val cameraExecutor: Executor = Executor { command -> glHandler.post(command) }

    /**
     * Coalescing gate for camera frames. The SurfaceTexture callback is registered WITHOUT a
     * handler, so it arrives on the producer's binder thread; it only flips [framePending] and
     * posts [frameDrain]. If the GL thread is still busy with an earlier frame, any number of
     * additional callbacks collapse into that one pending drain, which always consumes the
     * newest surface image through updateTexImage(). Without this, every callback would be
     * queued on the GL Handler while a frame is being rendered and a slow frame would build a
     * growing backlog of stale frames (preview latency / stutter).
     */
    private val framePending = AtomicBoolean(false)
    private val frameDrain = Runnable { drainPendingFrame() }

    private val frameListener =
        SurfaceTexture.OnFrameAvailableListener {
            if (closed.get()) return@OnFrameAvailableListener
            if (framePending.compareAndSet(false, true)) {
                if (!glHandler.post(frameDrain)) framePending.set(false)
            }
        }

    private val inputs = IdentityHashMap<InputRecord, Boolean>()
    private val outputs = IdentityHashMap<SurfaceOutput, OutputRecord>()
    private var currentInput: InputRecord? = null
    private var activeOutput: OutputRecord? = null

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglConfig: EGLConfig? = null
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var dummySurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var currentEglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

    private var oesProgram: LutProgram? = null
    private var lutCache: LutTextureCache? = null
    private var fallbackPlaceholder: Int = 0
    private var glInitialized = false
    private var glAlive = false
    private val closed = AtomicBoolean(false)

    private fun processingFailure(message: String, cause: Throwable? = null): ProcessingException =
        ProcessingException().also { error -> error.initCause(cause ?: IllegalStateException(message)) }

    override fun onInputSurface(request: SurfaceRequest) {
        if (closed.get()) throw processingFailure("PreviewSurfaceProcessor is closed")
        var createdTexture = 0
        var record: InputRecord? = null
        try {
            ensureGl()
            val width = request.resolution.width
            val height = request.resolution.height
            if (width <= 0 || height <= 0) {
                throw IllegalArgumentException("Invalid camera input size ${width}x$height")
            }

            val textureIds = IntArray(1)
            GLES20.glGenTextures(1, textureIds, 0)
            if (textureIds[0] == 0) {
                throw IllegalStateException("glGenTextures failed for camera input texture")
            }
            createdTexture = textureIds[0]
            val target = GLES11Ext.GL_TEXTURE_EXTERNAL_OES
            GLES20.glBindTexture(target, createdTexture)
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

            val surfaceTexture = SurfaceTexture(createdTexture)
            surfaceTexture.setDefaultBufferSize(width, height)
            val inputSurface = Surface(surfaceTexture)
            val newRecord = InputRecord(request, inputSurface, surfaceTexture, createdTexture)
            record = newRecord

            // A new input may be requested before the old one's provideSurface callback. Stop
            // listening to the old SurfaceTexture now; its callback will release the resources.
            currentInput?.let { old ->
                try {
                    old.surfaceTexture.setOnFrameAvailableListener(null)
                } catch (_: Throwable) {
                }
            }
            currentInput = newRecord
            inputs[newRecord] = true
            // No handler: the callback must stay cheap and run off the GL thread so it can
            // coalesce frames instead of queueing one GL message per camera frame.
            surfaceTexture.setOnFrameAvailableListener(frameListener)

            request.provideSurface(
                inputSurface,
                cameraExecutor,
                Consumer { _ -> releaseInput(newRecord) }
            )
        } catch (t: Throwable) {
            record?.let { releaseInput(it) }
            if (record == null && createdTexture != 0 && glAlive) {
                GLES20.glDeleteTextures(1, intArrayOf(createdTexture), 0)
            }
            if (t is ProcessingException) throw t
            throw processingFailure("Unable to provide camera input surface: ${t.message}", t)
        }
    }

    override fun onOutputSurface(surfaceOutput: SurfaceOutput) {
        if (closed.get()) throw processingFailure("PreviewSurfaceProcessor is closed")
        var eglWindow: EGLSurface = EGL14.EGL_NO_SURFACE
        try {
            ensureGl()
            val config = eglConfig ?: throw IllegalStateException("EGL config is not initialized")
            val outputSurface = surfaceOutput.getSurface(
                cameraExecutor,
                Consumer { event ->
                    if (event.eventCode == SurfaceOutput.Event.EVENT_REQUEST_CLOSE) {
                        handleOutputClose(event.surfaceOutput)
                    }
                }
            )
            val size = surfaceOutput.size
            if (size.width <= 0 || size.height <= 0) {
                throw IllegalArgumentException("Invalid camera output size ${size.width}x${size.height}")
            }
            val created = EGL14.eglCreateWindowSurface(
                eglDisplay, config, outputSurface, intArrayOf(EGL14.EGL_NONE), 0
            )
            if (created == null || created == EGL14.EGL_NO_SURFACE) {
                throw IllegalStateException(
                    "eglCreateWindowSurface failed: 0x${
                        java.lang.Integer.toHexString(EGL14.eglGetError())
                    }"
                )
            }
            eglWindow = created
            makeCurrent(eglWindow)

            val previous = outputs[surfaceOutput]
            if (previous != null) {
                if (activeOutput === previous) activeOutput = null
                if (previous.eglSurface != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(eglDisplay, previous.eglSurface)
                }
            }
            val record = OutputRecord(surfaceOutput, outputSurface, eglWindow, size.width, size.height)
            outputs[surfaceOutput] = record
            activeOutput = record
        } catch (t: Throwable) {
            if (eglWindow != EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(eglDisplay, eglWindow)
            }
            try {
                surfaceOutput.close()
            } catch (_: Throwable) {
            }
            if (t is ProcessingException) throw t
            throw processingFailure("Unable to consume camera output surface: ${t.message}", t)
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        val done = CountDownLatch(1)
        val task = Runnable {
            try {
                shutdownOnGlThread()
            } finally {
                done.countDown()
                glThread.quitSafely()
            }
        }
        if (Looper.myLooper() == glHandler.looper) {
            task.run()
            return
        }
        if (!glHandler.post(task)) return
        try {
            done.await(2, TimeUnit.SECONDS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    private fun ensureGl() {
        if (glInitialized) return
        val localDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (localDisplay == null || localDisplay == EGL14.EGL_NO_DISPLAY) {
            throw IllegalStateException("eglGetDisplay returned EGL_NO_DISPLAY")
        }
        val major = IntArray(1)
        val minor = IntArray(1)
        if (!EGL14.eglInitialize(localDisplay, major, 0, minor, 0)) {
            throw IllegalStateException(
                "eglInitialize failed: 0x${java.lang.Integer.toHexString(EGL14.eglGetError())}"
            )
        }
        eglDisplay = localDisplay

        val attributes = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        if (!EGL14.eglChooseConfig(localDisplay, attributes, 0, configs, 0, 1, count, 0) ||
            count[0] < 1 || configs[0] == null
        ) {
            throw IllegalStateException("No RGBA8888 GLES2 window/pbuffer EGLConfig found")
        }
        val localConfig = configs[0]!!
        eglConfig = localConfig

        val localContext = EGL14.eglCreateContext(
            localDisplay, localConfig, EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0
        )
        if (localContext == null || localContext == EGL14.EGL_NO_CONTEXT) {
            throw IllegalStateException(
                "eglCreateContext failed: 0x${java.lang.Integer.toHexString(EGL14.eglGetError())}"
            )
        }
        eglContext = localContext

        // We need GL current before CameraX supplies an output window (texGen/SurfaceTexture).
        // This tiny pbuffer only carries the context; real frames draw to the output window.
        val bootstrap = EGL14.eglCreatePbufferSurface(
            localDisplay, localConfig,
            intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0
        )
        if (bootstrap == null || bootstrap == EGL14.EGL_NO_SURFACE) {
            throw IllegalStateException(
                "eglCreatePbufferSurface failed: 0x${java.lang.Integer.toHexString(EGL14.eglGetError())}"
            )
        }
        dummySurface = bootstrap
        makeCurrent(dummySurface)
        glAlive = true

        oesProgram = LutProgram.create(externalOes = true)
        lutCache = lutSource?.let { LutTextureCache(it) }
        fallbackPlaceholder = createPlaceholderGlTexture()
        glInitialized = true
    }

    private fun makeCurrent(surface: EGLSurface) {
        if (!EGL14.eglMakeCurrent(eglDisplay, surface, surface, eglContext)) {
            throw IllegalStateException(
                "eglMakeCurrent failed: 0x${java.lang.Integer.toHexString(EGL14.eglGetError())}"
            )
        }
        currentEglSurface = surface
    }

    private fun drainPendingFrame() {
        // Clear first: a camera frame arriving during the draw below schedules exactly one
        // follow-up drain, so the newest frame is never lost while stale callbacks are dropped.
        framePending.set(false)
        if (closed.get()) return
        val input = currentInput ?: return
        if (input.released) return
        val surfaceTexture = input.surfaceTexture
        val output = activeOutput ?: return
        try {
            if (currentEglSurface !== output.eglSurface) makeCurrent(output.eglSurface)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, input.textureId)
            surfaceTexture.updateTexImage()
            surfaceTexture.getTransformMatrix(input.rawMatrix)
            // CameraX's viewport / target-rotation / crop transform is combined with the raw
            // SurfaceTexture matrix. Both are column-major 4x4 arrays for glUniformMatrix4fv.
            output.surfaceOutput.updateTransformMatrix(input.renderMatrix, input.rawMatrix)

            val preset = presetProvider()
            val intensity = if (preset.lutIntensity.isFinite()) {
                preset.lutIntensity.coerceIn(0f, 1f)
            } else {
                0f
            }
            val binding = resolveLutBinding(preset, intensity)
            val program = oesProgram ?: return

            GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glDisable(GLES20.GL_DEPTH_TEST)
            GLES20.glDisable(GLES20.GL_CULL_FACE)
            GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
            GLES20.glColorMask(true, true, true, true)
            GLES20.glViewport(0, 0, output.width, output.height)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            program.draw(
                textureId = input.textureId,
                lutTextureId = binding.textureId,
                preset = preset,
                lutMix = binding.lutMix,
                lutSize = binding.lutSize,
                textureMatrix = input.renderMatrix,
                flipY = false
            )

            val timestamp = surfaceTexture.timestamp
            if (timestamp != 0L) {
                EGLExt.eglPresentationTimeANDROID(eglDisplay, output.eglSurface, timestamp)
            }
            if (!EGL14.eglSwapBuffers(eglDisplay, output.eglSurface)) {
                Log.w(
                    PREVIEW_TAG,
                    "eglSwapBuffers failed: 0x${java.lang.Integer.toHexString(EGL14.eglGetError())}"
                )
            }
        } catch (t: Throwable) {
            // Preview frames are best-effort. Keep the processor alive; CameraX will request a
            // fresh input surface on the next pipeline reconfiguration.
            Log.e(PREVIEW_TAG, "Preview frame failed", t)
        }
    }

    private fun resolveLutBinding(preset: FilterPreset, intensity: Float): LutTextureBinding {
        val cache = lutCache
        if (cache == null) {
            return LutTextureBinding(fallbackPlaceholder, 0f, LutTextureCache.DEFAULT_LUT_SIZE)
        }
        val path = preset.lutAssetPath
        if (intensity <= 0f || path.isNullOrBlank()) {
            return cache.bind(null, 0f)
        }
        return try {
            cache.bind(path, intensity)
        } catch (t: Throwable) {
            Log.e(PREVIEW_TAG, "LUT asset failed: $path", t)
            LutTextureBinding(fallbackPlaceholder, 0f, LutTextureCache.DEFAULT_LUT_SIZE)
        }
    }

    private fun handleOutputClose(surfaceOutput: SurfaceOutput) {
        if (closed.get()) return
        val record = outputs.remove(surfaceOutput) ?: return
        if (activeOutput === record) activeOutput = null
        if (currentEglSurface === record.eglSurface) {
            try {
                makeCurrent(dummySurface)
            } catch (t: Throwable) {
                Log.e(PREVIEW_TAG, "Unable to switch back to bootstrap surface", t)
                currentEglSurface = EGL14.EGL_NO_SURFACE
            }
        }
        if (record.eglSurface != EGL14.EGL_NO_SURFACE) {
            EGL14.eglDestroySurface(eglDisplay, record.eglSurface)
        }
        try {
            surfaceOutput.close()
        } catch (_: Throwable) {
        }
    }

    private fun releaseInput(record: InputRecord) {
        if (record.released) return
        record.released = true
        inputs.remove(record)
        if (currentInput === record) currentInput = null
        try {
            record.surfaceTexture.setOnFrameAvailableListener(null)
        } catch (_: Throwable) {
        }
        try {
            record.surface.release()
        } catch (_: Throwable) {
        }
        try {
            record.surfaceTexture.release()
        } catch (_: Throwable) {
        }
        if (glAlive && record.textureId != 0) {
            try {
                GLES20.glDeleteTextures(1, intArrayOf(record.textureId), 0)
            } catch (_: Throwable) {
            }
        }
    }

    private fun shutdownOnGlThread() {
        var canMakeCurrent = false
        if (eglDisplay != EGL14.EGL_NO_DISPLAY &&
            eglContext != EGL14.EGL_NO_CONTEXT &&
            dummySurface != EGL14.EGL_NO_SURFACE
        ) {
            canMakeCurrent = try {
                EGL14.eglMakeCurrent(
                    eglDisplay, dummySurface, dummySurface, eglContext
                )
            } catch (_: Throwable) {
                false
            }
            if (canMakeCurrent) currentEglSurface = dummySurface
        }
        if (!canMakeCurrent) glAlive = false

        val pendingInputs = inputs.keys.toList()
        for (record in pendingInputs) releaseInput(record)
        currentInput = null

        val pendingOutputs = outputs.values.toList()
        outputs.clear()
        activeOutput = null
        for (record in pendingOutputs) {
            try {
                if (record.eglSurface != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(eglDisplay, record.eglSurface)
                }
            } catch (_: Throwable) {
            }
            try {
                record.surfaceOutput.close()
            } catch (_: Throwable) {
            }
        }

        if (canMakeCurrent) {
            try {
                oesProgram?.close()
            } catch (_: Throwable) {
            }
            try {
                lutCache?.close()
            } catch (_: Throwable) {
            }
            if (fallbackPlaceholder != 0) {
                try {
                    GLES20.glDeleteTextures(1, intArrayOf(fallbackPlaceholder), 0)
                } catch (_: Throwable) {
                }
            }
            EGL14.eglMakeCurrent(
                eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT
            )
        }
        oesProgram = null
        lutCache = null
        fallbackPlaceholder = 0
        currentEglSurface = EGL14.EGL_NO_SURFACE

        if (dummySurface != EGL14.EGL_NO_SURFACE) {
            try {
                EGL14.eglDestroySurface(eglDisplay, dummySurface)
            } catch (_: Throwable) {
            }
            dummySurface = EGL14.EGL_NO_SURFACE
        }
        if (eglContext != EGL14.EGL_NO_CONTEXT) {
            try {
                EGL14.eglDestroyContext(eglDisplay, eglContext)
            } catch (_: Throwable) {
            }
            eglContext = EGL14.EGL_NO_CONTEXT
        }
        eglConfig = null
        eglDisplay = EGL14.EGL_NO_DISPLAY
        glAlive = false
        glInitialized = false
        try {
            EGL14.eglReleaseThread()
        } catch (_: Throwable) {
        }
    }
}

/**
 * Low-level CameraX effect factory for a preset provider that may use scalar grading controls
 * only. The returned effect owns its processor but exposes no close handle; callers that need
 * deterministic release (and all callers using asset-backed LUT presets) should use
 * [createPreviewEffect] or the Context overload.
 */
@SuppressLint("RestrictedApi")
fun createCameraEffect(presetProvider: () -> FilterPreset): CameraEffect =
    MarktimePreviewEffect(PreviewSurfaceProcessor(presetProvider))

/** Context-aware convenience overload that keeps LUT asset loading enabled. */
@SuppressLint("RestrictedApi")
fun createCameraEffect(context: Context, presetProvider: () -> FilterPreset): CameraEffect =
    createPreviewEffect(context, presetProvider).first

/**
 * Primary integration entry: returns both the effect and the processor so the caller can keep
 * the processor reference and call [PreviewSurfaceProcessor.close] when the camera unbinds.
 */
@SuppressLint("RestrictedApi")
fun createPreviewEffect(
    context: Context,
    presetProvider: () -> FilterPreset
): Pair<CameraEffect, PreviewSurfaceProcessor> {
    val processor = PreviewSurfaceProcessor(context, presetProvider)
    return MarktimePreviewEffect(processor) to processor
}

@SuppressLint("RestrictedApi")
private class MarktimePreviewEffect(
    processor: PreviewSurfaceProcessor
) : CameraEffect(
    CameraEffect.PREVIEW,
    processor.cameraExecutor,
    processor,
    Consumer<Throwable> { error -> Log.e(PREVIEW_TAG, "CameraX preview effect error", error) }
)
