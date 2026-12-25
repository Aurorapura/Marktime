package com.marktime.ui.motion

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.marktime.ui.theme.LocalReducedMotion

/*
 * SPACE-COAXIAL PAGE MOTION — the project has no navigation-compose dependency
 * (app/build.gradle.kts), so these are plain AnimatedContent transitions, ready to drop
 * into MarktimeApp's existing overlay AnimatedContent. They also work inside a NavHost
 * if one is ever added: `enterTransition = { sharedAxisEnter(...) }`.
 *
 * One axis only, forwards = content rises 28dp from below. The old page drifts the other
 * way at 0.45x speed (12dp) and dims to 40% behind an 18% scrim. Back is the exact mirror.
 * Never four-direction random flying.
 */

/**
 * Enter spec for a space-coaxial page.
 *
 * @param forward true for "deeper" navigation (old page below, new page arrives from
 *   below); false for back (new page arrives from above at 0.45x slow parallax).
 * @param travelPx full 28dp travel in px — compute once from LocalDensity.
 */
fun <S> AnimatedContentTransitionScope<S>.sharedAxisEnter(
    forward: Boolean,
    travelPx: Int,
    reducedMotion: Boolean = false,
): EnterTransition {
    val duration = if (reducedMotion) 0 else MarktimeMotion.PAGE_ENTER
    val parallaxPx = travelPx * 45 / 100
    return if (forward) {
        slideInVertically(
            animationSpec = tween(duration, easing = MarktimeMotion.ExpoOut),
            initialOffsetY = { travelPx },
        ) + scaleIn(
            animationSpec = tween(duration, easing = MarktimeMotion.ExpoOut),
            initialScale = 0.96f,
            transformOrigin = TransformOrigin.Center,
        ) + fadeIn(tween(duration, easing = MarktimeMotion.ExpoOut))
    } else {
        slideInVertically(
            animationSpec = tween(duration, easing = MarktimeMotion.ExpoOut),
            initialOffsetY = { -parallaxPx },
        ) + fadeIn(
            animationSpec = tween(duration, easing = MarktimeMotion.ExpoOut),
            initialAlpha = 0.4f,
        )
    }
}

/**
 * Exit spec for a space-coaxial page. Outgoing moves at 0.45x speed in the opposite
 * direction and fades to 0.4. The 18% scrim is drawn by [MarktimeSharedAxisHost].
 */
fun <S> AnimatedContentTransitionScope<S>.sharedAxisExit(
    forward: Boolean,
    travelPx: Int,
    reducedMotion: Boolean = false,
): ExitTransition {
    val duration = if (reducedMotion) 0 else MarktimeMotion.PAGE_EXIT
    val parallaxPx = travelPx * 45 / 100
    return if (forward) {
        slideOutVertically(
            animationSpec = tween(duration, easing = MarktimeMotion.Emphasized),
            targetOffsetY = { -parallaxPx },
        ) + fadeOut(
            animationSpec = tween(duration, easing = MarktimeMotion.Emphasized),
            targetAlpha = 0.4f,
        )
    } else {
        slideOutVertically(
            animationSpec = tween(duration, easing = MarktimeMotion.Emphasized),
            targetOffsetY = { travelPx },
        ) + scaleOut(
            animationSpec = tween(duration, easing = MarktimeMotion.Emphasized),
            targetScale = 0.96f,
            transformOrigin = TransformOrigin.Center,
        ) + fadeOut(tween(duration, easing = MarktimeMotion.Emphasized))
    }
}

/**
 * Drop-in replacement host for MarktimeApp's overlay `AnimatedContent`.
 *
 * It keeps the same `content` shape as the original (`AnimatedContentScope.(S) -> Unit`),
 * adds the reverse-mirrored shared-axis specification, the 18% outgoing scrim and
 * reduced-motion support.
 *
 * @param forward tells whether the move from `initial` to `target` is "deeper". The
 *   default (null -> non-null = forward, non-null -> null = back) matches the overlay
 *   stack where an overlay opens on top of the current page.
 */
