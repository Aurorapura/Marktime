package com.marktime.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.marktime.ui.theme.LabelMedium
import com.marktime.ui.theme.Marktime
import com.marktime.ui.theme.Motion
import com.marktime.ui.theme.SerifSpecimen
import com.marktime.ui.theme.MonoSmall
import com.marktime.ui.theme.Overline

/** Hand-drawn line glyphs (no emoji, no extended icon pack dependency). */
enum class MarktimeGlyph { CAMERA, GALLERY, BATCH, SLIDERS, GRID, FLASH, FLASH_OFF, WATERMARK, FOCUS, LOCK }

@Composable
fun MarktimeGlyph(
    glyph: MarktimeGlyph,
    tint: Color,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 1.5.dp,
) {
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val sw = strokeWidth.toPx()
        fun p(x: Float, y: Float) = Offset(x * u, y * u)
        fun col(alpha: Float = 1f) = tint.copy(alpha = tint.alpha * alpha)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float, alpha: Float = 1f) =
            drawLine(col(alpha), p(x1, y1), p(x2, y2), strokeWidth = sw, cap = StrokeCap.Round)
        fun rect(l: Float, t: Float, r: Float, b: Float, radius: Float = 2f, alpha: Float = 1f) =
            drawRoundRect(col(alpha), p(l, t), Size((r - l) * u, (b - t) * u), CornerRadius(radius * u), style = Stroke(sw))
        fun circle(cx: Float, cy: Float, rad: Float, filled: Boolean = false, alpha: Float = 1f) =
            drawCircle(col(alpha), rad * u, p(cx, cy), style = if (filled) Fill else Stroke(sw))
        fun lightning(alpha: Float = 1f) {
            val path = Path().apply {
                moveTo(13.2f * u, 2.2f * u); lineTo(5.2f * u, 13.2f * u); lineTo(10.9f * u, 13.2f * u)
                lineTo(9.8f * u, 21.8f * u); lineTo(18.8f * u, 10.4f * u); lineTo(12.8f * u, 10.4f * u)
                close()
            }
            drawPath(path, col(alpha), style = Fill)
        }
        when (glyph) {
            MarktimeGlyph.CAMERA -> {
                rect(3f, 8f, 21f, 19.5f, 2.4f)
                circle(12f, 13.7f, 3.6f)
                line(8.2f, 8f, 9.4f, 5.4f); line(9.4f, 5.4f, 14.6f, 5.4f); line(14.6f, 5.4f, 15.8f, 8f)
                circle(18f, 11f, 0.7f, filled = true)
            }
            MarktimeGlyph.GALLERY -> {
                rect(3f, 5f, 21f, 19f, 2.2f)
                circle(8f, 9.4f, 1.25f, filled = true)
                line(3.8f, 16.6f, 9.4f, 11.2f); line(9.4f, 11.2f, 12.8f, 14.6f)
                line(12.8f, 14.6f, 15.4f, 12.4f); line(15.4f, 12.4f, 20.2f, 17.1f)
                line(18.6f, 5f, 21f, 5f); line(21f, 5f, 21f, 7.4f)
            }
            MarktimeGlyph.BATCH -> {
                rect(8f, 3.4f, 20.6f, 16.4f, 2f)
                rect(3.4f, 7.6f, 16f, 20.6f, 2f)
                line(6.4f, 12.4f, 13f, 12.4f); line(6.4f, 15.8f, 10.4f, 15.8f)
            }
            MarktimeGlyph.SLIDERS -> {
                line(3f, 6.5f, 21f, 6.5f); circle(8.6f, 6.5f, 2.3f, filled = true)
                line(3f, 12f, 21f, 12f); circle(15f, 12f, 2.3f, filled = true)
                line(3f, 17.5f, 21f, 17.5f); circle(7.6f, 17.5f, 2.3f, filled = true)
            }
            MarktimeGlyph.GRID -> {
                rect(3.5f, 3.5f, 20.5f, 20.5f, 1.4f, alpha = 0.85f)
                line(9.2f, 3.5f, 9.2f, 20.5f, 0.7f); line(14.8f, 3.5f, 14.8f, 20.5f, 0.7f)
                line(3.5f, 9.2f, 20.5f, 9.2f, 0.7f); line(3.5f, 14.8f, 20.5f, 14.8f, 0.7f)
            }
            MarktimeGlyph.FLASH -> lightning()
            MarktimeGlyph.FLASH_OFF -> {
                lightning(0.45f)
                line(3.4f, 3.4f, 20.6f, 20.6f)
            }
            MarktimeGlyph.WATERMARK -> {
                rect(3.5f, 5f, 20.5f, 19f, 2.2f)
                line(7.4f, 9.3f, 16.6f, 9.3f); line(12f, 9.3f, 12f, 15.4f)
            }
            MarktimeGlyph.FOCUS -> {
                line(4f, 8f, 4f, 4f); line(4f, 4f, 8f, 4f)
                line(16f, 4f, 20f, 4f); line(20f, 4f, 20f, 8f)
                line(20f, 16f, 20f, 20f); line(20f, 20f, 16f, 20f)
                line(8f, 20f, 4f, 20f); line(4f, 20f, 4f, 16f)
                circle(12f, 12f, 1.6f, filled = true)
            }
            MarktimeGlyph.LOCK -> {
                rect(5.5f, 10.5f, 18.5f, 20.5f, 2.2f)
                drawArc(col(), 180f, 180f, false, p(8f, 4.4f), Size(8f * u, 9.4f * u), style = Stroke(sw, cap = StrokeCap.Round))
                line(12f, 14f, 12f, 17f)
            }
        }
    }
}

