package com.dawainnovation.lens.core.util

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.location.Geocoder
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.dawainnovation.lens.BuildConfig
import com.dawainnovation.lens.R
import com.dawainnovation.lens.core.network.GitHubReleaseResponse
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float = 0f,
    val city: String? = null,
    val countryName: String? = null,
    val countryCode: String? = null,
)

@Singleton
class NativeLocationManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val fusedClient by lazy { LocationServices.getFusedLocationProviderClient(context) }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(): LocationFix? = withContext(Dispatchers.IO) {
        runCatching {
            val cts = CancellationTokenSource()
            val loc = fusedClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token).await()
                ?: fusedClient.lastLocation.await()
                ?: return@runCatching null

            val geocoder = Geocoder(context, Locale.getDefault())
            val addr = runCatching {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(loc.latitude, loc.longitude, 1)?.firstOrNull()
            }.getOrNull()

            LocationFix(
                latitude = loc.latitude,
                longitude = loc.longitude,
                accuracyMeters = loc.accuracy,
                city = addr?.locality ?: addr?.subAdminArea,
                countryName = addr?.countryName,
                countryCode = addr?.countryCode,
            )
        }.getOrNull()
    }
}

@Singleton
class NativeMapsNavigationManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun launchExternalNavigation(lat: Double, lng: Double, label: String, mode: String = "d") {
        val navMode = when (mode) {
            "walking" -> "w"
            "boda_boda" -> "l"
            else -> "d"
        }
        val uri = Uri.parse("google.navigation:q=$lat,$lng&mode=$navMode")
        val mapIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.apps.maps")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val fallbackIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("geo:$lat,$lng?q=$lat,$lng(${Uri.encode(label)})"),
        ).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }

        val started = runCatching {
            context.startActivity(mapIntent)
            true
        }.getOrDefault(false)
        if (!started) {
            runCatching { context.startActivity(fallbackIntent) }
        }
    }

    fun dialPhone(phone: String) {
        val clean = phone.trim()
        if (clean.isEmpty()) return
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            )
        }
    }
}

data class CareReportDayCadence(
    val dayShort: String,
    val dateNum: String,
    val state: String, // "taken", "missed", "empty"
)

data class CareReportMedicationItem(
    val name: String,
    val genericName: String? = null,
    val dosage: String = "Standard",
    val count7d: Int = 0,
)

data class CareReportPdfData(
    val refCode: String,
    val generatedDate: String,
    val periodLabel: String,
    val patientName: String,
    val patientAge: String,
    val patientGender: String,
    val adherenceScore: Int,
    val logsLast7Count: Int,
    val totalDoseLogs: Int,
    val dailyCadence: List<CareReportDayCadence> = emptyList(),
    val summary: String? = null,
    val dosagePatterns: String? = null,
    val lifestyleAnalysis: String? = null,
    val insights: List<String> = emptyList(),
    val actionItems: List<String> = emptyList(),
    val medications: List<CareReportMedicationItem> = emptyList(),
    val avgMood: Double? = null,
    val avgEnergy: Double? = null,
    val moodLabel: String = "No Data",
    val energyLabel: String = "No Data",
    val daysTracked: Int = 0,
    val wellnessEntryCount: Int = 0,
    val topSymptoms: List<Pair<String, Int>> = emptyList(),
)

