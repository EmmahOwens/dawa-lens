package com.dawainnovation.lens.feature.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dawainnovation.lens.core.util.HapticImpactStyle
import com.dawainnovation.lens.core.util.NativeHapticsManager
import com.dawainnovation.lens.ui.components.DawaAssetImage
import com.dawainnovation.lens.ui.components.EditorialEyebrow
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaMotion
import com.dawainnovation.lens.ui.theme.DawaShapes
import com.dawainnovation.lens.ui.theme.DawaTheme
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

@Immutable
private data class WelcomeStepSpec(
    val index: String,
    val category: String,
    val headline: String,
    val accent: String,
    val subtitle: String,
    val assetPath: String,
    val icon: ImageVector,
    val meta: String,
)

private val ONBOARDING_STEPS = listOf(
    WelcomeStepSpec(
        index = "01",
        category = "Welcome",
        headline = "Karibu,",
        accent = "Dawa Lens.",
        subtitle = "A personal pharmacist in your pocket — built for patients and families across East Africa.",
        assetPath = "images/onboarding/step-1-welcome.webp",
        icon = DawaIcons.Sparkles,
        meta = "Offline-first · Luganda & Swahili in DawaGPT",
    ),
    WelcomeStepSpec(
        index = "02",
        category = "Optical Vision",
        headline = "Snap. Identify.",
        accent = "Know.",
        subtitle = "Point your camera at any loose capsule, blister strip, or paper envelope to decode strength and usage in seconds.",
        assetPath = "images/onboarding/step-2-scan.webp",
        icon = DawaIcons.Search,
        meta = "On-device OCR · Sub-ms Rust search",
    ),
    WelcomeStepSpec(
        index = "03",
        category = "Verified Safety",
        headline = "Clinical data,",
        accent = "verified.",
        subtitle = "Authoritative guidance on dosages, side effects, and FDA boxed warnings cross-checked against essential medicine registries.",
        assetPath = "images/onboarding/step-3-safety.webp",
        icon = DawaIcons.ShieldCheck,
        meta = "EMLU · NIH RxNorm · OpenFDA",
    ),
    WelcomeStepSpec(
        index = "04",
        category = "Interaction Guard",
        headline = "Meal & drug",
        accent = "shield.",
        subtitle = "Proactively flags drug-drug conflicts alongside everyday Ugandan meals — from calcium-rich mukene to potassium-rich matooke.",
        assetPath = "images/onboarding/step-4-interactions.webp",
        icon = DawaIcons.Scan,
        meta = "Real-time clinical & dietary matrix",
    ),
    WelcomeStepSpec(
        index = "05",
        category = "Adherence",
        headline = "Never miss",
        accent = "a dose.",
        subtitle = "Calm, battery-resilient reminders engineered for real Android devices, with instant Take, Snooze, and Skip actions.",
        assetPath = "images/onboarding/step-5-reminders.webp",
        icon = DawaIcons.Bell,
        meta = "Exact native alarm watchdog",
    ),
    WelcomeStepSpec(
        index = "06",
        category = "Family Hub",
        headline = "Care for",
        accent = "everyone.",
        subtitle = "Coordinate prescriptions, stock counts, and live dose confirmations for aging parents and children from one place.",
        assetPath = "images/onboarding/step-6-family.webp",
        icon = DawaIcons.Users,
        meta = "Shared caregiver sync · PDF reports",
    ),
    WelcomeStepSpec(
        index = "07",
        category = "NDA Registry",
        headline = "Verified local",
        accent = "pharmacies.",
        subtitle = "Locate 3,800+ licensed Uganda National Drug Authority pharmacies by proximity — even when mobile data drops.",
        assetPath = "images/onboarding/step-7-guidance.webp",
        icon = DawaIcons.Globe,
        meta = "3,800+ NDA licensed pharmacies",
    ),
    WelcomeStepSpec(
        index = "08",
        category = "Ready",
        headline = "Clarity for",
        accent = "every dose.",
        subtitle = "Begin your personalized clinical lens in under a minute — private, offline-capable, and built around your daily routine.",
        assetPath = "images/onboarding/step-8-ready.webp",
        icon = DawaIcons.Sparkles,
        meta = "Private · Encrypted local persistence",
    ),
)

/**
 * Full-screen 8-step photographic editorial onboarding matching `src/pages/WelcomePage.tsx` 1:1.
 * Full-bleed edge-to-edge photography in the background with directional dark scrims and crisp
 * foreground wordmark, mono step counter, headline + italic Instrument Serif accent, hairline
 * progress rail, and tactile Continue / Get Started roll pill.
 */
