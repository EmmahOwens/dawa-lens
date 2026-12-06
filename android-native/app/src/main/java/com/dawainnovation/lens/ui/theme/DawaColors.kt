package com.dawainnovation.lens.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * Exact Compose port of Dawa Lens CSS tokens (`src/index.css`), supporting
 * Default Action Blue + Adaptive Mood Themes 1..5 in both Light and Dark modes.
 */
@Immutable
data class DawaPalette(
    val isDark: Boolean,
    val moodLevel: Int?,
    val background: Color,
    val foreground: Color,
    val card: Color,
    val cardForeground: Color,
    val primary: Color,
    val primaryForeground: Color,
    val secondary: Color,
    val secondaryForeground: Color,
    val muted: Color,
    val mutedForeground: Color,
    val accent: Color,
    val accentForeground: Color,
    val border: Color,
    val parchment: Color,
    val pearl: Color,
    val destructive: Color,
    val destructiveForeground: Color,
    val success: Color,
    val successForeground: Color,
    val warning: Color,
    val warningForeground: Color,
    val heroFrom: Color,
    val heroVia: Color,
    val heroTo: Color,
    val heroAccent: Color,
    val glassSurface: Color,
    val glassBorder: Color,
) {
    val heroGradient: Brush
        get() = Brush.linearGradient(listOf(heroVia, heroTo))

    val heroRadialHighlight: Color
        get() = heroFrom.copy(alpha = 0.58f)

    val heroRadialAccent: Color
        get() = heroAccent.copy(alpha = 0.26f)
}

object DawaJewelBrushes {
    val heroSapphire = Brush.linearGradient(
        colors = listOf(Color(0xFF0A4D9B), Color(0xFF0A3266), Color(0xFF071E3D))
    )

    val tealPanel = Brush.linearGradient(
        colors = listOf(Color(0xFF0F4C5C), Color(0xFF0D3A49), Color(0xFF092936))
    )
    val tealAccent = Color(0xFF2DD4BF)
    val tealBorder = Color(0x425EEAD4)

    val emeraldPanel = Brush.linearGradient(
        colors = listOf(Color(0xFF0E5343), Color(0xFF0B3E32), Color(0xFF082B23))
    )
    val emeraldAccent = Color(0xFF34D399)
    val emeraldBorder = Color(0x476EE7B7)

    val indigoPanel = Brush.linearGradient(
        colors = listOf(Color(0xFF1D3274), Color(0xFF16265C), Color(0xFF101C45))
    )
    val indigoAccent = Color(0xFF6366F1)
    val indigoBorder = Color(0x47A5B4FC)

    // Profile / Medicine accent swatch keys ("blue", "rose", "amber", "emerald", "violet", "slate")
    fun accentForKey(key: String?): Color = when (key?.lowercase()) {
        "rose", "red", "crimson" -> Color(0xFFE11D48)
        "amber", "orange", "gold" -> Color(0xFFD97706)
        "emerald", "green", "teal" -> Color(0xFF059669)
        "violet", "purple", "indigo" -> Color(0xFF7C3AED)
        "slate", "gray", "grey" -> Color(0xFF64748B)
        else -> Color(0xFF0066CC)
    }
}

private fun hsl(h: Float, s: Float, l: Float): Color =
    Color.hsl(h.coerceIn(0f, 360f), (s / 100f).coerceIn(0f, 1f), (l / 100f).coerceIn(0f, 1f))

