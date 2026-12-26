package com.dawainnovation.lens.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import com.dawainnovation.lens.core.ota.OtaAssetStore
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaJewelBrushes
import com.dawainnovation.lens.ui.theme.DawaMotion
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import com.dawainnovation.lens.ui.theme.rememberReducedMotion
import kotlin.math.roundToInt

@Composable
fun EditorialEyebrow(
    label: String,
    modifier: Modifier = Modifier,
    index: String? = null,
    dotColor: Color? = null,
    onDark: Boolean = false,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val textColor = if (onDark) Color.White.copy(alpha = 0.65f) else palette.mutedForeground
    val sepColor = if (onDark) Color.White.copy(alpha = 0.30f) else palette.foreground.copy(alpha = 0.25f)
    val indexColor = if (onDark) Color.White.copy(alpha = 0.48f) else palette.foreground.copy(alpha = 0.48f)

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        } else {
            Box(
                modifier = Modifier
                    .width(20.dp)
                    .height(1.dp)
                    .background(sepColor)
            )
        }
        if (!index.isNullOrBlank()) {
            Text(
                text = index.uppercase(),
                style = typo.monoEyebrow.copy(color = indexColor, fontSize = 10.sp),
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = "/",
                style = typo.monoEyebrow.copy(color = sepColor, fontSize = 10.sp),
                maxLines = 1,
                softWrap = false,
            )
        }
        Text(
            text = label.uppercase(),
            style = typo.monoEyebrow.copy(color = textColor, fontSize = 10.sp),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun EditorialSectionHeader(
    index: String,
    label: String,
    title: String? = null,
    accent: String? = null,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            EditorialEyebrow(index = index, label = label, modifier = Modifier.padding(bottom = 6.dp))
            if (!title.isNullOrEmpty() || !accent.isNullOrEmpty()) {
                val annotated = buildAnnotatedString {
                    if (!title.isNullOrEmpty()) {
                        append(title)
                    }
                    if (!accent.isNullOrEmpty()) {
                        if (!title.isNullOrEmpty()) append(" ")
                        withStyle(
                            SpanStyle(
                                fontFamily = typo.serifAccent.fontFamily,
                                fontStyle = typo.serifAccent.fontStyle,
                                color = palette.mutedForeground,
                            )
                        ) {
                            append(accent)
                        }
                    }
                }
                Text(
                    text = annotated,
                    style = typo.displayMedium.copy(
                        fontSize = 24.sp,
                        lineHeight = 27.sp,
                        color = palette.foreground,
                    ),
                )
            }
        }
        if (action != null) {
            Spacer(Modifier.width(12.dp))
            action()
        }
    }
}

enum class MetricTone { DEFAULT, PRIMARY, SUCCESS, WARNING, DANGER }

@Immutable
data class EditorialMetricItem(
    val label: String,
    val value: String,
    val unit: String? = null,
    val tone: MetricTone = MetricTone.DEFAULT,
)

@Composable
fun EditorialMetricStrip(
    items: List<EditorialMetricItem>,
    modifier: Modifier = Modifier,
    onDark: Boolean = false,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val dividerColor = if (onDark) Color.White.copy(alpha = 0.12f) else palette.border.copy(alpha = 0.75f)
    val labelColor = if (onDark) Color.White.copy(alpha = 0.55f) else palette.mutedForeground

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { idx, item ->
            if (idx > 0) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(44.dp)
                        .background(dividerColor)
                )
            }
            val valColor = when (item.tone) {
                MetricTone.PRIMARY -> if (onDark) Color(0xFF7DD3FC) else palette.primary
                MetricTone.SUCCESS -> if (onDark) Color(0xFF6EE7B7) else palette.success
                MetricTone.WARNING -> if (onDark) Color(0xFFFCD34D) else palette.warning
                MetricTone.DANGER -> if (onDark) Color(0xFFFDA4AF) else palette.destructive
                MetricTone.DEFAULT -> if (onDark) Color.White else palette.foreground
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = if (idx == 0) 0.dp else 14.dp),
            ) {
                Text(
                    text = item.label.uppercase(),
                    style = typo.monoEyebrow.copy(color = labelColor, fontSize = 9.5.sp),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = item.value,
                        style = typo.metricNumeral.copy(color = valColor),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!item.unit.isNullOrBlank()) {
                        Text(
                            text = item.unit,
                            style = typo.caption.copy(color = labelColor),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EditorialCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    cornerRadius: Dp = 24.dp,
    containerColor: Color = DawaTheme.palette.card,
    borderColor: Color = DawaTheme.palette.border.copy(alpha = 0.85f),
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(cornerRadius)
    val cardModifier = if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val pressed by interactionSource.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (pressed) 0.985f else 1f,
            animationSpec = DawaMotion.tactileSpring(),
            label = "cardScale",
        )
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
    } else {
        modifier
    }

    Surface(
        modifier = cardModifier,
        shape = shape,
        color = containerColor,
        contentColor = DawaTheme.palette.cardForeground,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = if (DawaTheme.palette.isDark) 0.dp else 1.dp,
    ) {
        Box(modifier = Modifier.padding(contentPadding), content = content)
    }
}

