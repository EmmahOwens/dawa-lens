package com.dawainnovation.lens.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaTheme
import com.dawainnovation.lens.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay

enum class PillLoaderSize { SM, MD, LG }

/**
 * 1:1 Compose implementation of `src/components/BouncingPillsLoader.tsx`:
 * Three 3D two-tone capsules (Primary Blue `-12°`, Dawa Coral `#E05C30` `0°`, Violet `#8B5CF6` `+12°`)
 * bouncing with staggered `150ms` phase offsets and specular gloss highlight.
 */
@Composable
fun BouncingPillsLoader(
    modifier: Modifier = Modifier,
    size: PillLoaderSize = PillLoaderSize.MD,
) {
    val palette = DawaTheme.palette
    val reducedMotion = rememberReducedMotion()
    val density = LocalDensity.current

    val (pillW, pillH, gap, bounceDp) = when (size) {
        PillLoaderSize.SM -> PillDimSpec(10.dp, 26.dp, 6.dp, 10.dp)
        PillLoaderSize.MD -> PillDimSpec(14.dp, 38.dp, 10.dp, 16.dp)
        PillLoaderSize.LG -> PillDimSpec(18.dp, 50.dp, 14.dp, 22.dp)
    }
    val bouncePx = with(density) { bounceDp.toPx() }

    val pillSpecs = listOf(
        Triple(palette.primary, palette.primary.copy(alpha = 0.25f), -12f),
        Triple(Color(0xFFE05C30), Color(0xFFE05C30).copy(alpha = 0.25f), 0f),
        Triple(Color(0xFF8B5CF6), Color(0xFF8B5CF6).copy(alpha = 0.25f), 12f),
    )

    val infinite = rememberInfiniteTransition(label = "bouncingPills")
    val shape = RoundedCornerShape(pillW)

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        pillSpecs.forEachIndexed { idx, (topColor, bottomColor, targetDeg) ->
            val frac by infinite.animateFloat(
                initialValue = 0f,
                targetValue = if (reducedMotion) 0f else 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 400, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                    initialStartOffset = StartOffset(idx * 150),
                ),
                label = "pillBounce$idx",
            )

            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationY = -bouncePx * frac
                        rotationZ = targetDeg * frac
                    }
                    .width(pillW)
                    .height(pillH)
                    .shadow(4.dp, shape, clip = false)
                    .clip(shape),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Top solid capsule half
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(topColor, topColor.copy(alpha = 0.82f)),
                                )
                            ),
                    )
                    // Bottom translucent capsule half
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(bottomColor),
                    )
                }
                // Specular 3D gloss highlight overlay matching BouncingPillsLoader.tsx lines 76-83
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.White.copy(alpha = 0.22f),
                                    0.42f to Color.Transparent,
                                    1.0f to Color.Black.copy(alpha = 0.10f),
                                )
                            )
                        )
                        .border(0.75.dp, Color.White.copy(alpha = 0.22f), shape),
                )
            }
        }
    }
}

private data class PillDimSpec(
    val width: Dp,
    val height: Dp,
    val gap: Dp,
    val bounce: Dp,
)

/**
 * 1:1 Compose implementation of `src/components/PageLoader.tsx`:
 * Supports `"inline"` (centered `BouncingPillsLoader`) and `"full"` (compact hero skeleton +
 * `BouncingPillsLoader` + label + dual content card skeletons).
 */
@Composable
fun PageLoader(
    modifier: Modifier = Modifier,
    inline: Boolean = false,
    label: String = "Loading view...",
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography

    if (inline) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BouncingPillsLoader(size = PillLoaderSize.SM)
            if (label.isNotBlank() && label != "Loading view...") {
                Text(
                    text = label,
                    style = typo.caption.copy(color = palette.mutedForeground),
                    textAlign = TextAlign.Center,
                )
            }
        }
        return
    }

    val infinite = rememberInfiniteTransition(label = "pageSkeletonPulse")
    val pulseAlpha by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseAlpha",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Hero placeholder matching ScreenHeroImage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(116.dp)
                .graphicsLayer { alpha = pulseAlpha }
                .clip(RoundedCornerShape(20.dp))
                .background(palette.muted)
                .border(1.dp, palette.border.copy(alpha = 0.6f), RoundedCornerShape(20.dp)),
        )

        // Centered BouncingPillsLoader + status label
        Column(
            modifier = Modifier.padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BouncingPillsLoader(size = PillLoaderSize.MD)
            Text(
                text = label,
                style = typo.labelMedium.copy(color = palette.mutedForeground),
                textAlign = TextAlign.Center,
            )
        }

        // Dual card skeletons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            repeat(2) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(92.dp)
                        .graphicsLayer { alpha = pulseAlpha }
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.muted)
                        .border(1.dp, palette.border.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
                )
            }
        }
    }
}