fun resolveDawaPalette(isDark: Boolean, moodLevel: Int?): DawaPalette {
    val m = moodLevel?.takeIf { it in 1..5 }

    val base = if (!isDark) {
        DawaPalette(
            isDark = false,
            moodLevel = m,
            background = hsl(0f, 0f, 100f),
            foreground = hsl(240f, 3f, 12f),
            card = hsl(0f, 0f, 100f),
            cardForeground = hsl(240f, 3f, 12f),
            primary = hsl(210f, 100f, 40f), // #0066CC
            primaryForeground = Color.White,
            secondary = hsl(240f, 6f, 97f), // #F5F5F7
            secondaryForeground = hsl(240f, 3f, 12f),
            muted = hsl(240f, 6f, 97f),
            mutedForeground = hsl(0f, 0f, 40f), // #666666 WCAG AA
            accent = hsl(240f, 6f, 97f),
            accentForeground = hsl(210f, 100f, 40f),
            border = hsl(0f, 0f, 88f), // #E0E0E0
            parchment = hsl(240f, 6f, 97f),
            pearl = hsl(240f, 20f, 99f),
            destructive = hsl(0f, 84f, 60f),
            destructiveForeground = Color.White,
            success = hsl(142f, 71f, 45f),
            successForeground = Color.White,
            warning = hsl(38f, 92f, 50f),
            warningForeground = hsl(48f, 96f, 89f),
            heroFrom = hsl(221f, 83f, 48f),
            heroVia = hsl(224f, 76f, 40f),
            heroTo = hsl(222f, 47f, 11f),
            heroAccent = hsl(199f, 95f, 60f),
            glassSurface = Color.White.copy(alpha = 0.86f),
            glassBorder = Color(0x171D1D1F),
        )
    } else {
        DawaPalette(
            isDark = true,
            moodLevel = m,
            background = Color.Black,
            foreground = Color.White,
            card = hsl(240f, 2f, 16f), // #272729
            cardForeground = Color.White,
            primary = hsl(211f, 100f, 58f), // #2997FF
            primaryForeground = Color.White,
            secondary = hsl(240f, 2f, 17f), // #2A2A2C
            secondaryForeground = Color.White,
            muted = hsl(240f, 2f, 15f), // #252527
            mutedForeground = hsl(0f, 0f, 80f), // #CCCCCC
            accent = hsl(240f, 2f, 17f),
            accentForeground = hsl(211f, 100f, 58f),
            border = hsl(240f, 2f, 23f), // #38383A
            parchment = hsl(240f, 2f, 9f), // #161617
            pearl = hsl(240f, 2f, 16f),
            destructive = hsl(0f, 72f, 51f),
            destructiveForeground = Color.White,
            success = hsl(142f, 70f, 45f),
            successForeground = Color.White,
            warning = hsl(38f, 92f, 50f),
            warningForeground = Color.White,
            heroFrom = hsl(221f, 83f, 45f),
            heroVia = hsl(224f, 76f, 36f),
            heroTo = hsl(222f, 47f, 10f),
            heroAccent = hsl(199f, 95f, 60f),
            glassSurface = Color(0xDB161619),
            glassBorder = Color(0x1CFFFFFF),
        )
    }

    if (m == null) return base

    return if (!isDark) {
        when (m) {
            1 -> base.copy( // Terracotta / Comfort Rose 😔
                primary = hsl(8f, 68f, 52f),
                accentForeground = hsl(8f, 68f, 52f),
                background = hsl(8f, 50f, 98.5f),
                card = hsl(8f, 60f, 99.5f),
                border = hsl(8f, 28f, 88f),
                secondary = hsl(8f, 38f, 95f),
                muted = hsl(8f, 38f, 95f),
                accent = hsl(8f, 38f, 95f),
                parchment = hsl(8f, 38f, 95f),
                heroFrom = hsl(8f, 68f, 46f),
                heroVia = hsl(4f, 64f, 36f),
                heroTo = hsl(358f, 48f, 13f),
                heroAccent = hsl(12f, 90f, 72f),
            )
            2 -> base.copy( // Honey Amber 😕
                primary = hsl(32f, 88f, 44f),
                accentForeground = hsl(32f, 88f, 44f),
                background = hsl(34f, 55f, 98f),
                card = hsl(34f, 60f, 99.5f),
                border = hsl(34f, 30f, 87f),
                secondary = hsl(34f, 42f, 94.5f),
                muted = hsl(34f, 42f, 94.5f),
                accent = hsl(34f, 42f, 94.5f),
                parchment = hsl(34f, 42f, 94.5f),
                heroFrom = hsl(32f, 86f, 42f),
                heroVia = hsl(28f, 82f, 33f),
                heroTo = hsl(24f, 56f, 12f),
                heroAccent = hsl(38f, 95f, 64f),
            )
            3 -> base.copy( // Sage Teal 😐
                primary = hsl(173f, 80f, 36f),
                accentForeground = hsl(173f, 80f, 36f),
                background = hsl(173f, 46f, 98f),
                card = hsl(173f, 55f, 99.5f),
                border = hsl(173f, 26f, 87f),
                secondary = hsl(173f, 36f, 94.5f),
                muted = hsl(173f, 36f, 94.5f),
                accent = hsl(173f, 36f, 94.5f),
                parchment = hsl(173f, 36f, 94.5f),
                heroFrom = hsl(173f, 78f, 34f),
                heroVia = hsl(176f, 74f, 26f),
                heroTo = hsl(180f, 54f, 11f),
                heroAccent = hsl(168f, 86f, 60f),
            )
            4 -> base.copy( // Vitality Emerald 🙂
                primary = hsl(152f, 69f, 38f),
                accentForeground = hsl(152f, 69f, 38f),
                background = hsl(152f, 46f, 98f),
                card = hsl(152f, 55f, 99.5f),
                border = hsl(152f, 26f, 87f),
                secondary = hsl(152f, 35f, 94.5f),
                muted = hsl(152f, 35f, 94.5f),
                accent = hsl(152f, 35f, 94.5f),
                parchment = hsl(152f, 35f, 94.5f),
                heroFrom = hsl(154f, 68f, 34f),
                heroVia = hsl(158f, 66f, 26f),
                heroTo = hsl(162f, 54f, 11f),
                heroAccent = hsl(148f, 84f, 60f),
            )
            else -> base.copy( // Mood 5 Radiant Violet 🤩
                primary = hsl(268f, 78f, 52f),
                accentForeground = hsl(268f, 78f, 52f),
                background = hsl(268f, 50f, 98f),
                card = hsl(268f, 60f, 99.5f),
                border = hsl(268f, 28f, 88f),
                secondary = hsl(268f, 38f, 95f),
                muted = hsl(268f, 38f, 95f),
                accent = hsl(268f, 38f, 95f),
                parchment = hsl(268f, 38f, 95f),
                heroFrom = hsl(268f, 74f, 48f),
                heroVia = hsl(272f, 68f, 36f),
                heroTo = hsl(276f, 52f, 13f),
                heroAccent = hsl(265f, 92f, 74f),
            )
        }
    } else {
        when (m) {
            1 -> base.copy(
                primary = hsl(8f, 80f, 64f),
                accentForeground = hsl(8f, 80f, 64f),
                background = hsl(8f, 30f, 5f),
                card = hsl(8f, 24f, 13f),
                secondary = hsl(8f, 22f, 16f),
                muted = hsl(8f, 20f, 14f),
                accent = hsl(8f, 22f, 16f),
                border = hsl(8f, 22f, 24f),
                parchment = hsl(8f, 26f, 9f),
                heroFrom = hsl(8f, 68f, 42f),
                heroVia = hsl(4f, 64f, 32f),
                heroTo = hsl(358f, 48f, 11f),
                heroAccent = hsl(12f, 90f, 72f),
            )
            2 -> base.copy(
                primary = hsl(35f, 92f, 56f),
                accentForeground = hsl(35f, 92f, 56f),
                background = hsl(32f, 30f, 5f),
                card = hsl(32f, 24f, 12.5f),
                secondary = hsl(32f, 22f, 15.5f),
                muted = hsl(32f, 20f, 13.5f),
                accent = hsl(32f, 22f, 15.5f),
                border = hsl(32f, 24f, 23f),
                parchment = hsl(32f, 26f, 8.5f),
                heroFrom = hsl(32f, 86f, 38f),
                heroVia = hsl(28f, 82f, 29f),
                heroTo = hsl(24f, 56f, 10f),
                heroAccent = hsl(38f, 95f, 64f),
            )
            3 -> base.copy(
                primary = hsl(173f, 82f, 50f),
                accentForeground = hsl(173f, 82f, 50f),
                background = hsl(173f, 30f, 4.5f),
                card = hsl(173f, 22f, 12.5f),
                secondary = hsl(173f, 20f, 15.5f),
                muted = hsl(173f, 18f, 13.5f),
                accent = hsl(173f, 20f, 15.5f),
                border = hsl(173f, 22f, 23f),
                parchment = hsl(173f, 26f, 8.5f),
                heroFrom = hsl(173f, 78f, 31f),
                heroVia = hsl(176f, 74f, 23f),
                heroTo = hsl(180f, 54f, 9f),
                heroAccent = hsl(168f, 86f, 60f),
            )
            4 -> base.copy(
                primary = hsl(152f, 72f, 48f),
                accentForeground = hsl(152f, 72f, 48f),
                background = hsl(152f, 30f, 4.5f),
                card = hsl(152f, 22f, 12.5f),
                secondary = hsl(152f, 20f, 15.5f),
                muted = hsl(152f, 18f, 13.5f),
                accent = hsl(152f, 20f, 15.5f),
                border = hsl(152f, 22f, 23f),
                parchment = hsl(152f, 26f, 8.5f),
                heroFrom = hsl(154f, 68f, 31f),
                heroVia = hsl(158f, 66f, 23f),
                heroTo = hsl(162f, 54f, 9f),
                heroAccent = hsl(148f, 84f, 60f),
            )
            else -> base.copy(
                primary = hsl(268f, 85f, 66f),
                accentForeground = hsl(268f, 85f, 66f),
                background = hsl(268f, 32f, 5f),
                card = hsl(268f, 24f, 13f),
                secondary = hsl(268f, 22f, 16f),
                muted = hsl(268f, 20f, 14f),
                accent = hsl(268f, 22f, 16f),
                border = hsl(268f, 24f, 24f),
                parchment = hsl(268f, 28f, 9f),
                heroFrom = hsl(268f, 74f, 44f),
                heroVia = hsl(272f, 68f, 33f),
                heroTo = hsl(276f, 52f, 11f),
                heroAccent = hsl(265f, 92f, 74f),
            )
        }
    }
}

val LocalDawaPalette = staticCompositionLocalOf { resolveDawaPalette(isDark = false, moodLevel = null) }