enum class JewelTone { ADAPTIVE_HERO, SAPPHIRE, TEAL, EMERALD, INDIGO }

@Composable
fun EditorialPanelCard(
    modifier: Modifier = Modifier,
    tone: JewelTone = JewelTone.ADAPTIVE_HERO,
    brush: Brush? = null,
    cornerRadius: Dp = 28.dp,
    contentPadding: PaddingValues = PaddingValues(24.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = DawaTheme.palette
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(cornerRadius)

    val (gradient, highlightColor, accentColor, border) = when {
        brush != null -> PanelStyleSpec(
            gradient = brush,
            highlightColor = Color(0xFF38BDF8).copy(alpha = 0.28f),
            accentColor = Color(0xFF818CF8).copy(alpha = 0.20f),
            border = Color.White.copy(alpha = 0.18f),
        )
        tone == JewelTone.SAPPHIRE -> PanelStyleSpec(
            gradient = DawaJewelBrushes.heroSapphire,
            highlightColor = Color(0xFF38BDF8).copy(alpha = 0.28f),
            accentColor = Color(0xFF818CF8).copy(alpha = 0.20f),
            border = Color.White.copy(alpha = 0.18f),
        )
        tone == JewelTone.ADAPTIVE_HERO -> PanelStyleSpec(
            gradient = palette.heroGradient,
            highlightColor = palette.heroRadialHighlight,
            accentColor = palette.heroRadialAccent,
            border = palette.heroAccent.copy(alpha = 0.28f),
        )
        tone == JewelTone.TEAL -> PanelStyleSpec(
            gradient = DawaJewelBrushes.tealPanel,
            highlightColor = DawaJewelBrushes.tealAccent.copy(alpha = 0.28f),
            accentColor = Color(0xFF38BDF8).copy(alpha = 0.22f),
            border = DawaJewelBrushes.tealBorder,
        )
        tone == JewelTone.EMERALD -> PanelStyleSpec(
            gradient = DawaJewelBrushes.emeraldPanel,
            highlightColor = DawaJewelBrushes.emeraldAccent.copy(alpha = 0.30f),
            accentColor = Color(0xFF2DD4BF).copy(alpha = 0.20f),
            border = DawaJewelBrushes.emeraldBorder,
        )
        else -> PanelStyleSpec(
            gradient = DawaJewelBrushes.indigoPanel,
            highlightColor = DawaJewelBrushes.indigoAccent.copy(alpha = 0.36f),
            accentColor = Color(0xFF38BDF8).copy(alpha = 0.22f),
            border = DawaJewelBrushes.indigoBorder,
        )
    }

    val lensRimBrush = remember(border) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.00f to Color.White.copy(alpha = 0.36f),
                0.22f to border,
                0.50f to border.copy(alpha = 0.25f),
                0.78f to border,
                1.00f to Color.White.copy(alpha = 0.26f),
            )
        )
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(gradient)
            .border(1.1.dp, lensRimBrush, shape)
            .drawWithCache {
                val c1 = Offset(size.width * 0.14f, 0f)
                val r1 = size.maxDimension * 0.62f
                val b1 = Brush.radialGradient(
                    colors = listOf(highlightColor, Color.Transparent),
                    center = c1,
                    radius = r1.coerceAtLeast(1f),
                )
                val c2 = Offset(size.width * 0.92f, size.height * 0.12f)
                val r2 = size.maxDimension * 0.55f
                val b2 = Brush.radialGradient(
                    colors = listOf(accentColor, Color.Transparent),
                    center = c2,
                    radius = r2.coerceAtLeast(1f),
                )
                val cTop = Offset(size.width * 0.50f, 0f)
                val rTop = size.maxDimension * 0.55f
                val bTop = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.09f), Color.Transparent),
                    center = cTop,
                    radius = rTop.coerceAtLeast(1f),
                )
                // Cached deterministic micro-grain points matching .editorial-grain (kills gradient banding at 0 frame cost)
                val grainPts = ArrayList<Offset>(220)
                var seed = 0x5DEECE66DL
                repeat(220) {
                    seed = (seed * 25214903917L + 11L) and ((1L shl 48) - 1)
                    val gx = ((seed ushr 16).toInt() and 0xFFFF) / 65535f
                    seed = (seed * 25214903917L + 11L) and ((1L shl 48) - 1)
                    val gy = ((seed ushr 16).toInt() and 0xFFFF) / 65535f
                    grainPts.add(Offset(gx * size.width, gy * size.height))
                }
                val grainStroke = 1.1.dp.toPx()

                onDrawBehind {
                    drawCircle(brush = b1, radius = r1, center = c1)
                    drawCircle(brush = b2, radius = r2, center = c2)
                    drawCircle(brush = bTop, radius = rTop, center = cTop)
                    drawPoints(
                        points = grainPts,
                        pointMode = PointMode.Points,
                        color = Color.White.copy(alpha = 0.038f),
                        strokeWidth = grainStroke,
                        cap = StrokeCap.Round,
                    )
                }
            }
            .padding(contentPadding),
        content = content,
    )
}