@Singleton
class NativePdfReportGenerator @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    suspend fun generateEditorialCareReport(
        data: CareReportPdfData,
        fileNamePrefix: String = "DawaLens_CareReport",
    ): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            val pageW = 595f
            val pageH = 842f
            val margin = 28f
            val cw = pageW - margin * 2f

            val baseInter = runCatching { ResourcesCompat.getFont(context, R.font.inter_variable) }.getOrNull()
            val baseSerifItalic = runCatching { ResourcesCompat.getFont(context, R.font.instrument_serif_italic) }.getOrNull()
            val baseMono = runCatching { ResourcesCompat.getFont(context, R.font.jetbrains_mono) }.getOrNull()

            fun makeTypeface(base: Typeface?, weight: Int, italic: Boolean = false, fallback: Typeface): Typeface {
                if (base == null) return Typeface.create(fallback, if (italic) Typeface.ITALIC else if (weight >= 600) Typeface.BOLD else Typeface.NORMAL)
                return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    Typeface.create(base, weight, italic)
                } else {
                    val style = when {
                        weight >= 600 && italic -> Typeface.BOLD_ITALIC
                        italic -> Typeface.ITALIC
                        weight >= 600 -> Typeface.BOLD
                        else -> Typeface.NORMAL
                    }
                    Typeface.create(base, style)
                }
            }

            val interLight = makeTypeface(baseInter, 300, false, Typeface.SANS_SERIF)
            val interRegular = makeTypeface(baseInter, 400, false, Typeface.SANS_SERIF)
            val interMedium = makeTypeface(baseInter, 500, false, Typeface.SANS_SERIF)
            val interSemiBold = makeTypeface(baseInter, 600, false, Typeface.SANS_SERIF)
            val serifItalic = makeTypeface(baseSerifItalic, 400, true, Typeface.SERIF)
            val monoRegular = makeTypeface(baseMono, 500, false, Typeface.MONOSPACE)
            val monoBold = makeTypeface(baseMono, 600, false, Typeface.MONOSPACE)

            // Editorial color system (1:1 with Web MedicalReportContent.tsx)
            val clampedScore = data.adherenceScore.coerceIn(0, 100)
            val isOptimal = clampedScore >= 80
            val cWhite = android.graphics.Color.WHITE
            val cPaper = android.graphics.Color.parseColor("#F7F5F0")
            val cBorder = android.graphics.Color.parseColor("#E5E2DC")
            val cInk = android.graphics.Color.parseColor("#0B1220")
            val cBody = android.graphics.Color.parseColor("#334155")
            val cMuted = android.graphics.Color.parseColor("#64748B")
            val cMutedLight = android.graphics.Color.parseColor("#94A3B8")
            val cMasthead = android.graphics.Color.parseColor(if (isOptimal) "#061C17" else "#071426")
            val cAccent = android.graphics.Color.parseColor(
                when {
                    isOptimal -> "#059669"
                    clampedScore >= 50 -> "#0066CC"
                    else -> "#D97706"
                }
            )
            val cRingAccent = android.graphics.Color.parseColor(
                when {
                    isOptimal -> "#34D399"
                    clampedScore >= 50 -> "#38BDF8"
                    else -> "#FBBF24"
                }
            )
            val cAccentTint = android.graphics.Color.parseColor(
                when {
                    isOptimal -> "#ECFDF5"
                    clampedScore >= 50 -> "#EFF6FF"
                    else -> "#FFFBEB"
                }
            )
            val cAccentBorder = android.graphics.Color.parseColor(
                when {
                    isOptimal -> "#A7F3D0"
                    clampedScore >= 50 -> "#BFDBFE"
                    else -> "#FDE68A"
                }
            )
            val adherenceLabel = when {
                isOptimal -> "OPTIMAL"
                clampedScore >= 50 -> "MODERATE"
                else -> "NEEDS FOCUS"
            }

            fun fillPaint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.FILL
            }

            fun strokePaint(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.STROKE
                strokeWidth = width
            }

            fun textPaint(color: Int, size: Float, tf: Typeface, letterSpacing: Float = 0f) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                textSize = size
                typeface = tf
                this.letterSpacing = letterSpacing
            }

            val normalizedRef = if (data.refCode.startsWith("DL-")) data.refCode else "DL-${data.refCode}"

            val doc = PdfDocument()

            // ═══════════════════════════════════════════════════════════════
            // PAGE 1: Inset Dark Folio Masthead, 7-Day Cadence, Executive Summary & Regimen
            // ═══════════════════════════════════════════════════════════════
            val page1 = doc.startPage(PdfDocument.PageInfo.Builder(pageW.toInt(), pageH.toInt(), 1).create())
            val c1 = page1.canvas
            c1.drawColor(cWhite)

            var y = margin

            // Dark Inset Folio Masthead
            val mastheadH = 170f
            val mastheadRect = RectF(margin, y, margin + cw, y + mastheadH)
            c1.drawRoundRect(mastheadRect, 16f, 16f, fillPaint(cMasthead))
            c1.drawRoundRect(mastheadRect, 16f, 16f, strokePaint(android.graphics.Color.argb(30, 255, 255, 255), 0.8f))

            // Top micro-label bar
            c1.drawCircle(margin + 22f, y + 23f, 3.2f, fillPaint(cRingAccent))
            c1.drawText(
                "DAWA LENS  ·  01 / CLINICAL DOSSIER",
                margin + 32f,
                y + 26f,
                textPaint(android.graphics.Color.argb(195, 255, 255, 255), 7.2f, monoRegular, 0.14f),
            )
            val refChipText = "REF · $normalizedRef"
            val refChipPaint = textPaint(android.graphics.Color.argb(235, 255, 255, 255), 7f, monoBold, 0.1f)
            val refChipW = refChipPaint.measureText(refChipText) + 18f
            val refChipRect = RectF(margin + cw - 18f - refChipW, y + 14f, margin + cw - 18f, y + 32f)
            c1.drawRoundRect(refChipRect, 9f, 9f, fillPaint(android.graphics.Color.argb(22, 255, 255, 255)))
            c1.drawRoundRect(refChipRect, 9f, 9f, strokePaint(android.graphics.Color.argb(45, 255, 255, 255), 0.7f))
            c1.drawText(refChipText, refChipRect.left + 9f, refChipRect.centerY() + 2.5f, refChipPaint)

            val datePaint = textPaint(android.graphics.Color.argb(155, 255, 255, 255), 7f, monoRegular, 0.1f)
            val dateStr = data.generatedDate.uppercase(Locale.US)
            c1.drawText(dateStr, refChipRect.left - datePaint.measureText(dateStr) - 10f, y + 26f, datePaint)

            // Masthead divider
            c1.drawLine(margin + 18f, y + 42f, margin + cw - 18f, y + 42f, strokePaint(android.graphics.Color.argb(32, 255, 255, 255), 0.7f))

            // Left title & patient identity
            val titleSans = textPaint(cWhite, 25f, interMedium, -0.03f)
            val titleSerif = textPaint(android.graphics.Color.argb(180, 255, 255, 255), 29f, serifItalic, -0.02f)
            val careWord = "Clinical Care "
            c1.drawText(careWord, margin + 20f, y + 86f, titleSans)
            c1.drawText("Dossier", margin + 20f + titleSans.measureText(careWord), y + 86f, titleSerif)

            c1.drawText(
                truncateToWidth(data.patientName, textPaint(cWhite, 13f, interSemiBold), 330f),
                margin + 20f,
                y + 116f,
                textPaint(cWhite, 13f, interSemiBold),
            )
            c1.drawText(
                "${data.patientGender}  ·  ${data.patientAge}",
                margin + 20f,
                y + 132f,
                textPaint(android.graphics.Color.argb(178, 255, 255, 255), 9.5f, interRegular),
            )
            c1.drawText(
                "WINDOW: ${data.periodLabel.uppercase(Locale.US)}",
                margin + 20f,
                y + 150f,
                textPaint(android.graphics.Color.argb(150, 255, 255, 255), 7.2f, monoRegular, 0.12f),
            )

            // Right Adherence Chrono-Ring
            val divX = margin + cw - 122f
            c1.drawLine(divX, y + 58f, divX, y + mastheadH - 18f, strokePaint(android.graphics.Color.argb(32, 255, 255, 255), 0.7f))
            val ringCx = divX + 61f
            val ringCy = y + 92f
            val ringR = 29f
            val ringBounds = RectF(ringCx - ringR, ringCy - ringR, ringCx + ringR, ringCy + ringR)
            c1.drawCircle(ringCx, ringCy, ringR, strokePaint(android.graphics.Color.argb(32, 255, 255, 255), 4.5f))
            val arcPaint = strokePaint(cRingAccent, 4.5f).apply { strokeCap = Paint.Cap.ROUND }
            c1.drawArc(ringBounds, -90f, 360f * (clampedScore / 100f), false, arcPaint)

            val scoreStr = "$clampedScore%"
            val scorePaint = textPaint(cWhite, 16.5f, interRegular).apply {
                textAlign = Paint.Align.CENTER
                fontFeatureSettings = "tnum"
            }
            c1.drawText(scoreStr, ringCx, ringCy + 5.8f, scorePaint)

            val tierPaint = textPaint(cRingAccent, 6.8f, monoBold, 0.14f)
            val tierW = tierPaint.measureText(adherenceLabel) + 16f
            val tierRect = RectF(ringCx - tierW / 2f, y + 134f, ringCx + tierW / 2f, y + 150f)
            c1.drawRoundRect(tierRect, 8f, 8f, fillPaint(android.graphics.Color.argb(18, 255, 255, 255)))
            c1.drawRoundRect(tierRect, 8f, 8f, strokePaint(android.graphics.Color.argb(42, 255, 255, 255), 0.6f))
            c1.drawText(adherenceLabel, tierRect.left + 8f, tierRect.centerY() + 2.4f, tierPaint)

            y += mastheadH + 16f

            // 01 / 7-Day Adherence Cadence Strip
            val cadenceH = 68f
            val cadenceRect = RectF(margin, y, margin + cw, y + cadenceH)
            c1.drawRoundRect(cadenceRect, 12f, 12f, fillPaint(cPaper))
            c1.drawRoundRect(cadenceRect, 12f, 12f, strokePaint(cBorder, 0.8f))

            c1.drawText(
                "01 / 7-DAY CADENCE",
                margin + 16f,
                y + 26f,
                textPaint(cMuted, 7.2f, monoBold, 0.14f),
            )
            c1.drawText(
                "${data.logsLast7Count} ${if (data.logsLast7Count == 1) "dose" else "doses"} logged (7d)  ·  ${data.totalDoseLogs} total",
                margin + 16f,
                y + 44f,
                textPaint(cInk, 9.8f, interMedium).apply { fontFeatureSettings = "tnum" },
            )

            val days = data.dailyCadence.takeLast(7)
            val tileSize = 25f
            val tileGap = 6f
            val totalTilesW = days.size * tileSize + (days.size - 1).coerceAtLeast(0) * tileGap
            var tileX = margin + cw - 16f - totalTilesW
            days.forEach { d ->
                val dayLabelPaint = textPaint(cMuted, 6.6f, monoRegular, 0.08f).apply { textAlign = Paint.Align.CENTER }
                c1.drawText(d.dayShort.take(2).uppercase(Locale.US), tileX + tileSize / 2f, y + 21f, dayLabelPaint)

                val tileRect = RectF(tileX, y + 26f, tileX + tileSize, y + 26f + tileSize)
                val (bg, bd, fg) = when (d.state) {
                    "taken" -> Triple(android.graphics.Color.parseColor("#059669"), android.graphics.Color.parseColor("#047857"), cWhite)
                    "missed" -> Triple(android.graphics.Color.parseColor("#FEF3C7"), android.graphics.Color.parseColor("#F59E0B"), android.graphics.Color.parseColor("#92400E"))
                    else -> Triple(cWhite, cBorder, cMutedLight)
                }
                c1.drawRoundRect(tileRect, 6.5f, 6.5f, fillPaint(bg))
                c1.drawRoundRect(tileRect, 6.5f, 6.5f, strokePaint(bd, 0.7f))
                val numPaint = textPaint(fg, 8.2f, interSemiBold).apply {
                    textAlign = Paint.Align.CENTER
                    fontFeatureSettings = "tnum"
                }
                c1.drawText(d.dateNum, tileRect.centerX(), tileRect.centerY() + (if (d.state == "taken") 1.5f else 3f), numPaint)
                if (d.state == "taken") {
                    c1.drawCircle(tileRect.centerX(), tileRect.bottom - 4.5f, 1.4f, fillPaint(android.graphics.Color.argb(215, 255, 255, 255)))
                }
                tileX += tileSize + tileGap
            }

            y += cadenceH + 16f

            // 02 —— Executive Assessment
            val cleanSummary = cleanPlainText(data.summary)
            if (cleanSummary.isNotBlank()) {
                val sumPaint = textPaint(cBody, 9.6f, interRegular)
                val sumLines = wrapTextToWidth(cleanSummary, sumPaint, cw - 36f).take(10)
                val sumH = (42f + sumLines.size * 13.8f + 14f).coerceAtLeast(86f)
                val sumRect = RectF(margin, y, margin + cw, y + sumH)
                c1.drawRoundRect(sumRect, 12f, 12f, fillPaint(cPaper))
                c1.drawRoundRect(sumRect, 12f, 12f, strokePaint(cBorder, 0.8f))
                c1.save()
                val clipPath = android.graphics.Path().apply { addRoundRect(sumRect, 12f, 12f, android.graphics.Path.Direction.CW) }
                c1.clipPath(clipPath)
                c1.drawRect(margin, y, margin + 3.2f, y + sumH, fillPaint(cAccent))
                c1.restore()

                c1.drawText("02 —— EXECUTIVE ASSESSMENT", margin + 18f, y + 23f, textPaint(cMuted, 7.2f, monoBold, 0.14f))
                val synthLabel = "AI CLINICAL SYNTHESIS"
                val synthPaint = textPaint(cBody, 6.5f, monoRegular, 0.12f)
                val synthW = synthPaint.measureText(synthLabel) + 14f
                val synthRect = RectF(margin + cw - 16f - synthW, y + 13f, margin + cw - 16f, y + 27f)
                c1.drawRoundRect(synthRect, 7f, 7f, fillPaint(cWhite))
                c1.drawRoundRect(synthRect, 7f, 7f, strokePaint(cBorder, 0.6f))
                c1.drawText(synthLabel, synthRect.left + 7f, synthRect.centerY() + 2.2f, synthPaint)

                var sy = y + 44f
                sumLines.forEach { ln ->
                    c1.drawText(ln, margin + 18f, sy, sumPaint)
                    sy += 13.8f
                }
                y += sumH + 18f
            }

            // 03 —— Medication Regimen
            c1.drawText("03 —— MEDICATION REGIMEN", margin, y + 10f, textPaint(cMuted, 7.2f, monoBold, 0.14f))
            val activeLabel = "${data.medications.size} ACTIVE"
            val activePaint = textPaint(cAccent, 6.8f, monoBold, 0.12f)
            val activeW = activePaint.measureText(activeLabel) + 14f
            val activeRect = RectF(margin + cw - activeW, y - 1f, margin + cw, y + 14f)
            c1.drawRoundRect(activeRect, 7.5f, 7.5f, fillPaint(cAccentTint))
            c1.drawRoundRect(activeRect, 7.5f, 7.5f, strokePaint(cAccentBorder, 0.7f))
            c1.drawText(activeLabel, activeRect.left + 7f, activeRect.centerY() + 2.4f, activePaint)
            y += 20f
            c1.drawLine(margin, y, margin + cw, y, strokePaint(cBorder, 0.8f))
            y += 12f

            val meds = data.medications.take(6)
            if (meds.isEmpty()) {
                val emptyRect = RectF(margin, y, margin + cw, y + 44f)
                c1.drawRoundRect(emptyRect, 10f, 10f, fillPaint(cPaper))
                c1.drawRoundRect(emptyRect, 10f, 10f, strokePaint(cBorder, 0.8f))
                val ep = textPaint(cMuted, 9f, interMedium).apply { textAlign = Paint.Align.CENTER }
                c1.drawText("No active medication logs recorded in the past 7 days.", emptyRect.centerX(), emptyRect.centerY() + 3f, ep)
                y += 56f
            } else {
                val colGap = 10f
                val cardW = (cw - colGap) / 2f
                val cardH = 48f
                meds.forEachIndexed { idx, med ->
                    val col = idx % 2
                    val row = idx / 2
                    val cx = margin + col * (cardW + colGap)
                    val cy = y + row * (cardH + 9f)
                    val rect = RectF(cx, cy, cx + cardW, cy + cardH)
                    c1.drawRoundRect(rect, 9f, 9f, fillPaint(cWhite))
                    c1.drawRoundRect(rect, 9f, 9f, strokePaint(cBorder, 0.8f))

                    val idxStr = String.format(Locale.US, "%02d", idx + 1)
                    c1.drawText(idxStr, cx + 11f, cy + 20f, textPaint(cMutedLight, 7.2f, monoRegular).apply { fontFeatureSettings = "tnum" })

                    val doseText = truncateToWidth(med.dosage.ifBlank { "Standard" }, textPaint(cInk, 7.6f, monoRegular), 78f)
                    val doseP = textPaint(cInk, 7.6f, monoRegular).apply { fontFeatureSettings = "tnum" }
                    val dosePillW = doseP.measureText(doseText) + 14f
                    val doseRect = RectF(rect.right - 10f - dosePillW, cy + 14f, rect.right - 10f, cy + 32f)
                    c1.drawRoundRect(doseRect, 9f, 9f, fillPaint(cPaper))
                    c1.drawRoundRect(doseRect, 9f, 9f, strokePaint(cBorder, 0.6f))
                    c1.drawText(doseText, doseRect.left + 7f, doseRect.centerY() + 2.6f, doseP)

                    val maxTextW = (doseRect.left - (cx + 28f) - 6f).coerceAtLeast(40f)
                    c1.drawText(
                        truncateToWidth(med.name, textPaint(cInk, 9.6f, interSemiBold), maxTextW),
                        cx + 28f,
                        cy + 21f,
                        textPaint(cInk, 9.6f, interSemiBold),
                    )
                    val subMed = buildString {
                        append(med.genericName?.takeIf { it.isNotBlank() } ?: "Prescribed therapy")
                        if (med.count7d > 0) append(" · ${med.count7d}x (7d)")
                    }
                    c1.drawText(
                        truncateToWidth(subMed, textPaint(cMuted, 7.6f, interRegular), maxTextW),
                        cx + 28f,
                        cy + 34f,
                        textPaint(cMuted, 7.6f, interRegular),
                    )
                }
                val rows = (meds.size + 1) / 2
                y += rows * cardH + (rows - 1).coerceAtLeast(0) * 9f + 14f
            }

            // Optional Timing & Dosage Patterns card
            val cleanPatterns = cleanPlainText(data.dosagePatterns)
            if (cleanPatterns.isNotBlank() && y < 712f) {
                val patPaint = textPaint(cBody, 8.9f, interRegular)
                val maxLines = ((772f - y - 36f) / 13f).toInt().coerceIn(2, 9)
                val patLines = wrapTextToWidth(cleanPatterns, patPaint, cw - 28f).take(maxLines)
                val patH = 34f + patLines.size * 13f + 10f
                val patRect = RectF(margin, y, margin + cw, y + patH)
                c1.drawRoundRect(patRect, 10f, 10f, fillPaint(cWhite))
                c1.drawRoundRect(patRect, 10f, 10f, strokePaint(cBorder, 0.8f))
                c1.drawText("TIMING & DOSAGE PATTERNS", margin + 14f, y + 19f, textPaint(cMuted, 6.8f, monoBold, 0.14f))
                var py = y + 35f
                patLines.forEach { ln ->
                    c1.drawText(ln, margin + 14f, py, patPaint)
                    py += 13f
                }
            }

            // Page 1 Running Footer
            c1.drawRect(0f, 796f, pageW, pageH, fillPaint(cPaper))
            c1.drawLine(0f, 796f, pageW, 796f, strokePaint(cBorder, 0.8f))
            c1.drawText("DAWA LENS CLINICAL INTELLIGENCE  ·  CONFIDENTIAL", margin, 822f, textPaint(cMuted, 6.8f, monoRegular, 0.12f))
            c1.drawText("REF: $normalizedRef", pageW / 2f, 822f, textPaint(cMuted, 6.8f, monoRegular, 0.12f).apply { textAlign = Paint.Align.CENTER })
            c1.drawText("PAGE 01 / 02", pageW - margin, 822f, textPaint(cInk, 6.8f, monoBold, 0.12f).apply { textAlign = Paint.Align.RIGHT })

            doc.finishPage(page1)

            // ═══════════════════════════════════════════════════════════════
            // PAGE 2: Outcomes, Clinical Patterns, Priority Action Plan & Compliance Footer
            // ═══════════════════════════════════════════════════════════════
            val page2 = doc.startPage(PdfDocument.PageInfo.Builder(pageW.toInt(), pageH.toInt(), 2).create())
            val c2 = page2.canvas
            c2.drawColor(cWhite)

            var y2 = 36f
            // Compact Running Folio Header
            c2.drawText("02 / OUTCOMES & ACTION PLAN", margin, y2, textPaint(cMuted, 7.2f, monoBold, 0.14f))
            val rightMeta = "${data.patientName.uppercase(Locale.US)}  ·  $normalizedRef  ·  ${data.periodLabel.uppercase(Locale.US)}"
            c2.drawText(
                truncateToWidth(rightMeta, textPaint(cMuted, 6.9f, monoRegular, 0.08f), 320f),
                pageW - margin,
                y2,
                textPaint(cMuted, 6.9f, monoRegular, 0.08f).apply { textAlign = Paint.Align.RIGHT },
            )
            y2 += 12f
            c2.drawLine(margin, y2, margin + cw, y2, strokePaint(cBorder, 0.8f))
            y2 += 20f

            // 04 —— Patient-Reported Outcomes (4-col metric grid)
            c2.drawText("04 —— PATIENT-REPORTED OUTCOMES", margin, y2, textPaint(cMuted, 7.2f, monoBold, 0.14f))
            y2 += 12f

            val statGap = 10f
            val statW = (cw - statGap * 3f) / 4f
            val statH = 82f
            data class StatSpec(val label: String, val value: String, val unit: String, val badge: String, val topColor: Int)
            val stats = listOf(
                StatSpec("AVG MOOD", data.avgMood?.let { String.format(Locale.US, "%.1f", it) } ?: "—", if (data.avgMood != null) "/5" else "", data.moodLabel.uppercase(Locale.US), android.graphics.Color.parseColor("#059669")),
                StatSpec("AVG ENERGY", data.avgEnergy?.let { String.format(Locale.US, "%.1f", it) } ?: "—", if (data.avgEnergy != null) "/5" else "", data.energyLabel.uppercase(Locale.US), android.graphics.Color.parseColor("#D97706")),
                StatSpec("DAYS TRACKED", "${data.daysTracked}", "/7", "CONSISTENCY", android.graphics.Color.parseColor("#0066CC")),
                StatSpec("CHECK-INS", "${data.wellnessEntryCount}", "", "LAST 7 DAYS", cInk),
            )
            stats.forEachIndexed { idx, s ->
                val sx = margin + idx * (statW + statGap)
                val sRect = RectF(sx, y2, sx + statW, y2 + statH)
                c2.drawRoundRect(sRect, 10f, 10f, fillPaint(cPaper))
                c2.drawRoundRect(sRect, 10f, 10f, strokePaint(cBorder, 0.8f))
                c2.save()
                val p = android.graphics.Path().apply { addRoundRect(sRect, 10f, 10f, android.graphics.Path.Direction.CW) }
                c2.clipPath(p)
                c2.drawRect(sx, y2, sx + statW, y2 + 2.5f, fillPaint(s.topColor))
                c2.restore()

                c2.drawText(s.label, sx + 12f, y2 + 20f, textPaint(cMuted, 6.7f, monoBold, 0.12f))
                val valP = textPaint(cInk, 21f, interLight).apply { fontFeatureSettings = "tnum" }
                c2.drawText(s.value, sx + 12f, y2 + 48f, valP)
                if (s.unit.isNotBlank()) {
                    c2.drawText(s.unit, sx + 14f + valP.measureText(s.value), y2 + 48f, textPaint(cMutedLight, 8.8f, interMedium))
                }
                val bp = textPaint(cBody, 6.3f, monoBold, 0.1f)
                val bw = bp.measureText(s.badge) + 12f
                val bRect = RectF(sx + 12f, y2 + 57f, (sx + 12f + bw).coerceAtMost(sRect.right - 8f), y2 + 71f)
                c2.drawRoundRect(bRect, 7f, 7f, fillPaint(cWhite))
                c2.drawRoundRect(bRect, 7f, 7f, strokePaint(cBorder, 0.6f))
                c2.drawText(s.badge, bRect.left + 6f, bRect.centerY() + 2.2f, bp)
            }
            y2 += statH + 16f

            // Primary Symptom Frequency & Lifestyle Analysis Split
            val cleanLifestyle = cleanPlainText(data.lifestyleAnalysis)
            val hasSymptoms = data.topSymptoms.isNotEmpty()
            val hasLifestyle = cleanLifestyle.isNotBlank()
            if (hasSymptoms || hasLifestyle) {
                val lifePaint = textPaint(cBody, 8.8f, interRegular)
                val splitGap = 12f
                val halfW = (cw - splitGap) / 2f
                val lifeMaxW = if (hasSymptoms) halfW - 26f else cw - 26f
                val lifeLines = if (hasLifestyle) wrapTextToWidth(cleanLifestyle, lifePaint, lifeMaxW).take(6) else emptyList()
                val symRows = if (hasSymptoms) ((data.topSymptoms.take(6).size + 1) / 2) else 0
                val splitH = maxOf(
                    if (hasSymptoms) 38f + symRows * 22f + 12f else 0f,
                    if (hasLifestyle) 34f + lifeLines.size * 12.8f + 14f else 0f,
                ).coerceAtLeast(80f)

                if (hasSymptoms) {
                    val symW = if (hasLifestyle) halfW else cw
                    val symRect = RectF(margin, y2, margin + symW, y2 + splitH)
                    c2.drawRoundRect(symRect, 10f, 10f, fillPaint(cWhite))
                    c2.drawRoundRect(symRect, 10f, 10f, strokePaint(cBorder, 0.8f))
                    c2.drawText("PRIMARY SYMPTOM FREQUENCY", margin + 13f, y2 + 20f, textPaint(cMuted, 6.8f, monoBold, 0.14f))

                    var chipX = margin + 13f
                    var chipY = y2 + 32f
                    data.topSymptoms.take(6).forEach { (sym, cnt) ->
                        val chipLabel = "$sym  ${cnt}x"
                        val cp = textPaint(cInk, 8f, interMedium).apply { fontFeatureSettings = "tnum" }
                        val chipW = cp.measureText(chipLabel) + 16f
                        if (chipX + chipW > symRect.right - 12f) {
                            chipX = margin + 13f
                            chipY += 23f
                        }
                        if (chipY + 18f <= symRect.bottom - 6f) {
                            val cr = RectF(chipX, chipY, chipX + chipW, chipY + 18f)
                            c2.drawRoundRect(cr, 9f, 9f, fillPaint(cPaper))
                            c2.drawRoundRect(cr, 9f, 9f, strokePaint(cBorder, 0.6f))
                            c2.drawText(chipLabel, cr.left + 8f, cr.centerY() + 2.8f, cp)
                            chipX += chipW + 6f
                        }
                    }
                }

                if (hasLifestyle) {
                    val lx = if (hasSymptoms) margin + halfW + splitGap else margin
                    val lw = if (hasSymptoms) halfW else cw
                    val lifeRect = RectF(lx, y2, lx + lw, y2 + splitH)
                    c2.drawRoundRect(lifeRect, 10f, 10f, fillPaint(cWhite))
                    c2.drawRoundRect(lifeRect, 10f, 10f, strokePaint(cBorder, 0.8f))
                    c2.drawText("LIFESTYLE & ENVIRONMENT", lx + 13f, y2 + 20f, textPaint(cMuted, 6.8f, monoBold, 0.14f))
                    var ly = y2 + 36f
                    lifeLines.forEach { ln ->
                        c2.drawText(ln, lx + 13f, ly, lifePaint)
                        ly += 12.8f
                    }
                }
                y2 += splitH + 18f
            }

            // 05 —— Observed Clinical Patterns
            val cleanInsights = data.insights.map { cleanPlainText(it) }.filter { it.isNotBlank() }.take(4)
            if (cleanInsights.isNotEmpty() && y2 < 610f) {
                c2.drawText("05 —— OBSERVED CLINICAL PATTERNS", margin, y2 + 4f, textPaint(cMuted, 7.2f, monoBold, 0.14f))
                y2 += 12f
                c2.drawLine(margin, y2, margin + cw, y2, strokePaint(cBorder, 0.8f))
                y2 += 12f

                val pGap = 10f
                val pW = (cw - pGap) / 2f
                val ip = textPaint(cBody, 8.6f, interRegular)
                var rowIdx = 0
                while (rowIdx < cleanInsights.size) {
                    val leftLines = wrapTextToWidth(cleanInsights[rowIdx], ip, pW - 44f).take(5)
                    val rightLines = cleanInsights.getOrNull(rowIdx + 1)?.let { wrapTextToWidth(it, ip, pW - 44f).take(5) }.orEmpty()
                    val rowH = (maxOf(leftLines.size, rightLines.size) * 12.5f + 24f).coerceAtLeast(52f)
                    if (y2 + rowH > 670f) break

                    listOfNotNull(
                        rowIdx to leftLines,
                        if (rowIdx + 1 < cleanInsights.size) (rowIdx + 1) to rightLines else null,
                    ).forEachIndexed { col, (itemIdx, lines) ->
                        val px = margin + col * (pW + pGap)
                        val pRect = RectF(px, y2, px + pW, y2 + rowH)
                        c2.drawRoundRect(pRect, 9f, 9f, fillPaint(cPaper))
                        c2.drawRoundRect(pRect, 9f, 9f, strokePaint(cBorder, 0.8f))

                        val idxBadge = RectF(px + 10f, y2 + 11f, px + 28f, y2 + 25f)
                        c2.drawRoundRect(idxBadge, 4f, 4f, fillPaint(cWhite))
                        c2.drawRoundRect(idxBadge, 4f, 4f, strokePaint(cBorder, 0.6f))
                        c2.drawText(
                            String.format(Locale.US, "%02d", itemIdx + 1),
                            idxBadge.centerX(),
                            idxBadge.centerY() + 2.5f,
                            textPaint(cInk, 6.8f, monoBold).apply { textAlign = Paint.Align.CENTER; fontFeatureSettings = "tnum" },
                        )

                        var ty = y2 + 21f
                        lines.forEach { ln ->
                            c2.drawText(ln, px + 36f, ty, ip)
                            ty += 12.5f
                        }
                    }
                    y2 += rowH + 10f
                    rowIdx += 2
                }
                y2 += 8f
            }

            // 06 —— Priority Clinical Action Plan
            val cleanActions = data.actionItems.map { cleanPlainText(it) }.filter { it.isNotBlank() }.take(3)
            if (cleanActions.isNotEmpty() && y2 < 680f) {
                val ap = textPaint(cInk, 9.2f, interMedium)
                val wrappedActions = cleanActions.map { wrapTextToWidth(it, ap, cw - 54f).take(3) }
                val contentH = wrappedActions.sumOf { (it.size * 13.2 + 10.0) }.toFloat()
                val actH = (38f + contentH + 10f).coerceAtMost(742f - y2)
                val actRect = RectF(margin, y2, margin + cw, y2 + actH)
                c2.drawRoundRect(actRect, 12f, 12f, fillPaint(android.graphics.Color.parseColor("#FAF7F0")))
                c2.drawRoundRect(actRect, 12f, 12f, strokePaint(android.graphics.Color.parseColor("#E7D7B1"), 0.9f))
                c2.save()
                val clipP = android.graphics.Path().apply { addRoundRect(actRect, 12f, 12f, android.graphics.Path.Direction.CW) }
                c2.clipPath(clipP)
                c2.drawRect(margin, y2, margin + 3.2f, y2 + actH, fillPaint(android.graphics.Color.parseColor("#D97706")))
                c2.restore()

                c2.drawText(
                    "06 —— PRIORITY CLINICAL ACTION PLAN",
                    margin + 18f,
                    y2 + 23f,
                    textPaint(android.graphics.Color.parseColor("#92400E"), 7.2f, monoBold, 0.14f),
                )
                var ay = y2 + 44f
                wrappedActions.forEachIndexed { idx, lines ->
                    if (ay + 8f <= actRect.bottom - 10f) {
                        c2.drawCircle(margin + 27f, ay - 3f, 8.5f, fillPaint(cInk))
                        c2.drawText(
                            String.format(Locale.US, "%02d", idx + 1),
                            margin + 27f,
                            ay - 0.5f,
                            textPaint(cWhite, 6.8f, monoBold).apply { textAlign = Paint.Align.CENTER; fontFeatureSettings = "tnum" },
                        )
                        lines.forEach { ln ->
                            c2.drawText(ln, margin + 43f, ay, ap)
                            ay += 13.2f
                        }
                        ay += 9f
                    }
                }
            }

            // Page 2 Compliance & Confidentiality Footer
            val footerTop = 752f
            c2.drawRect(0f, footerTop, pageW, pageH, fillPaint(cPaper))
            c2.drawLine(0f, footerTop, pageW, footerTop, strokePaint(cBorder, 0.8f))

            val confLabel = "CONFIDENTIAL PATIENT SUMMARY"
            val confP = textPaint(cInk, 6.6f, monoBold, 0.12f)
            val confW = confP.measureText(confLabel) + 22f
            val confRect = RectF(margin, footerTop + 14f, margin + confW, footerTop + 31f)
            c2.drawRoundRect(confRect, 8.5f, 8.5f, fillPaint(cWhite))
            c2.drawRoundRect(confRect, 8.5f, 8.5f, strokePaint(cBorder, 0.7f))
            c2.drawCircle(confRect.left + 9f, confRect.centerY(), 2.6f, fillPaint(android.graphics.Color.parseColor("#059669")))
            c2.drawText(confLabel, confRect.left + 15f, confRect.centerY() + 2.2f, confP)

            c2.drawText(
                "DAWA LENS  ·  CLINICAL INTELLIGENCE",
                pageW - margin,
                footerTop + 25f,
                textPaint(cMuted, 6.6f, monoRegular, 0.14f).apply { textAlign = Paint.Align.RIGHT },
            )

            val discPaint = textPaint(cMuted, 7.6f, interRegular)
            val discText = "Generated by the Dawa Lens AI clinical engine from self-reported dosage logs and patient-reported wellness entries. Always consult a licensed healthcare provider before adjusting any prescribed medication regimen."
            var dy = footerTop + 47f
            wrapTextToWidth(discText, discPaint, cw).take(2).forEach { ln ->
                c2.drawText(ln, margin, dy, discPaint)
                dy += 10.5f
            }

            c2.drawLine(margin, 808f, pageW - margin, 808f, strokePaint(cBorder, 0.7f))
            c2.drawText("DAWA LENS  ·  REF: $normalizedRef", margin, 825f, textPaint(cMuted, 6.8f, monoRegular, 0.12f))
            c2.drawText("PAGE 02 / 02", pageW - margin, 825f, textPaint(cInk, 6.8f, monoBold, 0.12f).apply { textAlign = Paint.Align.RIGHT })

            doc.finishPage(page2)

            val outDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val outFile = File(outDir, "${fileNamePrefix}_${System.currentTimeMillis()}.pdf")
            FileOutputStream(outFile).use { doc.writeTo(it) }
            doc.close()

            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        }.getOrNull()
    }

    private fun cleanPlainText(input: String?): String {
        if (input.isNullOrBlank()) return ""
        return input
            .replace("\\n", " ")
            .replace(Regex("[*_`#]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun truncateToWidth(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        var end = text.length
        while (end > 0 && paint.measureText(text.substring(0, end) + ellipsis) > maxWidth) {
            end--
        }
        return text.substring(0, end).trimEnd() + ellipsis
    }

    private fun wrapTextToWidth(text: String, paint: Paint, maxWidth: Float): List<String> {
        if (text.isBlank()) return emptyList()
        val words = text.split(Regex("\\s+"))
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = StringBuilder(candidate)
            } else {
                if (current.isNotEmpty()) lines.add(current.toString())
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        return lines
    }

    suspend fun generateAndShareCareReport(
        title: String,
        patientLabel: String,
        summaryLines: List<String>,
        fileNamePrefix: String = "DawaLens_CareReport",
    ): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            var page = doc.startPage(pageInfo)
            var canvas = page.canvas

            val titlePaint = Paint().apply { textSize = 18f; isFakeBoldText = true; isAntiAlias = true }
            val subPaint = Paint().apply { textSize = 11f; isAntiAlias = true; color = android.graphics.Color.DKGRAY }
            val bodyPaint = Paint().apply { textSize = 11f; isAntiAlias = true; color = android.graphics.Color.BLACK }

            var y = 52f
            canvas.drawText(title, 40f, y, titlePaint)
            y += 22f
            canvas.drawText("Patient: $patientLabel", 40f, y, subPaint)
            y += 18f
            canvas.drawLine(40f, y, 555f, y, subPaint)
            y += 24f

            var pageNumber = 1
            for (line in summaryLines) {
                val wrapped = wrapLine(line, 78)
                for (chunk in wrapped) {
                    if (y > 790f) {
                        doc.finishPage(page)
                        pageNumber++
                        page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
                        canvas = page.canvas
                        y = 52f
                    }
                    canvas.drawText(chunk, 40f, y, bodyPaint)
                    y += 16f
                }
                y += 4f
            }
            doc.finishPage(page)

            val outDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val outFile = File(outDir, "${fileNamePrefix}_${System.currentTimeMillis()}.pdf")
            FileOutputStream(outFile).use { doc.writeTo(it) }
            doc.close()

            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        }.getOrNull()
    }

    private fun wrapLine(text: String, maxChars: Int): List<String> {
        if (text.length <= maxChars) return listOf(text)
        val out = mutableListOf<String>()
        var idx = 0
        while (idx < text.length) {
            val end = (idx + maxChars).coerceAtMost(text.length)
            out.add(text.substring(idx, end))
            idx = end
        }
        return out
    }
}

