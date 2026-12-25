package com.marktime.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.marktime.ui.theme.LocalReducedMotion
import com.marktime.ui.theme.MarktimeBrand
import com.marktime.ui.theme.Motion

/** Process-wide latch: the boot sequence never replays on rotation / background return. */
object BootState {
    @Volatile
    var played: Boolean = false
}

private val bootArcEase = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

private fun backOut(x: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val p = x - 1f
    return 1f + c3 * p * p * p + c1 * p * p
}

private fun seg(t: Float, from: Float, to: Float): Float = ((t - from) / (to - from)).coerceIn(0f, 1f)

/**
 * 0–960ms boot: aperture ring sweep → rotate/settle → spring dot → wordmark.
 * Drawn 108dp viewbox. Owner calls onFinished exactly once at 960ms (or immediately for reduced motion).
 */
@Composable
fun BootOverlay(onFinished: () -> Unit) {
    val reduced = LocalReducedMotion.current
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        if (reduced || BootState.played) {
            onFinished()
            return@LaunchedEffect
        }
        BootState.played = true
        val start = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            t = (now - start) / 1_000_000f
            if (t >= Motion.BootTotal) break
        }
        t = Motion.BootTotal.toFloat()
        onFinished()
    }

    val ringAlpha = seg(t, 0f, 120f)
    val sweep = bootArcEase.transform(seg(t, 0f, 300f))
    val petalsAlpha = seg(t, 150f, 350f)
    val rotation = -45f + 45f * Motion.EnterEase.transform(seg(t, 150f, 650f))
    val markScale = 0.86f + 0.14f * backOut(seg(t, 150f, 560f))
    val focusAlpha = seg(t, 180f, 320f)
    val dotAlpha = seg(t, 300f, 380f)
    val dotScale = backOut(seg(t, 300f, 560f)).coerceIn(0f, 1.6f)
    val wordAlpha = seg(t, 450f, 650f)
    val wordShift = 8f * (1f - Motion.EnterEase.transform(seg(t, 450f, 750f)))
    val subAlpha = seg(t, 500f, 700f)
    val fade = 1f - seg(t, 800f, 960f)

    Box(
        Modifier
            .fillMaxSize()
            .background(MarktimeBrand.Ink)
            .zIndex(10f)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = (-22).dp)
                .graphicsLayer { alpha = fade },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Canvas(Modifier.size(108.dp)) {
                val u = size.minDimension / 108f
                val c = Offset(54f * u, 54f * u)
                val paper = MarktimeBrand.Paper
                val arcTopLeft = Offset(24f * u, 24f * u)
                val arcSize = Size(60f * u, 60f * u)
                // faint complete rail behind the sweeping ring
                drawArc(paper.copy(alpha = 0.07f * ringAlpha), -90f, 360f, false, arcTopLeft, arcSize, style = Stroke(2f * u))
                withTransform({
                    rotate(degrees = rotation, pivot = c)
                    scale(scaleX = markScale, scaleY = markScale, pivot = c)
                }) {
                    // outer aperture ring — sweep 0→360 in 300ms
                    drawArc(
                        color = paper.copy(alpha = ringAlpha),
                        startAngle = -90f,
                        sweepAngle = 360f * sweep,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = 5f * u, cap = StrokeCap.Round),
                    )
                    // 6 aperture blades: regular hexagon, each vertex extending the previous edge
                    val hex = arrayOf(
                        66f to 54f, 60f to 64.392f, 48f to 64.392f,
                        42f to 54f, 48f to 43.608f, 60f to 43.608f,
                    )
                    for (i in 0 until 6) {
                        val cur = hex[i]
                        val prev = hex[(i + 5) % 6]
                        val extX = 2f * cur.first - prev.first
                        val extY = 2f * cur.second - prev.second
                        drawLine(
                            color = paper.copy(alpha = 0.9f * petalsAlpha),
                            start = Offset(cur.first * u, cur.second * u),
                            end = Offset(extX * u, extY * u),
                            strokeWidth = 4f * u,
                            cap = StrokeCap.Round,
                        )
                        val next = hex[(i + 1) % 6]
                        drawLine(
                            color = paper.copy(alpha = 0.34f * petalsAlpha),
                            start = Offset(cur.first * u, cur.second * u),
                            end = Offset(next.first * u, next.second * u),
                            strokeWidth = 1.5f * u,
                            cap = StrokeCap.Round,
                        )
                    }
                    // thin focus ring
                    drawCircle(paper.copy(alpha = 0.5f * petalsAlpha), radius = 19f * u, center = c, style = Stroke(1.2f * u))
                }
                // signal dot springs in at 300ms
                drawCircle(
                    color = MarktimeBrand.Signal.copy(alpha = dotAlpha),
                    radius = 4.5f * u * dotScale,
                    center = c,
                )
                if (dotScale > 0.2f) {
                    drawCircle(
                        color = MarktimeBrand.Signal.copy(alpha = 0.25f * dotAlpha),
                        radius = 8f * u * dotScale,
                        center = c,
                        style = Stroke(1f * u),
                    )
                }
            }
            Spacer(Modifier.height(26.dp))
            Text(
                text = "MARKTIME",
                color = MarktimeBrand.Paper.copy(alpha = wordAlpha * fade),
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Medium,
                fontSize = 22.sp,
                letterSpacing = 5.sp,
                modifier = Modifier.graphicsLayer { translationY = wordShift.dp.toPx() },
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "时痕",
                color = MarktimeBrand.Paper.copy(alpha = (0.56f * subAlpha) * fade),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                fontSize = 8.sp,
                letterSpacing = 2.4.sp,
            )
        }
        Text(
            text = "MIT OPEN SOURCE  ·  ON-DEVICE  ·  NO ADS",
            color = MarktimeBrand.Paper.copy(alpha = 0.36f * fade),
            fontFamily = FontFamily.Monospace,
            fontSize = 8.sp,
            letterSpacing = 1.4.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 36.dp),
        )
    }
}