@Composable
fun MarktimeGlyphButton(
    glyph: MarktimeGlyph,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Marktime.colors.onSurface,
    glyphAlpha: Float = 1f,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, Motion.PressOut, label = "glyphPress")
    Box(
        modifier = modifier
            .size(48.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(24.dp))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        MarktimeGlyph(glyph, tint.copy(alpha = tint.alpha * glyphAlpha), Modifier.size(22.dp))
    }
}

/** Brand lockup used on top of camera HUD and app bars. */
@Composable
fun MarktimeWordmark(modifier: Modifier = Modifier, color: Color = Marktime.colors.onSurface) {
    Box(modifier) {
        Text("MARKTIME", style = SerifSpecimen, color = color, modifier = Modifier)
    }
}

/** The tiny red dot : the only brand mark allowed in dense layouts. */
@Composable
fun SignalDot(modifier: Modifier = Modifier, color: Color = Marktime.colors.accent, size: Dp = 6.dp) {
    Box(modifier.size(size).clip(RoundedCornerShape(size / 2)).background(color))
}

/** Two-line empty-state glyph: a thin viewfinder with a single horizon. */
@Composable
fun EmptyFrameGlyph(modifier: Modifier = Modifier, color: Color = Marktime.colors.outline, accent: Color = Marktime.colors.accent) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val sw = 1.dp.toPx()
        val pad = 10.dp.toPx()
        val l = pad; val t = pad; val r = w - pad; val b = h - pad
        // corner brackets
        val arm = minOf(w, h) * 0.16f
        fun corner(x: Float, y: Float, dx: Float, dy: Float) {
            drawLine(color, Offset(x, y), Offset(x + dx, y), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(color, Offset(x, y), Offset(x, y + dy), strokeWidth = sw, cap = StrokeCap.Round)
        }
        corner(l, t, arm, arm); corner(r, t, -arm, arm); corner(l, b, arm, -arm); corner(r, b, -arm, -arm)
        drawLine(color.copy(alpha = 0.5f), Offset(l + w * 0.16f, h * 0.62f), Offset(l + w * 0.36f, h * 0.48f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color.copy(alpha = 0.5f), Offset(l + w * 0.36f, h * 0.48f), Offset(l + w * 0.52f, h * 0.60f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color.copy(alpha = 0.5f), Offset(l + w * 0.52f, h * 0.60f), Offset(r - w * 0.18f, h * 0.42f), strokeWidth = sw, cap = StrokeCap.Round)
        drawCircle(accent, radius = 3.dp.toPx(), center = Offset(w * 0.68f, h * 0.30f))
        drawLine(color.copy(alpha = 0.25f), Offset(pad, h * 0.78f), Offset(w - pad, h * 0.78f), strokeWidth = sw)
    }
}
