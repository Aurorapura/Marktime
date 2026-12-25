package com.marktime.core.engine

import android.opengl.GLES11Ext
import android.opengl.GLES20
import com.marktime.core.model.FilterPreset
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/** Throws with the GL error code after an operation that must have succeeded. */
internal fun requireGlOk(operation: String) {
    val error = GLES20.glGetError()
    if (error != GLES20.GL_NO_ERROR) {
        throw IllegalStateException(
            "$operation failed (GL error 0x${java.lang.Integer.toHexString(error)})"
        )
    }
}

private val PRECISION_FRAGMENT = """
    #ifdef GL_FRAGMENT_PRECISION_HIGH
    precision highp float;
    #else
    precision mediump float;
    #endif
""".trimIndent()

/**
 * Shared GLSL grading core. It mirrors LutMath.applyGrade step for step and must be the only
 * grading body used by both the offscreen bitmap shader and the CameraX external-OES shader.
 *
 * The LUT is an RGBA_8888 2D atlas of width N*N and height N. G is the atlas row, and within
 * each row the slices are laid out as b = 0..N-1 with N texels per slice:
 *     texel index = y * (N*N) + b * N + r
 * Hardware bilinear filtering interpolates R/G at exact texel centers; B is interpolated by
 * mixing the two adjacent slice samples. This is the same trilinear lookup as Lut3D.sample().
 */
private val GRADING_COMMON_GLSL = """
    uniform float uTemperature;
    uniform float uExposure;
    uniform float uContrast;
    uniform float uSaturation;
    uniform float uVignette;
    uniform float uGrain;
    uniform float uLutMix;
    uniform float uLutSize;
    uniform sampler2D uLutTex;

    float marktime_hash(vec2 p) {
        float h = sin(p.x * 12.9898 + p.y * 78.233) * 43758.5453;
        return h - floor(h);
    }

    vec3 marktime_lutColor(vec3 c) {
        float n = uLutSize;
        float last = n - 1.0;
        float rr = clamp(c.r, 0.0, 1.0);
        float gg = clamp(c.g, 0.0, 1.0);
        float bb = clamp(c.b, 0.0, 1.0);
        float bScaled = bb * last;
        float b0 = floor(bScaled);
        float b1 = min(b0 + 1.0, last);
        float f = bScaled - b0;
        float atlasWidth = n * n;
        vec2 uv0 = vec2((b0 * n + rr * last + 0.5) / atlasWidth,
                        (gg * last + 0.5) / n);
        vec2 uv1 = vec2((b1 * n + rr * last + 0.5) / atlasWidth,
                        (gg * last + 0.5) / n);
        vec3 c0 = texture2D(uLutTex, uv0).rgb;
        vec3 c1 = texture2D(uLutTex, uv1).rgb;
        return clamp(mix(c0, c1, f), 0.0, 1.0);
    }

    vec3 marktime_grade(vec3 base, vec2 outUv) {
        vec3 c = base;
        // Uniform branches let the GPU skip pow()/sin()/smoothstep() entirely for the neutral
        // value of a control. A preset with grain=0 and exposure=0 (the default "original")
        // otherwise pays for a full-frame sin() + pow() on every preview frame.
        if (uTemperature != 0.0) {
            c.r += uTemperature * 0.06;
            c.b -= uTemperature * 0.06;
        }
        if (uExposure != 0.0) {
            c *= pow(2.0, uExposure * 0.75);
        }
        if (uLutMix > 0.0) {
            c = mix(c, marktime_lutColor(c), uLutMix);
        }
        if (uContrast != 1.0) {
            c = (c - vec3(0.45)) * uContrast + vec3(0.45);
        }
        if (uSaturation != 1.0) {
            float luma = dot(c, vec3(0.2126, 0.7152, 0.0722));
            c = vec3(luma) + (c - vec3(luma)) * uSaturation;
        }
        if (uVignette > 0.0) {
            float dist = distance(outUv, vec2(0.5));
            float vig = 1.0 - clamp(uVignette, 0.0, 1.0) * smoothstep(0.25, 0.70710677, dist);
            c *= vig;
        }
        if (uGrain > 0.0) {
            float n = marktime_hash(gl_FragCoord.xy);
            c += vec3((n - 0.5) * 2.0 * clamp(uGrain, 0.0, 1.0) * 0.06);
        }
        return clamp(c, 0.0, 1.0);
    }
""".trimIndent()

