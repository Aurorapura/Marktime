package com.marktime.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marktime.core.model.FilterPreset
import com.marktime.ui.motion.MarktimeMotion
import com.marktime.ui.components.motion.AnimatedSelectionCapsule
import com.marktime.ui.components.motion.magneticItemSelected
import com.marktime.ui.theme.LabelMedium
import com.marktime.ui.theme.Marktime
import com.marktime.ui.theme.MarktimeBrand
import com.marktime.ui.theme.Motion
import com.marktime.ui.theme.MonoSmall
import kotlin.math.roundToInt

/**
 * Exposure cards for the 9 main presets (original + eight solar-height grades).
 * The dark / mid / bright colours are the actual LUT outputs for sRGB greys .25 / .50 / .82,
 * so each swatch echoes the grade it selects (see 调色研发/交接说明.md §2).
 */
private fun swatchOf(id: String): Triple<Color, Color, Color> = when (id) {
    "original" -> Triple(Color(0xFF3F3E3E), Color(0xFF808080), Color(0xFFD4D4D4))
    "solar_01_dawn" -> Triple(Color(0xFF375D63), Color(0xFF80A5AB), Color(0xFFFDF4F8))
    "solar_02_sunrise" -> Triple(Color(0xFF5F4734), Color(0xFFC08F68), Color(0xFFFFF3B5))
    "solar_03_late_morning" -> Triple(Color(0xFF4A545D), Color(0xFFA5ACAF), Color(0xFFFDFCF5))
    "solar_04_noon" -> Triple(Color(0xFF343139), Color(0xFFC8B7B1), Color(0xFFFFFDEF))
    "solar_05_golden" -> Triple(Color(0xFF724313), Color(0xFFD78D41), Color(0xFFFFF388))
    "solar_06_horizon" -> Triple(Color(0xFF49143C), Color(0xFFD1666A), Color(0xFFFFEEB7))
    "solar_07_dusk" -> Triple(Color(0xFF081867), Color(0xFF3955C4), Color(0xFFB2B2FB))
    "solar_08_moon" -> Triple(Color(0xFF25324A), Color(0xFF6A7C9C), Color(0xFFC2D9F7))
    else -> Triple(Color(0xFF3F3E3E), Color(0xFF808080), Color(0xFFD4D4D4))
}

/** Fallback preview tint (used only until the live LUT effect is attached); derived from the mid swatch. */
fun previewTintForFilter(id: String): Color = when (id) {
    "solar_01_dawn" -> Color(0x2680A5AB)
    "solar_02_sunrise" -> Color(0x26C08F68)
    "solar_03_late_morning" -> Color(0x1FA5ACAF)
    "solar_04_noon" -> Color(0x1AC8B7B1)
    "solar_05_golden" -> Color(0x26D78D41)
    "solar_06_horizon" -> Color(0x26D1666A)
    "solar_07_dusk" -> Color(0x263955C4)
    "solar_08_moon" -> Color(0x266A7C9C)
    else -> Color.Transparent
}

@Composable
fun FilterSwatch(preset: FilterPreset, modifier: Modifier = Modifier) {
    val (top, bottom, sun) = remember(preset.id) { swatchOf(preset.id) }
    Canvas(modifier) {
        val w = size.width; val h = size.height
        drawRect(Brush.verticalGradient(0f to top, 0.62f to top, 1f to bottom))
        drawCircle(sun.copy(alpha = 0.9f), radius = w * 0.18f, center = Offset(w * 0.68f, h * 0.34f))
        // horizon
        drawLine(Color.White.copy(alpha = 0.32f), Offset(0f, h * 0.66f), Offset(w, h * 0.64f), strokeWidth = 1.dp.toPx())
        // land silhouette
        val land = Path().apply {
            moveTo(0f, h); lineTo(0f, h * 0.79f); lineTo(w * 0.27f, h * 0.64f)
            lineTo(w * 0.50f, h * 0.80f); lineTo(w * 0.74f, h * 0.70f); lineTo(w, h * 0.83f); lineTo(w, h); close()
        }
        drawPath(land, bottom.copy(alpha = 0.62f))
        // contact-sheet registration marks
        drawLine(sun.copy(alpha = 0.55f), Offset(w * 0.14f, h * 0.17f), Offset(w * 0.34f, h * 0.17f), strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round)
        drawLine(sun.copy(alpha = 0.55f), Offset(w * 0.14f, h * 0.17f), Offset(w * 0.14f, h * 0.27f), strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round)
        // fine grain ticks
        for (i in 0 until 5) {
            val x = w * (0.12f + i * 0.075f); val y = h * 0.88f
            drawLine(Color.White.copy(alpha = 0.22f), Offset(x, y), Offset(x + w * 0.03f, y), strokeWidth = 1f)
        }
    }
}

