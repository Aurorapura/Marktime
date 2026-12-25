package com.marktime.core.watermark

import com.marktime.core.model.WatermarkAnchor
import com.marktime.core.model.WatermarkSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WatermarkMathTest {

    private val imageW = 4000
    private val imageH = 3000
    private val blockW = 800f
    private val blockH = 400f

    private fun spec(
        anchor: WatermarkAnchor,
        offsetX: Float = 0.05f,
        offsetY: Float = 0.05f
    ) = WatermarkSpec(anchor = anchor, offsetXRatio = offsetX, offsetYRatio = offsetY)

    private fun rect(anchor: WatermarkAnchor) =
        WatermarkMath.computeBlockRect(imageW, imageH, blockW, blockH, spec(anchor))

    @Test
    fun allSevenAnchorsStayInsideTheImage() {
        for (anchor in WatermarkAnchor.values()) {
            val r = rect(anchor)
            assertTrue("$anchor left=${r.left}", r.left >= 0f)
            assertTrue("$anchor top=${r.top}", r.top >= 0f)
            assertTrue("$anchor right=${r.right}", r.right <= imageW.toFloat())
            assertTrue("$anchor bottom=${r.bottom}", r.bottom <= imageH.toFloat())
            assertEquals(blockW, r.width, 0.01f)
            assertEquals(blockH, r.height, 0.01f)
        }
    }

    @Test
    fun offsetsMatchEachAnchor() {
        val mx = imageW * 0.05f
        val my = imageH * 0.05f

        val topLeft = rect(WatermarkAnchor.TOP_LEFT)
        assertEquals(mx, topLeft.left, 0.01f)
        assertEquals(my, topLeft.top, 0.01f)

        val topRight = rect(WatermarkAnchor.TOP_RIGHT)
        assertEquals(imageW - mx, topRight.right, 0.01f)
        assertEquals(my, topRight.top, 0.01f)

        val bottomLeft = rect(WatermarkAnchor.BOTTOM_LEFT)
        assertEquals(mx, bottomLeft.left, 0.01f)
        assertEquals(imageH - my, bottomLeft.bottom, 0.01f)

        val bottomRight = rect(WatermarkAnchor.BOTTOM_RIGHT)
        assertEquals(imageW - mx, bottomRight.right, 0.01f)
        assertEquals(imageH - my, bottomRight.bottom, 0.01f)

        val topCenter = rect(WatermarkAnchor.TOP_CENTER)
        assertEquals((imageW - blockW) / 2f, topCenter.left, 0.01f)
        assertEquals(my, topCenter.top, 0.01f)

        val bottomCenter = rect(WatermarkAnchor.BOTTOM_CENTER)
        assertEquals((imageW - blockW) / 2f, bottomCenter.left, 0.01f)
        assertEquals(imageH - my, bottomCenter.bottom, 0.01f)

        val center = rect(WatermarkAnchor.CENTER)
        assertEquals((imageW - blockW) / 2f, center.left, 0.01f)
        assertEquals((imageH - blockH) / 2f, center.top, 0.01f)
    }

    @Test
    fun anchorsPointInExpectedDirections() {
        val topLeft = rect(WatermarkAnchor.TOP_LEFT)
        val bottomRight = rect(WatermarkAnchor.BOTTOM_RIGHT)
        assertTrue(topLeft.left < imageW / 2f && topLeft.top < imageH / 2f)
        assertTrue(bottomRight.left > imageW / 2f && bottomRight.top > imageH / 2f)

        val center = rect(WatermarkAnchor.CENTER)
        assertEquals(imageW / 2f, center.centerX, 0.01f)
        assertEquals(imageH / 2f, center.centerY, 0.01f)
    }

    @Test
    fun largeOffsetsAreClampedInsideTheImage() {
        for (anchor in WatermarkAnchor.values()) {
            val r = WatermarkMath.computeBlockRect(imageW, imageH, blockW, blockH, spec(anchor, 5f, 5f))
            assertTrue(r.left >= 0f)
            assertTrue(r.top >= 0f)
            assertTrue(r.right <= imageW.toFloat())
            assertTrue(r.bottom <= imageH.toFloat())
        }
    }
}
