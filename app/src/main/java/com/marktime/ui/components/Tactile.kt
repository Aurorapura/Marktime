package com.marktime.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.marktime.ui.theme.BodyMedium
import com.marktime.ui.theme.LabelLarge
import com.marktime.ui.motion.MarktimeMotion
import com.marktime.ui.theme.LabelMedium
import com.marktime.ui.theme.Marktime
import com.marktime.ui.theme.MarktimeShapes
import com.marktime.ui.theme.Motion
import com.marktime.ui.theme.Overline
import kotlin.math.roundToInt

/** Press feedback shared by every tactile control (scale 0.96 → spring back). */
@Composable
fun pressScale(interaction: MutableInteractionSource, pressed: Float = 0.96f): Float {
    val isPressed by interaction.collectIsPressedAsState()
    return animateFloatAsState(
        targetValue = if (isPressed) pressed else 1f,
        animationSpec = if (isPressed) {
            tween(MarktimeMotion.MICRO, easing = MarktimeMotion.Shutter)
        } else {
            MarktimeMotion.Press
        },
        label = "pressScale",
    ).value
}

enum class MarktimeButtonStyle { PRIMARY, OUTLINED, TEXT, DANGER }

@Composable
fun MarktimeButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: MarktimeButtonStyle = MarktimeButtonStyle.PRIMARY,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val c = Marktime.colors
    val interaction = remember { MutableInteractionSource() }
    val scale = pressScale(interaction, 0.97f)
    val bg = when (style) {
        MarktimeButtonStyle.PRIMARY -> c.accent
        MarktimeButtonStyle.OUTLINED -> Color.Transparent
        MarktimeButtonStyle.TEXT -> Color.Transparent
        MarktimeButtonStyle.DANGER -> c.error
    }
    val fg = when (style) {
        MarktimeButtonStyle.PRIMARY -> c.onAccent
        MarktimeButtonStyle.OUTLINED -> c.onSurface
        MarktimeButtonStyle.TEXT -> c.accent
        MarktimeButtonStyle.DANGER -> c.onError
    }
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else 0.4f }
            .clip(MarktimeShapes.small)
            .background(bg)
            .then(if (style == MarktimeButtonStyle.OUTLINED) Modifier.border(1.dp, c.outline, MarktimeShapes.small) else Modifier)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = if (style == MarktimeButtonStyle.TEXT) 8.dp else 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (icon != null) Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            Text(text = text, style = LabelLarge, color = fg, maxLines = 1)
        }
    }
}

@Composable
fun MarktimeIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Marktime.colors.onSurface,
    enabled: Boolean = true,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.size(48.dp),
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = tint,
            disabledContentColor = tint.copy(alpha = 0.3f),
        ),
    ) {
        Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(22.dp))
    }
}

/** Custom switch: 48dp target, 38×22 track, 16dp thumb, accent when on. */
@Composable
fun MarktimeSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = Marktime.colors
    val f by animateFloatAsState(if (checked) 1f else 0f, Motion.Snappy, label = "switch")
    Box(
        modifier = modifier
            .size(48.dp)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onValueChange = onCheckedChange,
            )
            .alpha(if (enabled) 1f else 0.4f),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .width(38.dp)
                .height(22.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(lerp(c.divider, c.accent, f)),
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset { IntOffset((4f + f * 12f).dp.roundToPx(), 0) }
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(c.surface),
            )
        }
    }
}

@Composable
fun MarktimeSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    enabled: Boolean = true,
) {
    val c = Marktime.colors
    val span = valueRange.endInclusive - valueRange.start
    val fraction = if (span > 0f) ((value - valueRange.start) / span).coerceIn(0f, 1f) else 0f
    val density = LocalDensity.current
    var widthPx by remember { mutableIntStateOf(0) }
    val currentRange by rememberUpdatedState(valueRange)
    val currentSteps by rememberUpdatedState(steps)
    val currentOnValueChange by rememberUpdatedState(onValueChange)

    fun valueAt(x: Float): Float {
        val usable = (widthPx - 2f * with(density) { THUMB_RADIUS_DP.dp.toPx() }).coerceAtLeast(1f)
        val f = ((x - with(density) { THUMB_RADIUS_DP.dp.toPx() }) / usable).coerceIn(0f, 1f)
        val lo = currentRange.start
        val hi = currentRange.endInclusive
        val raw = lo + f * (hi - lo)
        if (currentSteps <= 0) return raw.coerceIn(lo, hi)
        val step = (hi - lo) / (currentSteps + 1)
        if (step <= 0f) return raw.coerceIn(lo, hi)
        return (lo + ((raw - lo) / step).roundToInt() * step).coerceIn(lo, hi)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .onSizeChanged { widthPx = it.width }
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(valueRange.start, valueRange.endInclusive), valueRange, steps)
                if (!enabled) stateDescription = "不可用"
            }
            .pointerInput(enabled, valueRange, steps) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    currentOnValueChange(valueAt(down.position.x))
                    down.consume()
                    drag(down.id) { change ->
                        currentOnValueChange(valueAt(change.position.x))
                        change.consume()
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = THUMB_RADIUS_DP.dp.toPx()
            val trackHeight = 4.dp.toPx()
            val cy = size.height / 2f
            val startX = radius
            val usable = (size.width - 2f * radius).coerceAtLeast(0f)
            val active = if (enabled) c.accent else c.outline.copy(alpha = 0.45f)
            val inactive = if (enabled) c.divider else c.divider.copy(alpha = 0.5f)
            val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            drawRoundRect(
                color = inactive,
                topLeft = Offset(startX, cy - trackHeight / 2f),
                size = Size(usable, trackHeight),
                cornerRadius = corner,
            )
            if (fraction > 0f) {
                drawRoundRect(
                    color = active,
                    topLeft = Offset(startX, cy - trackHeight / 2f),
                    size = Size(usable * fraction, trackHeight),
                    cornerRadius = corner,
                )
            }
            drawCircle(color = active, radius = radius, center = Offset(startX + usable * fraction, cy))
        }
    }
}