private val VERTEX_BITMAP = """
    attribute vec2 aPos;
    attribute vec2 aTexCoord;
    uniform float uFlipY;
    varying vec2 vTexCoord;
    varying vec2 vOutUv;

    void main() {
        gl_Position = vec4(aPos, 0.0, 1.0);
        vOutUv = aTexCoord;
        vTexCoord = vec2(aTexCoord.x,
                         uFlipY > 0.5 ? 1.0 - aTexCoord.y : aTexCoord.y);
    }
""".trimIndent()

private val VERTEX_OES = """
    attribute vec2 aPos;
    attribute vec2 aTexCoord;
    uniform mat4 uTexMatrix;
    varying vec2 vTexCoord;
    varying vec2 vOutUv;

    void main() {
        gl_Position = vec4(aPos, 0.0, 1.0);
        vOutUv = aTexCoord;
        vTexCoord = (uTexMatrix * vec4(aTexCoord, 0.0, 1.0)).xy;
    }
""".trimIndent()

private val FRAGMENT_BITMAP = listOf(
    PRECISION_FRAGMENT,
    """
    varying vec2 vTexCoord;
    varying vec2 vOutUv;
    uniform sampler2D uTexture;
    """.trimIndent(),
    GRADING_COMMON_GLSL,
    """
    void main() {
        vec3 base = texture2D(uTexture, vTexCoord).rgb;
        gl_FragColor = vec4(marktime_grade(base, vOutUv), 1.0);
    }
    """.trimIndent()
).joinToString("\n")

private val FRAGMENT_OES = listOf(
    // This extension directive must precede every non-preprocessor token in the shader.
    "#extension GL_OES_EGL_image_external : require",
    PRECISION_FRAGMENT,
    """
    varying vec2 vTexCoord;
    varying vec2 vOutUv;
    uniform samplerExternalOES uCameraTex;
    """.trimIndent(),
    GRADING_COMMON_GLSL,
    """
    void main() {
        vec3 base = texture2D(uCameraTex, vTexCoord).rgb;
        gl_FragColor = vec4(marktime_grade(base, vOutUv), 1.0);
    }
    """.trimIndent()
).joinToString("\n")

/**
 * GLES 2.0 full-screen-quad program for both bitmap textures and CameraX external OES input.
 * [create] compiles and links synchronously; shader compile/link errors throw IllegalStateException
 * with the driver info log attached.
 */