sealed interface AppUpdateProgress {
    data class Downloading(val percent: Int) : AppUpdateProgress
    data class ReadyToInstall(val uri: Uri) : AppUpdateProgress
    data class Error(val message: String) : AppUpdateProgress
}

@Singleton
class NativeAppUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
) {
    private val allowedHosts = setOf(
        "github.com",
        "api.github.com",
        "objects.githubusercontent.com",
        "raw.githubusercontent.com",
        "release-assets.githubusercontent.com",
    )

    fun primaryAbi(): String =
        if (Build.SUPPORTED_ABIS.isNotEmpty()) Build.SUPPORTED_ABIS[0] else "arm64-v8a"

    private fun isAllowedHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val lower = host.lowercase(Locale.ROOT)
        if (lower.endsWith(".githubusercontent.com") || lower == "githubusercontent.com") return true
        if (lower == "github-cloud.s3.amazonaws.com" ||
            (lower.startsWith("github-production-release-asset-") && lower.endsWith(".s3.amazonaws.com"))
        ) return true
        return allowedHosts.contains(lower)
    }

    suspend fun fetchLatestRelease(): GitHubReleaseResponse? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(BuildConfig.GITHUB_RELEASES_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "DawaLens-AndroidNative")
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string() ?: return@runCatching null
                json.decodeFromString<GitHubReleaseResponse>(body)
            }
        }.getOrNull()
    }

    /**
     * Resolves SHA-256 checksum for a release APK asset via:
     * 1. GitHub native `asset.digest` (`sha256:...`)
     * 2. Sibling checksum asset (`<apk>.sha256`, `SHA256SUMS.txt`, or `checksums.txt`)
     * 3. Release notes body text
     */
    suspend fun resolveAssetSha256(
        release: GitHubReleaseResponse,
        apkAsset: com.dawainnovation.lens.core.network.GitHubReleaseAsset,
    ): String? = withContext(Dispatchers.IO) {
        val rawDigest = apkAsset.digest?.trim()
        if (!rawDigest.isNullOrEmpty() && rawDigest.lowercase(Locale.ROOT).startsWith("sha256:")) {
            val hex = rawDigest.substring(7).trim()
            if (hex.length == 64) return@withContext hex
        }

        val checksumAsset = release.assets.firstOrNull { a ->
            a.name.equals("${apkAsset.name}.sha256", ignoreCase = true) ||
                a.name.equals("SHA256SUMS.txt", ignoreCase = true) ||
                a.name.equals("checksums.txt", ignoreCase = true)
        }
        if (checksumAsset != null && checksumAsset.browser_download_url.isNotBlank()) {
            val fromAsset = runCatching {
                val req = Request.Builder()
                    .url(checksumAsset.browser_download_url)
                    .header("User-Agent", "DawaLens-AndroidNative")
                    .build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val text = resp.body?.string().orEmpty()
                    val lines = text.lines().filter { it.isNotBlank() }
                    for (line in lines) {
                        if (line.contains(apkAsset.name, ignoreCase = true) || lines.size == 1) {
                            val match = Regex("\\b([a-fA-F0-9]{64})\\b").find(line)
                            if (match != null) return@use match.groupValues[1]
                        }
                    }
                    null
                }
            }.getOrNull()
            if (!fromAsset.isNullOrBlank()) return@withContext fromAsset
        }

        if (release.body.isNotBlank()) {
            val escaped = Regex.escape(apkAsset.name)
            val bodyMatch = Regex("([a-fA-F0-9]{64})\\s+\\*?$escaped").find(release.body)
                ?: Regex("$escaped[^a-fA-F0-9\\n]*([a-fA-F0-9]{64})").find(release.body)
            if (bodyMatch != null) return@withContext bodyMatch.groupValues[1]
        }

        null
    }

    fun isNewerVersion(remote: String, local: String = BuildConfig.VERSION_NAME): Boolean {
        val rParts = remote.replace(Regex("^[^\\d]+"), "").split(".", "-").mapNotNull { it.toIntOrNull() }
        val lParts = local.replace(Regex("^[^\\d]+"), "").split(".", "-").mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    fun downloadApk(downloadUrl: String, expectedSha256: String? = null): Flow<AppUpdateProgress> = flow {
        var currentUrl = downloadUrl.trim()
        val initialUri = URI(currentUrl)
        if (!initialUri.scheme.equals("https", ignoreCase = true) || !isAllowedHost(initialUri.host)) {
            emit(AppUpdateProgress.Error("Untrusted release download URL."))
            return@flow
        }

        var conn: HttpURLConnection? = null
        var redirects = 0
        while (redirects < 5) {
            val url = URL(currentUrl)
            conn = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("Accept", "application/vnd.android.package-archive, application/octet-stream")
                setRequestProperty("User-Agent", "DawaLens-AppUpdater")
                connect()
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 307, 308)) {
                val loc = conn.getHeaderField("Location") ?: break
                val nextUri = URI(currentUrl).resolve(loc)
                if (!nextUri.scheme.equals("https", ignoreCase = true) || !isAllowedHost(nextUri.host)) {
                    emit(AppUpdateProgress.Error("Blocked untrusted redirect host: ${nextUri.host}"))
                    return@flow
                }
                currentUrl = nextUri.toString()
                redirects++
            } else {
                break
            }
        }

        val activeConn = conn ?: run {
            emit(AppUpdateProgress.Error("Failed to connect to release server"))
            return@flow
        }
        val totalBytes = activeConn.contentLengthLong
        val outFile = File(context.cacheDir, "update_${System.currentTimeMillis()}.apk")
        val digest = MessageDigest.getInstance("SHA-256")

        activeConn.inputStream.use { input ->
            FileOutputStream(outFile).use { output ->
                val buf = ByteArray(16 * 1024)
                var downloaded = 0L
                var lastPct = -1
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    output.write(buf, 0, read)
                    digest.update(buf, 0, read)
                    downloaded += read
                    if (downloaded > 150L * 1024L * 1024L) {
                        outFile.delete()
                        emit(AppUpdateProgress.Error("APK exceeds maximum allowed size"))
                        return@flow
                    }
                    if (totalBytes > 0) {
                        val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                        if (pct != lastPct) {
                            lastPct = pct
                            emit(AppUpdateProgress.Downloading(pct))
                        }
                    }
                }
            }
        }

        if (!expectedSha256.isNullOrBlank()) {
            val actualHex = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actualHex.equals(expectedSha256.trim(), ignoreCase = true)) {
                outFile.delete()
                emit(AppUpdateProgress.Error("APK SHA-256 verification failed"))
                return@flow
            }
        }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        emit(AppUpdateProgress.ReadyToInstall(uri))
    }.flowOn(Dispatchers.IO)

    fun launchInstaller(apkUri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
        }
        runCatching { context.startActivity(intent) }
    }
}
