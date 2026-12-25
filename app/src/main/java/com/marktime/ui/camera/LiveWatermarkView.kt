package com.marktime.ui.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import com.marktime.core.model.TextStyleSpec
import com.marktime.core.model.WatermarkAnchor
import com.marktime.core.model.WatermarkSpec
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max

/**
 * Live watermark layer drawn straight on top of the CameraX PreviewView.
 *
 * It intentionally uses the same ratios as the exporter (short side × textSizeSpRatio,
 * anchor + offsetXRatio/offsetYRatio, maxWidthRatio wrapping, letterSpacing in em,
 * shadowRadiusRatio / strokeWidthRatio) so what you frame is what gets burned in by
 * core.watermark.WatermarkRenderer. Placeholders are filled with representative sample
 * values here only; the exported render resolves the real date/location/project context.
 *
 * NOTE for integrator: the live preview cannot preview LUT pixels (that is CameraX's job);
 * this view only owns the watermark over the preview surface.
 */
class LiveWatermarkView(context: Context) : View(context) {
    var spec: WatermarkSpec? = null
        set(value) { field = value; invalidate() }
    var showWatermark: Boolean = true
        set(value) { field = value; invalidate() }

    /**
     * Root-Y (px) of the bottom controls' ISO/EV row. Bottom-anchored watermarks end above
     * this line instead of using the full-bleed preview height (which reaches behind the
     * filter strip and the Import button). 0 until the first layout pass → fall back to the
     * view's own bottom.
     */
    var frameBottomPx: Float = 0f
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private var logoPath: String? = null
    private var logoBitmap: Bitmap? = null
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val logoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    override fun onDraw(canvas: Canvas) {
        val s = spec
        if (!showWatermark || s == null || !s.enabled || width == 0 || height == 0) return

        val now = System.currentTimeMillis()
        // The CameraX preview is full-bleed and taller than a 4:3 photo. Use a logical portrait
        // frame of the same width (height = width × 4/3, like the exporter's 960×1280 output)
        // whose bottom sits at the measured controls top. Text size and offsets are then the
        // exact same short-side ratios that WatermarkRenderer burns into the exported photo.
        val frameWidth = width.toFloat()
        val frameHeight = frameWidth * 4f / 3f
        val frameBottom = if (frameBottomPx > 0f) frameBottomPx.coerceAtMost(height.toFloat()) else height.toFloat()
        val frameTop = frameBottom - frameHeight
        val shortSide = minOf(frameWidth, frameHeight)
        val maxTextWidth = frameWidth * s.maxWidthRatio

        // 1) expand placeholder-bearing lines into rows
        data class Logical(val text: String, val style: TextStyleSpec)
        val logical = ArrayList<Logical>()
        for (line in s.lines) {
            val raw = (line.prefix + line.templateText).ifBlank { line.label }
            if (raw.isBlank()) continue
            sampleText(raw, now).split('\n').forEach { part ->
                if (part.isNotBlank()) logical.add(Logical(part.trimEnd(), line.style))
            }
        }
        if (logical.isEmpty()) return

        // 2) wrap each logical line to maxWidthRatio of the frame
        data class Row(val text: String, val style: TextStyleSpec, val size: Float, val width: Float)
        val rows = ArrayList<Row>()
        for (l in logical) {
            val size = max(9f, shortSide * l.style.textSizeSpRatio)
            val paint = textPaint(l.style, size, shortSide)
            var rest = l.text
            var guard = 0
            while (rest.isNotEmpty() && guard++ < 16) {
                val count = paint.breakText(rest, true, maxTextWidth, null).coerceAtLeast(1)
                val part = rest.substring(0, count)
                rows.add(Row(part, l.style, size, paint.measureText(part)))
                rest = rest.substring(count).trimStart()
            }
        }
        if (rows.isEmpty()) return

        // 3) logo measure
        val logo = loadLogo(s.logoPath)
        val logoH = if (logo != null) shortSide * s.logoHeightRatio else 0f
        val logoW = if (logo != null && logo.height > 0) {
            minOf(logoH * logo.width / logo.height, maxTextWidth)
        } else 0f
        val logoGap = if (logo != null) logoH * s.logoSpacingRatio else 0f

        var textHeight = 0f
        for (row in rows) textHeight += row.size * 1.24f + row.size * s.lineSpacingRatio * 0.35f
        val blockH = logoH + logoGap + textHeight
        val blockW = max(rows.maxOf { it.width }, logoW)

        // 4) anchor + offset. Horizontal position follows the frame width. Bottom anchors are
        //    placed against frameBottom (the safe area top measured by CameraScreen) using the
        //    logical frame height, so the film-date block stays clear of the ISO row, filter
        //    strip and Import button instead of sliding behind them.
        val bottomAnchored = s.anchor == WatermarkAnchor.BOTTOM_LEFT ||
            s.anchor == WatermarkAnchor.BOTTOM_RIGHT ||
            s.anchor == WatermarkAnchor.BOTTOM_CENTER
        val mx = s.offsetXRatio * frameWidth
        val my = s.offsetYRatio * (if (bottomAnchored) frameHeight else height.toFloat())
        val left = when (s.anchor) {
            WatermarkAnchor.TOP_RIGHT, WatermarkAnchor.BOTTOM_RIGHT -> frameWidth - mx - blockW
            WatermarkAnchor.TOP_CENTER, WatermarkAnchor.BOTTOM_CENTER, WatermarkAnchor.CENTER -> (frameWidth - blockW) / 2f
            else -> mx
        }
        val top = when (s.anchor) {
            WatermarkAnchor.BOTTOM_LEFT, WatermarkAnchor.BOTTOM_RIGHT, WatermarkAnchor.BOTTOM_CENTER ->
                (frameBottom - my - blockH).coerceAtLeast(0f)
            WatermarkAnchor.CENTER -> frameTop + (frameHeight - blockH) / 2f
            else -> my
        }
        val align = when (s.anchor) {
            WatermarkAnchor.TOP_RIGHT, WatermarkAnchor.BOTTOM_RIGHT -> Paint.Align.RIGHT
            WatermarkAnchor.TOP_CENTER, WatermarkAnchor.BOTTOM_CENTER, WatermarkAnchor.CENTER -> Paint.Align.CENTER
            else -> Paint.Align.LEFT
        }
        val anchorX = when (align) {
            Paint.Align.RIGHT -> left + blockW
            Paint.Align.CENTER -> left + blockW / 2f
            else -> left
        }

        canvas.save()
        if (s.rotationDeg != 0f) canvas.rotate(s.rotationDeg, left + blockW / 2f, top + blockH / 2f)

        // optional backing plate
        if (!s.backgroundColorHex.isNullOrBlank()) {
            val baseSize = rows.first().size
            val pad = baseSize * s.backgroundPaddingRatio
            val radius = max(0f, baseSize * s.backgroundCornerRatio)
            bgPaint.color = parseColor(s.backgroundColorHex, 0x66000000.toInt())
            canvas.drawRoundRect(
                RectF(left - pad, top - pad, left + blockW + pad, top + blockH + pad), radius, radius, bgPaint,
            )
        }

        var y = top
        if (logo != null) {
            val lx = when (align) {
                Paint.Align.RIGHT -> left + blockW - logoW
                Paint.Align.CENTER -> left + (blockW - logoW) / 2f
                else -> left
            }
            canvas.drawBitmap(logo, null, RectF(lx, y, lx + logoW, y + logoH), logoPaint)
            y += logoH + logoGap
        }

        for (row in rows) {
            val paint = textPaint(row.style, row.size, shortSide)
            paint.textAlign = align
            val baseline = y + row.size * 0.97f
            if (row.style.strokeEnabled) {
                val strokePaint = Paint(paint)
                strokePaint.style = Paint.Style.STROKE
                strokePaint.strokeWidth = max(1f, shortSide * row.style.strokeWidthRatio)
                strokePaint.strokeJoin = Paint.Join.ROUND
                strokePaint.color = withOpacity(parseColor(row.style.strokeColorHex, 0x80000000.toInt()), row.style.opacity)
                strokePaint.clearShadowLayer()
                canvas.drawText(row.text, anchorX, baseline, strokePaint)
            }
            canvas.drawText(row.text, anchorX, baseline, paint)
            y += row.size * 1.24f + row.size * s.lineSpacingRatio * 0.35f
        }
        canvas.restore()
    }

