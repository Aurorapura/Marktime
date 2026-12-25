package com.marktime.ui.camera

import kotlin.math.roundToInt

/**
 * Pure pinch-to-zoom multiplier used by the camera viewfinder.
 *
 * `pinchFactor` is the relative scale reported by detectTransformGestures (e.g. 1.05 for a
 * 5% spread). The result is clamped to the active camera's range and kept at 2 decimal places
 * for stable internal state + a 1-decimal display (1.6×).
 */
internal fun computeNextZoom(
    current: Float,
    pinchFactor: Float,
    minZoom: Float = 1f,
    maxZoom: Float = 10f,
): Float {
    if (pinchFactor <= 0f || pinchFactor.isNaN()) return current.coerceIn(minZoom, maxZoom)
    val clamped = (current * pinchFactor).coerceIn(minZoom, maxZoom)
    val rounded = (clamped * 100f).roundToInt() / 100f
    return rounded.coerceIn(minZoom, maxZoom)
}