@Composable
fun WelcomeScreen(
    haptics: NativeHapticsManager,
    onFinished: () -> Unit,
) {
    val typo = DawaTheme.typography
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { ONBOARDING_STEPS.size })

    val currentStep = pagerState.currentPage
    val step = ONBOARDING_STEPS[currentStep]
    val isLast = currentStep == ONBOARDING_STEPS.lastIndex

    val frostedBg = Color(0xFF0A101D).copy(alpha = 0.62f)
    val frostedBorder = Color.White.copy(alpha = 0.18f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF060709)),
    ) {
        // 1. Full-Bleed Edge-to-Edge Photographic Pager with Settle-Zoom
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
            val settleScale by animateFloatAsState(
                targetValue = 1f + (pageOffset.coerceIn(0f, 1f) * 0.06f),
                animationSpec = DawaMotion.editorialTween(600),
                label = "welcomeBgZoom",
            )
            Box(modifier = Modifier.fillMaxSize()) {
                DawaAssetImage(
                    assetPath = ONBOARDING_STEPS[page].assetPath,
                    contentDescription = "${ONBOARDING_STEPS[page].headline} ${ONBOARDING_STEPS[page].accent}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = settleScale
                            scaleY = settleScale
                        },
                )
            }
        }

        // 2. Directional Edge-Blend Scrims (matching WelcomePage.tsx lines 222-224)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF060709).copy(alpha = 0.82f),
                            Color(0xFF060709).copy(alpha = 0.35f),
                            Color.Transparent,
                        )
                    )
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.74f)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.38f to Color(0xFF060709).copy(alpha = 0.82f),
                            1.0f to Color(0xFF060709),
                        )
                    )
                ),
        )

        // 3. Foreground Stage (Top Editorial Bar + Bottom Editorial Copy & Controls)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top Bar: Wordmark + Skip Intro Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(frostedBg)
                            .border(1.dp, frostedBorder, CircleShape)
                            .padding(8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        DawaAssetImage(
                            assetPath = "images/logo.webp",
                            contentDescription = "Dawa Lens",
                            contentScale = ContentScale.Fit,
                            placeholderColor = null,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Column {
                        Text(
                            text = buildAnnotatedString {
                                append("Dawa Lens")
                                withStyle(
                                    SpanStyle(
                                        fontSize = 9.sp,
                                        color = Color.White.copy(alpha = 0.55f),
                                        baselineShift = BaselineShift.Superscript,
                                    )
                                ) {
                                    append("®")
                                }
                            },
                            style = typo.body.copy(
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                            ),
                        )
                        Text(
                            text = "CLINICAL SUITE",
                            style = typo.monoEyebrow.copy(
                                fontSize = 9.sp,
                                color = Color.White.copy(alpha = 0.55f),
                            ),
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .height(40.dp)
                        .clip(DawaShapes.pill)
                        .clickable {
                            haptics.selection(view)
                            onFinished()
                        },
                    shape = DawaShapes.pill,
                    color = frostedBg,
                    border = BorderStroke(1.dp, frostedBorder),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Skip Intro",
                            style = typo.caption.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White.copy(alpha = 0.88f),
                            ),
                        )
                    }
                }
            }

            // Bottom-Anchored Editorial Stage
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        (fadeIn(DawaMotion.editorialTween(320)) + slideInVertically(DawaMotion.editorialTween(320)) { it / 5 })
                            .togetherWith(fadeOut(DawaMotion.editorialTween(200)) + slideOutVertically(DawaMotion.editorialTween(200)) { -it / 6 })
                    },
                    label = "welcomeCopy",
                ) { target ->
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(frostedBg)
                                    .border(1.dp, frostedBorder, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = target.icon,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.92f),
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                            EditorialEyebrow(
                                index = "${target.index} of 0${ONBOARDING_STEPS.size}",
                                label = target.category,
                                onDark = true,
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = target.headline,
                                style = typo.displayLarge.copy(
                                    fontSize = 40.sp,
                                    lineHeight = 40.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                ),
                            )
                            Text(
                                text = target.accent,
                                style = typo.serifAccent.copy(
                                    fontSize = 43.sp,
                                    lineHeight = 42.sp,
                                    color = Color.White.copy(alpha = 0.72f),
                                ),
                            )
                        }

                        Text(
                            text = target.subtitle,
                            style = typo.body.copy(
                                fontSize = 15.sp,
                                lineHeight = 23.sp,
                                color = Color.White.copy(alpha = 0.82f),
                            ),
                        )
                    }
                }

                // Quiet Metadata Strip + Segmented Hairline Progress Rail + Action Pill Row
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = step.meta.uppercase(),
                            style = typo.monoEyebrow.copy(
                                fontSize = 10.sp,
                                color = Color.White.copy(alpha = 0.55f),
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "${step.index} / 0${ONBOARDING_STEPS.size}",
                            style = typo.monoEyebrow.copy(
                                fontSize = 10.sp,
                                color = Color.White.copy(alpha = 0.45f),
                            ),
                        )
                    }

                    // 8-Segment Hairline Progress Rail
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ONBOARDING_STEPS.indices.forEach { idx ->
                            val segColor = when {
                                idx < currentStep -> Color.White.copy(alpha = 0.55f)
                                idx == currentStep -> Color.White
                                else -> Color.White.copy(alpha = 0.20f)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        haptics.selection(view)
                                        scope.launch { pagerState.animateScrollToPage(idx) }
                                    }
                                    .padding(vertical = 10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(2.5.dp)
                                        .clip(CircleShape)
                                        .background(segColor),
                                )
                            }
                        }
                    }

                    // Action Pill Row (Back Circle + Editorial White Roll Pill)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (currentStep > 0) {
                            Surface(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clickable {
                                        haptics.selection(view)
                                        scope.launch { pagerState.animateScrollToPage(currentStep - 1) }
                                    },
                                shape = CircleShape,
                                color = frostedBg,
                                border = BorderStroke(1.dp, frostedBorder),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = DawaIcons.ArrowLeft,
                                        contentDescription = "Previous step",
                                        tint = Color.White.copy(alpha = 0.9f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .clickable {
                                    haptics.impact(HapticImpactStyle.MEDIUM, view)
                                    if (!isLast) {
                                        scope.launch { pagerState.animateScrollToPage(currentStep + 1) }
                                    } else {
                                        onFinished()
                                    }
                                },
                            shape = DawaShapes.pill,
                            color = Color.White,
                            shadowElevation = 6.dp,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = 24.dp, end = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = if (isLast) "Get Started" else "Continue",
                                    style = typo.body.copy(
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color(0xFF0D2244),
                                    ),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF0066CC)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = DawaIcons.ArrowRight,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
