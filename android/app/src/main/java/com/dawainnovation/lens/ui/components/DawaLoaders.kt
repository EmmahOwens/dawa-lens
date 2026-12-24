package com.dawainnovation.lens.ui.components

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Path as AndroidPath
import android.graphics.RectF
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaMotion
import com.dawainnovation.lens.ui.theme.DawaTheme
import com.dawainnovation.lens.ui.theme.rememberReducedMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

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

private data class SplashPillSpec(
    val xFrac: Float,
    val yFrac: Float,
    val rotateDeg: Float,
    val blurDp: Float,
    val opacity: Float,
    val widthDp: Float,
    val heightDp: Float,
    val colorA: Long,
    val colorB: Long? = null,
)

private val SPLASH_BG_PILLS = listOf(
    SplashPillSpec(0.05f, 0.04f, -30f, 6f, 0.55f, 40f, 18f, 0xFFE8E0D0),
    SplashPillSpec(0.80f, 0.03f, 20f, 5f, 0.50f, 36f, 15f, 0xFFCCC9C0),
    SplashPillSpec(0.92f, 0.08f, -10f, 4f, 0.45f, 28f, 12f, 0xFFE07070),
    SplashPillSpec(0.02f, 0.20f, 45f, 7f, 0.40f, 44f, 19f, 0xFF4DC0E0),
    SplashPillSpec(0.88f, 0.22f, -50f, 6f, 0.50f, 38f, 16f, 0xFFE8A030),
    SplashPillSpec(0.07f, 0.75f, -15f, 5f, 0.55f, 46f, 20f, 0xFF4DC0E0),
    SplashPillSpec(0.85f, 0.70f, 30f, 6f, 0.45f, 42f, 18f, 0xFFD4A017),
    SplashPillSpec(0.15f, 0.90f, 10f, 4f, 0.50f, 36f, 15f, 0xFFE07070, 0xFFFFFFFF),
    SplashPillSpec(0.70f, 0.88f, -25f, 5f, 0.48f, 40f, 17f, 0xFF888888, 0xFFAAAAAA),
    SplashPillSpec(0.50f, 0.06f, 60f, 7f, 0.35f, 30f, 13f, 0xFFD4C0B0),
    SplashPillSpec(0.95f, 0.45f, -40f, 8f, 0.30f, 38f, 16f, 0xFFE8C0C0),
    SplashPillSpec(0.03f, 0.50f, 20f, 6f, 0.35f, 32f, 14f, 0xFFB0C0D8),
    SplashPillSpec(0.60f, 0.92f, 15f, 5f, 0.42f, 38f, 16f, 0xFFE8A020),
    SplashPillSpec(0.25f, 0.05f, -5f, 4f, 0.30f, 24f, 11f, 0xFFD0D0C0),
)

/**
 * 1:1 Compose recreation of `src/components/SplashScreen.tsx`:
 * Full-bleed `#111114` / `#E8EAF0` canvas + 14 cached blurred background pill shapes (including
 * split two-tone capsules) + radial edge vignette + 220dp floating orbital `images/logo.webp` with
 * soft drop-shadow + "Dawa" + coral `#E05C30` "Lens" + "Smart Medicine Reminder" + minimal 22dp
 * 0.85s ring spinner + "Loading...".
 */
