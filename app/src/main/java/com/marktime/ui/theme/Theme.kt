package com.marktime.ui.theme

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class Scene { LIFE, WORK }
enum class ThemeMode { SYSTEM, LIGHT, DARK }

private fun MarktimePalette.toColorScheme(): ColorScheme {
    val c = if (isDark) darkColorScheme() else lightColorScheme()
    return c.copy(
        primary = primary, onPrimary = onPrimary,
        primaryContainer = primaryContainer, onPrimaryContainer = onPrimaryContainer,
        secondary = onSurfaceVariant, onSecondary = surface,
        tertiary = accent, onTertiary = onAccent,
        background = background, onBackground = onBackground,
        surface = surface, onSurface = onSurface,
        surfaceVariant = surfaceVariant, onSurfaceVariant = onSurfaceVariant,
        outline = outline, outlineVariant = divider,
        error = error, onError = onError, scrim = scrim,
        surfaceContainer = surfaceContainer, surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerLow = surface, surfaceContainerHighest = surfaceContainerHigh,
        surfaceTint = Color.Transparent,
        inverseSurface = onBackground, inverseOnSurface = background, inversePrimary = primaryContainer,
    )
}

val MarktimeShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(4.dp),       // buttons, chips, font cards
    medium = RoundedCornerShape(8.dp),      // dialogs, small sheets
    large = RoundedCornerShape(16.dp),      // editor sheet top / tab bar corner only
)

@Composable
private fun animatedColor(target: Color): Color =
    animateColorAsState(targetValue = target, animationSpec = tween(220, easing = Motion.StandardEase), label = "palette").value

/** Scene / theme switches cross-fade the token set instead of a hard cut. */
@Composable
private fun rememberAnimatedPalette(target: MarktimePalette): MarktimePalette = target.copy(
    primary = animatedColor(target.primary), onPrimary = animatedColor(target.onPrimary),
    primaryContainer = animatedColor(target.primaryContainer), onPrimaryContainer = animatedColor(target.onPrimaryContainer),
    accent = animatedColor(target.accent), onAccent = animatedColor(target.onAccent),
    background = animatedColor(target.background), onBackground = animatedColor(target.onBackground),
    surface = animatedColor(target.surface), onSurface = animatedColor(target.onSurface),
    surfaceVariant = animatedColor(target.surfaceVariant), onSurfaceVariant = animatedColor(target.onSurfaceVariant),
    surfaceContainer = animatedColor(target.surfaceContainer), surfaceContainerHigh = animatedColor(target.surfaceContainerHigh),
    outline = animatedColor(target.outline), divider = animatedColor(target.divider),
    success = animatedColor(target.success), onSuccess = animatedColor(target.onSuccess),
    error = animatedColor(target.error), onError = animatedColor(target.onError),
    cameraSurface = animatedColor(target.cameraSurface),
)

/** The one and only appearance entry point. */
@Composable
fun MarktimeTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    scene: Scene = Scene.LIFE,
    content: @Composable () -> Unit,
) {
    val systemDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    // 工作场景固定石墨深色工程相机配色（不随系统浅色主题退回 WorkLight），
    // 与生活的暖奶油胶片调性明确区分。
    val work = scene == Scene.WORK
    val dark = work || systemDark
    val target = when {
        work -> WorkDark
        systemDark -> LifeDark
        else -> LifeLight
    }
    val palette = rememberAnimatedPalette(target)
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    CompositionLocalProvider(LocalMarktimeColors provides palette) {
        MaterialTheme(
            colorScheme = palette.toColorScheme(),
            typography = MarktimeTypography,
            shapes = MarktimeShapes,
            content = content,
        )
    }
}

/** Marktime.colors.accent — never use raw Color(...) in screens. */
object Marktime {
    val colors: MarktimePalette
        @Composable @ReadOnlyComposable get() = LocalMarktimeColors.current
}

/** Maps the persisted camera scene onto the theme enum (single conversion point). */
fun sceneOf(work: Boolean): Scene = if (work) Scene.WORK else Scene.LIFE
