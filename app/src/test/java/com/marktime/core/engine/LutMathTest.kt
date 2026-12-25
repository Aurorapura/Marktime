package com.marktime.core.engine

import com.marktime.core.model.FilterCategory
import com.marktime.core.model.FilterPreset
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.math.abs
import kotlin.math.pow

class LutMathTest {
    private fun preset(
        lutIntensity: Float = 0.8f,
        exposure: Float = 0f,
        contrast: Float = 1f,
        saturation: Float = 1f,
        temperature: Float = 0f,
        vignette: Float = 0f,
        grain: Float = 0f
    ): FilterPreset = FilterPreset(
        id = "test",
        name = "Test",
        subtitle = "",
        category = enumValues<FilterCategory>().first(),
        lutAssetPath = null,
        lutIntensity = lutIntensity,
        exposure = exposure,
        contrast = contrast,
        saturation = saturation,
        temperature = temperature,
        vignette = vignette,
        grain = grain
    )

    private fun identityCube(size: Int, prefix: String = ""): String {
        val sb = StringBuilder()
        if (prefix.isNotEmpty()) {
            sb.append(prefix)
            if (!prefix.endsWith("\n")) sb.append('\n')
        }
        sb.append("LUT_3D_SIZE ").append(size).append('\n')
        val max = (size - 1).toFloat()
        for (b in 0 until size) {
            for (g in 0 until size) {
                for (r in 0 until size) {
                    sb.append(r / max).append(' ')
                        .append(g / max).append(' ')
                        .append(b / max).append('\n')
                }
            }
        }
        return sb.toString()
    }

    private fun assertComponents(
        expected: FloatArray,
        actual: FloatArray,
        offset: Int = 0,
        delta: Float = 1e-5f
    ) {
        assertTrue("actual array has enough elements", actual.size >= offset + expected.size)
        for (i in expected.indices) {
            assertEquals("component $i", expected[i], actual[offset + i], delta)
        }
    }

