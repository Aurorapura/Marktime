package com.marktime.core.engine

import android.content.Context
import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import com.marktime.core.model.FilterPreset
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Offscreen 1:1 bitmap renderer for export.
 *
 * An EGL pbuffer (sized to the source bitmap when the driver allows it, otherwise a 1x1
 * bootstrap pbuffer) makes the dedicated GLES 2 context current. Rendering itself goes to a
 * texture-backed FBO of exactly source.width x source.height, never to the pbuffer, so the
 * output dimensions never scale. render() makes the context current on every call and releases
 * it from the calling thread in a finally block, which makes it safe to call from a worker.
 *
 * Pixel orientation: the bitmap program flips Y while sampling GlUtils' bottom-origin texture,
 * and the readback loop flips the FBO rows while converting RGBA bytes to ARGB_8888.
 * The FBO returns RGBA bytes, not Android-native ARGB ints, so channel order is handled
 * explicitly instead of relying on ByteBuffer endianness or Bitmap.copyPixelsFromBuffer.
 */
class OffscreenLutRenderer(private val context: Context) : AutoCloseable {
    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var config: EGLConfig? = null
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var pbuffer: EGLSurface = EGL14.EGL_NO_SURFACE
    private var pbufferWidth = 0
    private var pbufferHeight = 0
    private var program: LutProgram? = null
    private var textureCache: LutTextureCache? = null
    private var closed = false

    // GL objects and readback buffers live for the whole renderer lifetime. Re-creating a
    // texture+FBO pair and a width*height ByteBuffer + IntArray per photo caused GC churn and
    // repeated glGen/glDelete traffic in batch export; only a (rare) size change reallocates the
    // output attachment. The source texture is re-uploaded each call because the bitmap changes.
    private var sourceTexture = 0
    private var targetTexture = 0
    private var framebuffer = 0
    private var targetWidth = 0
    private var targetHeight = 0
    private var readBuffer: ByteBuffer? = null
    private var pixelArray: IntArray? = null

    init {
        try {
            initEgl()
        } catch (t: Throwable) {
            close()
            throw t
        }
    }

    @Synchronized
    fun render(source: Bitmap, preset: FilterPreset, lutIntensity: Float): Bitmap {
        check(!closed) { "OffscreenLutRenderer is closed" }
        val width = source.width
        val height = source.height
        require(width > 0 && height > 0) { "source bitmap must not be empty" }

        val intensity = if (lutIntensity.isFinite()) lutIntensity.coerceIn(0f, 1f) else 0f
        if (isNeutral(preset, intensity)) {
            return source.copy(Bitmap.Config.ARGB_8888, false)
        }

        // 1x1 pbuffer: FBO output always carries the exact bitmap size, so a source-sized
        // pbuffer would only waste another width*height*4 bytes of EGL surface memory.
        ensurePbuffer()
        if (!EGL14.eglMakeCurrent(display, pbuffer, pbuffer, eglContext)) {
            throw IllegalStateException(
                "eglMakeCurrent failed: 0x${java.lang.Integer.toHexString(EGL14.eglGetError())}"
            )
        }

        var uploadCopy: Bitmap? = null
        try {
            ensureGlResources()
            ensureSourceTexture()
            ensureOutputTarget(width, height)

            // --- Source bitmap texture (re-uploaded per photo) ------------------------------
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sourceTexture)
            val uploadBitmap: Bitmap
            if (source.config == Bitmap.Config.HARDWARE) {
                val copy = source.copy(Bitmap.Config.ARGB_8888, false)
                uploadCopy = copy
                uploadBitmap = copy
            } else {
                uploadBitmap = source
            }
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, uploadBitmap, 0)
            requireGlOk("Uploading source bitmap")

            // --- Draw full-screen graded quad at exact viewport size ------------------------
            val binding = textureCache!!.bind(preset.lutAssetPath, intensity)
            GLES20.glViewport(0, 0, width, height)
            GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glDisable(GLES20.GL_DEPTH_TEST)
            GLES20.glDisable(GLES20.GL_CULL_FACE)
            GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
            GLES20.glColorMask(true, true, true, true)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            program!!.draw(
                textureId = sourceTexture,
                lutTextureId = binding.textureId,
                preset = preset,
                lutMix = binding.lutMix,
                lutSize = binding.lutSize,
                textureMatrix = null,
                flipY = true
            )
            requireGlOk("Drawing offscreen LUT frame")

