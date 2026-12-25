package com.marktime.core.watermark

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.CharacterStyle
import com.marktime.core.model.RenderContext
import com.marktime.core.model.TextStyleSpec
import com.marktime.core.model.WatermarkLine
import com.marktime.core.model.WatermarkSpec
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * 原图分辨率 Canvas 矢量水印渲染器（清晰、不拉伸）。
 *
 * 版式约定：
 * - 每行用各自 style.textSizeSpRatio * shortSide 建独立 TextPaint；行间距用该行字号 *
 *   spec.lineSpacingRatio（仅加在相邻两行之间，末行之后不加）。
 * - maxTextWidth = imageWidth * maxWidthRatio - 2 * cardPaddingX；有 Logo 时再扣掉 Logo 与间距，
 *   保证 anchor + block 不出界。正文字号过大时会整体等比缩放兜底。
 * - 背景卡片的水平内边距 = mainTextPx * backgroundPaddingRatio；垂直内边距 =
 *   mainTextPx * paddingRatio * 0.8f；圆角 = mainTextPx * backgroundCornerRatio。
 *   mainTextPx = shortSide * 第一条 line 的 textSizeSpRatio（无行时用 TextStyleSpec 默认值）。
 * - label 与正文用同一 TextPaint 与同一 StaticLayout（以 "label body" 拼接，首行左对齐），
 *   label 通过 RelativeAlphaSpan 把 alpha 再乘 0.72，正文 alpha = style.opacity。
 * - 绘制顺序：STROKE 描边 -> FILL + 阴影 -> （阴影自带填充）即完成；无描边时直接 FILL。
 * - Logo 高度 = shortSide * logoHeightRatio，宽度严格按原始宽高比；放文字块左侧、垂直居中，
 *   与文字块一起参与 anchor 定位。旋转时按旋转后的 AABB 再做一次 inner clamp。
 */
object WatermarkRenderer {

    private const val LABEL_ALPHA_FACTOR = 0.72f

    /** 只乘 alpha、不覆盖色相：不会破坏 STROKE pass 的 strokeColorHex。 */
    private class RelativeAlphaSpan(private val factor: Float) : CharacterStyle() {
        override fun updateDrawState(tp: TextPaint) {
            val color = tp.color
            val alpha = (Color.alpha(color) * factor + 0.5f).toInt().coerceIn(0, 255)
            tp.color = (color and 0x00FFFFFF) or (alpha shl 24)
        }
    }

    private class ResolvedLine(val line: WatermarkLine, val label: String, val body: String)

    private class PreparedLine(
        val layout: StaticLayout,
        val paint: TextPaint,
        val style: TextStyleSpec,
        val height: Float,
        val width: Float,
        val spacingAfter: Float
    )