@Composable
fun DawaSplashScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current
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

    // Smooth Draw-phase entrance for logo + wordmark + tagline (zero recompositions during animation)
    val heroEntrance = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            heroEntrance.snapTo(1f)
        } else if (heroEntrance.value < 1f) {
            heroEntrance.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 280, easing = DawaMotion.EditorialOut),
            )
        }
    }

    // Off-main-thread generation of the 14 blurred background pill shapes so Frame 0 never stalls
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val pillsBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = canvasSize,
        key2 = isDark,
        key3 = density,
    ) {
        if (canvasSize.width <= 0 || canvasSize.height <= 0) return@produceState
        value = withContext(Dispatchers.Default) {
            val scale = 0.5f
            val bw = (canvasSize.width * scale).roundToInt().coerceAtLeast(1)
            val bh = (canvasSize.height * scale).roundToInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            val swCanvas = android.graphics.Canvas(bitmap)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            val pillPath = AndroidPath()
            val rect = RectF()

            for (spec in SPLASH_BG_PILLS) {
                val w = with(density) { spec.widthDp.dp.toPx() } * scale
                val h = with(density) { spec.heightDp.dp.toPx() } * scale
                val r = h / 2f
                val blurPx = (with(density) { spec.blurDp.dp.toPx() } * scale).coerceAtLeast(0.5f)
                val effAlpha = ((if (isDark) spec.opacity * 0.75f else spec.opacity) * 255f)
                    .roundToInt()
                    .coerceIn(0, 255)

                paint.maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                swCanvas.save()
                swCanvas.translate(spec.xFrac * bw, spec.yFrac * bh)
                swCanvas.rotate(spec.rotateDeg)

                val colA = Color(spec.colorA).toArgb()
                val alphaColorA = (colA and 0x00FFFFFF) or (effAlpha shl 24)

                if (spec.colorB != null) {
                    val colB = Color(spec.colorB).toArgb()
                    val alphaColorB = (colB and 0x00FFFFFF) or (effAlpha shl 24)

                    // Clip to full capsule outline so split halves share the exact pill silhouette
                    rect.set(0f, 0f, w, h)
                    pillPath.reset()
                    pillPath.addRoundRect(rect, r, r, AndroidPath.Direction.CW)

                    swCanvas.save()
                    swCanvas.clipRect(0f, -blurPx * 2f, w / 2f, h + blurPx * 2f)
                    paint.color = alphaColorA
                    swCanvas.drawPath(pillPath, paint)
                    swCanvas.restore()

                    swCanvas.save()
                    swCanvas.clipRect(w / 2f, -blurPx * 2f, w + blurPx * 2f, h + blurPx * 2f)
                    paint.color = alphaColorB
                    swCanvas.drawPath(pillPath, paint)
                    swCanvas.restore()
                } else {
                    rect.set(0f, 0f, w, h)
                    paint.color = alphaColorA
                    swCanvas.drawRoundRect(rect, r, r, paint)
                }
                swCanvas.restore()
            }
            bitmap.asImageBitmap()
        }
    }

    val pillsAlpha = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(pillsBitmap, reducedMotion) {
        if (pillsBitmap != null && pillsAlpha.value < 1f) {
            if (reducedMotion) {
                pillsAlpha.snapTo(1f)
            } else {
                pillsAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 260, easing = DawaMotion.EditorialOut),
                )
            }
        }
    }

    val infinite = rememberInfiniteTransition(label = "splashSpin")
    val spinDeg by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
        ),
        label = "spinDeg",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bg)
            .onSizeChanged { canvasSize = it }
            .drawWithCache {
                // Subtle radial edge vignette matching SplashScreen.tsx lines 139-149 (z=2)
                val vigRadius = (size.maxDimension * 0.72f).coerceAtLeast(1f)
                val vignetteBrush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.00f to Color.Transparent,
                        0.42f to Color.Transparent,
                        1.00f to if (isDark) Color.Black.copy(alpha = 0.55f) else Color(0x73B4B9C8),
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                    radius = vigRadius,
                )

                val dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                onDrawBehind {
                    val bmp = pillsBitmap
                    if (bmp != null) {
                        drawImage(image = bmp, dstSize = dstSize, alpha = pillsAlpha.value)
                    }
                    drawRect(brush = vignetteBrush)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                val t = heroEntrance.value
                alpha = t
                val s = 0.94f + 0.06f * t
                scaleX = s
                scaleY = s
                translationY = (1f - t) * 10.dp.toPx()
            },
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
