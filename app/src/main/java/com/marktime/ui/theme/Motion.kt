package com.marktime.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset

object Motion {
    // duration (ms)
    const val Micro = 70       // press-in
    const val Fast = 120       // fade-out
    const val Base = 180       // fade-in / underline
    const val Medium = 240     // push slide
    const val Large = 320      // shared bounds / sheet
    const val ShutterFlash = 80
    const val BootTotal = 960  // hard cap 1000ms

    // curves
    val EnterEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val ExitEase = CubicBezierEasing(0.4f, 0f, 1f, 1f)
    val StandardEase = FastOutSlowInEasing

    // springs
    val PressIn: FiniteAnimationSpec<Float> = tween(Micro, easing = StandardEase)
    val PressOut: FiniteAnimationSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )
    val Snappy = spring<Float>(dampingRatio = 0.82f, stiffness = 520f, visibilityThreshold = 0.01f)
    val Indicator = spring<Float>(dampingRatio = 0.82f, stiffness = 520f, visibilityThreshold = 0.5f)
    val SharedBounds = spring<Float>(dampingRatio = 0.86f, stiffness = 380f, visibilityThreshold = 0.5f)
    val ScrubReturn = spring<Float>(dampingRatio = 0.90f, stiffness = 600f, visibilityThreshold = 0.5f)

    val FadeIn: FiniteAnimationSpec<Float> = tween(Base, easing = EnterEase)
    val FadeOut: FiniteAnimationSpec<Float> = tween(Fast, easing = ExitEase)
    val Slide: FiniteAnimationSpec<IntOffset> = tween(Medium, easing = StandardEase)
    val TabEnter: FiniteAnimationSpec<Float> = tween(140, easing = EnterEase)
    val Underline: FiniteAnimationSpec<Float> = tween(Base, easing = StandardEase)
}

/** Wire from animator duration scale; durations can collapse to 0 when true. */
val LocalReducedMotion = compositionLocalOf { false }

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}

/** Small helper for haptics without depending on newer Compose.UI enum values. */
internal fun Context.animatorScale(): Float =
    runCatching { Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }
        .getOrDefault(1f)