@Composable
fun FilterStrip(
    presets: List<FilterPreset>,
    selectedId: String,
    intensity: Float,
    onSelect: (FilterPreset) -> Unit,
    onIntensityChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    textColor: Color = Marktime.colors.onSurface,
    dimColor: Color = Marktime.colors.onSurfaceVariant,
    accentColor: Color = Marktime.colors.accent,
    showIntensity: Boolean = true,
    itemSize: Dp = 56.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp),
    sliderTrackColor: Color = MarktimeBrand.SliderTrack,
) {
    val listState = rememberLazyListState()
    // 场景切换（默认回到原色直出）或外部选中变化时，把选中项滚入视野。
    LaunchedEffect(selectedId, presets) {
        val index = presets.indexOfFirst { it.id == selectedId }
        if (index >= 0) {
            listState.animateScrollToItem(index = (index - 1).coerceAtLeast(0))
        }
    }
    val selectedIndex = presets.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().clipToBounds()) {
            LazyRow(
                state = listState,
                contentPadding = contentPadding,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(presets, key = { it.id }) { preset ->
                    val selected = preset.id == selectedId
                    Column(
                        modifier = Modifier
                            .width(itemSize + 6.dp)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Tab,
                            ) { onSelect(preset) }
                            .semantics {
                                contentDescription = "滤镜 ${preset.name}"
                                this.selected = selected
                            }
                            .padding(top = 4.dp, bottom = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier
                                .magneticItemSelected(selected)
                                .size(itemSize)
                                .clip(RoundedCornerShape(6.dp))
                                .border(
                                    width = 1.dp,
                                    color = if (selected) accentColor else dimColor.copy(alpha = 0.22f),
                                    shape = RoundedCornerShape(6.dp),
                                )
                                .padding(1.dp),
                        ) {
                            FilterSwatch(preset, Modifier.fillMaxSize().clip(RoundedCornerShape(4.dp)))
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = preset.name,
                            style = LabelMedium.copy(fontSize = 11.sp, letterSpacing = 0.2.sp),
                            color = if (selected) textColor else dimColor.copy(alpha = 0.82f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(5.dp))
                    }
                }
            }
            AnimatedSelectionCapsule(
                selectedIndex = selectedIndex,
                itemWidth = itemSize + 6.dp,
                itemSpacing = 12.dp,
                contentPaddingStart = 20.dp,
                listState = listState,
                modifier = Modifier.align(Alignment.BottomStart).padding(bottom = 2.dp),
                capsuleWidth = 20.dp,
                height = 2.dp,
                cornerRadius = 2.dp,
                fillColor = accentColor,
            )
        }
        // 选中预设的副标题（太阳高度标签 + 一句话气质）；单行省略，不挤动滤镜几何。
        val selectedPreset = presets.firstOrNull { it.id == selectedId }
        if (selectedPreset != null && selectedPreset.subtitle.isNotBlank()) {
            Text(
                text = selectedPreset.subtitle,
                style = MonoSmall.copy(fontSize = 9.sp, letterSpacing = 0.2.sp),
                color = dimColor.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 1.dp, bottom = 1.dp),
            )
        }
        AnimatedVisibility(
            visible = showIntensity,
            enter = fadeIn(tween(MarktimeMotion.DEVELOP, easing = MarktimeMotion.ExpoOut)),
            exit = fadeOut(tween(MarktimeMotion.MICRO, easing = MarktimeMotion.Shutter)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("强度", style = MonoSmall, color = dimColor)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${(intensity * 100f).roundToInt()}",
                    style = MonoSmall.copy(fontSize = 12.sp),
                    color = textColor,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(28.dp),
                )
                Spacer(Modifier.width(10.dp))
                FilterIntensitySlider(
                    value = intensity.coerceIn(0f, 1f),
                    onValueChange = onIntensityChange,
                    activeColor = accentColor,
                    inactiveColor = sliderTrackColor,
                    thumbColor = textColor,
                    modifier = Modifier.weight(1f).height(48.dp),
                )
            }
        }
    }
}

/**
 * Single-axis intensity slider drawn in one Canvas: a 4dp rail, an 18dp warm-white thumb and
 * a 2dp accent ring. Track, filled segment and thumb all derive from the same centreY and the
 * thumb centre is clamped to `thumbRadius .. width - thumbRadius`, so nothing can separate
 * horizontally or drift off-axis. The full 48dp-tall canvas is the touch target.
 */
@Composable
private fun FilterIntensitySlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    activeColor: Color,
    inactiveColor: Color,
    thumbColor: Color,
    modifier: Modifier = Modifier,
) {
    val fraction = value.coerceIn(0f, 1f)
    val latestOnValueChange by rememberUpdatedState(onValueChange)

    Canvas(
        modifier
            .semantics { contentDescription = "滤镜强度" }
            .pointerInput(Unit) {
                val thumbRadiusPx = 9.dp.toPx()
                awaitEachGesture {
                    fun update(x: Float) {
                        val travel = (size.width - 2f * thumbRadiusPx).coerceAtLeast(1f)
                        latestOnValueChange(((x - thumbRadiusPx) / travel).coerceIn(0f, 1f))
                    }
                    val down = awaitFirstDown(requireUnconsumed = false)
                    update(down.position.x)
                    down.consume()
                    drag(down.id) { change ->
                        update(change.position.x)
                        change.consume()
                    }
                }
            },
    ) {
        val thumbRadius = 9.dp.toPx()
        val ringWidth = 2.dp.toPx()
        val trackHeight = 4.dp.toPx()
        val centerY = size.height / 2f
        val startX = thumbRadius
        val endX = size.width - thumbRadius
        val travel = (endX - startX).coerceAtLeast(1f)
        val centerX = startX + travel * fraction

        drawRoundRect(
            color = inactiveColor,
            topLeft = Offset(startX, centerY - trackHeight / 2f),
            size = Size(travel, trackHeight),
            cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f),
        )
        val filledWidth = (centerX - startX).coerceAtLeast(0f)
        if (filledWidth > 0f) {
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(startX, centerY - trackHeight / 2f),
                size = Size(filledWidth, trackHeight),
                cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f),
            )
        }
        // 18dp thumb on the same centre line: warm-white fill + 2dp accent ring.
        drawCircle(color = thumbColor, radius = thumbRadius, center = Offset(centerX, centerY))
        drawCircle(
            color = activeColor,
            radius = thumbRadius - ringWidth / 2f,
            center = Offset(centerX, centerY),
            style = Stroke(width = ringWidth),
        )
    }
}
