package com.dawainnovation.lens.ui.components

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Rendering tiers for Dawa Lens's frosted liquid-glass floating dock.
 * Selected automatically per device capability so blur remains crisp and
 * performant across Android 7–16 without collapsing into an opaque bar.
 */
enum class LiquidGlassTier {
    /** API 33+ hardware `RenderEffect` blur chained into an AGSL `RuntimeShader` (refraction + saturation + frost grain + Fresnel lift). */
    AGSL_LIQUID_GLASS,

    /** API 31–32 (or API 33+ shader compile fallback) hardware `RenderEffect` blur chained with a `ColorMatrix` saturation boost. */
    RENDER_EFFECT_SATURATED,

    /** API 24–30 non-low-RAM devices rendered via Haze's `RenderScriptBlurEffect`. */
    HAZE_RENDERSCRIPT,

    /** Non-hardware-accelerated canvas or API < 31 low-RAM fallback using a crisp translucent surface. */
    TRANSLUCENT_FALLBACK,
}

/**
 * Pure capability resolver for [LiquidGlassTier]. Kept free of Android globals so it is
 * directly unit-testable across API levels, RAM classes, and shader availability.
 */
fun resolveLiquidGlassTier(
    sdkInt: Int,
    isLowRam: Boolean,
    isHardwareAccelerated: Boolean,
    agslAvailable: Boolean,
): LiquidGlassTier = when {
    !isHardwareAccelerated -> LiquidGlassTier.TRANSLUCENT_FALLBACK
    sdkInt >= Build.VERSION_CODES.TIRAMISU && agslAvailable -> LiquidGlassTier.AGSL_LIQUID_GLASS
    sdkInt >= Build.VERSION_CODES.S -> LiquidGlassTier.RENDER_EFFECT_SATURATED
    !isLowRam -> LiquidGlassTier.HAZE_RENDERSCRIPT
    else -> LiquidGlassTier.TRANSLUCENT_FALLBACK
}

/**
 * Visual parameters for a frosted liquid-glass surface modeled after:
 * - apkmody.com `.liquid-glass` (`rgba(255,255,255,0.20)`, `blur(20px) saturate(120%)`)
 * - Dawa Lens Web `.frosted-bottom-dock` (`saturate(185%) blur(20px)`)
 */
@Immutable
data class LiquidGlassStyle(
    val blurRadius: Dp,
    val saturation: Float,
    val inputScale: Float,
    val noiseFactor: Float,
    val refractionPx: Float,
    val veilTopAlpha: Float,
    val veilMidAlpha: Float,
    val veilBottomAlpha: Float,
    val veilBaseColor: Color,
)

/**
 * Computes the frosted floating-dock style for the given theme, RAM class, and tier.
 * Keeps live-blur veil alphas deliberately low so saturated blurred content underneath
 * visibly shines through instead of getting washed out to a flat bar.
 */
fun dawaFrostedDockStyle(
    isDark: Boolean,
    isLowRam: Boolean,
    tier: LiquidGlassTier,
): LiquidGlassStyle {
    val isLiveBlur = tier != LiquidGlassTier.TRANSLUCENT_FALLBACK
    val veilBaseColor = if (isDark) Color(0xFF1A1A24) else Color.White
    val (topA, midA, botA) = when {
        !isLiveBlur && isDark -> Triple(0.86f, 0.86f, 0.86f)
        !isLiveBlur -> Triple(0.82f, 0.82f, 0.82f)
        isDark -> Triple(0.36f, 0.24f, 0.32f)
        else -> Triple(0.28f, 0.18f, 0.24f)
    }
    return LiquidGlassStyle(
        blurRadius = 14.dp,
        saturation = if (isDark) 1.55f else 1.65f,
        inputScale = if (isLowRam) 0.38f else 0.50f,
        noiseFactor = 0.032f,
        refractionPx = if (isLowRam || tier != LiquidGlassTier.AGSL_LIQUID_GLASS) 0f else 3.5f,
        veilTopAlpha = topA,
        veilMidAlpha = midA,
        veilBottomAlpha = botA,
        veilBaseColor = veilBaseColor,
    )
}

/**
 * Analytical signed distance from point `(px, py)` to a horizontal stadium/pill
 * centered inside `[0, width] x [0, height]`. Negative inside, 0 on rim, positive outside.
 * Mirrors the exact math inside [LIQUID_GLASS_AGSL_SHADER] for unit testing.
 */