    /**
     * 把水印画到 [canvas] 上。
     *
     * [appContext] 是可选的追加参数（有默认值，原来的 6 参调用保持源码兼容），仅用于加载
     * assets: 字体；不传时会使用 FontResolver 缓存的 applicationContext。
     */
    fun draw(
        canvas: Canvas,
        imageWidth: Int,
        imageHeight: Int,
        spec: WatermarkSpec,
        contextData: RenderContext,
        logoBitmap: Bitmap? = null,
        appContext: Context? = null
    ) {
        if (imageWidth <= 0 || imageHeight <= 0) return
        val shortSide = min(imageWidth, imageHeight).toFloat()
        if (shortSide <= 0f) return

        val context: Context? = appContext ?: FontResolver.cachedContext()
        val baseStyle = spec.lines.firstOrNull()?.style ?: TextStyleSpec()
        val mainTextPx = shortSide * baseStyle.textSizeSpRatio.coerceAtLeast(0.0001f)

        val backgroundArgb: Int? = parseColorOrNull(spec.backgroundColorHex)
            ?.takeIf { Color.alpha(it) > 0 }
        val hasBackground = backgroundArgb != null
        val cardPaddingX = mainTextPx * spec.backgroundPaddingRatio.coerceAtLeast(0f)
        val cardPaddingY = mainTextPx * spec.paddingRatio.coerceAtLeast(0f) * 0.8f

        val resolved = spec.lines.mapNotNull { line ->
            val (label, body) = PlaceholderResolver.lineDisplayText(line, contextData)
            if (body.isBlank()) null else ResolvedLine(line, label, body)
        }

        val logo: Bitmap? = logoBitmap?.takeIf {
            !it.isRecycled && it.width > 0 && it.height > 0 && spec.logoHeightRatio > 0f
        }
        var logoHeight = if (logo != null) shortSide * spec.logoHeightRatio.coerceAtLeast(0f) else 0f
        var logoWidth = if (logo != null) logoHeight * logo.width.toFloat() / logo.height.toFloat() else 0f
        val logoGap = if (logo != null) mainTextPx * spec.logoSpacingRatio.coerceAtLeast(0f) else 0f

        if (resolved.isEmpty()) {
            if (logo != null) {
                drawLogoOnly(canvas, imageWidth, imageHeight, spec, logo, logoWidth, logoHeight)
            }
            return
        }

        val widthRatio = spec.maxWidthRatio.takeIf { it > 0f }?.coerceAtMost(1f) ?: 0.88f
        val maxBlockWidth = imageWidth * widthRatio

        // 给文字预留宽度：扣掉两侧卡片 padding 与 Logo 占位，必要时等比缩小 Logo。
        var maxTextWidth = maxBlockWidth - 2f * cardPaddingX -
            (if (logo != null) logoWidth + logoGap else 0f)
        if (logo != null && maxTextWidth < maxBlockWidth * 0.25f) {
            val allowedLogoWidth = (maxBlockWidth * 0.75f - 2f * cardPaddingX - logoGap).coerceAtLeast(0f)
            if (logoWidth > allowedLogoWidth && logoWidth > 0f) {
                val scale = allowedLogoWidth / logoWidth
                logoWidth *= scale
                logoHeight *= scale
            }
            maxTextWidth = maxBlockWidth - 2f * cardPaddingX - logoWidth - logoGap
        }
        if (maxTextWidth < 1f) maxTextWidth = 1f
        val layoutWidth = maxTextWidth.toInt().coerceAtLeast(1)

        val prepared = ArrayList<PreparedLine>(resolved.size)
        var textBlockWidth = 0f

        for (resolvedLine in resolved) {
            val line = resolvedLine.line
            val style = line.style
            val sizePx = shortSide * style.textSizeSpRatio.coerceAtLeast(0.0001f)
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
            paint.textSize = sizePx
            val typeface = if (context != null) {
                FontResolver.resolve(context, style.fontFamily, style.bold)
            } else {
                FontResolver.resolveWithCachedContext(style.fontFamily, style.bold)
            }
            paint.typeface = typeface
            paint.isFakeBoldText = style.bold && (typeface.style and Typeface.BOLD) == 0
            paint.letterSpacing = style.letterSpacing
            paint.color = composeColor(style.colorHex, style.opacity)

            // label 与 body 只在这里拼接一次：label 只画一次（并用 alpha span 降权），
            // 后续 StaticLayout 只负责这一个文本串，绝不把 body 再画第二遍。
            val text = SpannableStringBuilder(WatermarkLineLayout.composeText(resolvedLine.label, resolvedLine.body))
            if (resolvedLine.label.isNotEmpty()) {
                text.setSpan(
                    RelativeAlphaSpan(LABEL_ALPHA_FACTOR),
                    0,
                    resolvedLine.label.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }

            val layout = StaticLayout.Builder
                .obtain(text, 0, text.length, paint, layoutWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setIncludePad(false)
                .setLineSpacing(0f, 1f)
                .setMaxLines(2)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()

            var lineWidth = 0f
            for (i in 0 until layout.lineCount) {
                lineWidth = max(lineWidth, layout.getLineWidth(i))
            }
            val lineHeight = layout.height.toFloat()
            if (lineWidth <= 0f || lineHeight <= 0f) continue

            val spacingAfter = sizePx * spec.lineSpacingRatio.coerceAtLeast(0f)
            prepared.add(PreparedLine(layout, paint, style, lineHeight, lineWidth, spacingAfter))
            textBlockWidth = max(textBlockWidth, lineWidth)
        }

        if (prepared.isEmpty()) {
            if (logo != null) {
                drawLogoOnly(canvas, imageWidth, imageHeight, spec, logo, logoWidth, logoHeight)
            }
            return
        }

        // 行高与行间距只在这里累计一次；下方绘制也用同一份 tops，避免两套公式漂移。
        val lineTops = WatermarkLineLayout.lineTops(
            heights = prepared.map { it.height },
            spacingAfter = prepared.map { it.spacingAfter }
        )
        val textBlockHeight = WatermarkLineLayout.blockHeight(
            heights = prepared.map { it.height },
            spacingAfter = prepared.map { it.spacingAfter }
        )

        val textPartWidth = if (hasBackground) textBlockWidth + 2f * cardPaddingX else textBlockWidth
        val textPartHeight = if (hasBackground) textBlockHeight + 2f * cardPaddingY else textBlockHeight
        val logoPartWidth = if (logo != null) logoWidth + logoGap else 0f
        val blockWidth = logoPartWidth + textPartWidth
        val blockHeight = max(textPartHeight, if (logo != null) logoHeight else 0f)
        if (blockWidth <= 0f || blockHeight <= 0f) return

        // 极端字号/行数下的兜底：整体等比缩到画面内。
        var fit = 1f
        if (blockWidth > imageWidth) fit = min(fit, imageWidth / blockWidth)
        if (blockHeight > imageHeight) fit = min(fit, imageHeight / blockHeight)
        val drawWidth = blockWidth * fit
        val drawHeight = blockHeight * fit

        val rect = WatermarkMath.computeBlockRect(imageWidth, imageHeight, drawWidth, drawHeight, spec)
        var bx = rect.left
        var by = rect.top
        val rotation = spec.rotationDeg
        if (rotation != 0f) {
            val center = centerInsideImage(
                imageWidth, imageHeight, drawWidth, drawHeight, rotation,
                bx + drawWidth / 2f, by + drawHeight / 2f
            )
            bx = center[0] - drawWidth / 2f
            by = center[1] - drawHeight / 2f
        }

        canvas.save()
        if (rotation != 0f) canvas.rotate(rotation, bx + drawWidth / 2f, by + drawHeight / 2f)
        canvas.translate(bx, by)
        if (fit != 1f) canvas.scale(fit, fit)

        // 以下均为 block 局部坐标（0..blockWidth / 0..blockHeight）。
        val textColumnLeft = logoPartWidth
        val textColumnTop = (blockHeight - textPartHeight) / 2f

        if (hasBackground && backgroundArgb != null) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            bgPaint.color = backgroundArgb
            val corner = mainTextPx * spec.backgroundCornerRatio.coerceAtLeast(0f)
            val radius = min(corner, min(textPartWidth, textPartHeight) / 2f)
            canvas.drawRoundRect(
                RectF(
                    textColumnLeft,
                    textColumnTop,
                    textColumnLeft + textPartWidth,
                    textColumnTop + textPartHeight
                ),
                radius,
                radius,
                bgPaint
            )
        }

        if (logo != null && logoWidth > 0f && logoHeight > 0f) {
            val logoLeft = 0f
            val logoTop = (blockHeight - logoHeight) / 2f
            val logoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(
                logo,
                null,
                RectF(logoLeft, logoTop, logoLeft + logoWidth, logoTop + logoHeight),
                logoPaint
            )
        }

        val textLeft = textColumnLeft + (if (hasBackground) cardPaddingX else 0f)
        val textTop = textColumnTop + (if (hasBackground) cardPaddingY else 0f)
        for (i in prepared.indices) {
            // 每行 Y 来自统一的 lineTops，不再用另一套 cursorY += height + spacing 递增。
            drawPreparedLine(canvas, prepared[i], textLeft, textTop + lineTops[i], shortSide)
        }

        canvas.restore()
    }

    private fun drawPreparedLine(
        canvas: Canvas,
        line: PreparedLine,
        x: Float,
        y: Float,
        shortSide: Float
    ) {
        val paint = line.paint
        val style = line.style
        canvas.save()
        canvas.translate(x, y)
        try {
            val strokeWidth = shortSide * style.strokeWidthRatio
            if (style.strokeEnabled && strokeWidth > 0f) {
                paint.clearShadowLayer()
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokeWidth
                paint.strokeJoin = Paint.Join.ROUND
                paint.strokeCap = Paint.Cap.ROUND
                paint.color = composeColor(style.strokeColorHex, style.opacity)
                line.layout.draw(canvas)
            }

            paint.style = Paint.Style.FILL
            paint.color = composeColor(style.colorHex, style.opacity)
            if (style.shadowEnabled) {
                val radius = max(shortSide * style.shadowRadiusRatio, 1f)
                val dx = style.shadowDx * shortSide
                val dy = if (style.shadowDy == 0f) radius * 0.45f else style.shadowDy * shortSide
                paint.setShadowLayer(
                    radius,
                    dx,
                    dy,
                    parseColorOrNull(style.shadowColorHex) ?: Color.TRANSPARENT
                )
            } else {
                paint.clearShadowLayer()
            }
            line.layout.draw(canvas)
        } finally {
            paint.clearShadowLayer()
            paint.style = Paint.Style.FILL
            canvas.restore()
        }
    }

    private fun drawLogoOnly(
        canvas: Canvas,
        imageWidth: Int,
        imageHeight: Int,
        spec: WatermarkSpec,
        logo: Bitmap,
        requestedWidth: Float,
        requestedHeight: Float
    ) {
        var lw = requestedWidth
        var lh = requestedHeight
        if (lw <= 0f || lh <= 0f) return
        val widthRatio = spec.maxWidthRatio.takeIf { it > 0f }?.coerceAtMost(1f) ?: 0.88f
        val maxBlockWidth = imageWidth * widthRatio
        if (lw > maxBlockWidth) {
            val scale = maxBlockWidth / lw
            lw *= scale
            lh *= scale
        }
        if (lh > imageHeight) {
            val scale = imageHeight / lh
            lw *= scale
            lh *= scale
        }
        val rect = WatermarkMath.computeBlockRect(imageWidth, imageHeight, lw, lh, spec)
        var bx = rect.left
        var by = rect.top
        val rotation = spec.rotationDeg
        if (rotation != 0f) {
            val center = centerInsideImage(
                imageWidth, imageHeight, lw, lh, rotation,
                bx + lw / 2f, by + lh / 2f
            )
            bx = center[0] - lw / 2f
            by = center[1] - lh / 2f
        }
        canvas.save()
        if (rotation != 0f) canvas.rotate(rotation, bx + lw / 2f, by + lh / 2f)
        canvas.drawBitmap(
            logo,
            null,
            RectF(bx, by, bx + lw, by + lh),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        )
        canvas.restore()
    }

    /** 计算旋转后 AABB 仍位于画面内时，block 中心应处的坐标。 */
    private fun centerInsideImage(
        imageWidth: Int,
        imageHeight: Int,
        blockW: Float,
        blockH: Float,
        rotationDeg: Float,
        defaultCenterX: Float,
        defaultCenterY: Float
    ): FloatArray {
        if (rotationDeg == 0f) return floatArrayOf(defaultCenterX, defaultCenterY)
        val radians = Math.toRadians(rotationDeg.toDouble())
        val cosValue = abs(cos(radians)).toFloat()
        val sinValue = abs(sin(radians)).toFloat()
        val halfW = (blockW * cosValue + blockH * sinValue) * 0.5f
        val halfH = (blockW * sinValue + blockH * cosValue) * 0.5f
        val cx = if (halfW * 2f >= imageWidth) {
            imageWidth * 0.5f
        } else {
            defaultCenterX.coerceIn(halfW, imageWidth - halfW)
        }
        val cy = if (halfH * 2f >= imageHeight) {
            imageHeight * 0.5f
        } else {
            defaultCenterY.coerceIn(halfH, imageHeight - halfH)
        }
        return floatArrayOf(cx, cy)
    }

    private fun parseColorOrNull(hex: String?): Int? {
        if (hex.isNullOrBlank()) return null
        return try {
            Color.parseColor(hex.trim())
        } catch (t: Throwable) {
            null
        }
    }

    /** 把 colorHex 的 alpha 乘以 opacity（颜色自带 alpha * style.opacity）。 */
    private fun composeColor(hex: String, opacity: Float): Int {
        val color = parseColorOrNull(hex) ?: Color.WHITE
        val baseAlpha = Color.alpha(color) / 255f
        val alpha = (baseAlpha * opacity.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (color and 0x00FFFFFF) or (alpha shl 24)
    }
}