@Composable
fun <S> MarktimeSharedAxisHost(
    targetState: S,
    modifier: Modifier = Modifier,
    label: String = "sharedAxis",
    forward: (initial: S, target: S) -> Boolean = { initial, target ->
        initial == null && target != null
    },
    content: @Composable AnimatedContentScope.(S) -> Unit,
) {
    val density = LocalDensity.current
    val reduced = LocalReducedMotion.current
    val travelPx = with(density) { 28.dp.roundToPx() }
    val currentTarget = targetState

    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = {
            val advancing = forward(initialState, targetState)
            val enter = sharedAxisEnter(advancing, travelPx, reduced)
            val exit = sharedAxisExit(advancing, travelPx, reduced)
            enter togetherWith exit
        },
        label = label,
    ) { target ->
        // AnimatedContent composes both the incoming and outgoing entries. `target` is
        // the outgoing entry while it differs from the host's current target.
        val outgoing = target != currentTarget
        val scrimState = animateFloatAsState(
            targetValue = if (outgoing && !reduced) 0.18f else 0f,
            animationSpec = tween(
                if (reduced) 0 else MarktimeMotion.PAGE_EXIT,
                easing = MarktimeMotion.Emphasized,
            ),
            label = "sharedAxisScrim",
        )
        Box(Modifier.fillMaxSize()) {
            content(target)
            if (outgoing) {
                Box(
                    Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = scrimState.value }
                        .background(Color.Black),
                )
            }
        }
    }
}

/**
 * List entrance used by template rows, filter-rail items and batch tiles.
 *
 * Initial state is exactly 0 (alpha 0, 24dp low, 0.98 scale) in the very first frame,
 * so nothing flashes before it moves. The read happens only inside the graphicsLayer
 * lambda: no recomposition and no layout per frame.
 *
 * [index] is the position in the list; delay = 26ms × index capped at 160ms, and the
 * 160ms item tween ends by 320ms. [stepMs] / [maxIndex] can be left at their defaults.
 */
@Composable
fun StaggeredAppear(
    index: Int,
    modifier: Modifier = Modifier,
    stepMs: Int = MarktimeMotion.STAGGER_STEP,
    maxIndex: Int = MarktimeMotion.STAGGER_MAX_INDEX,
    content: @Composable () -> Unit,
) {
    val reduced = LocalReducedMotion.current
    val progress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = if (reduced) 0 else MarktimeMotion.STAGGER_ITEM,
                delayMillis = if (reduced) 0 else MarktimeMotion.staggerDelay(index, stepMs, maxIndex),
                easing = MarktimeMotion.ExpoOut,
            ),
        )
    }

    Box(
        modifier = modifier.graphicsLayer {
            val v = progress.value
            alpha = v
            translationY = 24.dp.toPx() * (1f - v)
            scaleX = 0.98f + 0.02f * v
            scaleY = 0.98f + 0.02f * v
        },
    ) {
        content()
    }
}

/**
 * Rolling counter for shutter counts / batch progress. Old digit slides out while the
 * new digit slides in on the same vertical axis (200ms Expo-out, 120/110ms fades);
 * `fontFeatureSettings = "tnum"` keeps all digits tabular so the number never jitters
 * horizontally. Wrap in a fixed-width box if the count can change digit count.
 */
@Composable
fun RollingCounter(
    value: Int,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    suffix: String = "",
) {
    val reduced = LocalReducedMotion.current
    AnimatedContent(
        targetState = value,
        modifier = modifier.clipToBounds(),
        contentAlignment = Alignment.Center,
        transitionSpec = {
            val rising = targetState >= initialState
            val enter = slideInVertically(
                animationSpec = tween(
                    if (reduced) 0 else MarktimeMotion.ROLL,
                    easing = MarktimeMotion.ExpoOut,
                ),
            ) { h -> if (rising) h / 3 else -h / 3 } + fadeIn(
                tween(if (reduced) 0 else 120),
                initialAlpha = 0f,
            )
            val exit = slideOutVertically(
                animationSpec = tween(
                    if (reduced) 0 else 110,
                    easing = MarktimeMotion.Emphasized,
                ),
            ) { h -> if (rising) -h / 3 else h / 3 } + fadeOut(
                tween(if (reduced) 0 else 110),
                targetAlpha = 0f,
            )
            enter togetherWith exit
        },
        label = "rollingCounter",
    ) { target ->
        Text(
            text = target.toString() + suffix,
            style = style.copy(fontFeatureSettings = "tnum"),
            color = color,
            maxLines = 1,
        )
    }
}