internal class LutProgram private constructor(
    private val externalOes: Boolean,
    private val programId: Int
) : AutoCloseable {
    private val uniformLocations = HashMap<String, Int>()
    private var closed = false

    // Resolved once at program creation: draw() runs per preview frame and must not do string
    // map lookups / glGetUniformLocation calls in the hot path.
    private var uTexture = -1
    private var uLutTex = -1
    private var uTemperature = -1
    private var uExposure = -1
    private var uContrast = -1
    private var uSaturation = -1
    private var uVignette = -1
    private var uGrain = -1
    private var uLutMix = -1
    private var uLutSize = -1
    private var uTexMatrix = -1
    private var uFlipY = -1

    private val vertexBuffer: FloatBuffer = floatBuffer(
        -1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f
    )
    private val texCoordBuffer: FloatBuffer = floatBuffer(
        0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f
    )

    init {
        GLES20.glUseProgram(programId)
        uTexture = uniform(if (externalOes) "uCameraTex" else "uTexture")
        uLutTex = uniform("uLutTex")
        uTemperature = uniform("uTemperature")
        uExposure = uniform("uExposure")
        uContrast = uniform("uContrast")
        uSaturation = uniform("uSaturation")
        uVignette = uniform("uVignette")
        uGrain = uniform("uGrain")
        uLutMix = uniform("uLutMix")
        uLutSize = uniform("uLutSize")
        if (externalOes) {
            uTexMatrix = uniform("uTexMatrix")
        } else {
            uFlipY = uniform("uFlipY")
        }
        GLES20.glUniform1i(uTexture, 0)
        GLES20.glUniform1i(uLutTex, 1)
    }

    /**
     * Draws the full-screen triangle strip. [textureMatrix] is the SurfaceTexture transform
     * already combined through SurfaceOutput.updateTransformMatrix (OES program only).
     * [flipY] flips only the sampled Y coordinate in the bitmap program; the vignette still uses
     * unflipped normalized output coordinates.
     */
    fun draw(
        textureId: Int,
        lutTextureId: Int,
        preset: FilterPreset,
        lutMix: Float,
        lutSize: Int,
        textureMatrix: FloatArray?,
        flipY: Boolean = false
    ) {
        check(!closed) { "LutProgram is closed" }
        GLES20.glUseProgram(programId)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(
            if (externalOes) GLES11Ext.GL_TEXTURE_EXTERNAL_OES else GLES20.GL_TEXTURE_2D,
            textureId
        )
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTextureId)
        GLES20.glUniform1i(uTexture, 0)
        GLES20.glUniform1i(uLutTex, 1)

        setFloat(uTemperature, preset.temperature)
        setFloat(uExposure, preset.exposure)
        setFloat(uContrast, preset.contrast)
        setFloat(uSaturation, preset.saturation)
        setFloat(uVignette, preset.vignette)
        setFloat(uGrain, preset.grain)
        setFloat(uLutMix, if (lutMix.isFinite()) lutMix.coerceIn(0f, 1f) else 0f)
        setFloat(uLutSize, lutSize.toFloat().coerceAtLeast(2f))

        if (externalOes) {
            GLES20.glUniformMatrix4fv(
                uTexMatrix, 1, false, textureMatrix ?: IDENTITY_MATRIX, 0
            )
        } else {
            setFloat(uFlipY, if (flipY) 1f else 0f)
        }

        GLES20.glEnableVertexAttribArray(ATTR_POSITION)
        GLES20.glEnableVertexAttribArray(ATTR_TEX_COORD)
        vertexBuffer.position(0)
        texCoordBuffer.position(0)
        GLES20.glVertexAttribPointer(
            ATTR_POSITION, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer
        )
        GLES20.glVertexAttribPointer(
            ATTR_TEX_COORD, 2, GLES20.GL_FLOAT, false, 0, texCoordBuffer
        )
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(ATTR_TEX_COORD)
        GLES20.glDisableVertexAttribArray(ATTR_POSITION)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    }

    override fun close() {
        if (closed) return
        closed = true
        GLES20.glDeleteProgram(programId)
    }

    private fun uniform(name: String): Int {
        uniformLocations[name]?.let { return it }
        val location = GLES20.glGetUniformLocation(programId, name)
        uniformLocations[name] = location
        return location
    }

    private fun setFloat(location: Int, value: Float) {
        if (location >= 0) GLES20.glUniform1f(location, value)
    }

    private fun floatBuffer(vararg values: Float): FloatBuffer =
        ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder())
            .asFloatBuffer().apply {
                put(values)
                position(0)
            }

    companion object {
        private const val ATTR_POSITION = 0
        private const val ATTR_TEX_COORD = 1

        private val IDENTITY_MATRIX = floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 0f, 0f, 1f
        )

        fun create(externalOes: Boolean): LutProgram {
            val vertexSource = if (externalOes) VERTEX_OES else VERTEX_BITMAP
            val fragmentSource = if (externalOes) FRAGMENT_OES else FRAGMENT_BITMAP
            val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, "vertex", vertexSource)
            var fragmentShader = 0
            var programId = 0
            try {
                fragmentShader = compileShader(
                    GLES20.GL_FRAGMENT_SHADER, "fragment", fragmentSource
                )
                programId = GLES20.glCreateProgram()
                if (programId == 0) {
                    throw IllegalStateException("glCreateProgram failed for LutProgram")
                }
                GLES20.glAttachShader(programId, vertexShader)
                GLES20.glAttachShader(programId, fragmentShader)
                GLES20.glBindAttribLocation(programId, ATTR_POSITION, "aPos")
                GLES20.glBindAttribLocation(programId, ATTR_TEX_COORD, "aTexCoord")
                GLES20.glLinkProgram(programId)

                val status = IntArray(1)
                GLES20.glGetProgramiv(programId, GLES20.GL_LINK_STATUS, status, 0)
                if (status[0] != GLES20.GL_TRUE) {
                    val log = GLES20.glGetProgramInfoLog(programId)
                    throw IllegalStateException("LutProgram link failed:\n$log")
                }
                return LutProgram(externalOes, programId)
            } catch (t: Throwable) {
                if (programId != 0) GLES20.glDeleteProgram(programId)
                throw t
            } finally {
                if (fragmentShader != 0) GLES20.glDeleteShader(fragmentShader)
                GLES20.glDeleteShader(vertexShader)
            }
        }

        private fun compileShader(type: Int, label: String, source: String): Int {
            val shader = GLES20.glCreateShader(type)
            if (shader == 0) {
                throw IllegalStateException("glCreateShader failed for $label shader")
            }
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            val status = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
            if (status[0] != GLES20.GL_TRUE) {
                val log = GLES20.glGetShaderInfoLog(shader)
                GLES20.glDeleteShader(shader)
                throw IllegalStateException("$label shader compile failed:\n$log")
            }
            return shader
        }
    }
}
