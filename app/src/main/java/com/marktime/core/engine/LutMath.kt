package com.marktime.core.engine

import com.marktime.core.model.FilterPreset
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin grading reference. It runs in the same sRGB/gamma-encoded [0, 1] domain as the GLSL:
 * build the GPU shader from LutProgram's shared GLSL, and every constant below has a matching
 * literal there. This file deliberately has no Android imports so JVM tests can run standalone.
 */
object LutMath {
    const val CONTRAST_PIVOT = 0.45f
    const val TEMPERATURE_GAIN = 0.06f
    const val EXPOSURE_GAMMA = 0.75f
    const val GRAIN_MAX = 0.06f
    const val VIGNETTE_START = 0.25f
    const val VIGNETTE_END = 0.70710677f
    const val LUMA_R = 0.2126f
    const val LUMA_G = 0.7152f
    const val LUMA_B = 0.0722f

    /**
     * Full reference pipeline, ordered exactly like the shader:
     * temperature -> exposure -> LUT mix -> contrast -> saturation -> vignette -> grain -> clamp.
     * [uvX]/[uvY] are the normalized output coordinates used by the vignette; [grainX]/[grainY]
     * are the logical gl_FragCoord.xy values. The three-argument top-level overload uses the
     * image center for both.
     */
    fun applyGrade(
        preset: FilterPreset,
        lut: Lut3D?,
        inputRgb: FloatArray,
        uvX: Float = 0.5f,
        uvY: Float = 0.5f,
        grainX: Float = 0.5f,
        grainY: Float = 0.5f
    ): FloatArray {
        require(inputRgb.size >= 3) { "inputRgb must contain at least three components" }
        var r = inputRgb[0]
        var g = inputRgb[1]
        var b = inputRgb[2]

        // 1. Temperature: warm shifts red up and blue down by the same fixed amount as GLSL.
        if (preset.temperature != 0f) {
            val shift = preset.temperature * TEMPERATURE_GAIN
            r += shift
            b -= shift
        }

        // 2. Exposure: gamma-domain approximation, identical in both implementations.
        if (preset.exposure != 0f) {
            val factor = 2f.pow(preset.exposure * EXPOSURE_GAMMA)
            r *= factor
            g *= factor
            b *= factor
        }

        // 3. Lookup is clamped by sample(), then mixed with the pre-LUT value.
        if (lut != null) {
            val mix = clampUnit(preset.lutIntensity)
            if (mix > 0f) {
                val mapped = lut.sample(r, g, b)
                r += (clampUnit(mapped[0]) - r) * mix
                g += (clampUnit(mapped[1]) - g) * mix
                b += (clampUnit(mapped[2]) - b) * mix
            }
        }

        // 4. Contrast around the shared 0.45 pivot rather than mid-grey 0.5.
        val contrast = preset.contrast
        r = (r - CONTRAST_PIVOT) * contrast + CONTRAST_PIVOT
        g = (g - CONTRAST_PIVOT) * contrast + CONTRAST_PIVOT
        b = (b - CONTRAST_PIVOT) * contrast + CONTRAST_PIVOT

        // 5. Saturation around Rec.709 luma.
        val luma = LUMA_R * r + LUMA_G * g + LUMA_B * b
        val saturation = preset.saturation
        r = luma + (r - luma) * saturation
        g = luma + (g - luma) * saturation
        b = luma + (b - luma) * saturation

        // 6. Vignette uses normalized output UV distance from the image center.
        val vignette = vignetteFactor(uvX, uvY, preset.vignette)
        r *= vignette
        g *= vignette
        b *= vignette

        // 7. Monochrome film grain with a hash/normalize, bounded to +/- GRAIN_MAX.
        val delta = grainDelta(preset.grain, grainX, grainY)
        r += delta
        g += delta
        b += delta

        // 8. Final display clamp.
        return floatArrayOf(clampUnit(r), clampUnit(g), clampUnit(b))
    }

    /**
     * GLSL equivalent:
     * `1.0 - clamp(vignette, 0.0, 1.0) * smoothstep(0.25, 0.70710677, distance(uv, vec2(0.5)))`.
     */
    fun vignetteFactor(uvX: Float, uvY: Float, vignette: Float): Float {
        val dx = uvX - 0.5f
        val dy = uvY - 0.5f
        val distance = sqrt(dx * dx + dy * dy)
        val t = ((distance - VIGNETTE_START) / (VIGNETTE_END - VIGNETTE_START))
            .coerceIn(0f, 1f)
        val smooth = t * t * (3f - 2f * t)
        return 1f - clampUnit(vignette) * smooth
    }

    /** GLSL equivalent: `fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453)`. */
    fun grainHash(x: Float, y: Float): Float {
        val h = sin(x * 12.9898f + y * 78.233f) * 43758.5453f
        return h - floor(h)
    }

    /** Signed luminance delta shared by all three channels; |delta| is at most GRAIN_MAX. */
    fun grainDelta(grain: Float, x: Float, y: Float): Float {
        val amount = if (grain.isFinite()) grain.coerceIn(0f, 1f) else 0f
        return (grainHash(x, y) - 0.5f) * 2f * amount * GRAIN_MAX
    }

    private fun clampUnit(value: Float): Float = when {
        value.isNaN() -> 0f
        value <= 0f -> 0f
        value >= 1f -> 1f
        else -> value
    }
}

/** Public three-argument reference entry point required by the image pipeline/tests. */
fun applyGrade(preset: FilterPreset, lut: Lut3D?, inputRgb: FloatArray): FloatArray =
    LutMath.applyGrade(preset, lut, inputRgb)
