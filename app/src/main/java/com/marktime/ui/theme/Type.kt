package com.marktime.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Bundled SIL OFL / Apache-2.0 families can be dropped in later without touching screens:
// replace these three definitions with FontFamily(Font(R.font.xxx, ...)).
val MarktimeSans = FontFamily.SansSerif
val MarktimeSerif = FontFamily.Serif
val MarktimeMono = FontFamily.Monospace
private const val TNUM = "tnum"

val MarktimeTypography = Typography(
    displayLarge = TextStyle(fontFamily = MarktimeSerif, fontWeight = FontWeight.Medium, fontSize = 28.sp, lineHeight = 36.sp, letterSpacing = (-0.2).sp),
    headlineMedium = TextStyle(fontFamily = MarktimeSerif, fontWeight = FontWeight.Medium, fontSize = 22.sp, lineHeight = 30.sp, letterSpacing = 0.2.sp),
    titleLarge = TextStyle(fontFamily = MarktimeSans, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 26.sp, letterSpacing = 0.sp),
    titleMedium = TextStyle(fontFamily = MarktimeSans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 22.sp, letterSpacing = 0.2.sp),
    bodyLarge = TextStyle(fontFamily = MarktimeSans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.2.sp),
    bodyMedium = TextStyle(fontFamily = MarktimeSans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp, letterSpacing = 0.2.sp),
    labelLarge = TextStyle(fontFamily = MarktimeSans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.3.sp),
    labelMedium = TextStyle(fontFamily = MarktimeSans, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp),
    labelSmall = TextStyle(fontFamily = MarktimeSans, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.2.sp),
)

val MonoReadout = TextStyle(fontFamily = MarktimeMono, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.6.sp, fontFeatureSettings = TNUM)
val MonoSmall = TextStyle(fontFamily = MarktimeMono, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.6.sp, fontFeatureSettings = TNUM)
val MonoBig = TextStyle(fontFamily = MarktimeMono, fontWeight = FontWeight.Normal, fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.2).sp, fontFeatureSettings = TNUM)
val Overline = TextStyle(fontFamily = MarktimeMono, fontWeight = FontWeight.Medium, fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 1.6.sp)
val SerifSpecimen = TextStyle(fontFamily = MarktimeSerif, fontWeight = FontWeight.Medium, fontSize = 20.sp, lineHeight = 28.sp, letterSpacing = 0.2.sp)
val NavLabel = TextStyle(fontFamily = MarktimeSans, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.2.sp)
val DisplaySerif = TextStyle(fontFamily = MarktimeSerif, fontWeight = FontWeight.Medium, fontSize = 28.sp, lineHeight = 36.sp, letterSpacing = (-0.2).sp)
val HeadlineSerif = TextStyle(fontFamily = MarktimeSerif, fontWeight = FontWeight.Medium, fontSize = 22.sp, lineHeight = 30.sp, letterSpacing = 0.2.sp)
val PanelTitle = TextStyle(fontFamily = MarktimeSans, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 26.sp)
val BodyMedium = TextStyle(fontFamily = MarktimeSans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp, letterSpacing = 0.2.sp)
val LabelLarge = TextStyle(fontFamily = MarktimeSans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.3.sp)
val LabelMedium = TextStyle(fontFamily = MarktimeSans, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp)