fun computeCapsuleSdf(
    px: Float,
    py: Float,
    width: Float,
    height: Float,
): Float {
    val halfW = 0.5f * width
    val halfH = 0.5f * height
    val r = min(halfW, halfH)
    val segHalf = max(halfW - r, 0f)
    val cx = px - halfW
    val cy = py - halfH
    val dx = cx - cx.coerceIn(-segHalf, segHalf)
    val dy = cy
    return hypot(dx, dy) - r
}

/**
 * AGSL fragment shader (API 33+) delivering:
 * 1. Analytical capsule meniscus refraction along the curved rim
 * 2. Vibrant saturation boost so blurred cards stay rich rather than muddy gray
 * 3. Deterministic etched-frost micro-grain to eliminate gradient banding
 * 4. Subtle top-edge Fresnel glass highlight & light/dark luminance lift
 */
const val LIQUID_GLASS_AGSL_SHADER: String = """
uniform shader content;
uniform float2 resolution;
uniform float overscan;
uniform float saturation;
uniform float isDark;
uniform float noiseAmount;
uniform float refractionPx;

float hash12(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

half4 main(float2 fragCoord) {
    float2 p = fragCoord - float2(overscan, overscan);
    float2 halfSize = 0.5 * resolution;
    float r = min(halfSize.x, halfSize.y);
    float segHalf = max(halfSize.x - r, 0.0);
    float2 c = p - halfSize;
    float2 delta = c - float2(clamp(c.x, -segHalf, segHalf), 0.0);
    float dist = length(delta);
    float sdf = dist - r;
    float2 normal = delta / max(dist, 0.0001);

    float edgeBand = smoothstep(-r * 0.42, 0.0, sdf);
    float refractOffset = edgeBand * edgeBand * refractionPx;
    float2 sampleCoord = fragCoord - normal * refractOffset;

    half4 src = content.eval(sampleCoord);
    float3 rgb = float3(src.rgb);

    // Saturation boost (matches CSS saturate(155%–165%))
    float luma = dot(rgb, float3(0.2126, 0.7152, 0.0722));
    rgb = clamp(mix(float3(luma), rgb, saturation), 0.0, 1.0);

    // Subtle light/dark luminance lift so glass reads frosted rather than muddy
    float lift = mix(0.05, 0.03, isDark);
    rgb = clamp(rgb + lift, 0.0, 1.0);

    // Top-edge Fresnel sheen inside the curved meniscus
    float topMask = clamp(-normal.y, 0.0, 1.0);
    float fresnelStrength = mix(0.07, 0.05, isDark);
    rgb = clamp(rgb + topMask * edgeBand * fresnelStrength, 0.0, 1.0);

    // Etched-frost deterministic micro-grain
    float grain = (hash12(floor(p)) - 0.5) * 2.0 * noiseAmount;
    rgb = clamp(rgb + grain, 0.0, 1.0);

    return half4(rgb, src.a);
}
"""

/**
 * Shared state linking a scrolling content subtree (`liquidGlassBackdropSource`)
 * to one or more floating frosted surfaces (`liquidGlassBackdropEffect`).
 */
class LiquidGlassBackdropState {
    var contentLayer: GraphicsLayer? = null
    var sourceRootOffset: Offset = Offset.Zero
    var isRecordingSource: Boolean = false
    @Volatile var isTransitioning: Boolean = false
    internal var effectDrawInvalidator: (() -> Unit)? = null
    private var lastEffectInvalidateNs: Long = 0L

    fun invalidateEffect(force: Boolean = false) {
        val nowNs = System.nanoTime()
        if (force || nowNs - lastEffectInvalidateNs >= EFFECT_THROTTLE_NS) {
            lastEffectInvalidateNs = nowNs
            effectDrawInvalidator?.invoke()
        }
    }

    companion object {
        private const val EFFECT_THROTTLE_NS = 32_000_000L // ~30Hz during rapid scroll/transitions
    }
}

@Composable
fun rememberLiquidGlassBackdropState(): LiquidGlassBackdropState =
    remember { LiquidGlassBackdropState() }

/**
 * Captures this subtree into a hardware [GraphicsLayer] and triggers same-frame
 * pre-draw invalidations on linked [liquidGlassBackdropEffect] nodes whenever any
 * descendant scrolls, animates, or navigates.
 */
