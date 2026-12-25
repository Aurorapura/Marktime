package com.marktime.core.watermark

import com.marktime.core.model.WatermarkAnchor
import com.marktime.core.model.WatermarkSpec
import kotlin.math.max

/**
 * 纯数据矩形（像素坐标），与 android.graphics.RectF 字段语义一致。
 *
 * 刻意不 import android.*：普通 JVM 单元测试可以直接构造并断言坐标，不需要 Robolectric。
 * WatermarkRenderer 在绘制时会按需转换成 android.graphics.RectF。
 */
data class BlockRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
}

/**
 * 水印版式数学：只做纯数据计算，不 touch Canvas。
 */
object WatermarkMath {

    /**
     * 按 [WatermarkSpec.anchor] 计算水印整体 block 的左上角并返回轴对齐包围盒（未旋转）。
     *
     * 定位规则：
     * - 左列：offsetXRatio * imageW；右列：imageW - offsetXRatio * imageW - blockW；
     *   CENTER 类锚点：水平居中。
     * - 上行：offsetYRatio * imageH；下行：imageH - offsetYRatio * imageH - blockH；
     *   CENTER 锚点：垂直居中。
     * 最终 left/top 会被夹紧到画面内（block 尺寸大于画面时贴左上，不产生负坐标），
     * 因而大偏移或异常比例也不会把整个 block 推到画面外。
     */
    fun computeBlockRect(
        imageW: Int,
        imageH: Int,
        blockW: Float,
        blockH: Float,
        spec: WatermarkSpec
    ): BlockRect {
        if (imageW <= 0 || imageH <= 0) return BlockRect(0f, 0f, 0f, 0f)
        val w = imageW.toFloat()
        val h = imageH.toFloat()
        val bw = blockW.coerceAtLeast(0f)
        val bh = blockH.coerceAtLeast(0f)
        val maxLeft = max(0f, w - bw)
        val maxTop = max(0f, h - bh)
        val offsetX = spec.offsetXRatio.coerceAtLeast(0f)
        val offsetY = spec.offsetYRatio.coerceAtLeast(0f)

        val rawLeft = when (spec.anchor) {
            WatermarkAnchor.TOP_LEFT, WatermarkAnchor.BOTTOM_LEFT -> offsetX * w
            WatermarkAnchor.TOP_RIGHT, WatermarkAnchor.BOTTOM_RIGHT -> w - offsetX * w - bw
            WatermarkAnchor.TOP_CENTER, WatermarkAnchor.BOTTOM_CENTER, WatermarkAnchor.CENTER -> (w - bw) * 0.5f
            else -> offsetX * w
        }
        val rawTop = when (spec.anchor) {
            WatermarkAnchor.TOP_LEFT, WatermarkAnchor.TOP_RIGHT, WatermarkAnchor.TOP_CENTER -> offsetY * h
            WatermarkAnchor.BOTTOM_LEFT, WatermarkAnchor.BOTTOM_RIGHT, WatermarkAnchor.BOTTOM_CENTER -> h - offsetY * h - bh
            WatermarkAnchor.CENTER -> (h - bh) * 0.5f
            else -> offsetY * h
        }
        val left = rawLeft.coerceIn(0f, maxLeft)
        val top = rawTop.coerceIn(0f, maxTop)
        return BlockRect(left, top, left + bw, top + bh)
    }
}
