package com.marktime.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.marktime.ui.theme.MarktimeBrand
import com.marktime.ui.theme.Motion

/**
 * 76dp professional shutter: 3.5dp outer ring, 62dp inner disc, 62→54dp press in 70ms,
 * outer 0.96×, spring back on release. While capturing a thin accent arc orbits the ring.
 */
@Composable
fun ShutterButton(
    capturing: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: androidx.compose.ui.graphics.Color = MarktimeBrand.Paper,
    accent: androidx.compose.ui.graphics.Color = MarktimeBrand.Signal,
    progress: Float? = null,
    /** 内圆颜色：工作场景外环用冷银，内圆仍保持暖白。 */
    innerTint: androidx.compose.ui.graphics.Color = tint,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val innerScale by animateFloatAsState(
        targetValue = if (pressed) 54f / 62f else 1f,
        animationSpec = if (pressed) tween(Motion.Micro, easing = Motion.StandardEase) else Motion.PressOut,
        label = "shutterInner",
    )
    val outerScale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = Motion.PressOut,
        label = "shutterOuter",
    )
    val transition = rememberInfiniteTransition(label = "shutterBusy")
    val busyAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "busy",
    )
    Box(
        modifier = modifier
            .size(76.dp)
            .graphicsLayer { scaleX = outerScale; scaleY = outerScale; alpha = if (enabled) 1f else 0.45f }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = if (capturing) "正在处理" else "拍照" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.minDimension
            val sw = 3.5.dp.toPx()
            // outer ring
            drawCircle(tint.copy(alpha = 0.92f), radius = w / 2f - sw / 2f, style = Stroke(sw))
            // inner disc 62dp, shrinking to 54dp on press
            drawCircle(innerTint, radius = (w / 2f - sw - 3.5.dp.toPx()) * innerScale)
            if (capturing) {
                val topLeft = Offset(sw / 2f, sw / 2f)
                val arcSize = Size(w - sw, w - sw)
                if (progress != null) {
                    drawArc(accent, -90f, 360f * progress.coerceIn(0f, 1f), false, topLeft, arcSize, style = Stroke(sw, cap = StrokeCap.Round))
                } else {
                    drawArc(accent, busyAngle, 96f, false, topLeft, arcSize, style = Stroke(sw, cap = StrokeCap.Round))
                }
            }
        }
    }
}
