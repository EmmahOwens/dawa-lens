package com.dawainnovation.lens.ui.theme

import android.os.Build
import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.dawainnovation.lens.R

/**
 * Binds OpenType Variable Font `wght` axes explicitly on API 26+ so `inter_variable.ttf`
 * and `jetbrains_mono.ttf` render genuine Light (300), Regular (400), Medium (500),
 * SemiBold (600), and Bold (700) optical weights — matching Web CSS (`src/index.css`) 1:1.
 */
@OptIn(ExperimentalTextApi::class)
private fun variableFont(resId: Int, weight: FontWeight): Font =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Font(
            resId = resId,
            weight = weight,
            style = FontStyle.Normal,
            variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
        )
    } else {
        Font(resId = resId, weight = weight, style = FontStyle.Normal)
    }

val InterFontFamily = FontFamily(
    variableFont(R.font.inter_variable, FontWeight.Light),
    variableFont(R.font.inter_variable, FontWeight.Normal),
    variableFont(R.font.inter_variable, FontWeight.Medium),
    variableFont(R.font.inter_variable, FontWeight.SemiBold),
    variableFont(R.font.inter_variable, FontWeight.Bold),
)

val InstrumentSerifFontFamily = FontFamily(
    Font(R.font.instrument_serif_regular, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.instrument_serif_italic, FontWeight.Normal, FontStyle.Italic),
)

val JetBrainsMonoFontFamily = FontFamily(
    variableFont(R.font.jetbrains_mono, FontWeight.Normal),
    variableFont(R.font.jetbrains_mono, FontWeight.Medium),
    variableFont(R.font.jetbrains_mono, FontWeight.SemiBold),
)

object DawaFontFamilies {
    val Inter = InterFontFamily
    val InstrumentSerif = InstrumentSerifFontFamily
    val JetBrainsMono = JetBrainsMonoFontFamily
}

/**
 * 1:1 Compose Typography matching `src/index.css`:
 * - `.editorial-display`: Inter Medium (500), `-0.035em` tracking, `1.04` line-height
 * - `.editorial-serif`: Instrument Serif Italic (400), `-0.015em` tracking
 * - `.editorial-mono`: JetBrains Mono Medium (500), `10.5sp`, `0.16em` tracking, `tnum`
 * - `.editorial-tabular`: Inter Light (300), `-0.03em` tracking, `tnum`
 * - Base body: Inter Regular (400), `-0.022em` tracking, `1.47` line-height
 */
@Immutable
data class DawaEditorialTextStyles(
    val displayLarge: TextStyle = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 36.sp,
        lineHeight = 37.5.sp,
        letterSpacing = (-1.26).sp,
    ),
    val displayMedium: TextStyle = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 26.sp,
        lineHeight = 27.5.sp,
        letterSpacing = (-0.91).sp,
    ),
    val displaySmall: TextStyle = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 22.sp,
        lineHeight = 23.8.sp,
        letterSpacing = (-0.66).sp,
    ),
    val serifAccent: TextStyle = TextStyle(
        fontFamily = InstrumentSerifFontFamily,
        fontStyle = FontStyle.Italic,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.35).sp,
    ),
    val monoEyebrow: TextStyle = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp,
        lineHeight = 13.2.sp,
        letterSpacing = 1.68.sp,
        fontFeatureSettings = "tnum",
    ),
    val metricNumeral: TextStyle = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Light,
        fontSize = 28.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.84).sp,
        fontFeatureSettings = "tnum",
    ),
    val body: TextStyle = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.5.sp,
        lineHeight = 22.8.sp,
        letterSpacing = (-0.30).sp,
    ),
    val caption: TextStyle = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.12).sp,
    ),
    val headlineMedium: TextStyle = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 24.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.72).sp,
    ),
    val headlineSmall: TextStyle = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 19.sp,
        lineHeight = 22.5.sp,
        letterSpacing = (-0.45).sp,
    ),
    val titleMedium: TextStyle = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 21.5.sp,
        letterSpacing = (-0.28).sp,
    ),
    val titleSmall: TextStyle = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        letterSpacing = (-0.18).sp,
    ),
    val bodyMedium: TextStyle = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.5.sp,
        letterSpacing = (-0.20).sp,
    ),
    val bodySmall: TextStyle = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.5.sp,
        letterSpacing = (-0.10).sp,
    ),
    val labelLarge: TextStyle = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.15).sp,
    ),
    val labelMedium: TextStyle = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = (-0.08).sp,
    ),
    val labelSmall: TextStyle = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
    ),
    val eyebrow: TextStyle = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 1.55.sp,
        fontFeatureSettings = "tnum",
    ),
    val monoSmall: TextStyle = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 10.5.sp,
        lineHeight = 14.5.sp,
        fontFeatureSettings = "tnum",
    ),
)

val DefaultDawaTypography = DawaEditorialTextStyles()

val LocalDawaTypography = staticCompositionLocalOf { DefaultDawaTypography }

val DawaMaterialTypography = Typography(
    displayLarge = DefaultDawaTypography.displayLarge,
    headlineMedium = DefaultDawaTypography.displayMedium,
    headlineSmall = DefaultDawaTypography.displaySmall,
    titleLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.35).sp,
    ),
    titleMedium = DefaultDawaTypography.titleMedium,
    bodyLarge = DefaultDawaTypography.body,
    bodyMedium = DefaultDawaTypography.bodyMedium,
    labelMedium = DefaultDawaTypography.labelMedium,
    labelSmall = DefaultDawaTypography.labelSmall,
)
