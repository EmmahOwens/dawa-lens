package com.dawainnovation.lens.ui.components

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidGlassBackdropTest {

    @Test
    fun `resolveLiquidGlassTier selects correct tier across API levels and device capabilities`() {
        assertEquals(
            LiquidGlassTier.TRANSLUCENT_FALLBACK,
            resolveLiquidGlassTier(sdkInt = 35, isLowRam = false, isHardwareAccelerated = false, agslAvailable = true),
        )
        assertEquals(
            LiquidGlassTier.AGSL_LIQUID_GLASS,
            resolveLiquidGlassTier(sdkInt = 33, isLowRam = false, isHardwareAccelerated = true, agslAvailable = true),
        )
        assertEquals(
            LiquidGlassTier.AGSL_LIQUID_GLASS,
            resolveLiquidGlassTier(sdkInt = 36, isLowRam = true, isHardwareAccelerated = true, agslAvailable = true),
        )
        assertEquals(
            LiquidGlassTier.RENDER_EFFECT_SATURATED,
            resolveLiquidGlassTier(sdkInt = 34, isLowRam = false, isHardwareAccelerated = true, agslAvailable = false),
        )
        assertEquals(
            LiquidGlassTier.RENDER_EFFECT_SATURATED,
            resolveLiquidGlassTier(sdkInt = 31, isLowRam = false, isHardwareAccelerated = true, agslAvailable = false),
        )
        assertEquals(
            LiquidGlassTier.RENDER_EFFECT_SATURATED,
            resolveLiquidGlassTier(sdkInt = 32, isLowRam = true, isHardwareAccelerated = true, agslAvailable = false),
        )
        assertEquals(
            LiquidGlassTier.HAZE_RENDERSCRIPT,
            resolveLiquidGlassTier(sdkInt = 30, isLowRam = false, isHardwareAccelerated = true, agslAvailable = false),
        )
        assertEquals(
            LiquidGlassTier.HAZE_RENDERSCRIPT,
            resolveLiquidGlassTier(sdkInt = 24, isLowRam = false, isHardwareAccelerated = true, agslAvailable = false),
        )
        assertEquals(
            LiquidGlassTier.TRANSLUCENT_FALLBACK,
            resolveLiquidGlassTier(sdkInt = 29, isLowRam = true, isHardwareAccelerated = true, agslAvailable = false),
        )
    }

    @Test
    fun `dawaFrostedDockStyle prevents opaque veil regressions on live blur tiers`() {
        val liveLight = dawaFrostedDockStyle(
            isDark = false,
            isLowRam = false,
            tier = LiquidGlassTier.AGSL_LIQUID_GLASS,
        )
        assertTrue(liveLight.veilTopAlpha <= 0.35f)
        assertTrue(liveLight.veilMidAlpha <= 0.35f)
        assertTrue(liveLight.veilBottomAlpha <= 0.35f)
        assertTrue(liveLight.saturation >= 1.5f)
        assertTrue(liveLight.blurRadius in 10.dp..16.dp)
        assertEquals(0.50f, liveLight.inputScale, 0.001f)
        assertTrue(liveLight.refractionPx > 0f)

        val liveDark = dawaFrostedDockStyle(
            isDark = true,
            isLowRam = false,
            tier = LiquidGlassTier.RENDER_EFFECT_SATURATED,
        )
        assertTrue(liveDark.veilTopAlpha <= 0.42f)
        assertTrue(liveDark.veilMidAlpha <= 0.42f)
        assertTrue(liveDark.veilBottomAlpha <= 0.42f)
        assertTrue(liveDark.saturation >= 1.5f)
        assertTrue(liveDark.blurRadius in 10.dp..16.dp)
        assertEquals(0f, liveDark.refractionPx, 0.001f)

        val lowRamLight = dawaFrostedDockStyle(
            isDark = false,
            isLowRam = true,
            tier = LiquidGlassTier.AGSL_LIQUID_GLASS,
        )
        assertEquals(0.38f, lowRamLight.inputScale, 0.001f)
        assertEquals(0f, lowRamLight.refractionPx, 0.001f)

        val fallbackDark = dawaFrostedDockStyle(
            isDark = true,
            isLowRam = true,
            tier = LiquidGlassTier.TRANSLUCENT_FALLBACK,
        )
        assertTrue(fallbackDark.veilMidAlpha >= 0.80f)
    }

    @Test
    fun `AGSL shader declares all required uniforms and main entry point`() {
        val required = listOf(
            "uniform shader content;",
            "uniform float2 resolution;",
            "uniform float overscan;",
            "uniform float saturation;",
            "uniform float isDark;",
            "uniform float noiseAmount;",
            "uniform float refractionPx;",
            "half4 main(float2",
        )
        for (token in required) {
            assertTrue("Missing AGSL token: $token", LIQUID_GLASS_AGSL_SHADER.contains(token))
        }
    }

    @Test
    fun `computeCapsuleSdf reports negative inside, zero on rim, and positive outside`() {
        val width = 300f
        val height = 56f
        val r = height / 2f

        // Center point is deeply inside (-r)
        assertEquals(-r, computeCapsuleSdf(150f, 28f, width, height), 0.01f)
        // Top, bottom, left, right mid-edge points lie exactly on the capsule rim (0)
        assertEquals(0f, computeCapsuleSdf(150f, 0f, width, height), 0.01f)
        assertEquals(0f, computeCapsuleSdf(150f, 56f, width, height), 0.01f)
        assertEquals(0f, computeCapsuleSdf(0f, 28f, width, height), 0.01f)
        assertEquals(0f, computeCapsuleSdf(300f, 28f, width, height), 0.01f)
        // Exterior corner point (0, 0) lies outside (> 0)
        assertTrue(computeCapsuleSdf(0f, 0f, width, height) > 0f)
        // Point along the inner semicircle tangent (x = r, y = 0) lies on rim (0)
        assertEquals(0f, computeCapsuleSdf(r, 0f, width, height), 0.01f)
    }
}