private data class PanelStyleSpec(
    val gradient: Brush,
    val highlightColor: Color,
    val accentColor: Color,
    val border: Color,
)

@Composable
fun EditorialPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = DawaTheme.palette.primary,
    contentColor: Color = DawaTheme.palette.primaryForeground,
    trailingChip: (@Composable () -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.97f else 1f,
        animationSpec = DawaMotion.tactileSpring(),
        label = "pillScale",
    )

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 46.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .specularGlassSheen(
                pressed = pressed,
                enabled = enabled,
                shape = DawaShapes.pill,
                triggerKey = enabled,
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        shape = DawaShapes.pill,
        color = if (enabled) containerColor else containerColor.copy(alpha = 0.5f),
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(
                start = 20.dp,
                end = if (trailingChip != null) 8.dp else 20.dp,
                top = 10.dp,
                bottom = 10.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = text,
                style = DawaTheme.typography.body.copy(
                    fontSize = 14.5.sp,
                    color = contentColor,
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            if (trailingChip != null) {
                val chipRot by animateFloatAsState(
                    targetValue = if (pressed && enabled) -45f else 0f,
                    animationSpec = DawaMotion.tactileSpring(),
                    label = "rollChipRot",
                )
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .graphicsLayer { rotationZ = chipRot }
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    trailingChip()
                }
            }
        }
    }
}

/**
 * 5. Magnetic Sliding Segmented Filter Rail (`uiverse.io/radio-inputs`):
 * Spring-gliding liquid-glass active indicator pill behind segmented tabs with
 * layout-deferred `IntOffset` motion (zero per-frame recomposition).
 */
@Composable
fun EditorialSegmentRail(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (options.isEmpty()) return
    val palette = DawaTheme.palette
    val reducedMotion = rememberReducedMotion()
    val density = LocalDensity.current
    val safeIndex = selectedIndex.coerceIn(0, options.lastIndex)

    val animatedIndexState = animateFloatAsState(
        targetValue = safeIndex.toFloat(),
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            spring(dampingRatio = 0.76f, stiffness = 430f)
        },
        label = "magneticRailIndex",
    )

    val pillRimBrush = remember(palette.isDark, palette.border) {
        Brush.verticalGradient(
            colors = listOf(
                if (palette.isDark) Color.White.copy(alpha = 0.26f) else Color.White.copy(alpha = 0.90f),
                palette.border.copy(alpha = 0.65f),
            )
        )
    }
    val count = options.size.coerceAtLeast(1)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(DawaShapes.pill)
            .background(palette.secondary)
            .border(1.dp, palette.border.copy(alpha = 0.78f), DawaShapes.pill)
            .padding(4.dp),
    ) {
        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                // Spring-gliding frosted glass active indicator pill (read strictly in Layout/Draw)
                Surface(
                    modifier = Modifier
                        .layoutId("indicator")
                        .graphicsLayer {
                            val travelDelta = kotlin.math.abs(animatedIndexState.value - safeIndex.toFloat()).coerceIn(0f, 1f)
                            scaleX = 1f + travelDelta * 0.03f
                            scaleY = 1f - travelDelta * 0.02f
                        },
                    shape = DawaShapes.pill,
                    color = palette.card,
                    border = BorderStroke(1.dp, pillRimBrush),
                    shadowElevation = if (!palette.isDark) 2.dp else 0.dp,
                ) {}

                // Foreground clickable segment labels
                Row(
                    modifier = Modifier
                        .layoutId("labels")
                        .fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    options.forEachIndexed { idx, label ->
                        val selected = idx == safeIndex
                        val labelColor by animateColorAsState(
                            targetValue = if (selected) palette.foreground else palette.mutedForeground,
                            animationSpec = tween(180),
                            label = "railLabelColor",
                        )
                        val itemInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(
                                    interactionSource = itemInteraction,
                                    indication = null,
                                    onClick = { onSelect(idx) },
                                )
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = DawaTheme.typography.caption.copy(
                                    color = labelColor,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            },
        ) { measurables, constraints ->
            val maxW = constraints.maxWidth.coerceAtLeast(1)
            val maxH = constraints.maxHeight.coerceAtLeast(1)
            val slotWidthPx = (maxW / count).coerceAtLeast(1)
            val indicatorMeasurable = measurables.first { it.layoutId == "indicator" }
            val labelsMeasurable = measurables.first { it.layoutId == "labels" }
            val indicatorPlaceable = indicatorMeasurable.measure(Constraints.fixed(slotWidthPx, maxH))
            val labelsPlaceable = labelsMeasurable.measure(Constraints.fixed(maxW, maxH))
            layout(maxW, maxH) {
                indicatorPlaceable.placeRelative(
                    x = (animatedIndexState.value * slotWidthPx).roundToInt(),
                    y = 0,
                )
                labelsPlaceable.placeRelative(0, 0)
            }
        }
    }
}

