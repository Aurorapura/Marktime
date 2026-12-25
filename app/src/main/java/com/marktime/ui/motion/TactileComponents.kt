package com.marktime.ui.motion

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Indication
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
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.marktime.ui.theme.LocalReducedMotion

/**
 * Physical press feedback for any surface that is already clickable elsewhere.
 *
 * Order matters: apply this BEFORE (outside) `clickable`, and give both the same
 * [interactionSource] so the ripple/indication of the clickable sees the same press.
 *
 *  - Press-in is a 110ms mechanical tween (no springy press-down).
 *  - Release uses [MarktimeMotion.Press] (0.85 / 650), so it settles without a visible
 *    second bounce.
 *  - Only `graphicsLayer.scaleX/Y` are animated. The optional dim layer and press outline
 *    are drawn in `drawWithContent`, so nothing relayouts per frame.
 *
 * @param interactionSource share the caller's source to avoid a second, conflicting
 *   ripple. Pass `null` to let this modifier own one.
 * @param pressedScale scale while pressed. 0.965 is intentionally subtle.
 * @param pressedDim black overlay alpha at full press (0.06 is a local dim, never a flash).
 * @param shape clipping shape, also the geometry of the optional press outline.
 * @param borderColor outline colour; its own alpha is the maximum press-outline alpha.
 */
fun Modifier.tactilePress(
    interactionSource: MutableInteractionSource? = null,
    enabled: Boolean = true,
    pressedScale: Float = 0.965f,
    pressedDim: Float = 0.06f,
    shape: Shape = RectangleShape,
    borderColor: Color = Color.Transparent,
    borderWidth: Dp = 1.dp,
    pressDurationMs: Int = MarktimeMotion.MICRO,
    releaseSpring: SpringSpec<Float> = MarktimeMotion.Press,
): Modifier = composed {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val isPressed by source.collectIsPressedAsState()
    val active = isPressed && enabled
    val reduced = LocalReducedMotion.current

    val scaleState = animateFloatAsState(
        targetValue = if (active && !reduced) pressedScale else 1f,
        animationSpec = if (active) tween(pressDurationMs, easing = MarktimeMotion.Shutter) else releaseSpring,
        label = "tactilePressScale",
    )
    val dimState = animateFloatAsState(
        targetValue = if (active && !reduced) pressedDim else 0f,
        animationSpec = if (active) tween(pressDurationMs, easing = MarktimeMotion.Shutter) else releaseSpring,
        label = "tactilePressDim",
    )

    this
        .graphicsLayer {
            scaleX = scaleState.value
            scaleY = scaleState.value
            this.shape = shape
            clip = true
        }
        .drawWithContent {
            drawContent()
            val dim = dimState.value
            if (dim > 0.001f) {
                drawRect(color = Color.Black.copy(alpha = dim))
            }
            if (borderColor.alpha > 0f && borderWidth > 0.dp) {
                val scale = scaleState.value
                val progress = if (pressedScale < 1f) {
                    ((1f - scale) / (1f - pressedScale)).coerceIn(0f, 1f)
                } else {
                    0f
                }
                if (progress > 0.001f) {
                    drawShapeStroke(
                        shape = shape,
                        color = borderColor.copy(alpha = borderColor.alpha * progress),
                        width = borderWidth.toPx(),
                    )
                }
            }
        }
}

/**
 * `tactilePress` + click without a ripple. This is the drop-in replacement for the
 * `Modifier.clickable(...indication = null...)` used by the project's custom buttons.
 * For ripple-preserving call sites use `tactilePress(sharedSource).clickable(sharedSource)`.
 */
@Composable
fun Modifier.tactileClickable(
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    indication: Indication? = null,
    enabled: Boolean = true,
    role: Role? = null,
    onClickLabel: String? = null,
    pressedScale: Float = 0.965f,
    shape: Shape = RectangleShape,
    borderColor: Color = Color.Transparent,
    borderWidth: Dp = 1.dp,
    onClick: () -> Unit,
): Modifier = this
    .tactilePress(
        interactionSource = interactionSource,
        enabled = enabled,
        pressedScale = pressedScale,
        shape = shape,
        borderColor = borderColor,
        borderWidth = borderWidth,
    )
    .clickable(
        interactionSource = interactionSource,
        indication = indication,
        enabled = enabled,
        onClickLabel = onClickLabel,
        role = role,
        onClick = onClick,
    )

/**
 * A professional camera shutter: warm paper hairline ring + inner paper disc.
 *
 * Press-in: the outer ring contracts 0.88 and the disc 0.94 inside 110ms (mechanical
 * tween); release springs back once with [MarktimeMotion.Press]. While [capturing],
 * a determinate accent arc replaces the old infinite spinner: pass [progress] for a
 * known fraction, or leave it `null` for a static 96° arc. No ripple is used.
 *
 * @param description accessibility label; defaults to 拍照 / 正在处理.
 */
@Composable
fun PressRingShutterButton(
    capturing: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MarktimeMotionColors.Paper,
    accent: Color = MarktimeMotionColors.Signal,
    innerTint: Color = MarktimeMotionColors.Paper,
    progress: Float? = null,
    diameter: Dp = 76.dp,
    description: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduced = LocalReducedMotion.current
    val active = pressed && enabled && !reduced

    val ringScale = animateFloatAsState(
        targetValue = if (active) 0.88f else 1f,
        animationSpec = if (active) tween(MarktimeMotion.MICRO, easing = MarktimeMotion.Shutter) else MarktimeMotion.Press,
        label = "shutterRingScale",
    )
    val discScale = animateFloatAsState(
        targetValue = if (active) 0.94f else 1f,
        animationSpec = if (active) tween(MarktimeMotion.MICRO, easing = MarktimeMotion.Shutter) else MarktimeMotion.Press,
        label = "shutterDiscScale",
    )

    Box(
        modifier = modifier
            .size(diameter)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                contentDescription = description ?: if (capturing) "正在处理" else "拍照"
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = ringScale.value
                    scaleY = ringScale.value
                },
        ) {
            val w = size.minDimension
            val sw = 3.5.dp.toPx()
            drawCircle(
                color = tint.copy(alpha = 0.92f),
                radius = w / 2f - sw / 2f,
                style = Stroke(width = sw),
            )
            if (capturing) {
                val topLeft = Offset(sw / 2f, sw / 2f)
                val arcSize = Size(w - sw, w - sw)
                val sweep = progress?.let { 360f * it.coerceIn(0f, 1f) } ?: 96f
                if (sweep > 0f) {
                    drawArc(
                        color = accent,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = sw, cap = StrokeCap.Round),
                    )
                }
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = discScale.value
                    scaleY = discScale.value
                },
        ) {
            val w = size.minDimension
            val sw = 3.5.dp.toPx()
            drawCircle(
                color = innerTint,
                radius = w / 2f - sw - 3.5.dp.toPx(),
            )
        }
    }
}

/** Outline stroke for an arbitrary Shape without relying on drawOutline APIs. */
private fun DrawScope.drawShapeStroke(shape: Shape, color: Color, width: Float) {
    val outline = shape.createOutline(size, layoutDirection, this)
    val style = Stroke(width = width)
    when (outline) {
        is Outline.Rectangle -> drawRect(
            color = color,
            topLeft = outline.rect.topLeft,
            size = outline.rect.size,
            style = style,
        )
        is Outline.Rounded -> {
            val path = Path().apply { addRoundRect(outline.roundRect) }
            drawPath(path = path, color = color, style = style)
        }
        is Outline.Generic -> drawPath(
            path = outline.path,
            color = color,
            style = style,
        )
    }
}