    private fun textPaint(style: TextStyleSpec, sizePx: Float, shortSide: Float): Paint {
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
        p.textSize = sizePx
        p.typeface = typefaceFor(style.fontFamily, style.bold)
        p.color = withOpacity(parseColor(style.colorHex, Color.WHITE), style.opacity)
        p.letterSpacing = style.letterSpacing
        if (style.shadowEnabled) {
            // Same geometry as WatermarkRenderer.drawPreparedLine: offsets are ratios of the
            // short side, and a zero dy falls back to 45% of the blur radius.
            val radius = max(1f, shortSide * style.shadowRadiusRatio)
            p.setShadowLayer(
                radius,
                style.shadowDx * shortSide,
                if (style.shadowDy == 0f) radius * 0.45f else style.shadowDy * shortSide,
                parseColor(style.shadowColorHex, Color.TRANSPARENT),
            )
        }
        return p
    }

    private fun loadLogo(path: String?): Bitmap? {
        if (path.isNullOrBlank()) { logoBitmap = null; logoPath = null; return null }
        if (path == logoPath) return logoBitmap
        logoPath = path
        logoBitmap = runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
        return logoBitmap
    }

    private fun typefaceFor(fontFamily: String, bold: Boolean): Typeface {
        val lower = fontFamily.lowercase(Locale.ROOT)
        val base: Typeface = when {
            fontFamily.startsWith("/") -> runCatching { Typeface.createFromFile(File(fontFamily)) }.getOrNull() ?: Typeface.SANS_SERIF
            lower == "serif" || (lower.contains("serif") && !lower.contains("sans")) -> Typeface.SERIF
            lower.contains("mono") -> Typeface.MONOSPACE
            else -> Typeface.SANS_SERIF
        }
        return Typeface.create(base, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun withOpacity(color: Int, opacity: Float): Int {
        val alpha = (Color.alpha(color) * opacity.coerceIn(0f, 1f)).toInt()
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun parseColor(hex: String?, fallback: Int): Int =
        runCatching { Color.parseColor(hex) }.getOrDefault(fallback)

    private fun sampleText(raw: String, now: Long): String {
        val token = Regex("\\{([^{}]+)\\}")
        return token.replace(raw) { m ->
            val key = m.groupValues[1]
            when {
                key == "date" -> SimpleDateFormat("yyyy.MM.dd", Locale.getDefault()).format(Date(now))
                key == "time" -> SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now))
                key == "datetime" -> SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.getDefault()).format(Date(now))
                key == "weekday" -> weekday(now)
                key == "location" -> "上海 · 徐汇"
                key == "latlng" -> "31.2304°N 121.4737°E"
                key == "project" -> "项目进度记录"
                key == "note" -> "今日现场记录"
                key == "weather" -> "晴 18°C"
                key == "sn" -> "LC-0001"
                key.startsWith("custom:") -> key.removePrefix("custom:").ifBlank { "自定义" }
                else -> m.value
            }
        }
    }

    private fun weekday(now: Long): String {
        return when (Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> "星期一"
            Calendar.TUESDAY -> "星期二"
            Calendar.WEDNESDAY -> "星期三"
            Calendar.THURSDAY -> "星期四"
            Calendar.FRIDAY -> "星期五"
            Calendar.SATURDAY -> "星期六"
            else -> "星期日"
        }
    }
}
