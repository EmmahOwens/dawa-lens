package com.dawainnovation.lens.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dawainnovation.lens.ui.theme.DawaJewelBrushes
import com.dawainnovation.lens.ui.theme.DawaMotion
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme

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
            )
            Text(
                text = "/",
                style = typo.monoEyebrow.copy(color = sepColor, fontSize = 10.sp),
                maxLines = 1,
            )
        }
        Text(
            text = label.uppercase(),
            style = typo.monoEyebrow.copy(color = textColor, fontSize = 10.sp),
            maxLines = 1,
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
                    )
                    if (!item.unit.isNullOrBlank()) {
                        Text(
                            text = item.unit,
                            style = typo.caption.copy(color = labelColor),
                            maxLines = 1,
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
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (onClick != null && pressed) 0.985f else 1f,
        animationSpec = DawaMotion.tactileSpring(),
        label = "cardScale",
    )

    Surface(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                }
            ),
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

    Box(
        modifier = modifier
            .clip(shape)
            .background(gradient)
            .border(1.dp, border, shape)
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
                onDrawBehind {
                    drawCircle(brush = b1, radius = r1, center = c1)
                    drawCircle(brush = b2, radius = r2, center = c2)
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
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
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
                overflow = TextOverflow.Ellipsis,
            )
            if (trailingChip != null) {
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size(32.dp)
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

@Composable
fun EditorialSegmentRail(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = DawaTheme.palette
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(DawaShapes.pill)
            .background(palette.secondary)
            .border(1.dp, palette.border.copy(alpha = 0.75f), DawaShapes.pill)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelect(idx) },
                shape = DawaShapes.pill,
                color = if (selected) palette.card else Color.Transparent,
                border = if (selected) BorderStroke(1.dp, palette.border.copy(alpha = 0.6f)) else null,
                shadowElevation = if (selected && !palette.isDark) 1.dp else 0.dp,
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 9.dp, horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = DawaTheme.typography.caption.copy(
                            color = if (selected) palette.foreground else palette.mutedForeground,
                            fontSize = 13.sp,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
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