@Composable
fun <T> EditorialSegmentRail(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val idx = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    EditorialSegmentRail(
        options = options.map { it.second },
        selectedIndex = idx,
        onSelect = { i -> options.getOrNull(i)?.let { onSelect(it.first) } },
        modifier = modifier,
    )
}

private val dawaAssetBitmapCache = object : LruCache<String, ImageBitmap>(32) {}

private fun normalizeDawaAssetPath(assetPath: String): String =
    assetPath
        .removePrefix("file:///android_asset/")
        .removePrefix("/")

/**
 * Clears cached decoded asset bitmaps so newly synced OTA `.webp` images appear immediately.
 */
fun invalidateDawaAssetBitmapCache(assetPath: String? = null) {
    if (assetPath == null) {
        dawaAssetBitmapCache.evictAll()
    } else {
        dawaAssetBitmapCache.remove(normalizeDawaAssetPath(assetPath))
    }
}

/**
 * Synchronous cache lookup or decode for critical Frame-0 bundled APK assets (e.g. splash logo).
 * Prefers a verified OTA override from `OtaAssetStore` and falls back to the APK asset on error.
 * Safe to invoke from a high-priority background pre-warm thread in `Application.onCreate()`.
 */
fun preloadDawaAssetSync(context: Context, assetPath: String): ImageBitmap? {
    val normalized = normalizeDawaAssetPath(assetPath)
    dawaAssetBitmapCache.get(normalized)?.let { return it }
    val hadOtaOverride = OtaAssetStore.hasOtaOverride(context, normalized)
    val decoded = runCatching {
        OtaAssetStore.openAsset(context, normalized).use { stream ->
            BitmapFactory.decodeStream(stream)?.asImageBitmap()
        }
    }.getOrNull() ?: if (hadOtaOverride) {
        OtaAssetStore.clearCorruptOverride(context, normalized)
        runCatching {
            context.assets.open(normalized).use { stream ->
                BitmapFactory.decodeStream(stream)?.asImageBitmap()
            }
        }.getOrNull()
    } else {
        null
    }
    return decoded?.also { dawaAssetBitmapCache.put(normalized, it) }
}

/**
 * Background pre-warmer for frequently displayed bundled APK WebP/PNG assets.
 */
suspend fun preloadDawaAsset(context: Context, assetPath: String) {
    val normalized = normalizeDawaAssetPath(assetPath)
    if (dawaAssetBitmapCache.get(normalized) != null) return
    withContext(Dispatchers.IO) {
        preloadDawaAssetSync(context, normalized)
    }
}

/**
 * Zero-flicker bundled APK asset image renderer (`assets/images/...`).
 * Serves already-cached bitmaps synchronously on frame 0 and decodes misses off the main thread.
 */
@Composable
fun DawaAssetImage(
    assetPath: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    placeholderColor: Color? = DawaTheme.palette.secondary,
) {
    val context = LocalContext.current
    val reducedMotion = rememberReducedMotion()
    val normalized = remember(assetPath) { normalizeDawaAssetPath(assetPath) }
    val cachedBitmap = remember(normalized) { dawaAssetBitmapCache.get(normalized) }
    val bitmap by produceState(initialValue = cachedBitmap, key1 = normalized) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                preloadDawaAssetSync(context, normalized)
            }
        }
    }

    val revealAlpha = remember(normalized) {
        Animatable(if (cachedBitmap != null || reducedMotion) 1f else 0f)
    }
    LaunchedEffect(bitmap, reducedMotion) {
        if (bitmap != null && revealAlpha.value < 1f) {
            if (reducedMotion) {
                revealAlpha.snapTo(1f)
            } else {
                revealAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 160, easing = DawaMotion.EditorialOut),
                )
            }
        }
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier.graphicsLayer { alpha = revealAlpha.value },
        )
    } else {
        Box(
            modifier = if (placeholderColor != null) {
                modifier.background(placeholderColor)
            } else {
                modifier
            },
        )
    }
}

