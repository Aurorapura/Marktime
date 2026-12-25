package com.marktime.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.marktime.ui.theme.LocalReducedMotion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * CAMERA RITUAL — the three things that separate a camera app from a form.
 * All of it is pure Compose drawn ABOVE the GL preview: no pixel buffer copy, no
 * Activity rebuild, no preset-keyed recomposition of the preview tree.
 */

/**
 * A. Mechanical focal-plane shutter curtain. Increment [trigger] to play exactly once.
 *
 * Timeline (320ms total, all measured from the trigger):
 *   0–140ms   top & bottom warm-black curtains close to a 2dp seam (Shutter curve)
 *   140–156ms one-frame warm-paper reflector flash, peak alpha 0.32 (never pure white 1.0)
 *   140–180ms hold
 *   180–320ms curtains retract and the flash decays at 120ms (Expo-out)
 *
 * It is an overlay: no clickable, no pointerInput, it never consumes touch. Draw it as
 * a sibling of the preview content in the root Box with `Modifier.matchParentSize()`.
 * First composition never plays (`lastPlayed` starts at [trigger]); only later increments do.
 */
@Composable
fun ShutterCurtainOverlay(
    trigger: Int,
    modifier: Modifier = Modifier,
    curtainColor: Color = MarktimeMotionColors.WarmBlack,
    flashColor: Color = MarktimeMotionColors.Paper,
) {
    val reduced = LocalReducedMotion.current
    val close = remember { Animatable(0f) }
    val flash = remember { Animatable(0f) }
    var lastPlayed by remember { mutableIntStateOf(trigger) }

    LaunchedEffect(trigger) {
        if (trigger <= 0 || trigger == lastPlayed) return@LaunchedEffect
        lastPlayed = trigger
        if (reduced) {
            close.snapTo(0f)
            flash.snapTo(0f)
            return@LaunchedEffect
        }
        close.snapTo(0f)
        flash.snapTo(0f)
        close.animateTo(
            targetValue = 1f,
            animationSpec = tween(MarktimeMotion.SHUTTER_CLOSE, easing = MarktimeMotion.Shutter),
        )
        flash.animateTo(
            targetValue = 0.32f,
            animationSpec = tween(MarktimeMotion.SHUTTER_FLASH, easing = LinearEasing),
        )
        delay(MarktimeMotion.SHUTTER_FLASH_HOLD.toLong())
        coroutineScope {
            launch {
                flash.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(MarktimeMotion.SHUTTER_FLASH_FADE, easing = MarktimeMotion.ExpoOut),
                )
            }
            close.animateTo(
                targetValue = 0f,
                animationSpec = tween(MarktimeMotion.SHUTTER_OPEN, easing = MarktimeMotion.ExpoOut),
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Top curtain: unfolds from its top edge down to the centre seam.
        Box(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.5f)
                .align(Alignment.TopCenter)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleY = close.value * (1f - 2.dp.toPx() / size.height.coerceAtLeast(1f))
                }
                .background(curtainColor),
        )
        // Bottom curtain: mirrors from the bottom edge up.
        Box(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.5f)
                .align(Alignment.BottomCenter)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 1f)
                    scaleY = close.value * (1f - 2.dp.toPx() / size.height.coerceAtLeast(1f))
                }
                .background(curtainColor),
        )
        // Warm reflector flash, a hair after the curtains meet, on top of both.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = flash.value }
                .background(flashColor),
        )
    }
}

/**
 * B. Film-develop breath for a filter / preset switch. Change [intensityKey] to play.
 *
 * 160ms total: warm paper alpha 0 → 0.10 in 60ms, then back to 0 in 100ms. It is driven
 * by a graphicsLayer alpha on a plain full-size Box above the preview — it never touches
 * the GL preset or the preview effect, and never wraps, keys or recomposes the preview
 * tree. The first composition and any intensity-slider drag (same key) do not play.
 *
 * @param intensityKey use the selected filter preset id (not the strength value), so
 *   dragging the strength slider does not strobe the screen.
 */
@Composable
fun FilterDevelopOverlay(
    intensityKey: Any?,
    modifier: Modifier = Modifier,
    tint: Color = MarktimeMotionColors.Paper,
    peakAlpha: Float = 0.10f,
    durationMs: Int = MarktimeMotion.DEVELOP,
) {
    val reduced = LocalReducedMotion.current
    val develop = remember { Animatable(0f) }
    var lastKey by remember { mutableStateOf(intensityKey) }

    LaunchedEffect(intensityKey) {
        if (intensityKey == lastKey) return@LaunchedEffect
        lastKey = intensityKey
        if (reduced) {
            develop.snapTo(0f)
            return@LaunchedEffect
        }
        val t = durationMs.coerceAtLeast(0)
        val inMs = t * 3 / 8
        val outMs = t - inMs
        develop.snapTo(0f)
        develop.animateTo(1f, tween(inMs, easing = MarktimeMotion.ExpoOut))
        develop.animateTo(0f, tween(outMs, easing = MarktimeMotion.Emphasized))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = peakAlpha * develop.value }
            .background(tint),
    )
}
