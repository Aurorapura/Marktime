package com.marktime.ui.components.motion

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.marktime.ui.motion.MarktimeMotion
import com.marktime.ui.motion.MarktimeMotionColors
import com.marktime.ui.theme.LocalReducedMotion
import kotlin.math.abs

/**
 * FILTER-RAIL MOTION — all of it lives above the GL preview and never keys, wraps or
 * re-creates the preview effect. Animations are graphicsLayer-only.
 */

/**
 * Selected filter item: 1.06x scale and a 4dp rise (translationY), magnet spring
 * (0.78 → here [MarktimeMotion.Magnet] 0.74 / 460 per the rail contract), purely in
 * graphicsLayer. Apply it to the item's inner column/swatch, not to the LazyRow item
 * wrapper — the item slot stays the same size (graphicsLayer does not relayout).
 *
 * The selection capsule is a separate, shared indicator: see [AnimatedSelectionCapsule].
 */
fun Modifier.magneticItemSelected(
    isSelected: Boolean,
    scale: Float = 1.06f,
    lift: Dp = 4.dp,
): Modifier = composed {
    val reduced = LocalReducedMotion.current
    val density = LocalDensity.current
    val liftPx = with(density) { lift.toPx() }
    val scaleState = animateFloatAsState(
        targetValue = if (isSelected && !reduced) scale else 1f,
        animationSpec = MarktimeMotion.Magnet,
        label = "magneticItemScale",
    )
    val liftState = animateFloatAsState(
        targetValue = if (isSelected && !reduced) -liftPx else 0f,
        animationSpec = MarktimeMotion.Magnet,
        label = "magneticItemLift",
    )
    this.graphicsLayer {
        scaleX = scaleState.value
        scaleY = scaleState.value
        translationY = liftState.value
    }
}

/**
 * One shared, magnetically-following selection capsule for a horizontal filter rail.
 *
 * Place it in a `Box` together with the LazyRow, AFTER the LazyRow (so it draws on top),
 * and give it the same `itemWidth`, `itemSpacing`, `contentPaddingStart` and `listState`
 * as the row. The wrapper Box must have `Modifier.clipToBounds()` so the capsule cannot
 * draw outside the row while the first item scrolls off.
 *
 * Geometry is read inside the graphicsLayer block: `firstVisibleItemIndex` and
 * `firstVisibleItemScrollOffset` drive translationX, so when the LazyRow scrolls to the
 * selected item the capsule slides with it without recomposing the rail. `scaleX`
 * stretches up to 8% while travelling and settles with the 0.78 / 480 spring.
 *
 * Example (bottom indicator, replaces the old per-item underline):
 *   Box(Modifier.fillMaxWidth().clipToBounds()) {
 *       LazyRow(...) { ... }
 *       AnimatedSelectionCapsule(
 *           selectedIndex = selectedIndex,
 *           itemWidth = 62.dp, itemSpacing = 12.dp, contentPaddingStart = 20.dp,
 *           listState = listState,
 *           modifier = Modifier.align(Alignment.BottomStart).padding(bottom = 2.dp),
 *           capsuleWidth = 20.dp, height = 2.dp, cornerRadius = 2.dp,
 *       )
 *   }
 *
 * @param capsuleWidth width of the capsule itself; centred in the item slot.
 * @param topOffset extra vertical translation (use when placing from TopStart).
 */
@Composable
fun AnimatedSelectionCapsule(
    selectedIndex: Int,
    itemWidth: Dp,
    itemSpacing: Dp,
    contentPaddingStart: Dp,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    capsuleWidth: Dp = 20.dp,
    height: Dp = 2.dp,
    topOffset: Dp = 0.dp,
    fillColor: Color = MarktimeMotionColors.Signal,
    strokeColor: Color = Color.Transparent,
    strokeWidth: Dp = 1.5.dp,
    cornerRadius: Dp = 2.dp,
) {
    val reduced = LocalReducedMotion.current
    val density = LocalDensity.current
    val slotPx = with(density) { (itemWidth + itemSpacing).toPx() }
    val startPx = with(density) { contentPaddingStart.toPx() } +
        with(density) { (itemWidth - capsuleWidth).toPx() } / 2f
    val topPx = with(density) { topOffset.toPx() }
    val cornerPx = with(density) { cornerRadius.toPx() }
    val strokePx = with(density) { strokeWidth.toPx() }

    val capsuleIndexState = animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = if (reduced) snap() else MarktimeMotion.Capsule,
        label = "selectionCapsuleIndex",
    )

    Box(
        modifier = modifier
            .size(width = capsuleWidth, height = height)
            .graphicsLayer {
                val idx = capsuleIndexState.value
                val scrolled = listState.firstVisibleItemIndex * slotPx +
                    listState.firstVisibleItemScrollOffset
                translationX = startPx + idx * slotPx - scrolled
                translationY = topPx
                val stretch = (abs(idx - selectedIndex) * 0.08f).coerceAtMost(0.08f)
                scaleX = 1f + stretch
                transformOrigin = TransformOrigin(0.5f, 0.5f)
            }
            .drawBehind {
                if (fillColor.alpha > 0f) {
                    drawRoundRect(
                        color = fillColor,
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                    )
                }
                if (strokeColor.alpha > 0f && strokePx > 0f) {
                    drawRoundRect(
                        color = strokeColor,
                        topLeft = Offset(strokePx / 2f, strokePx / 2f),
                        size = Size(size.width - strokePx, size.height - strokePx),
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                        style = Stroke(strokePx),
                    )
                }
            },
    )
}