fun Modifier.liquidGlassBackdropSource(
    state: LiquidGlassBackdropState,
    backgroundColor: Color,
): Modifier = this.then(
    LiquidGlassBackdropSourceElement(
        state = state,
        backgroundColor = backgroundColor,
    )
)

private data class LiquidGlassBackdropSourceElement(
    val state: LiquidGlassBackdropState,
    val backgroundColor: Color,
) : ModifierNodeElement<LiquidGlassBackdropSourceNode>() {
    override fun create(): LiquidGlassBackdropSourceNode =
        LiquidGlassBackdropSourceNode(state = state, backgroundColor = backgroundColor)

    override fun update(node: LiquidGlassBackdropSourceNode) {
        node.updateConfig(newState = state, newBackgroundColor = backgroundColor)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "liquidGlassBackdropSource"
        properties["backgroundColor"] = backgroundColor
    }
}

private class LiquidGlassBackdropSourceNode(
    private var state: LiquidGlassBackdropState,
    private var backgroundColor: Color,
) : Modifier.Node(),
    DrawModifierNode,
    LayoutAwareModifierNode,
    CompositionLocalConsumerModifierNode {

    private var layer: GraphicsLayer? = null
    private var hasPlacedOffset: Boolean = false

    override fun onAttach() {
        val created = requireGraphicsContext().createGraphicsLayer()
        layer = created
        state.contentLayer = created
        hasPlacedOffset = false
    }

    override fun onDetach() {
        if (state.contentLayer === layer) {
            state.contentLayer = null
        }
        layer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        layer = null
        hasPlacedOffset = false
    }

    fun updateConfig(newState: LiquidGlassBackdropState, newBackgroundColor: Color) {
        val stateChanged = state !== newState
        val colorChanged = backgroundColor != newBackgroundColor
        if (stateChanged) {
            if (state.contentLayer === layer) {
                state.contentLayer = null
            }
            state = newState
            state.contentLayer = layer
        }
        backgroundColor = newBackgroundColor
        if (stateChanged || colorChanged) {
            invalidateDraw()
            state.invalidateEffect(force = true)
        }
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        updateOffset(coordinates)
    }

    private fun updateOffset(coordinates: LayoutCoordinates) {
        if (!coordinates.isAttached) return
        val nextOffset = coordinates.positionInRoot()
        hasPlacedOffset = true
        if (state.sourceRootOffset != nextOffset) {
            state.sourceRootOffset = nextOffset
            state.invalidateEffect(force = true)
        }
    }

    override fun ContentDrawScope.draw() {
        if (state.isRecordingSource || state.isTransitioning) {
            drawContent()
            return
        }
        if (!hasPlacedOffset && isAttached) {
            updateOffset(requireLayoutCoordinates())
        }
        var targetLayer = layer
        if (targetLayer == null || targetLayer.isReleased) {
            targetLayer = requireGraphicsContext().createGraphicsLayer()
            layer = targetLayer
            state.contentLayer = targetLayer
        }
        if (size.width > 0f && size.height > 0f) {
            state.isRecordingSource = true
            try {
                targetLayer.record {
                    drawRect(color = backgroundColor)
                    this@draw.drawContent()
                }
            } finally {
                state.isRecordingSource = false
            }
            drawLayer(targetLayer)
            state.invalidateEffect(force = false)
        } else {
            drawContent()
        }
    }
}

/**
 * Draws the live blurred, saturated (and on API 33+, AGSL-refracted) region of
 * [state]'s recorded source directly behind this composable's content.
 */
fun Modifier.liquidGlassBackdropEffect(
    state: LiquidGlassBackdropState,
    style: LiquidGlassStyle,
    isDark: Boolean,
    fallbackBackgroundColor: Color,
): Modifier = this.then(
    LiquidGlassBackdropEffectElement(
        state = state,
        style = style,
        isDark = isDark,
        fallbackBackgroundColor = fallbackBackgroundColor,
    )
)

private data class LiquidGlassBackdropEffectElement(
    val state: LiquidGlassBackdropState,
    val style: LiquidGlassStyle,
    val isDark: Boolean,
    val fallbackBackgroundColor: Color,
) : ModifierNodeElement<LiquidGlassBackdropEffectNode>() {
    override fun create(): LiquidGlassBackdropEffectNode = LiquidGlassBackdropEffectNode(
        state = state,
        style = style,
        isDark = isDark,
        fallbackBackgroundColor = fallbackBackgroundColor,
    )

    override fun update(node: LiquidGlassBackdropEffectNode) {
        node.updateConfig(
            newState = state,
            newStyle = style,
            newIsDark = isDark,
            newFallbackColor = fallbackBackgroundColor,
        )
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "liquidGlassBackdropEffect"
        properties["blurRadius"] = style.blurRadius
        properties["saturation"] = style.saturation
        properties["inputScale"] = style.inputScale
        properties["isDark"] = isDark
    }
}

