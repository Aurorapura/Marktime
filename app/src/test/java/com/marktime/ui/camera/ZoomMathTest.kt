package com.marktime.ui.camera

import org.junit.Assert.assertEquals
import org.junit.Test

class ZoomMathTest {
    @Test fun pinchInMultipliesCurrentRatio() {
        assertEquals(2f, computeNextZoom(1f, 2f, 1f, 3f), 0.0001f)
        assertEquals(2.5f, computeNextZoom(2f, 1.25f, 1f, 3f), 0.0001f)
    }

    @Test fun pinchOutMultipliesAndClampsAtMinimum() {
        assertEquals(1.5f, computeNextZoom(2f, 0.75f, 1f, 3f), 0.0001f)
        assertEquals(1f, computeNextZoom(1.2f, 0.4f, 1f, 3f), 0.0001f)
    }

    @Test fun pinchInClampsAtMaximum() {
        assertEquals(3f, computeNextZoom(2.6f, 2f, 1f, 3f), 0.0001f)
        assertEquals(10f, computeNextZoom(8f, 4f), 0.0001f)
    }

    @Test fun resultIsRoundedToTwoDecimals() {
        assertEquals(1.23f, computeNextZoom(1f, 1.2345f, 1f, 3f), 0.0001f)
        assertEquals(1.38f, computeNextZoom(1.5f, 0.923f, 1f, 3f), 0.0001f)
    }

    @Test fun invalidFactorDoesNotChangeZoom() {
        assertEquals(1.5f, computeNextZoom(1.5f, 0f, 1f, 3f), 0.0001f)
        assertEquals(1.5f, computeNextZoom(1.5f, Float.NaN, 1f, 3f), 0.0001f)
        assertEquals(1.5f, computeNextZoom(1.5f, 1f, 1f, 3f), 0.0001f)
    }
}