private const val THUMB_RADIUS_DP = 8f

/** Underline-only field; 48dp height, 1dp divider → accent 1.5dp on focus. */
@Composable
fun MarktimeTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    maxLines: Int = 1,
    textStyle: TextStyle = BodyMedium,
    imeAction: ImeAction = ImeAction.Done,
    keyboardType: KeyboardType = KeyboardType.Text,
    onImeAction: (() -> Unit)? = null,
    onFocusChanged: ((Boolean) -> Unit)? = null,
) {
    val c = Marktime.colors
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    LaunchedEffect(focused) { onFocusChanged?.invoke(focused) }
    Column(modifier) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(top = 8.dp, bottom = 6.dp),
            singleLine = singleLine,
            maxLines = if (singleLine) 1 else maxLines,
            textStyle = textStyle.copy(color = c.onSurface),
            cursorBrush = SolidColor(c.accent),
            interactionSource = interaction,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                keyboardType = keyboardType,
                imeAction = imeAction,
            ),
            keyboardActions = KeyboardActions(
                onDone = { onImeAction?.invoke() },
                onGo = { onImeAction?.invoke() },
                onNext = { onImeAction?.invoke() },
                onSearch = { onImeAction?.invoke() },
            ),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(placeholder, style = textStyle, color = c.onSurfaceVariant.copy(alpha = 0.65f), maxLines = 1)
                    }
                    inner()
                }
            },
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(if (focused) 1.5.dp else 1.dp)
                .background(if (focused) c.accent else c.divider),
        )
    }
}

@Composable
fun ChipToggle(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    showCheck: Boolean = false,
) {
    val c = Marktime.colors
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(MarktimeShapes.small)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .height(32.dp)
                .clip(MarktimeShapes.small)
                .background(if (selected) c.primaryContainer else Color.Transparent)
                .border(1.dp, if (selected) c.accent else c.divider, MarktimeShapes.small)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (showCheck && selected) "✓ $label" else label,
                style = LabelMedium,
                color = if (selected) c.onPrimaryContainer else c.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Only top-HUD control allowed to be a pill: 生活 / 工作 segmented slider. */
@Composable
fun SegmentedPill(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemWidth: Dp = 56.dp,
    track: Color = Marktime.colors.surfaceVariant,
    indicator: Color = Marktime.colors.surface,
    selectedText: Color = Marktime.colors.onSurface,
    unselectedText: Color = Marktime.colors.onSurfaceVariant,
) {
    // Two fixed, equal-weight slots: each slot paints its own selected capsule. No shared
    // offset is animated, so the indicator can never drift across a label mid-transition.
    val selected = selectedIndex.coerceIn(0, (labels.size - 1).coerceAtLeast(0))
    Box(
        modifier = modifier.width(itemWidth * labels.size).height(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(35.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(track)
                .padding(2.dp),
        ) {
            labels.forEachIndexed { index, label ->
                val isSelected = index == selected
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSelected) indicator else Color.Transparent)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Tab,
                        ) { onSelect(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = LabelMedium,
                        color = if (isSelected) selectedText else unselectedText,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
fun PanelTabBar(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Marktime.colors
    Column(modifier.fillMaxWidth()) {
        MarktimeDivider()
        Row(Modifier.fillMaxWidth().height(48.dp)) {
            labels.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val lineWidth by androidx.compose.animation.core.animateDpAsState(
                    targetValue = if (selected) 24.dp else 0.dp,
                    animationSpec = androidx.compose.animation.core.tween(Motion.Base, easing = Motion.StandardEase),
                    label = "tabLine",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Tab,
                        ) { onSelect(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(13.dp))
                        Text(
                            text = label,
                            style = LabelLarge,
                            color = if (selected) c.onSurface else c.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        Box(
                            Modifier
                                .width(lineWidth)
                                .height(2.dp)
                                .background(c.accent),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun OverlineLabel(text: String, modifier: Modifier = Modifier, color: Color = Marktime.colors.onSurfaceVariant) {
    Text(text = text.uppercase(), style = Overline, color = color, modifier = modifier)
}

@Composable
fun MarktimeDivider(modifier: Modifier = Modifier, color: Color = Marktime.colors.divider) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

/** Small mono readout, tnum figures. */
@Composable
fun ReadoutText(text: String, modifier: Modifier = Modifier, color: Color = Marktime.colors.onSurfaceVariant) {
    Text(text = text, style = com.marktime.ui.theme.MonoReadout, color = color, modifier = modifier)
}