    private fun assertInvalidCube(cube: String) {
        try {
            LutParser.parse(cube)
            fail("Expected IllegalArgumentException for invalid cube")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }

    @Test
    fun parsesIdentityCubeInRFastestRowOrder() {
        val cube = identityCube(
            2,
            prefix = """
                # leading comment
                
                TITLE "Marktime identity"
                DOMAIN_MIN 0 0 0
                DOMAIN_MAX 2 2 2
            """.trimIndent()
        )
        val lut = LutParser.parse(cube)

        assertEquals(2, lut.size)
        assertEquals(24, lut.floats.size)
        assertComponents(floatArrayOf(0f, 0f, 0f), lut.floats, 0)
        assertComponents(floatArrayOf(1f, 0f, 0f), lut.floats, 3)
        assertComponents(floatArrayOf(0f, 1f, 0f), lut.floats, 6)
        assertComponents(floatArrayOf(1f, 1f, 0f), lut.floats, 9)
        assertComponents(floatArrayOf(0f, 0f, 1f), lut.floats, 12)

        assertComponents(floatArrayOf(0.25f, 0.5f, 0.75f), lut.sample(0.25f, 0.5f, 0.75f))
        assertComponents(floatArrayOf(0.5f, 0.5f, 0.5f), lut.sample(0.5f, 0.5f, 0.5f))

        val out = FloatArray(3)
        lut.sampleInto(1.4f, -0.2f, 0.6f, out)
        assertComponents(floatArrayOf(1f, 0f, 0.6f), out)
    }

    @Test
    fun trilinearInterpolatesAllThreeAxes() {
        val sb = StringBuilder("LUT_3D_SIZE 2\n")
        for (b in 0..1) {
            for (g in 0..1) {
                for (r in 0..1) {
                    sb.append(r * 0.5f).append(' ')
                        .append(g * 0.25f).append(' ')
                        .append(b * 0.75f).append('\n')
                }
            }
        }
        val lut = LutParser.parse(sb.toString())
        assertComponents(floatArrayOf(0.2f, 0.2f, 0.15f), lut.sample(0.4f, 0.8f, 0.2f))
        assertComponents(floatArrayOf(0.5f, 0f, 0.375f), lut.sample(2f, -1f, 0.5f))
    }

    @Test
    fun rejectsOneDimensionalAndIncompleteCubes() {
        assertInvalidCube("LUT_1D_SIZE 2\n0 0 0\n1 1 1\n")
        assertInvalidCube("LUT_3D_SIZE 2\n0 0 0\n")
        assertInvalidCube("0 0 0\n")
    }

    @Test
    fun identityLutAndIntensityMixMatchTheReferencePipeline() {
        val lut = LutParser.parse(identityCube(2))
        val source = floatArrayOf(0.2f, 0.4f, 0.6f)
        assertComponents(source, applyGrade(preset(lutIntensity = 0.7f), lut, source))

        val inverseRows = StringBuilder("LUT_3D_SIZE 2\n")
        for (b in 0..1) {
            for (g in 0..1) {
                for (r in 0..1) {
                    inverseRows.append(1 - r).append(' ')
                        .append(1 - g).append(' ')
                        .append(1 - b).append('\n')
                }
            }
        }
        val inverse = LutParser.parse(inverseRows.toString())
        // center(D) = D; mix(.2, .8, .5) = .5
        assertComponents(
            floatArrayOf(0.5f, 0.5f, 0.5f),
            applyGrade(preset(lutIntensity = 0.5f), inverse, source)
        )
    }

    @Test
    fun temperatureMovesRedAndBlueInOppositeDirections() {
        val out = applyGrade(
            preset(temperature = 0.5f),
            null,
            floatArrayOf(0.5f, 0.5f, 0.5f)
        )
        assertComponents(floatArrayOf(0.53f, 0.5f, 0.47f), out)
    }

    @Test
    fun exposureUsesGammaApproximationAndFinalClamp() {
        val out = applyGrade(
            preset(exposure = 1f),
            null,
            floatArrayOf(0.25f, 0.5f, 0.5f)
        )
        val factor = 2f.pow(0.75f)
        assertComponents(
            floatArrayOf(0.25f * factor, 0.5f * factor, 0.5f * factor),
            out,
            delta = 1e-5f
        )

        val bright = applyGrade(
            preset(exposure = 2f),
            null,
            floatArrayOf(0.9f, 0.9f, 0.9f)
        )
        assertComponents(floatArrayOf(1f, 1f, 1f), bright)
    }

    @Test
    fun contrastUsesThe045PivotAndClampsFinalValues() {
        val out = applyGrade(
            preset(contrast = 1.5f),
            null,
            floatArrayOf(0.25f, 0.45f, 0.5f)
        )
        assertComponents(floatArrayOf(0.15f, 0.45f, 0.525f), out)

        val extreme = applyGrade(
            preset(contrast = -4f),
            null,
            floatArrayOf(0.1f, 0.5f, 0.9f)
        )
        for (value in extreme) {
            assertTrue("value $value must be clamped to [0,1]", value in 0f..1f)
        }
        assertComponents(floatArrayOf(1f, 0.25f, 0f), extreme)
    }

    @Test
    fun saturationUsesRec709Luma() {
        val out = applyGrade(
            preset(saturation = 0f),
            null,
            floatArrayOf(0.8f, 0.4f, 0.2f)
        )
        val luma = 0.2126f * 0.8f + 0.7152f * 0.4f + 0.0722f * 0.2f
        assertComponents(floatArrayOf(luma, luma, luma), out)
    }

    @Test
    fun vignetteDarkensCornersButLeavesCenterUntouched() {
        val p = preset(vignette = 1f)
        val center = LutMath.applyGrade(
            p, null, floatArrayOf(0.8f, 0.8f, 0.8f),
            uvX = 0.5f, uvY = 0.5f
        )
        val corner = LutMath.applyGrade(
            p, null, floatArrayOf(0.8f, 0.8f, 0.8f),
            uvX = 1f, uvY = 1f
        )
        assertComponents(floatArrayOf(0.8f, 0.8f, 0.8f), center)
        assertTrue(corner[0] < center[0])
        assertComponents(floatArrayOf(0f, 0f, 0f), corner)
    }

    @Test
    fun grainIsDeterministicAndBoundedAtSixHundredths() {
        val a = LutMath.grainDelta(1f, 123.4f, 567.8f)
        val b = LutMath.grainDelta(1f, 123.4f, 567.8f)
        assertEquals(a, b, 0f)
        assertTrue(abs(a) <= 0.06f + 1e-6f)
        assertEquals(0f, LutMath.grainDelta(0f, 123.4f, 567.8f), 0f)

        val out = applyGrade(
            preset(grain = 1f),
            null,
            floatArrayOf(0.5f, 0.5f, 0.5f)
        )
        assertArrayEquals(floatArrayOf(out[0], out[0], out[0]), out, 0f)
        assertTrue(out.all { it in 0f..1f })
    }
}
