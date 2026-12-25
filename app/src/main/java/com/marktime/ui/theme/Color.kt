package com.marktime.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Marktime design tokens. These are the ONLY raw colour literals in the UI layer.
 * Canonical spec: 规划/调研资料/03-视觉交互与动效设计规范.md §1.
 */
@Immutable
data class MarktimePalette(
    val isDark: Boolean,
    val primary: Color, val onPrimary: Color,
    val primaryContainer: Color, val onPrimaryContainer: Color,
    val accent: Color, val onAccent: Color,
    val background: Color, val onBackground: Color,
    val surface: Color, val onSurface: Color,
    val surfaceVariant: Color, val onSurfaceVariant: Color,
    val surfaceContainer: Color, val surfaceContainerHigh: Color,
    val outline: Color, val divider: Color,
    val success: Color, val onSuccess: Color,
    val error: Color, val onError: Color,
    val scrim: Color = Color(0xFF000000),
    val cameraSurface: Color = Color(0xFF0A0908),
)

val LifeLight = MarktimePalette(
    isDark = false,
    primary = Color(0xFFC9471F), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF6DCCF), onPrimaryContainer = Color(0xFF4A1B0C),
    accent = Color(0xFFC9471F), onAccent = Color(0xFFFFFFFF),
    background = Color(0xFFF5F2EB), onBackground = Color(0xFF1B1A18),
    surface = Color(0xFFFCFAF5), onSurface = Color(0xFF23211E),
    surfaceVariant = Color(0xFFECE6DB), onSurfaceVariant = Color(0xFF6B645B),
    surfaceContainer = Color(0xFFF1ECE2), surfaceContainerHigh = Color(0xFFE8E2D6),
    outline = Color(0xFFA39A8D), divider = Color(0xFFD8D1C5),
    success = Color(0xFF3D6B45), onSuccess = Color(0xFFFFFFFF),
    error = Color(0xFFA6392C), onError = Color(0xFFFFFFFF),
)

val LifeDark = MarktimePalette(
    isDark = true,
    primary = Color(0xFFE4572E), onPrimary = Color(0xFF1B0E08),
    primaryContainer = Color(0xFF4D2517), onPrimaryContainer = Color(0xFFFFD9CB),
    accent = Color(0xFFE4572E), onAccent = Color(0xFF1B0E08),
    background = Color(0xFF121110), onBackground = Color(0xFFF5F2EB),
    surface = Color(0xFF1A1815), onSurface = Color(0xFFEDE8DE),
    surfaceVariant = Color(0xFF25211C), onSurfaceVariant = Color(0xFFA9A296),
    surfaceContainer = Color(0xFF201D19), surfaceContainerHigh = Color(0xFF2A2520),
    outline = Color(0xFF6B645B), divider = Color(0xFF35302A),
    success = Color(0xFF8FB58A), onSuccess = Color(0xFF102010),
    error = Color(0xFFF07A6A), onError = Color(0xFF2A0B06),
)

val WorkLight = MarktimePalette(
    isDark = false,
    primary = Color(0xFFC9471F), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF1DCD3), onPrimaryContainer = Color(0xFF3D1A0D),
    accent = Color(0xFFC9471F), onAccent = Color(0xFFFFFFFF),
    background = Color(0xFFF1F2F0), onBackground = Color(0xFF121416),
    surface = Color(0xFFFAFAF8), onSurface = Color(0xFF1A1D1F),
    surfaceVariant = Color(0xFFE6E8E6), onSurfaceVariant = Color(0xFF5E666B),
    surfaceContainer = Color(0xFFEDEFED), surfaceContainerHigh = Color(0xFFE2E5E2),
    outline = Color(0xFF98A0A4), divider = Color(0xFFCED2D1),
    success = Color(0xFF3D6B52), onSuccess = Color(0xFFFFFFFF),
    error = Color(0xFFA6392C), onError = Color(0xFFFFFFFF),
)

val WorkDark = MarktimePalette(
    isDark = true,
    primary = Color(0xFF8FA3B5), onPrimary = Color(0xFF0E1012),
    primaryContainer = Color(0xFF24313B), onPrimaryContainer = Color(0xFFD9E4EC),
    accent = Color(0xFF8FA3B5), onAccent = Color(0xFF0E1012),
    background = Color(0xFF0E1012), onBackground = Color(0xFFE8EAEC),
    surface = Color(0xFF15181B), onSurface = Color(0xFFE8EAEC),
    surfaceVariant = Color(0xFF1F2326), onSurfaceVariant = Color(0xFF7D8A96),
    surfaceContainer = Color(0xFF191D20), surfaceContainerHigh = Color(0xFF24292C),
    outline = Color(0xFF5A646A), divider = Color(0xFF2C3236),
    success = Color(0xFF8CB59C), onSuccess = Color(0xFF0F1C15),
    error = Color(0xFFF07A6A), onError = Color(0xFF2A0B06),
)

val LocalMarktimeColors = staticCompositionLocalOf { LifeDark }

/** Brand constants that are deliberately invariant of theme (boot screen, camera HUD, logo dot). */
object MarktimeBrand {
    val Ink = Color(0xFF121110)
    val Graphite = Color(0xFF0E1012)
    val CameraSurface = Color(0xFF0A0908)
    val Paper = Color(0xFFF5F2EB)
    val Signal = Color(0xFFE4572E)
    /** Idle icons / labels on the always-dark camera tab bar. */
    val TabIdle = Color(0xFFA9A296)
    /** Unfilled rail of the filter-intensity slider on the camera page. */
    val SliderTrack = Color(0xFF3A352F)
    val White = Color(0xFFFFFFFF)

    // ---- 工作场景「石墨冷峻工程相机」----
    /** 工作场景主强调色：冷银蓝灰，替代生活场景的暖橙 Signal。 */
    val WorkSilver = Color(0xFF8FA3B5)
    /** 工作场景主字：偏冷银白。 */
    val WorkText = Color(0xFFE8EAEC)
    /** 工作场景次级灰字。 */
    val WorkMuted = Color(0xFF7D8A96)
    /** 工作场景面板色（比 #0E1012 底色略亮一档）。 */
    val WorkPanel = Color(0xFF15181B)
    val WorkSliderTrack = Color(0xFF2C3236)
}