/**
 * 1:1 Compose recreation of `src/components/SplashScreen.tsx`:
 * Full-bleed `#111114` / `#E8EAF0` canvas + clean dual GPU radial ambient glows (blue top-left,
 * coral bottom-right — no loose pills) + subtle radial edge vignette + static 220dp central
 * `images/logo.webp` with soft drop-shadow halo + "Dawa" + coral `#E05C30` "Lens" +
 * "Smart Medicine Reminder" + minimal 22dp 0.85s ring spinner + "Loading...".
 */
@Composable
fun DawaSplashScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val reducedMotion = rememberReducedMotion()
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val isDark = palette.isDark

    val bg = if (isDark) Color(0xFF111114) else Color(0xFFE8EAF0)
    val titleDawa = if (isDark) Color.White else Color(0xFF1A2540)
    val titleLens = Color(0xFFE05C30)
    val taglineColor = if (isDark) Color(0xA6C8CDD7) else Color(0x9E3C4155)

    // Frame-0 ready logo: instant cache hit from DawaLensApplication pre-warm, or ~2ms fallback decode
    val logoBitmap = remember(context) { preloadDawaAssetSync(context, "images/logo.webp") }

    val infinite = rememberInfiniteTransition(label = "splashSpin")
    val spinDeg by infinite.animateFloat(
        initialValue = 0f,
        targetValue = if (reducedMotion) 0f else 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
        ),
        label = "spinDeg",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bg)
            .drawWithCache {
                val maxDim = size.maxDimension.coerceAtLeast(1f)
                // Dual GPU radial ambient glows matching BackgroundPills in SplashScreen.tsx
                val blueGlowCenter = Offset(size.width * 0.18f, size.height * 0.20f)
                val blueGlowRadius = maxDim * 0.46f
                val blueGlowBrush = Brush.radialGradient(
                    colors = listOf(
                        if (isDark) Color(0xFF2997FF).copy(alpha = 0.14f)
                        else Color(0xFF0066CC).copy(alpha = 0.11f),
                        Color.Transparent,
                    ),
                    center = blueGlowCenter,
                    radius = blueGlowRadius,
                )

                val coralGlowCenter = Offset(size.width * 0.82f, size.height * 0.78f)
                val coralGlowRadius = maxDim * 0.48f
                val coralGlowBrush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFE05C30).copy(alpha = if (isDark) 0.14f else 0.10f),
                        Color.Transparent,
                    ),
                    center = coralGlowCenter,
                    radius = coralGlowRadius,
                )

                // Subtle radial edge vignette matching SplashScreen.tsx (z=2)
                val vigRadius = maxDim * 0.72f
                val vignetteBrush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.00f to Color.Transparent,
                        0.40f to Color.Transparent,
                        1.00f to if (isDark) Color.Black.copy(alpha = 0.55f) else Color(0x73B4B9C8),
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                    radius = vigRadius,
                )

                onDrawBehind {
                    drawRect(brush = blueGlowBrush)
                    drawRect(brush = coralGlowBrush)
                    drawRect(brush = vignetteBrush)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 220dp Central Orbital Hero Logo with soft elevation halo matching OrbitalCenter
            Box(
                modifier = Modifier
                    .size(220.dp)
                    .drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    if (isDark) Color.Black.copy(alpha = 0.48f) else Color(0x2E505A78),
                                    Color.Transparent,
                                ),
                                center = Offset(size.width * 0.5f, size.height * 0.54f),
                                radius = size.minDimension * 0.48f,
                            ),
                            radius = size.minDimension * 0.48f,
                            center = Offset(size.width * 0.5f, size.height * 0.54f),
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (logoBitmap != null) {
                    Image(
                        bitmap = logoBitmap,
                        contentDescription = "Dawa Lens",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(220.dp),
                    )
                } else {
                    DawaAssetImage(
                        assetPath = "images/logo.webp",
                        contentDescription = "Dawa Lens",
                        contentScale = ContentScale.Fit,
                        placeholderColor = null,
                        modifier = Modifier.size(220.dp),
                    )
                }
            }

            Spacer(Modifier.height(28.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Dawa",
                    style = typo.displayLarge.copy(
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        color = titleDawa,
                    ),
                )
                Text(
                    text = "Lens",
                    style = typo.displayLarge.copy(
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        color = titleLens,
                    ),
                )
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = "Smart Medicine Reminder",
                style = typo.body.copy(
                    fontSize = 14.8.sp,
                    letterSpacing = 0.15.sp,
                    color = taglineColor,
                ),
            )

            Spacer(Modifier.height(56.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Canvas(
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer { rotationZ = spinDeg },
                ) {
                    val sw = 2.5.dp.toPx()
                    val s = Size(size.width - sw, size.height - sw)
                    val tl = Offset(sw / 2f, sw / 2f)
                    drawArc(
                        color = if (isDark) Color.White.copy(alpha = 0.15f) else Color(0x2E646478),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = tl,
                        size = s,
                        style = Stroke(width = sw),
                    )
                    drawArc(
                        color = if (isDark) Color.White.copy(alpha = 0.72f) else Color(0xBF50506E),
                        startAngle = -90f,
                        sweepAngle = 90f,
                        useCenter = false,
                        topLeft = tl,
                        size = s,
                        style = Stroke(width = sw, cap = StrokeCap.Round),
                    )
                }
                Text(
                    text = "Loading...",
                    style = typo.caption.copy(
                        fontSize = 11.5.sp,
                        letterSpacing = 0.25.sp,
                        color = if (isDark) Color.White.copy(alpha = 0.55f) else Color(0x8C505064),
                    ),
                )
            }
        }
    }
}