private data class CachedEffectKey(
    val scaledW: Int,
    val scaledH: Int,
    val overscanPx: Int,
    val blurPx: Float,
    val saturation: Float,
    val noiseFactor: Float,
    val refractionPx: Float,
    val isDark: Boolean,
    val tier: LiquidGlassTier,
)

private class LiquidGlassBackdropEffectNode(
    private var state: LiquidGlassBackdropState,
    private var style: LiquidGlassStyle,
    private var isDark: Boolean,
    private var fallbackBackgroundColor: Color,
) : Modifier.Node(),
    DrawModifierNode,
    LayoutAwareModifierNode,
    CompositionLocalConsumerModifierNode {

    private var effectLayer: GraphicsLayer? = null
    private var effectRootOffset: Offset = Offset.Zero
    private var hasPlacedOffset: Boolean = false
    private var hasRecordedEffectLayer: Boolean = false
    private var lastInvScale: Float = 1f
    private var lastOverscanPx: Int = 0
    private var cachedKey: CachedEffectKey? = null
    private var cachedEffect: ComposeRenderEffect? = null
    private var agslCompileFailed: Boolean = false
    private var runtimeShader: Any? = null

    override fun onAttach() {
        effectLayer = requireGraphicsContext().createGraphicsLayer()
        state.effectDrawInvalidator = ::invalidateDraw
        hasPlacedOffset = false
        hasRecordedEffectLayer = false
    }

    override fun onDetach() {
        if (state.effectDrawInvalidator === ::invalidateDraw) {
            state.effectDrawInvalidator = null
        }
        effectLayer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        effectLayer = null
        hasPlacedOffset = false
        hasRecordedEffectLayer = false
        cachedKey = null
        cachedEffect = null
        runtimeShader = null
    }

    fun updateConfig(
        newState: LiquidGlassBackdropState,
        newStyle: LiquidGlassStyle,
        newIsDark: Boolean,
        newFallbackColor: Color,
    ) {
        val stateChanged = state !== newState
        val visualChanged = style != newStyle || isDark != newIsDark || fallbackBackgroundColor != newFallbackColor
        if (stateChanged) {
            state.effectDrawInvalidator = null
            state = newState
            state.effectDrawInvalidator = ::invalidateDraw
        }
        style = newStyle
        isDark = newIsDark
        fallbackBackgroundColor = newFallbackColor
        if (stateChanged || visualChanged) {
            cachedKey = null
            hasRecordedEffectLayer = false
            invalidateDraw()
        }
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        updateOffset(coordinates)
    }

    private fun updateOffset(coordinates: LayoutCoordinates) {
        if (!coordinates.isAttached) return
        val nextOffset = coordinates.positionInRoot()
        hasPlacedOffset = true
        if (effectRootOffset != nextOffset) {
            effectRootOffset = nextOffset
            invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        val sourceLayer = state.contentLayer
        var targetLayer = effectLayer
        if (targetLayer == null || targetLayer.isReleased) {
            targetLayer = requireGraphicsContext().createGraphicsLayer()
            effectLayer = targetLayer
            hasRecordedEffectLayer = false
        }

        if (state.isTransitioning && hasRecordedEffectLayer && !targetLayer.isReleased) {
            translate(
                left = -lastOverscanPx.toFloat() * lastInvScale,
                top = -lastOverscanPx.toFloat() * lastInvScale,
            ) {
                scale(scaleX = lastInvScale, scaleY = lastInvScale, pivot = Offset.Zero) {
                    drawLayer(targetLayer)
                }
            }
            drawContent()
            return
        }

        if (!hasPlacedOffset && isAttached) {
            updateOffset(requireLayoutCoordinates())
        }

        val canHardwareBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            sourceLayer != null &&
            !sourceLayer.isReleased &&
            size.width > 0f &&
            size.height > 0f

        if (canHardwareBlur) {
            val scale = style.inputScale.coerceIn(0.25f, 1.0f)
            val scaledW = (size.width * scale).roundToInt().coerceAtLeast(1)
            val scaledH = (size.height * scale).roundToInt().coerceAtLeast(1)
            val blurPx = (style.blurRadius.toPx() * scale).coerceAtLeast(0.5f)
            val overscanPx = (blurPx * 2.2f).roundToInt().coerceAtLeast(16)
            val layerW = scaledW + overscanPx * 2
            val layerH = scaledH + overscanPx * 2

            val effectiveTier = if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !agslCompileFailed
            ) {
                LiquidGlassTier.AGSL_LIQUID_GLASS
            } else {
                LiquidGlassTier.RENDER_EFFECT_SATURATED
            }

            val key = CachedEffectKey(
                scaledW = scaledW,
                scaledH = scaledH,
                overscanPx = overscanPx,
                blurPx = blurPx,
                saturation = style.saturation,
                noiseFactor = style.noiseFactor,
                refractionPx = style.refractionPx * scale,
                isDark = isDark,
                tier = effectiveTier,
            )

            val effect = if (key == cachedKey && cachedEffect != null) {
                cachedEffect
            } else {
                buildRenderEffect(key).also {
                    cachedKey = key
                    cachedEffect = it
                }
            }

            if (effect != null) {
                val relX = effectRootOffset.x - state.sourceRootOffset.x
                val relY = effectRootOffset.y - state.sourceRootOffset.y
                targetLayer.record(size = IntSize(layerW, layerH)) {
                    drawRect(color = fallbackBackgroundColor)
                    clipRect(0f, 0f, layerW.toFloat(), layerH.toFloat()) {
                        translate(
                            left = -relX * scale + overscanPx.toFloat(),
                            top = -relY * scale + overscanPx.toFloat(),
                        ) {
                            scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero) {
                                drawLayer(sourceLayer)
                            }
                        }
                    }
                }
                targetLayer.renderEffect = effect
                targetLayer.clip = true
                val invScale = 1f / scale
                lastInvScale = invScale
                lastOverscanPx = overscanPx
                hasRecordedEffectLayer = true
                translate(
                    left = -overscanPx.toFloat() * invScale,
                    top = -overscanPx.toFloat() * invScale,
                ) {
                    scale(scaleX = invScale, scaleY = invScale, pivot = Offset.Zero) {
                        drawLayer(targetLayer)
                    }
                }
            }
        }
        drawContent()
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun buildRenderEffect(key: CachedEffectKey): ComposeRenderEffect? {
        val blur = AndroidRenderEffect.createBlurEffect(
            key.blurPx,
            key.blurPx,
            Shader.TileMode.MIRROR,
        )
        if (key.tier == LiquidGlassTier.AGSL_LIQUID_GLASS &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            val agsl = tryBuildAgslEffect(blur = blur, key = key)
            if (agsl != null) return agsl.asComposeRenderEffect()
            agslCompileFailed = true
        }
        return buildSaturatedEffect(blur = blur, saturation = key.saturation).asComposeRenderEffect()
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun tryBuildAgslEffect(
        blur: AndroidRenderEffect,
        key: CachedEffectKey,
    ): AndroidRenderEffect? = runCatching {
        val shader = (runtimeShader as? RuntimeShader)
            ?: RuntimeShader(LIQUID_GLASS_AGSL_SHADER).also { runtimeShader = it }
        shader.setFloatUniform("resolution", key.scaledW.toFloat(), key.scaledH.toFloat())
        shader.setFloatUniform("overscan", key.overscanPx.toFloat())
        shader.setFloatUniform("saturation", key.saturation)
        shader.setFloatUniform("isDark", if (key.isDark) 1f else 0f)
        shader.setFloatUniform("noiseAmount", key.noiseFactor)
        shader.setFloatUniform("refractionPx", key.refractionPx)
        val agslEffect = AndroidRenderEffect.createRuntimeShaderEffect(shader, "content")
        AndroidRenderEffect.createChainEffect(agslEffect, blur)
    }.getOrNull()

    @RequiresApi(Build.VERSION_CODES.S)
    private fun buildSaturatedEffect(
        blur: AndroidRenderEffect,
        saturation: Float,
    ): AndroidRenderEffect {
        val matrix = ColorMatrix().apply { setSaturation(saturation) }
        val saturate = AndroidRenderEffect.createColorFilterEffect(ColorMatrixColorFilter(matrix))
        return AndroidRenderEffect.createChainEffect(saturate, blur)
    }
}
