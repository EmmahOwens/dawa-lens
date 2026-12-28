package com.dawainnovation.lens.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import com.dawainnovation.lens.ui.components.SuppressWindowScrollbars

/**
 * Indicates whether the enclosing screen or warm dock tab is currently visible and active.
 * Inactive warm tabs stay composed in memory while pausing Lottie and infinite animations.
 */
val LocalIsActiveScreen = compositionLocalOf { true }

@Composable
fun DawaTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    adaptiveMoodEnabled: Boolean = true,
    activeMoodLevel: Int? = null,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val effectiveMood = if (adaptiveMoodEnabled) activeMoodLevel else null
    val target = resolveDawaPalette(isDark = isDark, moodLevel = effectiveMood)

    // Smoothly transition background & primary surfaces when mood shifts
    val bgAnim = animateColorAsState(target.background, DawaMotion.editorialTween(320), label = "bg").value
    val cardAnim = animateColorAsState(target.card, DawaMotion.editorialTween(320), label = "card").value
    val primaryAnim = animateColorAsState(target.primary, DawaMotion.editorialTween(320), label = "primary").value
    val borderAnim = animateColorAsState(target.border, DawaMotion.editorialTween(320), label = "border").value
    val secondaryAnim = animateColorAsState(target.secondary, DawaMotion.editorialTween(320), label = "secondary").value

    val animatedPalette = target.copy(
        background = bgAnim,
        card = cardAnim,
        primary = primaryAnim,
        border = borderAnim,
        secondary = secondaryAnim,
        muted = secondaryAnim,
        parchment = secondaryAnim,
    )

    val m3Scheme = if (isDark) {
        darkColorScheme(
            primary = animatedPalette.primary,
            onPrimary = animatedPalette.primaryForeground,
            secondary = animatedPalette.secondary,
            onSecondary = animatedPalette.secondaryForeground,
            background = animatedPalette.background,
            onBackground = animatedPalette.foreground,
            surface = animatedPalette.card,
            onSurface = animatedPalette.cardForeground,
            surfaceVariant = animatedPalette.secondary,
            onSurfaceVariant = animatedPalette.mutedForeground,
            outline = animatedPalette.border,
            error = animatedPalette.destructive,
            onError = Color.White,
        )
    } else {
        lightColorScheme(
            primary = animatedPalette.primary,
            onPrimary = animatedPalette.primaryForeground,
            secondary = animatedPalette.secondary,
            onSecondary = animatedPalette.secondaryForeground,
            background = animatedPalette.background,
            onBackground = animatedPalette.foreground,
            surface = animatedPalette.card,
            onSurface = animatedPalette.cardForeground,
            surfaceVariant = animatedPalette.secondary,
            onSurfaceVariant = animatedPalette.mutedForeground,
            outline = animatedPalette.border,
            error = animatedPalette.destructive,
            onError = Color.White,
        )
    }

    CompositionLocalProvider(
        LocalDawaPalette provides animatedPalette,
        LocalDawaTypography provides DefaultDawaTypography,
    ) {
        SuppressWindowScrollbars()
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = DawaMaterialTypography,
            shapes = DawaMaterialShapes,
            content = content,
        )
    }
}

object DawaTheme {
    val palette: DawaPalette
        @Composable get() = LocalDawaPalette.current

    val typography: DawaEditorialTextStyles
        @Composable get() = LocalDawaTypography.current
}