            // --- RGBA bytes -> vertically corrected ARGB_8888 ints --------------------------
            // Buffers grow to the largest photo seen and are reused on the next render.
            val read = ensureReadBuffer(width * height * 4)
            GLES20.glPixelStorei(GLES20.GL_PACK_ALIGNMENT, 1)
            try {
                GLES20.glReadPixels(
                    0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, read
                )
            } finally {
                GLES20.glPixelStorei(GLES20.GL_PACK_ALIGNMENT, 4)
            }
            requireGlOk("Reading offscreen pixels")
            read.rewind()
            val pixels = ensurePixelArray(width * height)
            for (outY in 0 until height) {
                // glReadPixels returns bottom-up rows. The source flip makes the framebuffer
                // upright, so reverse the rows again to get Bitmap's top-down row order.
                val sourceY = height - 1 - outY
                val sourceBase = sourceY * width * 4
                val outBase = outY * width
                for (x in 0 until width) {
                    val i = sourceBase + x * 4
                    val r = read.get(i).toInt() and 0xFF
                    val g = read.get(i + 1).toInt() and 0xFF
                    val b = read.get(i + 2).toInt() and 0xFF
                    val a = read.get(i + 3).toInt() and 0xFF
                    pixels[outBase + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            return Bitmap.createBitmap(pixels, 0, width, width, height, Bitmap.Config.ARGB_8888)
        } finally {
            // Unbind state and release the EGL context from this thread, but keep the program,
            // textures, FBO and readback buffers alive for the next photo.
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
            uploadCopy?.recycle()
            EGL14.eglMakeCurrent(
                display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT
            )
        }
    }

    private fun ensureSourceTexture() {
        if (sourceTexture != 0) return
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        if (ids[0] == 0) throw IllegalStateException("glGenTextures failed for source")
        sourceTexture = ids[0]
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sourceTexture)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    }