@Immutable
data class ScreenHeroMetric(
    val label: String,
    val value: String,
)

/**
 * 1:1 Jetpack Compose equivalent of `src/components/ScreenHeroImage.tsx`:
 * Split-frame glass editorial hero with mono eyebrow, compact 64dp inset photography frame,
 * mixed Inter + italic Instrument Serif headline, subtitle, tabular metrics, and actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScreenHeroImage(
    assetPath: String,
    alt: String,
    modifier: Modifier = Modifier,
    indexLabel: String? = null,
    eyebrow: String? = null,
    title: String? = null,
    accentWord: String? = null,
    subtitle: String? = null,
    metrics: List<ScreenHeroMetric> = emptyList(),
    actions: (@Composable () -> Unit)? = null,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography

    EditorialCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 26.dp,
        contentPadding = PaddingValues(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (!eyebrow.isNullOrBlank()) {
                        EditorialEyebrow(
                            index = indexLabel,
                            label = eyebrow,
                            dotColor = palette.primary,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, palette.border.copy(alpha = 0.75f), RoundedCornerShape(16.dp)),
                ) {
                    DawaAssetImage(
                        assetPath = assetPath,
                        contentDescription = alt,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            if (!title.isNullOrBlank()) {
                val annotated = buildAnnotatedString {
                    val idx = if (!accentWord.isNullOrBlank()) {
                        title.lowercase().indexOf(accentWord.lowercase())
                    } else {
                        -1
                    }
                    if (idx >= 0 && !accentWord.isNullOrBlank()) {
                        append(title.substring(0, idx))
                        withStyle(
                            SpanStyle(
                                fontFamily = typo.serifAccent.fontFamily,
                                fontStyle = typo.serifAccent.fontStyle,
                                fontWeight = FontWeight.Normal,
                                color = palette.mutedForeground,
                            )
                        ) {
                            append(title.substring(idx, idx + accentWord.length))
                        }
                        append(title.substring(idx + accentWord.length))
                    } else {
                        append(title)
                    }
                }
                Text(
                    text = annotated,
                    style = typo.displayMedium.copy(
                        fontSize = 26.sp,
                        lineHeight = 28.sp,
                        color = palette.foreground,
                    ),
                )
            }

            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = typo.caption.copy(
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        color = palette.mutedForeground,
                    ),
                )
            }

            if (metrics.isNotEmpty()) {
                HorizontalDivider(color = palette.border.copy(alpha = 0.6f))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    metrics.forEach { m ->
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = m.value,
                                style = typo.metricNumeral.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.foreground,
                                ),
                                maxLines = 1,
                                softWrap = false,
                            )
                            Text(
                                text = m.label.uppercase(),
                                style = typo.monoEyebrow.copy(
                                    fontSize = 9.5.sp,
                                    color = palette.mutedForeground,
                                ),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(bottom = 1.dp),
                            )
                        }
                    }
                }
            }

            if (actions != null) {
                Box(modifier = Modifier.padding(top = 2.dp)) {
                    actions()
                }
            }
        }
    }
}

enum class HairlineFigureKind { CAPSULE, VAULT_BOTTLE, ALARM_BELL, CHRONO_DIAL }

/**
 * Interactive Isometric Hairline Figure (`1.15dp` orthographic line drawing that answers
 * touch/drag & tap gestures with critically-damped spring physics, inspired by `@lucasmarkes/hairline`).
 */
