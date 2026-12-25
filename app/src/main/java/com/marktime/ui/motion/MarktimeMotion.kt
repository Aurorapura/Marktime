package com.marktime.ui.motion

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset

/**
 * MARKTIME MOTION CONTRACT (P007 — restrained, mechanical, physical, filmic).
 *
 * One source of truth for every new motion file in `ui/motion` and
 * `ui/components/motion`. These tokens are additive: the legacy `ui/theme/Motion.kt`
 * stays untouched so existing call sites keep compiling during migration.
 *
 * Rules:
 *  - Every transform runs in a `graphicsLayer` block; never animate size, padding or offset
 *    layout values (they relayout the tree on every frame).
 *  - Routine transitions never exceed 450 ms. The long ones here are 360/320 ms.
 *  - No infinite decorative loops. Busy states use a determinate arc instead.
 */
object MarktimeMotion {
    // ── Duration tokens (milliseconds) ─────────────────────────────────────────────
    /** Press-in, selection tick, any touch acknowledgement. */
    const val MICRO = 110

    /** Mechanical shutter curtain closing. */
    const val SHUTTER_CLOSE = 140
    /** One-frame reflector flash (16ms), held for 24ms. */
    const val SHUTTER_FLASH = 16
    const val SHUTTER_FLASH_HOLD = 24
    /** Curtain release + flash decay. 140 + 16 + 24 + 140 = 320ms, under the 380ms cap. */
    const val SHUTTER_OPEN = 140
    const val SHUTTER_FLASH_FADE = 120

    /** Film-develop breath for a filter switch: 60ms in + 100ms out = 160ms. */
    const val DEVELOP = 160
    const val DEVELOP_IN = 60
    const val DEVELOP_OUT = 100

    /** Rolling counter flip (Expo-out). */
    const val ROLL = 200

    /** Page enter / exit. The only long moves allowed. */
    const val PAGE_ENTER = 360
    const val PAGE_EXIT = 320

    /** List stagger: 26ms per item; the last item starts by 160ms (160 + 160 = 320ms). */
    const val STAGGER_STEP = 26
    const val STAGGER_ITEM = 160
    const val STAGGER_MAX_DELAY = 160
    const val STAGGER_MAX_INDEX = 8

    // ── Curves ─────────────────────────────────────────────────────────────────────
    /** Mechanical shutter: sharp start, hard stop. Use for press-in and curtain close. */
    val Shutter: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** Expo-out: fast arrival with a long deceleration. Page enter, reveals. */
    val ExpoOut: Easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

    /** Emphasized in-out: page exit, scrim, outgoing parallax. */
    val Emphasized: Easing = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)

    /** Exit-only deceleration. Not for entrances. */
    val Exit: Easing = CubicBezierEasing(0.4f, 0f, 1f, 1f)

    // ── Springs ────────────────────────────────────────────────────────────────────
    /** Press release: crisp, settles once, no visible second bounce. */
    val Press: SpringSpec<Float> = spring(
        dampingRatio = 0.85f,
        stiffness = 650f,
        visibilityThreshold = 0.001f,
    )

    /** Magnetic return: at most one soft overshoot. Capsule, magnetic selection. */
    val Magnet: SpringSpec<Float> = spring(
        dampingRatio = 0.74f,
        stiffness = 460f,
        visibilityThreshold = 0.001f,
    )

    /** Shared-axis page motion: damped, no jelly. */
    val SharedAxis: SpringSpec<Float> = spring(
        dampingRatio = 0.88f,
        stiffness = 380f,
        visibilityThreshold = 0.001f,
    )

    /** Filter-rail selection capsule (explicit 0.78 / 480 contract). */
    val Capsule: SpringSpec<Float> = spring(
        dampingRatio = 0.78f,
        stiffness = 480f,
        visibilityThreshold = 0.001f,
    )

    /** Shared-axis pixel offsets (28dp travel, 12dp parallax) driven by the same spring. */
    val SharedAxisOffset: FiniteAnimationSpec<IntOffset> = spring(
        dampingRatio = 0.88f,
        stiffness = 380f,
        visibilityThreshold = IntOffset(1, 1),
    )

    /**
     * Stagger delay in milliseconds for a list item at [index].
     * 26ms per step by default, clamped to 8 indices and capped at 160ms, so the
     * longest item finishes no later than 160ms delay + 160ms item animation = 320ms.
     */
    fun staggerDelay(
        index: Int,
        stepMs: Int = STAGGER_STEP,
        maxIndex: Int = STAGGER_MAX_INDEX,
    ): Int = (index.coerceIn(0, maxIndex) * stepMs).coerceAtMost(STAGGER_MAX_DELAY)
}

/** P007 palette, duplicated here on purpose so `ui/motion` has zero theme coupling. */
object MarktimeMotionColors {
    val WarmBlack = Color(0xFF121110)
    val Paper = Color(0xFFF5F2EB)
    val Graphite = Color(0xFF3A3734)
    val Signal = Color(0xFFE4572E)
}