    private fun ensureOutputTarget(width: Int, height: Int) {
        if (targetTexture == 0) {
            val ids = IntArray(1)
            GLES20.glGenTextures(1, ids, 0)
            if (ids[0] == 0) throw IllegalStateException("glGenTextures failed for output")
            targetTexture = ids[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, targetTexture)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        }
        if (framebuffer == 0) {
            val ids = IntArray(1)
            GLES20.glGenFramebuffers(1, ids, 0)
            if (ids[0] == 0) throw IllegalStateException("glGenFramebuffers failed")
            framebuffer = ids[0]
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, framebuffer)
        if (targetWidth != width || targetHeight != height) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, targetTexture)
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0,
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
            )
            requireGlOk("Allocating output texture")
            targetWidth = width
            targetHeight = height
        }
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
            GLES20.GL_TEXTURE_2D, targetTexture, 0
        )
        val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
        if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
            throw IllegalStateException(
                "Output FBO incomplete: 0x${java.lang.Integer.toHexString(status)}"
            )
        }
    }

    private fun ensureReadBuffer(bytes: Int): ByteBuffer {
        val existing = readBuffer
        if (existing != null && existing.capacity() >= bytes) {
            existing.clear()
            return existing
        }
        return ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder()).also {
            readBuffer = it
        }
    }

    private fun ensurePixelArray(size: Int): IntArray {
        val existing = pixelArray
        if (existing != null && existing.size >= size) return existing
        return IntArray(size).also { pixelArray = it }
    }

    @Synchronized
    override fun close() {
        if (closed) return
        try {
            val canReleaseGl = display != EGL14.EGL_NO_DISPLAY &&
                eglContext != EGL14.EGL_NO_CONTEXT &&
                pbuffer != EGL14.EGL_NO_SURFACE &&
                try {
                    EGL14.eglMakeCurrent(display, pbuffer, pbuffer, eglContext)
                } catch (_: Throwable) {
                    false
                }

            if (canReleaseGl) {
                try {
                    program?.close()
                } catch (_: Throwable) {
                }
                try {
                    textureCache?.close()
                } catch (_: Throwable) {
                }
                if (framebuffer != 0) {
                    try {
                        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
                        GLES20.glDeleteFramebuffers(1, intArrayOf(framebuffer), 0)
                    } catch (_: Throwable) {
                    }
                }
                if (targetTexture != 0) {
                    try {
                        GLES20.glDeleteTextures(1, intArrayOf(targetTexture), 0)
                    } catch (_: Throwable) {
                    }
                }
                if (sourceTexture != 0) {
                    try {
                        GLES20.glDeleteTextures(1, intArrayOf(sourceTexture), 0)
                    } catch (_: Throwable) {
                    }
                }
                program = null
                textureCache = null
                EGL14.eglMakeCurrent(
                    display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT
                )
            } else {
                program = null
                textureCache = null
            }
            framebuffer = 0
            targetTexture = 0
            sourceTexture = 0
            targetWidth = 0
            targetHeight = 0
            readBuffer = null
            pixelArray = null

            if (pbuffer != EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(display, pbuffer)
                pbuffer = EGL14.EGL_NO_SURFACE
            }
            if (eglContext != EGL14.EGL_NO_CONTEXT) {
                EGL14.eglDestroyContext(display, eglContext)
                eglContext = EGL14.EGL_NO_CONTEXT
            }
            // Deliberately do not eglTerminate the process-wide default display: a live CameraX
            // preview EGL context may share it. Destroying our context frees all owned GL objects.
            display = EGL14.EGL_NO_DISPLAY
            config = null
        } finally {
            closed = true
        }
    }

    private fun initEgl() {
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
        display = localDisplay

        val attributes = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        if (!EGL14.eglChooseConfig(localDisplay, attributes, 0, configs, 0, 1, count, 0) ||
            count[0] < 1 || configs[0] == null
        ) {
            throw IllegalStateException("No RGBA8888 GLES2 pbuffer EGLConfig found")
        }
        val localConfig = configs[0]!!
        config = localConfig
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
    }

    private fun ensurePbuffer() {
        // The pbuffer only carries the EGL context; every pixel is rendered into the FBO with
        // its own exact-size attachment. A 1x1 pbuffer is therefore enough for any photo size
        // and avoids a second width*height*4 surface (up to ~256MB for an 8192px long side).
        if (pbuffer != EGL14.EGL_NO_SURFACE) return
        val localConfig = config ?: throw IllegalStateException("EGL config is not initialized")
        val created = tryCreatePbuffer(localConfig, 1, 1)
        if (created == null || created == EGL14.EGL_NO_SURFACE) {
            throw IllegalStateException(
                "eglCreatePbufferSurface failed: 0x${java.lang.Integer.toHexString(EGL14.eglGetError())}"
            )
        }
        if (!EGL14.eglMakeCurrent(display, created, created, eglContext)) {
            val code = EGL14.eglGetError()
            EGL14.eglDestroySurface(display, created)
            throw IllegalStateException(
                "eglMakeCurrent failed for pbuffer: 0x${java.lang.Integer.toHexString(code)}"
            )
        }
        pbuffer = created
        pbufferWidth = 1
        pbufferHeight = 1
    }

    private fun tryCreatePbuffer(localConfig: EGLConfig, width: Int, height: Int): EGLSurface? {
        val result = EGL14.eglCreatePbufferSurface(
            display, localConfig,
            intArrayOf(EGL14.EGL_WIDTH, width, EGL14.EGL_HEIGHT, height, EGL14.EGL_NONE), 0
        )
        if (result == null || result == EGL14.EGL_NO_SURFACE) {
            EGL14.eglGetError() // consume the failed attempt before the optional 1x1 fallback
            return null
        }
        return result
    }

    private fun ensureGlResources() {
        if (program == null) program = LutProgram.create(externalOes = false)
        if (textureCache == null) textureCache = LutTextureCache(context)
    }

    private fun isNeutral(preset: FilterPreset, lutIntensity: Float): Boolean {
        val hasActiveLut = !preset.lutAssetPath.isNullOrBlank() && lutIntensity > 0.001f
        if (hasActiveLut) return false
        return preset.temperature == 0f &&
            preset.exposure == 0f &&
            preset.contrast == 1f &&
            preset.saturation == 1f &&
            preset.vignette == 0f &&
            preset.grain == 0f
    }
}