@Composable
fun InteractiveHairlineFigure(
    kind: HairlineFigureKind,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    accentColor: Color = DawaTheme.palette.primary,
) {
    val palette = DawaTheme.palette
    var targetYaw by remember { mutableFloatStateOf(0f) }
    var targetPitch by remember { mutableFloatStateOf(0f) }
    var toggled by remember { mutableStateOf(false) }

    val yaw by animateFloatAsState(
        targetValue = targetYaw,
        animationSpec = DawaMotion.tactileSpring(),
        label = "hairlineYaw",
    )
    val pitch by animateFloatAsState(
        targetValue = targetPitch,
        animationSpec = DawaMotion.tactileSpring(),
        label = "hairlinePitch",
    )
    val openAmount by animateFloatAsState(
        targetValue = if (toggled) 1f else 0f,
        animationSpec = DawaMotion.tactileSpring(),
        label = "hairlineGesture",
    )

    val ink = palette.foreground.copy(alpha = 0.82f)
    val faintInk = palette.mutedForeground.copy(alpha = 0.28f)

    Box(
        modifier = modifier
            .size(size)
            .pointerInput(kind) {
                detectTapGestures(
                    onPress = { pos ->
                        val boxW = this@pointerInput.size.width.toFloat().coerceAtLeast(1f)
                        val boxH = this@pointerInput.size.height.toFloat().coerceAtLeast(1f)
                        val nx = ((pos.x / boxW) - 0.5f) * 2f
                        val ny = ((pos.y / boxH) - 0.5f) * 2f
                        targetYaw = nx * 0.42f
                        targetPitch = ny * 0.30f
                        tryAwaitRelease()
                        targetYaw = 0f
                        targetPitch = 0f
                    },
                    onTap = { toggled = !toggled },
                )
            }
            .pointerInput(kind) {
                detectDragGestures(
                    onDragEnd = {
                        targetYaw = 0f
                        targetPitch = 0f
                    },
                    onDragCancel = {
                        targetYaw = 0f
                        targetPitch = 0f
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        targetYaw = (targetYaw + dragAmount.x * 0.012f).coerceIn(-0.65f, 0.65f)
                        targetPitch = (targetPitch + dragAmount.y * 0.010f).coerceIn(-0.45f, 0.45f)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = this.size.width / 2f
            val cy = this.size.height * 0.54f
            val unit = this.size.minDimension * 0.22f
            val hairline = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val accentStroke = Stroke(width = 1.45.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val gridStroke = Stroke(width = 0.85.dp.toPx(), cap = StrokeCap.Round)

            val baseYaw = (PI / 4.0) + yaw.toDouble()
            val basePitch = (PI / 6.0) + pitch.toDouble()
            val cosY = cos(baseYaw).toFloat()
            val sinY = sin(baseYaw).toFloat()
            val cosP = cos(basePitch).toFloat()
            val sinP = sin(basePitch).toFloat()

            fun iso(x: Float, y: Float, z: Float): Offset {
                val rx = x * cosY - z * sinY
                val rz = x * sinY + z * cosY
                val sx = cx + rx * unit
                val sy = cy + (rz * sinP - y * cosP) * unit
                return Offset(sx, sy)
            }

            // Subtle isometric architectural plinth grid
            for (g in -1..1) {
                val gf = g * 0.85f
                drawLine(faintInk, iso(-1.25f, -0.95f, gf), iso(1.25f, -0.95f, gf), strokeWidth = gridStroke.width)
                drawLine(faintInk, iso(gf, -0.95f, -1.25f), iso(gf, -0.95f, 1.25f), strokeWidth = gridStroke.width)
            }

            fun drawIsoRing(centerY: Float, radius: Float, color: Color, stroke: Stroke, steps: Int = 24) {
                val p = Path()
                for (i in 0..steps) {
                    val a = (i.toDouble() / steps) * 2.0 * PI
                    val pt = iso(cos(a).toFloat() * radius, centerY, sin(a).toFloat() * radius)
                    if (i == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y)
                }
                drawPath(p, color = color, style = stroke)
            }

            when (kind) {
                HairlineFigureKind.CAPSULE -> {
                    val split = 0.28f * openAmount
                    val r = 0.56f
                    // Lower shell
                    drawIsoRing(-0.55f - split, r, ink, hairline)
                    drawIsoRing(-0.04f - split, r, ink, hairline)
                    for (aDeg in listOf(0, 90, 180, 270)) {
                        val rad = aDeg * PI / 180.0
                        val x = cos(rad).toFloat() * r
                        val z = sin(rad).toFloat() * r
                        drawLine(ink, iso(x, -0.55f - split, z), iso(x, -0.04f - split, z), strokeWidth = hairline.width)
                    }
                    // Upper accent cap (answers tap by lifting to reveal inner molecular core)
                    drawIsoRing(0.05f + split, r * 1.03f, accentColor, accentStroke)
                    drawIsoRing(0.62f + split, r * 1.03f, accentColor, accentStroke)
                    drawIsoRing(0.86f + split, r * 0.58f, accentColor, accentStroke)
                    for (aDeg in listOf(0, 90, 180, 270)) {
                        val rad = aDeg * PI / 180.0
                        val x = cos(rad).toFloat() * r * 1.03f
                        val z = sin(rad).toFloat() * r * 1.03f
                        drawLine(accentColor, iso(x, 0.05f + split, z), iso(x, 0.62f + split, z), strokeWidth = accentStroke.width)
                    }
                    if (openAmount > 0.05f) {
                        drawCircle(
                            color = accentColor.copy(alpha = 0.85f * openAmount),
                            radius = 2.4.dp.toPx(),
                            center = iso(0f, 0.0f, 0f),
                        )
                    }
                }

                HairlineFigureKind.VAULT_BOTTLE -> {
                    val lift = 0.30f * openAmount
                    // Isometric apothecary bottle body
                    val rBody = 0.72f
                    drawIsoRing(-0.72f, rBody, ink, hairline)
                    drawIsoRing(0.28f, rBody, ink, hairline)
                    for (aDeg in listOf(0, 60, 120, 180, 240, 300)) {
                        val rad = aDeg * PI / 180.0
                        val x = cos(rad).toFloat() * rBody
                        val z = sin(rad).toFloat() * rBody
                        drawLine(ink, iso(x, -0.72f, z), iso(x, 0.28f, z), strokeWidth = hairline.width)
                    }
                    // Clinical cross emblem on front face
                    drawLine(accentColor, iso(0f, -0.36f, rBody), iso(0f, -0.04f, rBody), strokeWidth = accentStroke.width)
                    drawLine(accentColor, iso(-0.16f, -0.20f, rBody), iso(0.16f, -0.20f, rBody), strokeWidth = accentStroke.width)
                    // Neck & liftable ribbed cap
                    drawIsoRing(0.46f, 0.44f, ink, hairline)
                    drawIsoRing(0.56f + lift, 0.50f, accentColor, accentStroke)
                    drawIsoRing(0.84f + lift, 0.50f, accentColor, accentStroke)
                }

                HairlineFigureKind.ALARM_BELL -> {
                    val swing = 0.22f * openAmount
                    // Bell dome rings
                    drawIsoRing(-0.42f, 0.82f, ink, hairline)
                    drawIsoRing(0.05f, 0.64f, ink, hairline)
                    drawIsoRing(0.48f, 0.42f, accentColor, accentStroke)
                    drawIsoRing(0.76f, 0.16f, accentColor, accentStroke)
                    for (aDeg in listOf(0, 90, 180, 270)) {
                        val rad = aDeg * PI / 180.0
                        val c = cos(rad).toFloat()
                        val s = sin(rad).toFloat()
                        val p = Path().apply {
                            val p0 = iso(c * 0.82f, -0.42f, s * 0.82f)
                            val p1 = iso(c * 0.64f, 0.05f, s * 0.64f)
                            val p2 = iso(c * 0.42f, 0.48f, s * 0.42f)
                            val p3 = iso(c * 0.16f, 0.76f, s * 0.16f)
                            moveTo(p0.x, p0.y)
                            lineTo(p1.x, p1.y)
                            lineTo(p2.x, p2.y)
                            lineTo(p3.x, p3.y)
                        }
                        drawPath(p, ink, style = hairline)
                    }
                    // Clapper sphere answering touch
                    drawCircle(
                        color = accentColor,
                        radius = 3.2.dp.toPx(),
                        center = iso(swing, -0.58f, -swing),
                    )
                }

                HairlineFigureKind.CHRONO_DIAL -> {
                    val handAngle = (-PI / 3.0) + (openAmount * PI * 0.65)
                    drawIsoRing(-0.25f, 0.92f, ink, hairline)
                    drawIsoRing(0.08f, 0.92f, accentColor, accentStroke)
                    for (tick in 0 until 12) {
                        val rad = (tick / 12.0) * 2.0 * PI
                        val c = cos(rad).toFloat()
                        val s = sin(rad).toFloat()
                        drawLine(
                            color = if (tick % 3 == 0) accentColor else ink.copy(alpha = 0.55f),
                            start = iso(c * 0.72f, 0.08f, s * 0.72f),
                            end = iso(c * 0.88f, 0.08f, s * 0.88f),
                            strokeWidth = hairline.width,
                        )
                    }
                    // Hour & minute isometric hands
                    val center = iso(0f, 0.10f, 0f)
                    val minuteTip = iso(cos(handAngle).toFloat() * 0.64f, 0.10f, sin(handAngle).toFloat() * 0.64f)
                    val hourTip = iso(cos(handAngle * 0.35).toFloat() * 0.42f, 0.10f, sin(handAngle * 0.35).toFloat() * 0.42f)
                    drawLine(accentColor, center, minuteTip, strokeWidth = accentStroke.width)
                    drawLine(ink, center, hourTip, strokeWidth = hairline.width)
                    drawCircle(accentColor, radius = 2.4.dp.toPx(), center = center)
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// MOBILE ERGONOMIC PRIMITIVES (Icon-Only Action Buttons & Compact Dropdowns)
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Tactile icon-only circular/squircle action button designed for mobile toolbars & cards.
 * Eliminates wordy multi-button header clutter while maintaining >=40-44dp accessible hit bounds.
 */
@Composable
fun EditorialIconActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 42.dp,
    iconSize: Dp = 18.dp,
    containerColor: Color = DawaTheme.palette.card,
    contentColor: Color = DawaTheme.palette.foreground,
    borderColor: Color = DawaTheme.palette.border.copy(alpha = 0.85f),
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.91f else 1f,
        animationSpec = DawaMotion.tactileSpring(),
        label = "iconActionScale",
    )

    Surface(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        shape = CircleShape,
        color = if (enabled) containerColor else containerColor.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, borderColor),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) contentColor else contentColor.copy(alpha = 0.5f),
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Immutable
data class DropdownOption<T>(
    val value: T,
    val label: String,
    val count: Int? = null,
    val dotColor: Color? = null,
    val groupHeader: String? = null,
)

/**
 * Compact mobile dropdown filter/selector pill that replaces horizontal-scrolling chip strips
 * while keeping full tabular count badges and color dots inside an anchored menu.
 */
@Composable
fun <T> EditorialFilterDropdown(
    options: List<DropdownOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    prefixLabel: String? = null,
    leadingIcon: ImageVector? = null,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    var expanded by remember { mutableStateOf(false) }

    val activeOpt = remember(options, selected) {
        options.firstOrNull { it.value == selected } ?: options.firstOrNull()
    }
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = DawaMotion.tactileSpring(),
        label = "dropdownChevron",
    )

    Box(modifier = modifier) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(CircleShape)
                .clickable { expanded = true },
            shape = CircleShape,
            color = palette.card,
            border = BorderStroke(
                1.dp,
                if (expanded) palette.primary else palette.border.copy(alpha = 0.88f),
            ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    if (activeOpt?.dotColor != null) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(activeOpt.dotColor),
                        )
                    } else if (leadingIcon != null) {
                        Icon(
                            imageVector = leadingIcon,
                            contentDescription = null,
                            tint = palette.primary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    if (!prefixLabel.isNullOrBlank()) {
                        Text(
                            text = "$prefixLabel:",
                            style = typo.caption.copy(
                                fontSize = 11.5.sp,
                                color = palette.mutedForeground,
                            ),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    Text(
                        text = activeOpt?.label ?: "Select",
                        style = typo.caption.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.foreground,
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (activeOpt?.count != null) {
                        Surface(
                            shape = CircleShape,
                            color = palette.primary.copy(alpha = 0.12f),
                        ) {
                            Text(
                                text = "${activeOpt.count}",
                                style = typo.metricNumeral.copy(
                                    fontSize = 10.5.sp,
                                    color = palette.primary,
                                ),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Icon(
                        imageVector = DawaIcons.ChevronDown,
                        contentDescription = null,
                        tint = palette.mutedForeground,
                        modifier = Modifier
                            .size(14.dp)
                            .graphicsLayer { rotationZ = chevronRot },
                    )
                }
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = palette.card,
        ) {
            var lastGroup: String? = null
            options.forEach { opt ->
                if (!opt.groupHeader.isNullOrBlank() && opt.groupHeader != lastGroup) {
                    lastGroup = opt.groupHeader
                    Text(
                        text = opt.groupHeader.uppercase(),
                        style = typo.monoEyebrow.copy(
                            fontSize = 9.sp,
                            color = palette.mutedForeground,
                        ),
                        modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 4.dp),
                    )
                }
                val isSel = opt.value == selected
                DropdownMenuItem(
                    text = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (opt.dotColor != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(opt.dotColor),
                                    )
                                }
                                Text(
                                    text = opt.label,
                                    style = typo.body.copy(
                                        fontSize = 13.5.sp,
                                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isSel) palette.primary else palette.foreground,
                                    ),
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (opt.count != null) {
                                    Text(
                                        text = "${opt.count}",
                                        style = typo.metricNumeral.copy(
                                            fontSize = 11.5.sp,
                                            color = if (isSel) palette.primary else palette.mutedForeground,
                                        ),
                                    )
                                }
                                if (isSel) {
                                    Icon(
                                        imageVector = DawaIcons.CheckPlain,
                                        contentDescription = null,
                                        tint = palette.primary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(opt.value)
                    },
                )
            }
        }
    }
}
