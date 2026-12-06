package com.dawainnovation.lens.feature.scan

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dawainnovation.lens.ui.components.EditorialCard
import com.dawainnovation.lens.ui.components.EditorialEyebrow
import com.dawainnovation.lens.ui.components.EditorialPillButton
import com.dawainnovation.lens.ui.theme.DawaTheme

@Composable
fun ResultsScreen(
    viewModel: ScanViewModel,
    onBack: () -> Unit,
    onCreateReminder: (medicineName: String, dosage: String) -> Unit,
    onOpenMedicineInfo: (medicineName: String) -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography

    val highConfidence = state.matches.filter { it.confidence >= 0.70 }
    val lowConfidence = state.matches.filter { it.confidence < 0.70 }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable(onClick = onBack),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.mutedForeground, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("BACK TO SCANNER", style = typo.monoEyebrow.copy(color = palette.mutedForeground))
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            EditorialEyebrow(index = "01", label = "Optical Clinical Dossier", dotColor = palette.primary)
            Text(
                text = buildAnnotatedString {
                    append("Recognition ")
                    withStyle(SpanStyle(fontFamily = typo.serifAccent.fontFamily, fontStyle = typo.serifAccent.fontStyle, color = palette.mutedForeground)) {
                        append("results.")
                    }
                },
                style = typo.displayLarge.copy(fontSize = 34.sp, color = palette.foreground),
            )
        }

        // Captured Specimen Frame
        state.capturedBitmap?.let { bmp ->
            EditorialCard(contentPadding = PaddingValues(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.25f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Captured scan",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (state.loading) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                CircularProgressIndicator(color = Color.White)
                                Text("DECODING OPTICAL SPECIMEN...", style = typo.monoEyebrow.copy(color = Color.White))
                            }
                        }
                    }
                }
            }
        }

        if (state.summary.isNotBlank()) {
            EditorialCard {
                Text(state.summary, style = typo.body.copy(fontSize = 14.sp, color = palette.foreground))
            }
        }

        if (state.errorMessage != null && !state.loading) {
            EditorialCard(borderColor = palette.warning.copy(alpha = 0.45f)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = palette.warning)
                        Text(state.errorMessage!!, style = typo.body.copy(fontSize = 14.sp))
                    }
                    EditorialPillButton(text = "Scan Again", onClick = onBack)
                }
            }
        }

        if (highConfidence.isNotEmpty()) {
            Text("PRIMARY CLINICAL MATCHES", style = typo.monoEyebrow.copy(color = palette.mutedForeground))
            highConfidence.forEach { match ->
                MatchResultCard(
                    match = match,
                    isSaved = state.savedMedicineName == match.name,
                    onSaveCabinet = { viewModel.addScannedMedicineToCabinet(match) },
                    onCreateReminder = { onCreateReminder(match.name, match.dosage) },
                    onOpenDrugInfo = { onOpenMedicineInfo(match.name) },
                )
            }
        }

        if (lowConfidence.isNotEmpty()) {
            Text("ALTERNATIVE CANDIDATES (< 70%)", style = typo.monoEyebrow.copy(color = palette.mutedForeground))
            lowConfidence.forEach { match ->
                MatchResultCard(
                    match = match,
                    isSaved = state.savedMedicineName == match.name,
                    onSaveCabinet = { viewModel.addScannedMedicineToCabinet(match) },
                    onCreateReminder = { onCreateReminder(match.name, match.dosage) },
                    onOpenDrugInfo = { onOpenMedicineInfo(match.name) },
                )
            }
        }

        if (state.ocrRawText.isNotBlank()) {
            EditorialCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("DETECTED PACKAGE TEXT (OCR)", style = typo.monoEyebrow.copy(color = palette.mutedForeground))
                    Text(state.ocrRawText, style = typo.caption.copy(color = palette.mutedForeground))
                }
            }
        }

        Spacer(Modifier.height(92.dp))
    }
}

@Composable
private fun MatchResultCard(
    match: ScanMatchItem,
    isSaved: Boolean,
    onSaveCabinet: () -> Unit,
    onCreateReminder: () -> Unit,
    onOpenDrugInfo: () -> Unit,
) {
    val palette = DawaTheme.palette
    val typo = DawaTheme.typography
    val pct = (match.confidence * 100).toInt().coerceIn(1, 99)

    EditorialCard(borderColor = palette.primary.copy(alpha = 0.30f)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(match.name, style = typo.displaySmall.copy(color = palette.foreground))
                    if (match.genericName.isNotBlank() || match.dosage.isNotBlank()) {
                        Text(
                            text = listOf(match.genericName, match.dosage).filter { it.isNotBlank() }.joinToString(" · "),
                            style = typo.caption.copy(color = palette.mutedForeground),
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = palette.success.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = "$pct% MATCH",
                        style = typo.monoEyebrow.copy(color = palette.success, fontSize = 9.5.sp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            if (!match.boxedWarning.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.destructive.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, palette.destructive.copy(alpha = 0.4f)),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("⚠️ FDA BOXED WARNING", style = typo.monoEyebrow.copy(color = palette.destructive))
                        Text(match.boxedWarning, style = typo.caption.copy(color = palette.foreground))
                    }
                }
            }

            if (match.description.isNotBlank()) {
                Text(match.description, style = typo.body.copy(fontSize = 14.sp, color = palette.foreground))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Surface(
                    modifier = Modifier.weight(1f).clickable(enabled = !isSaved, onClick = onSaveCabinet),
                    shape = CircleShape,
                    color = if (isSaved) palette.success else palette.primary,
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(if (isSaved) Icons.Default.Check else Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isSaved) "Added" else "Add to Cabinet", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Surface(
                    modifier = Modifier.weight(1f).clickable(onClick = onCreateReminder),
                    shape = CircleShape,
                    color = palette.secondary,
                    border = BorderStroke(1.dp, palette.border),
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Notifications, contentDescription = null, tint = palette.foreground, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Schedule", color = palette.foreground, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenDrugInfo),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Default.Info, contentDescription = null, tint = palette.primary, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text("View Full FDA & RxNorm Safety Monograph →", style = typo.caption.copy(color = palette.primary))
            }
        }
    }
}
