package com.dawainnovation.lens.feature.auth

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.dawainnovation.lens.ui.components.EditorialEyebrow
import com.dawainnovation.lens.ui.components.EditorialPillButton
import com.dawainnovation.lens.ui.theme.DawaTheme
import kotlinx.coroutines.launch

private data class WelcomeStepSpec(
    val index: String,
    val category: String,
    val headline: String,
    val accent: String,
    val subtitle: String,
    val assetPath: String,
    val meta: String,
)

private val WELCOME_STEPS = listOf(
    WelcomeStepSpec(
        index = "01",
        category = "Welcome",
        headline = "Karibu,",
        accent = "Dawa Lens.",
        subtitle = "A personal pharmacist in your pocket — built for patients and families across East Africa.",
        assetPath = "file:///android_asset/images/onboarding/step-1-welcome.webp",
        meta = "Offline-first · EN / LG / SW",
    ),
    WelcomeStepSpec(
        index = "02",
        category = "Optical Vision",
        headline = "Snap. Identify.",
        accent = "Know.",
        subtitle = "Point your camera at any loose capsule, blister strip, or paper envelope to decode strength and usage in seconds.",
        assetPath = "file:///android_asset/images/onboarding/step-2-scan.webp",
        meta = "On-device OCR · Sub-ms Rust search",
    ),
    WelcomeStepSpec(
        index = "03",
        category = "Verified Safety",
        headline = "Clinical data,",
        accent = "verified.",
        subtitle = "Authoritative guidance on dosages, side effects, and FDA boxed warnings cross-checked against essential medicine registries.",
        assetPath = "file:///android_asset/images/onboarding/step-3-safety.webp",
        meta = "EMLU · NIH RxNorm · OpenFDA",
    ),
    WelcomeStepSpec(
        index = "04",
        category = "Interaction Guard",
        headline = "Meal & drug",
        accent = "shield.",
        subtitle = "Proactively flags drug-drug conflicts alongside everyday Ugandan meals — from calcium-rich mukene to potassium-rich matooke.",
        assetPath = "file:///android_asset/images/onboarding/step-4-interactions.webp",
        meta = "Real-time clinical & dietary matrix",
    ),
    WelcomeStepSpec(
        index = "05",
        category = "Adherence",
        headline = "Never miss",
        accent = "a dose.",
        subtitle = "Calm, battery-resilient reminders engineered for real Android devices, with instant Take, Snooze, and Skip actions.",
        assetPath = "file:///android_asset/images/onboarding/step-5-reminders.webp",
        meta = "Exact native alarm watchdog",
    ),
    WelcomeStepSpec(
        index = "06",
        category = "Family Hub",
        headline = "Care for",
        accent = "everyone.",
        subtitle = "Coordinate prescriptions, stock counts, and live dose confirmations for aging parents and children from one place.",
        assetPath = "file:///android_asset/images/onboarding/step-6-family.webp",
        meta = "Shared caregiver sync · PDF reports",
    ),
    WelcomeStepSpec(
        index = "07",
        category = "NDA Registry",
        headline = "Verified local",
        accent = "pharmacies.",
        subtitle = "Locate 1,800+ licensed Uganda National Drug Authority pharmacies by proximity — even when mobile data drops.",
        assetPath = "file:///android_asset/images/onboarding/step-7-guidance.webp",
        meta = "1,800+ NDA licensed pharmacies",
    ),
    WelcomeStepSpec(
        index = "08",
        category = "Ready",
        headline = "Clarity for",
        accent = "every dose.",
        subtitle = "Begin your personalized clinical lens in under a minute — private, offline-capable, and built around your daily routine.",
        assetPath = "file:///android_asset/images/onboarding/step-8-ready.webp",
        meta = "Private · Encrypted local persistence",
    ),
)

@Composable
fun WelcomeScreen(
    onFinished: () -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val pagerState = rememberPagerState(pageCount = { WELCOME_STEPS.size })
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Top Brand + Skip Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.secondary)
                        .border(1.dp, palette.border.copy(alpha = 0.8f), RoundedCornerShape(12.dp))
                        .padding(6.dp),
                ) {
                    AsyncImage(
                        model = "file:///android_asset/images/logo.webp",
                        contentDescription = "Dawa Lens",
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Column {
                    Text("Dawa Lens", style = typo.body.copy(fontSize = 15.sp, color = palette.foreground))
                    Text("0${pagerState.currentPage + 1} / 08", style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = palette.mutedForeground))
                }
            }
            if (pagerState.currentPage < WELCOME_STEPS.lastIndex) {
                TextButton(onClick = onFinished) {
                    Text("SKIP", style = typo.monoEyebrow.copy(color = palette.mutedForeground))
                }
            }
        }

        // 8-segment hairline progress strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            WELCOME_STEPS.indices.forEach { idx ->
                val bg = animateColorAsState(
                    targetValue = when {
                        idx == pagerState.currentPage -> palette.primary
                        idx < pagerState.currentPage -> palette.foreground.copy(alpha = 0.35f)
                        else -> palette.border
                    },
                    label = "stepBar",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(2.5.dp)
                        .clip(CircleShape)
                        .background(bg.value)
                        .clickable { scope.launch { pagerState.animateScrollToPage(idx) } }
                )
            }
        }

        // Main Pager Card
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            pageSpacing = 16.dp,
        ) { page ->
            val step = WELCOME_STEPS[page]
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(28.dp))
                    .background(palette.card)
                    .border(1.dp, palette.border.copy(alpha = 0.85f), RoundedCornerShape(28.dp)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.52f)
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                ) {
                    AsyncImage(
                        model = step.assetPath,
                        contentDescription = step.category,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.58f)),
                                )
                            )
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(16.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = step.meta.uppercase(),
                            style = typo.monoEyebrow.copy(color = Color.White, fontSize = 9.5.sp),
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(0.48f)
                        .padding(24.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        EditorialEyebrow(
                            index = step.index,
                            label = step.category,
                            dotColor = palette.primary,
                            modifier = Modifier.padding(bottom = 10.dp),
                        )
                        Text(
                            text = buildAnnotatedString {
                                append(step.headline)
                                append(" ")
                                withStyle(
                                    SpanStyle(
                                        fontFamily = typo.serifAccent.fontFamily,
                                        fontStyle = typo.serifAccent.fontStyle,
                                        color = palette.mutedForeground,
                                    )
                                ) {
                                    append(step.accent)
                                }
                            },
                            style = typo.displayLarge.copy(
                                fontSize = 33.sp,
                                lineHeight = 36.sp,
                                color = palette.foreground,
                            ),
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = step.subtitle,
                            style = typo.body.copy(
                                fontSize = 14.5.sp,
                                lineHeight = 22.sp,
                                color = palette.mutedForeground,
                            ),
                        )
                    }
                }
            }
        }

        // Bottom Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (pagerState.currentPage > 0) {
                IconButton(
                    onClick = { scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) } },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(palette.secondary)
                        .border(1.dp, palette.border, CircleShape),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous", tint = palette.foreground)
                }
            }
            val isLast = pagerState.currentPage == WELCOME_STEPS.lastIndex
            EditorialPillButton(
                text = if (isLast) "Get Started" else "Continue",
                onClick = {
                    if (isLast) onFinished()
                    else scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                },
                modifier = Modifier.weight(1f),
                trailingChip = {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = palette.primary,
                        modifier = Modifier.size(16.dp),
                    )
                },
            )
        }
    }
}