/**
 * 1:1 Compose implementation of `src/components/PremiumLoader.tsx`:
 * Multi-step Apple-styled diagnostic overlay card used on Recognition Results and Cabinet Safety scans.
 */
@Composable
fun PremiumLoader(
    onComplete: (() -> Unit)? = null,
    durationPerStepMs: Long = 1200L,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography

    val steps = remember {
        listOf(
            "Calibrating Vision Systems..." to DawaIcons.Search,
            "Extracting Molecular Markers..." to DawaIcons.Brain,
            "Cross-referencing Safety Registries..." to DawaIcons.Shield,
        )
    }
    var currentStep by remember { mutableIntStateOf(0) }

    LaunchedEffect(steps.size, durationPerStepMs) {
        for (i in 1 until steps.size) {
            delay(durationPerStepMs)
            currentStep = i
        }
        delay(600L)
        onComplete?.invoke()
    }

    val infinite = rememberInfiniteTransition(label = "premiumRing")
    val ringDeg by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
        ),
        label = "ringDeg",
    )

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        SuppressWindowScrollbars()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.background.copy(alpha = 0.84f))
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp),
                shape = RoundedCornerShape(22.dp),
                color = palette.card.copy(alpha = 0.97f),
                shadowElevation = 14.dp,
                border = androidx.compose.foundation.BorderStroke(1.dp, palette.border),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Central Icon Disc + Spinning Track Ring
                    Box(
                        modifier = Modifier.size(80.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { rotationZ = ringDeg },
                        ) {
                            val sw = 2.2.dp.toPx()
                            val arcSize = Size(size.width - sw, size.height - sw)
                            val tl = Offset(sw / 2f, sw / 2f)
                            drawArc(
                                color = palette.primary.copy(alpha = 0.20f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = tl,
                                size = arcSize,
                                style = Stroke(width = sw),
                            )
                            drawArc(
                                color = palette.primary,
                                startAngle = -90f,
                                sweepAngle = 95f,
                                useCenter = false,
                                topLeft = tl,
                                size = arcSize,
                                style = Stroke(width = sw, cap = StrokeCap.Round),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(palette.primary.copy(alpha = 0.10f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            AnimatedContent(
                                targetState = currentStep,
                                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(180)) },
                                label = "stepIcon",
                            ) { stepIdx ->
                                Icon(
                                    imageVector = steps[stepIdx].second,
                                    contentDescription = null,
                                    tint = palette.primary,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(22.dp))

                    // Step Label
                    Box(
                        modifier = Modifier.height(44.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(
                            targetState = steps[currentStep].first,
                            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(180)) },
                            label = "stepLabel",
                        ) { labelText ->
                            Text(
                                text = labelText,
                                style = typo.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.foreground,
                                ),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    // Apple Segmented Step Dots
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        steps.indices.forEach { idx ->
                            val dotW by animateDpAsState(
                                targetValue = if (idx == currentStep) 28.dp else 12.dp,
                                animationSpec = tween(260),
                                label = "stepDot$idx",
                            )
                            val dotColor = when {
                                idx == currentStep -> palette.primary
                                idx < currentStep -> palette.primary.copy(alpha = 0.42f)
                                else -> palette.muted
                            }
                            Box(
                                modifier = Modifier
                                    .width(dotW)
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(dotColor),
                            )
                        }
                    }

                    Spacer(Modifier.height(22.dp))

                    // Status Tag
                    Surface(
                        shape = CircleShape,
                        color = palette.secondary,
                        border = androidx.compose.foundation.BorderStroke(1.dp, palette.border),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = DawaIcons.Sparkles,
                                contentDescription = null,
                                tint = palette.primary,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "Dawa AI Analysis",
                                style = typo.caption.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.mutedForeground,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}
