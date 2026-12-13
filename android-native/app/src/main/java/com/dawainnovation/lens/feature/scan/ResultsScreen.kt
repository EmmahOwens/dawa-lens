package com.dawainnovation.lens.feature.scan

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dawainnovation.lens.ui.components.DawaMarkdownText
import com.dawainnovation.lens.ui.components.EditorialCard
import com.dawainnovation.lens.ui.components.EditorialEyebrow
import com.dawainnovation.lens.ui.components.EditorialPillButton
import com.dawainnovation.lens.ui.components.EditorialSectionHeader
import com.dawainnovation.lens.ui.components.PremiumLoader
import com.dawainnovation.lens.ui.icons.DawaIcons
import com.dawainnovation.lens.ui.theme.DawaTheme
import kotlin.math.roundToInt

@Composable
fun ResultsScreen(
    viewModel: ScanViewModel,
    onBack: () -> Unit,
    onCreateReminder: (medicineName: String, dosage: String) -> Unit,
    onOpenMedicineInfo: (medicineName: String) -> Unit,
    onEditReminder: ((editId: String) -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsState()
    val reminders by viewModel.scopedReminders.collectAsState()
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val uriHandler = LocalUriHandler.current

    var animationComplete by remember { mutableStateOf(false) }
    LaunchedEffect(state.capturedBitmap) {
        if (state.loading) {
            animationComplete = false
        }
    }

    val isProcessing = state.loading || !animationComplete
    val highConfidence = remember(state.matches) { state.matches.filter { it.confidence >= 0.70 } }
    val lowConfidence = remember(state.matches) { state.matches.filter { it.confidence < 0.70 } }

    if (isProcessing) {
        PremiumLoader(onComplete = { animationComplete = true })
    }

    val infinite = rememberInfiniteTransition(label = "specimenSweep")
    val sweepFrac by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 0.86f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "sweepFrac",
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Top Back Navigation (ResultsPage.tsx lines 130-137)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onBack)
                    .padding(vertical = 4.dp, horizontal = 2.dp),
            ) {
                Icon(
                    imageVector = DawaIcons.ArrowLeft,
                    contentDescription = "Back",
                    tint = palette.mutedForeground,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "BACK",
                    style = typo.monoEyebrow.copy(fontSize = 10.sp, color = palette.mutedForeground),
                )
            }

            // Editorial Header (ResultsPage.tsx lines 140-157)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                EditorialEyebrow(
                    index = "01",
                    label = "Optical Clinical Dossier",
                    dotColor = palette.primary,
                )
                Text(
                    text = buildAnnotatedString {
                        append("Recognition ")
                        withStyle(
                            SpanStyle(
                                fontFamily = typo.serifAccent.fontFamily,
                                fontStyle = typo.serifAccent.fontStyle,
                                fontWeight = FontWeight.Normal,
                                color = palette.mutedForeground,
                            )
                        ) {
                            append("results.")
                        }
                    },
                    style = typo.displayLarge.copy(
                        fontSize = 34.sp,
                        lineHeight = 36.sp,
                        color = palette.foreground,
                    ),
                )
            }

            // Inset Captured Specimen Frame (ResultsPage.tsx lines 164-182)
            state.capturedBitmap?.let { bmp ->
                EditorialCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 420.dp)
                        .align(Alignment.CenterHorizontally),
                    cornerRadius = 24.dp,
                    contentPadding = PaddingValues(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.Black),
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Captured medication scan",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (isProcessing) {
                            val primaryColor = palette.primary
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val bandH = size.height * 0.14f
                                val topY = size.height * sweepFrac
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, primaryColor.copy(alpha = 0.40f)),
                                        startY = topY,
                                        endY = topY + bandH,
                                    ),
                                    topLeft = Offset(0f, topY),
                                    size = Size(size.width, bandH),
                                )
                                drawLine(
                                    color = primaryColor,
                                    start = Offset(0f, topY + bandH),
                                    end = Offset(size.width, topY + bandH),
                                    strokeWidth = 2.dp.toPx(),
                                )
                            }
                        }
                    }
                }
            }

            // Scan Error Banner (ResultsPage.tsx lines 232-284)
            if (state.errorMessage != null && !isProcessing) {
                EditorialCard(
                    containerColor = palette.destructive.copy(alpha = 0.04f),
                    borderColor = palette.destructive.copy(alpha = 0.35f),
                    contentPadding = PaddingValues(20.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = DawaIcons.AlertTriangle,
                                contentDescription = null,
                                tint = palette.destructive,
                                modifier = Modifier.size(19.dp).padding(top = 2.dp),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val errTitle = when (state.errorCode) {
                                    "API_KEY_MISSING", "INVALID_API_KEY", "GEMINI_KEY_MISSING", "GEMINI_KEY_2_MISSING" ->
                                        "API KEY NOT CONFIGURED"
                                    "RATE_LIMITED" -> "RATE LIMIT REACHED"
                                    "SAFETY_BLOCKED" -> "IMAGE BLOCKED"
                                    else -> "SCAN FAILED"
                                }
                                Text(
                                    text = errTitle,
                                    style = typo.monoEyebrow.copy(
                                        fontSize = 10.5.sp,
                                        color = palette.destructive,
                                    ),
                                )
                                Text(
                                    text = state.errorMessage.orEmpty(),
                                    style = typo.body.copy(
                                        fontSize = 13.5.sp,
                                        lineHeight = 20.sp,
                                        color = palette.mutedForeground,
                                    ),
                                )
                                if (state.errorCode == "API_KEY_MISSING" || state.errorCode == "INVALID_API_KEY") {
                                    Row(
                                        modifier = Modifier
                                            .clickable {
                                                runCatching { uriHandler.openUri("https://aistudio.google.com/app/apikey") }
                                            }
                                            .padding(top = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = DawaIcons.Sparkles,
                                            contentDescription = null,
                                            tint = palette.primary,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = "Get Free Gemini API Key →",
                                            style = typo.caption.copy(
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = palette.primary,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                        EditorialPillButton(text = "Scan Again", onClick = onBack)
                    }
                }
            }

            if (!isProcessing) {
                // AI Summary Glass Card (ResultsPage.tsx lines 289-309)
                if (state.summary.isNotBlank() && state.errorMessage == null) {
                    EditorialCard(
                        cornerRadius = 22.dp,
                        containerColor = palette.card.copy(alpha = 0.88f),
                        borderColor = palette.border.copy(alpha = 0.85f),
                        contentPadding = PaddingValues(20.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(palette.primary.copy(alpha = 0.10f))
                                    .border(1.dp, palette.primary.copy(alpha = 0.20f), RoundedCornerShape(11.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = DawaIcons.Sparkles,
                                    contentDescription = null,
                                    tint = palette.primary,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                            DawaMarkdownText(
                                markdown = state.summary,
                                color = palette.foreground.copy(alpha = 0.88f),
                                fontSize = 13.5.sp,
                                lineHeight = 21.sp,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // 02 / High Confidence Verified Matches (ResultsPage.tsx lines 311-467)
                if (highConfidence.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        EditorialSectionHeader(
                            index = "02",
                            label = "High Confidence",
                            title = "Verified",
                            accent = "matches",
                            action = {
                                val emerald = if (palette.isDark) Color(0xFF34D399) else Color(0xFF059669)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = DawaIcons.ThumbsUp,
                                        contentDescription = null,
                                        tint = emerald,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = "${highConfidence.size} FOUND",
                                        style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = emerald),
                                    )
                                }
                            },
                        )

                        highConfidence.forEach { match ->
                            val existingReminder = reminders.firstOrNull {
                                it.medicineName.equals(match.name, ignoreCase = true)
                            }
                            VerifiedMatchCard(
                                match = match,
                                isConfirmed = state.savedMedicineName == match.name,
                                hasConfirmedAny = state.savedMedicineName != null,
                                hasReminder = existingReminder != null,
                                onSaveCabinet = { viewModel.addScannedMedicineToCabinet(match) },
                                onSetOrEditReminder = {
                                    if (existingReminder != null && onEditReminder != null) {
                                        onEditReminder(existingReminder.id)
                                    } else {
                                        onCreateReminder(match.name, match.dosage)
                                    }
                                },
                                onOpenDrugInfo = { onOpenMedicineInfo(match.name) },
                            )
                        }
                    }
                }

                // 03 / Low Confidence Possible Matches (ResultsPage.tsx lines 469-505)
                if (lowConfidence.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val amber = if (palette.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
                        EditorialSectionHeader(
                            index = "03",
                            label = "Low Confidence",
                            title = "Possible",
                            accent = "matches",
                            action = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = DawaIcons.ThumbsDown,
                                        contentDescription = null,
                                        tint = amber,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = "NEEDS REVIEW",
                                        style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = amber),
                                    )
                                }
                            },
                        )

                        lowConfidence.forEach { match ->
                            val pct = (match.confidence * 100.0).roundToInt().coerceIn(1, 99)
                            EditorialCard(
                                borderColor = Color(0xFFF59E0B).copy(alpha = 0.30f),
                                contentPadding = PaddingValues(18.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                        Text(
                                            text = match.name,
                                            style = typo.body.copy(
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = palette.foreground,
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = "$pct% CONFIDENCE",
                                            style = typo.monoEyebrow.copy(
                                                fontSize = 9.5.sp,
                                                color = amber,
                                            ),
                                        )
                                    }

                                    Surface(
                                        modifier = Modifier.clickable { onOpenMedicineInfo(match.name) },
                                        shape = CircleShape,
                                        color = palette.secondary.copy(alpha = 0.72f),
                                        border = BorderStroke(1.dp, palette.border),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .height(36.dp)
                                                .padding(horizontal = 16.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                imageVector = DawaIcons.Search,
                                                contentDescription = null,
                                                tint = palette.foreground,
                                                modifier = Modifier.size(13.dp),
                                            )
                                            Text(
                                                text = "Verify",
                                                style = typo.caption.copy(
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = palette.foreground,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(92.dp))
        }

        // Saved Confirmation Overlay Modal (ResultsPage.tsx lines 185-229)
        AnimatedVisibility(
            visible = state.showSavedToast,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(200)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.background.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center,
            ) {
                val emerald = if (palette.isDark) Color(0xFF34D399) else Color(0xFF059669)
                EditorialCard(
                    modifier = Modifier.size(192.dp),
                    contentPadding = PaddingValues(24.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Canvas(modifier = Modifier.size(52.dp)) {
                            val sw = 2.6.dp.toPx()
                            drawCircle(
                                color = emerald,
                                radius = (size.minDimension - sw) / 2f,
                                style = Stroke(width = sw),
                            )
                            val check = Path().apply {
                                moveTo(size.width * 0.28f, size.height * 0.52f)
                                lineTo(size.width * 0.44f, size.height * 0.68f)
                                lineTo(size.width * 0.76f, size.height * 0.32f)
                            }
                            drawPath(
                                path = check,
                                color = emerald,
                                style = Stroke(
                                    width = 3.2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "SAVED TO CABINET",
                            style = typo.monoEyebrow.copy(fontSize = 10.5.sp, color = emerald),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VerifiedMatchCard(
    match: ScanMatchItem,
    isConfirmed: Boolean,
    hasConfirmedAny: Boolean,
    hasReminder: Boolean,
    onSaveCabinet: () -> Unit,
    onSetOrEditReminder: () -> Unit,
    onOpenDrugInfo: () -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val pct = (match.confidence * 100.0).roundToInt().coerceIn(1, 99)
    val emerald = if (palette.isDark) Color(0xFF34D399) else Color(0xFF059669)
    val sky = if (palette.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    val amber = if (palette.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    val clinicalUseText = match.indications.ifBlank { match.description }

    EditorialCard(
        containerColor = if (isConfirmed) palette.primary.copy(alpha = 0.04f) else palette.card,
        borderColor = if (isConfirmed) palette.primary else palette.border.copy(alpha = 0.85f),
        contentPadding = PaddingValues(22.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Top Title + Badges + Tabular Confidence %
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = match.name,
                            style = typo.displayMedium.copy(
                                fontSize = 23.sp,
                                lineHeight = 27.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.foreground,
                            ),
                        )
                        if (match.ndcValidated) {
                            VerificationTagPill(
                                icon = DawaIcons.CheckPlain,
                                text = "NDC VERIFIED",
                                color = emerald,
                            )
                        }
                        if (!match.unverifiedNotice.isNullOrBlank()) {
                            VerificationTagPill(
                                icon = DawaIcons.CheckPlain,
                                text = match.unverifiedNotice.uppercase(),
                                color = sky,
                            )
                        }
                        if (!match.deaSchedule.isNullOrBlank()) {
                            VerificationTagPill(
                                icon = DawaIcons.ShieldAlert,
                                text = match.deaSchedule.uppercase(),
                                color = amber,
                            )
                        }
                    }

                    if (match.genericName.isNotBlank() || match.dosage.isNotBlank()) {
                        Text(
                            text = listOf(match.genericName, match.dosage)
                                .filter { it.isNotBlank() }
                                .joinToString(" · ")
                                .uppercase(),
                            style = typo.monoEyebrow.copy(
                                fontSize = 10.sp,
                                color = palette.mutedForeground,
                            ),
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "$pct%",
                        style = typo.metricNumeral.copy(
                            fontSize = 24.sp,
                            lineHeight = 25.sp,
                            fontWeight = FontWeight.Light,
                            color = emerald,
                        ),
                    )
                    Text(
                        text = "MATCH",
                        style = typo.monoEyebrow.copy(
                            fontSize = 8.5.sp,
                            color = palette.mutedForeground,
                        ),
                    )
                }
            }

            // Amber Unverified Match Verification Notice (ResultsPage.tsx lines 379-385)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFFF59E0B).copy(alpha = 0.07f),
                border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.22f)),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = DawaIcons.ShieldAlert,
                        contentDescription = null,
                        tint = Color(0xFFF59E0B),
                        modifier = Modifier.size(15.dp).padding(top = 1.dp),
                    )
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                                append("Unverified match: ")
                            }
                            append("Confirm dosage on physical packaging or with a licensed pharmacist.")
                        },
                        style = typo.caption.copy(
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = if (palette.isDark) Color(0xFFFCD34D) else Color(0xFFB45309),
                        ),
                    )
                }
            }

            // FDA Boxed Warning Badge (if present)
            if (!match.boxedWarning.isNullOrBlank()) {
                FdaBoxedWarningCard(
                    warning = match.boxedWarning,
                    drugName = match.name,
                )
            }

            // Typical Clinical Use Box (ResultsPage.tsx lines 393-405)
            if (clinicalUseText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.secondary.copy(alpha = 0.62f),
                    border = BorderStroke(1.dp, palette.border.copy(alpha = 0.72f)),
                ) {
                    Row(
                        modifier = Modifier.padding(15.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = DawaIcons.Info,
                            contentDescription = null,
                            tint = palette.primary,
                            modifier = Modifier.size(15.dp).padding(top = 1.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "TYPICAL CLINICAL USE",
                                style = typo.monoEyebrow.copy(
                                    fontSize = 9.5.sp,
                                    color = palette.foreground,
                                ),
                            )
                            DawaMarkdownText(
                                markdown = clinicalUseText,
                                color = palette.mutedForeground,
                                fontSize = 13.sp,
                                lineHeight = 19.5.sp,
                            )
                        }
                    }
                }
            }

            // Action Buttons (ResultsPage.tsx lines 407-461)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HorizontalDivider(color = palette.border.copy(alpha = 0.6f))
                Spacer(Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !hasConfirmedAny, onClick = onSaveCabinet),
                        shape = CircleShape,
                        color = when {
                            isConfirmed -> emerald
                            hasConfirmedAny -> palette.primary.copy(alpha = 0.45f)
                            else -> palette.primary
                        },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = DawaIcons.CheckPlain,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = if (isConfirmed) "Saved" else "Save",
                                style = typo.body.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                ),
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onSetOrEditReminder),
                        shape = CircleShape,
                        color = palette.card,
                        border = BorderStroke(1.dp, palette.border),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = DawaIcons.Bell,
                                contentDescription = null,
                                tint = palette.foreground,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = if (hasReminder) "Edit Reminder" else "Set Reminder",
                                style = typo.body.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.foreground,
                                ),
                            )
                        }
                    }
                }

                // View Clinical Monograph & Safety roll button
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenDrugInfo),
                    shape = CircleShape,
                    color = palette.secondary.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, palette.border.copy(alpha = 0.72f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 16.dp, end = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "View Clinical Monograph & Safety",
                            style = typo.caption.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.foreground,
                            ),
                        )
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(palette.card)
                                .border(1.dp, palette.border, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = DawaIcons.ArrowRight,
                                contentDescription = null,
                                tint = palette.foreground,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VerificationTagPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    color: Color,
) {
    val typo = DawaTheme.typography
    Surface(
        shape = CircleShape,
        color = color.copy(alpha = 0.11f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.24f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(10.dp),
            )
            Text(
                text = text,
                style = typo.monoEyebrow.copy(fontSize = 9.5.sp, color = color),
            )
        }
    }
}
