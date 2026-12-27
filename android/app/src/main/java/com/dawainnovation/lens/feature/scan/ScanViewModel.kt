package com.dawainnovation.lens.feature.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.data.model.Reminder
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.ml.EastAfricanDosageParser
import com.dawainnovation.lens.core.ml.EdgeHtrEngine
import com.dawainnovation.lens.core.ml.EdgeHtrResult
import com.dawainnovation.lens.core.ml.Gs1BarcodeParser
import com.dawainnovation.lens.core.ml.Gs1PackData
import com.dawainnovation.lens.core.ml.ParsedScheduleHint
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.dawainnovation.lens.core.network.DawaApiService
import com.dawainnovation.lens.core.network.PillIdRequest
import com.dawainnovation.lens.core.ota.RemoteConfigStore
import com.dawainnovation.lens.core.search.NativeSearchEngine
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.HttpException
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.Period
import java.util.Calendar
import java.util.Locale
import javax.inject.Inject
import kotlin.math.max

data class ScanMatchItem(
    val name: String,
    val genericName: String = "",
    val dosage: String = "",
    val confidence: Double = 0.85,
    val indications: String = "",
    val description: String = "",
    val boxedWarning: String? = null,
    val ndcValidated: Boolean = false,
    val deaSchedule: String? = null,
    val unverifiedNotice: String? = null,
    val storageWarning: String? = null,
    val warnings: List<String> = emptyList(),
    val rxcui: String? = null,
    val expiryDate: String? = null,
    val batchNumber: String? = null,
    val gtin: String? = null,
    val source: String = "ML Kit + Rust Engine",
    val scheduleHint: ParsedScheduleHint? = null,
)

data class ScanUiState(
    val capturedBitmap: Bitmap? = null,
    val loading: Boolean = false,
    val ocrRawText: String = "",
    val summary: String = "",
    val matches: List<ScanMatchItem> = emptyList(),
    val errorMessage: String? = null,
    val errorCode: String? = null,
    val savedMedicineName: String? = null,
    val savedMedicineNames: Set<String> = emptySet(),
    val showSavedToast: Boolean = false,
    val edgeHtrResult: EdgeHtrResult? = null,
    val gs1PackInfo: Gs1PackData? = null,
)

@HiltViewModel
class ScanViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val repository: DawaRepository,
    private val searchEngine: NativeSearchEngine,
    private val edgeHtrEngine: EdgeHtrEngine,
    private val apiService: DawaApiService,
    private val remoteConfigStore: RemoteConfigStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScanUiState())
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()
    val scopedReminders: StateFlow<List<Reminder>> = repository.scopedReminders

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val barcodeScanner by lazy {
        val opts = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_DATA_MATRIX,
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_QR_CODE,
            )
            .build()
        BarcodeScanning.getClient(opts)
    }

    fun preloadEdgeHtr() {
        if (!remoteConfigStore.current.features.edgeHtrEnabled) return
        viewModelScope.launch {
            edgeHtrEngine.preload()
        }
    }

    fun analyzeBitmap(bitmap: Bitmap) {
        _uiState.value = ScanUiState(capturedBitmap = bitmap, loading = true)
        viewModelScope.launch {
            processBitmapInternal(bitmap)
        }
    }

    fun analyzeUri(uri: Uri, onReady: () -> Unit) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                runCatching {
                    // 1. Probe dimensions only (zero pixel allocation) and compute power-of-2 inSampleSize <= 1600px
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    appContext.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, bounds)
                    }
                    var sample = 1
                    val maxDim = max(bounds.outWidth, bounds.outHeight)
                    while (maxDim / sample > 1600) {
                        sample *= 2
                    }
                    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                    val decoded = appContext.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, opts)
                    } ?: return@runCatching null

                    // 2. Apply EXIF orientation rotation so portrait gallery photos aren't fed sideways to OCR/HTR
                    val rotationDeg = runCatching {
                        appContext.contentResolver.openInputStream(uri)?.use { stream ->
                            val exif = android.media.ExifInterface(stream)
                            when (exif.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)) {
                                android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                                android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                                android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                                else -> 0f
                            }
                        } ?: 0f
                    }.getOrDefault(0f)

                    if (rotationDeg != 0f) {
                        val m = android.graphics.Matrix().apply { postRotate(rotationDeg) }
                        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
                        if (rotated !== decoded) decoded.recycle()
                        rotated
                    } else {
                        decoded
                    }
                }.getOrNull()
            } ?: return@launch
            _uiState.value = ScanUiState(capturedBitmap = bmp, loading = true)
            onReady()
            processBitmapInternal(bmp)
        }
    }

    private fun resolveActivePatientAge(): String? {
        val activePatientId = repository.prefsFlow.value.selectedPatientId
        if (!activePatientId.isNullOrBlank()) {
            val age = repository.patients.value.find { it.id == activePatientId }?.age
            if (age != null && age > 0) return age.toString()
        }
        val dobRaw = repository.userProfile.value?.dateOfBirth?.trim().orEmpty()
        if (dobRaw.length >= 10) {
            return runCatching {
                val years = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val dob = LocalDate.parse(dobRaw.take(10))
                    Period.between(dob, LocalDate.now()).years
                } else {
                    val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dobRaw.take(10))
                        ?: return@runCatching null
                    val dobCal = Calendar.getInstance().apply { time = parsed }
                    val nowCal = Calendar.getInstance()
                    var y = nowCal.get(Calendar.YEAR) - dobCal.get(Calendar.YEAR)
                    if (nowCal.get(Calendar.DAY_OF_YEAR) < dobCal.get(Calendar.DAY_OF_YEAR)) y--
                    y
                }
                if (years in 1..120) years.toString() else null
            }.getOrNull()
        }
        return null
    }

    private fun isTransientScanError(t: Throwable): Boolean {
        return when (t) {
            is IOException -> true
            is HttpException -> t.code() == 408 || t.code() >= 500
            else -> false
        }
    }

    private fun describeScanError(t: Throwable): Pair<String, String?> {
        if (t is HttpException) {
            return when (t.code()) {
                429 -> "AI rate limit reached. Please wait a moment and try again." to "RATE_LIMITED"
                408 -> "The scan server took too long to respond while waking up. Please try again in a moment." to "TIMEOUT"
                401 -> "Session expired or authentication failed. Please sign in again." to "AUTH_REQUIRED"
                in 500..599 -> "The scan service is temporarily unavailable. Please try again shortly." to "SERVER_ERROR"
                else -> "Failed to identify medication accurately. Please try a manual search or rescan." to null
            }
        }
        if (t is IOException) {
            return "Cannot reach the Dawa Lens server. Check your internet connection or hold label text steady for offline OCR." to "NETWORK_ERROR"
        }
        return (t.message ?: "An unknown error occurred during scan processing.") to null
    }

    private suspend fun processBitmapInternal(bitmap: Bitmap) {
        val features = remoteConfigStore.current.features
        val emluSnapThreshold = remoteConfigStore.current.tunables.emluSnapThreshold
        val mlImage = InputImage.fromBitmap(bitmap, 0)

        // 1. On-device ML Kit Barcode/GS1 DataMatrix scan (non-fatal)
        val gs1PackInfo: Gs1PackData? = runCatching {
            val barcodes = barcodeScanner.process(mlImage).await()
            barcodes.firstNotNullOfOrNull { bc ->
                Gs1BarcodeParser.parse(bc.rawValue)
            }
        }.getOrNull()

        // 2. On-device ML Kit OCR FIRST so we can crop individual text lines for Edge HTR
        val visionText = runCatching {
            recognizer.process(mlImage).await()
        }.getOrNull()
        val mlKitText = visionText?.text.orEmpty().trim()

        // 3. Custom on-device INT8 Edge HTR on ML Kit Text.Line crops (max 6 lines), falling back
        // to full-frame only when no usable line bounding boxes are returned.
        val edgeResult: EdgeHtrResult? = if (features.edgeHtrEnabled) {
            val lineBoxes = visionText?.textBlocks
                ?.flatMap { it.lines }
                ?.mapNotNull { it.boundingBox }
                ?.filter { it.width() >= 24 && it.height() >= 12 }
                ?.sortedBy { it.top }
                ?.take(6)
                .orEmpty()

            if (lineBoxes.isNotEmpty()) {
                var best: EdgeHtrResult? = null
                for (box in lineBoxes) {
                    val padX = (box.width() * 0.08f).toInt().coerceAtLeast(4)
                    val padY = (box.height() * 0.08f).toInt().coerceAtLeast(4)
                    val left = (box.left - padX).coerceAtLeast(0)
                    val top = (box.top - padY).coerceAtLeast(0)
                    val right = (box.right + padX).coerceAtMost(bitmap.width)
                    val bottom = (box.bottom + padY).coerceAtMost(bitmap.height)
                    val cropW = right - left
                    val cropH = bottom - top
                    if (cropW < 16 || cropH < 10) continue

                    val crop = runCatching { Bitmap.createBitmap(bitmap, left, top, cropW, cropH) }.getOrNull() ?: continue
                    try {
                        val candidate = runCatching { edgeHtrEngine.recognize(crop) }.getOrNull()
                        if (candidate != null) {
                            val candRank = (if (candidate.matchedDrug != null) 10.0 else 0.0) +
                                (if (!candidate.parsedSchedule.confirmationPrompt.isNullOrBlank()) 2.0 else 0.0) +
                                candidate.matchScore + candidate.confidence * 0.2
                            val bestRank = if (best == null) -1.0 else (
                                (if (best!!.matchedDrug != null) 10.0 else 0.0) +
                                    (if (!best!!.parsedSchedule.confirmationPrompt.isNullOrBlank()) 2.0 else 0.0) +
                                    best!!.matchScore + best!!.confidence * 0.2
                                )
                            if (candRank > bestRank) best = candidate
                        }
                    } finally {
                        if (crop !== bitmap) crop.recycle()
                    }
                }
                best
            } else {
                runCatching { edgeHtrEngine.recognize(bitmap) }.getOrNull()
            }
        } else {
            null
        }

        // Lead with Edge HTR output if it snapped an EMLU drug or parsed East African shorthand
        val hasStrongEdgeSignal = edgeResult != null && (
            (edgeResult.matchedDrug != null && edgeResult.matchScore >= emluSnapThreshold) ||
                !edgeResult.parsedSchedule.confirmationPrompt.isNullOrBlank()
            )
        val ocrText = when {
            edgeResult != null && hasStrongEdgeSignal -> {
                val resolved = edgeResult.resolvedText
                if (mlKitText.isNotBlank() && !mlKitText.equals(resolved, ignoreCase = true)) {
                    "$resolved\n$mlKitText"
                } else {
                    resolved
                }
            }
            mlKitText.isNotBlank() -> mlKitText
            else -> edgeResult?.resolvedText.orEmpty()
        }.trim()

        // 3. Local Rust JNI Jaro-Winkler fuzzy search over Edge HTR + OCR tokens (< 1ms offline)
        val localMatches = extractOfflineMatches(ocrText, edgeResult)

        // 3. Compress JPEG max 800px @ 75% and strip data URL prefix (raw Base64 per pillIdService.ts)
        val cleanBase64 = withContext(Dispatchers.Default) {
            encodeDownscaledJpegBase64(bitmap, maxSide = 800, quality = 75)
        }

        val patientAge = resolveActivePatientAge()
        var cloudMatches = emptyList<ScanMatchItem>()
        var cloudSummary = ""
        var apiFailure: Pair<String, String?>? = null

        if (features.cloudVisionFallbackEnabled && repository.isOnline.value && (cleanBase64.length > 50 || ocrText.isNotBlank())) {
            val request = PillIdRequest(
                image = cleanBase64,
                patientAge = patientAge,
                ocrText = ocrText,
            )
            val attempt = runCatching { apiService.identifyPill(request) }
                .recoverCatching { firstErr ->
                    if (isTransientScanError(firstErr)) {
                        apiService.identifyPill(request)
                    } else {
                        throw firstErr
                    }
                }

            attempt.onSuccess { resp ->
                val parsed = parseCloudResponse(resp)
                cloudMatches = parsed.first
                cloudSummary = parsed.second
                val errObj = resp["error"] as? JsonObject
                if (cloudMatches.isEmpty() && errObj != null) {
                    val code = errObj["code"]?.jsonPrimitive?.content
                    val msg = errObj["message"]?.jsonPrimitive?.content
                    if (!msg.isNullOrBlank()) {
                        apiFailure = msg to code
                    }
                }
            }.onFailure { err ->
                apiFailure = describeScanError(err)
            }
        }

        val finalMatches = (cloudMatches + localMatches)
            .distinctBy { it.name.lowercase() }
            .sortedByDescending { it.confidence }
            .map { m ->
                if (gs1PackInfo != null) {
                    m.copy(
                        expiryDate = m.expiryDate ?: gs1PackInfo.expiryDate,
                        batchNumber = m.batchNumber ?: gs1PackInfo.batchNumber,
                        gtin = m.gtin ?: gs1PackInfo.gtin,
                    )
                } else m
            }

        val resolvedError: Pair<String, String?>? = when {
            finalMatches.isNotEmpty() || gs1PackInfo != null -> null
            apiFailure != null -> apiFailure
            else -> "No medication label, barcode, or imprint detected. Position the blister strip or DataMatrix code under bright light and rescan." to "NO_INPUT_DETECTED"
        }

        val parsedHintNote = localMatches.firstOrNull { !it.scheduleHint?.confirmationPrompt.isNullOrBlank() }
            ?.scheduleHint?.confirmationPrompt
        _uiState.update {
            it.copy(
                loading = false,
                ocrRawText = ocrText,
                edgeHtrResult = edgeResult,
                gs1PackInfo = gs1PackInfo,
                summary = cloudSummary.ifBlank {
                    if (finalMatches.isNotEmpty() && cloudMatches.isEmpty()) {
                        val engineDesc = if (edgeResult?.matchedDrug != null && edgeResult.matchScore >= emluSnapThreshold) {
                            "Identified offline via **on-device INT8 Edge HTR (ONNX)** and the **Dawa Lens Rust EMLU Formulary**."
                        } else {
                            "Identified offline via **on-device ML Kit OCR** and the **Dawa Lens Rust Clinical Formulary**."
                        }
                        if (!parsedHintNote.isNullOrBlank()) {
                            "$engineDesc Parsed shorthand: \"$parsedHintNote\" — verify against your prescription before saving."
                        } else {
                            engineDesc
                        }
                    } else {
                        ""
                    }
                },
                matches = finalMatches,
                errorMessage = resolvedError?.first,
                errorCode = resolvedError?.second,
            )
        }
    }

    private suspend fun extractOfflineMatches(
        ocrText: String,
        edgeResult: EdgeHtrResult? = null,
    ): List<ScanMatchItem> {
        val scheduleHint = EastAfricanDosageParser.parse(ocrText)
        val effectiveHint = scheduleHint.takeIf { !it.confirmationPrompt.isNullOrBlank() }
        val dosageRegex = Regex(
            """\b(\d+(?:\.\d+)?\s*(?:mg|mcg|g|ml|iu)(?:/\d+(?:\.\d+)?\s*(?:mg|ml))?)\b""",
            RegexOption.IGNORE_CASE,
        )
        val detectedDosage = dosageRegex.find(ocrText)?.value ?: scheduleHint.strength.orEmpty()

        val hits = mutableListOf<ScanMatchItem>()

        // Prefer direct Edge HTR + Rust EMLU snap when above threshold
        if (edgeResult?.matchedDrug != null && edgeResult.matchScore >= 0.78) {
            hits += ScanMatchItem(
                name = edgeResult.matchedDrug,
                dosage = detectedDosage,
                confidence = edgeResult.matchScore.coerceIn(0.60, 0.98),
                indications = "Matched offline by INT8 Edge HTR from '${edgeResult.rawText}'. Confirm dosage with physical label or pharmacist.",
                description = "Recognized offline via MobileNetV3-BiLSTM-CTC (INT8 ONNX) in ${edgeResult.latencyMs} ms.",
                unverifiedNotice = "Edge HTR · Verify Dose",
                rxcui = edgeResult.rxcui,
                source = "Edge HTR (INT8 ONNX) + Rust JNI",
                scheduleHint = effectiveHint,
            )
        }

        if (ocrText.isNotBlank()) {
            val candidateWords = ocrText
                .split(Regex("""[\s,;/()\[\]\n\r]+"""))
                .map { it.trim() }
                .filter { it.length >= 4 && it.any { c -> c.isLetter() } }
                .distinct()
                .take(16)

            for (word in candidateWords) {
                val res = searchEngine.fuzzySearch(word, limit = 2)
                for (h in res) {
                    if (h.score >= 0.84) {
                        hits += ScanMatchItem(
                            name = h.name,
                            dosage = detectedDosage,
                            confidence = h.score.coerceIn(0.50, 0.95),
                            indications = "Matched offline from package text ('$word'). Open clinical monograph when online for full FDA & NDA labeling.",
                            description = "Identified offline from package text ('$word').",
                            unverifiedNotice = "Offline Formulary",
                            rxcui = h.rxcui,
                            source = "Offline ML Kit + Rust JNI",
                            scheduleHint = effectiveHint,
                        )
                    }
                }
            }
        }
        return hits.distinctBy { it.name.lowercase() }.take(4)
    }

    private fun parseCloudResponse(obj: JsonObject): Pair<List<ScanMatchItem>, String> {
        val out = mutableListOf<ScanMatchItem>()
        val summary = obj["summary"]?.jsonPrimitive?.content.orEmpty()

        fun JsonObject.str(key: String): String? =
            this[key]?.jsonPrimitive?.content?.takeIf { it != "null" && it.isNotBlank() }

        fun mapObj(m: JsonObject): ScanMatchItem? {
            val name = m.str("name") ?: m.str("brandName") ?: return null
            val generic = m.str("genericName").orEmpty()
            val dosage = m.str("dosage") ?: m.str("strength").orEmpty()
            val conf = m["confidence"]?.jsonPrimitive?.doubleOrNull ?: 0.88
            val indications = m.str("indications") ?: m.str("description") ?: m.str("uses").orEmpty()
            val desc = m.str("description") ?: indications
            val boxed = m.str("boxedWarning")
            val ndcValidated = m["ndcValidated"]?.jsonPrimitive?.booleanOrNull ?: false
            val deaSchedule = m.str("deaSchedule")
            val unverifiedNotice = m.str("unverifiedNotice")
            val storageWarning = m.str("storageWarning")
            val warnings = (m["warnings"] as? JsonArray)
                ?.mapNotNull { runCatching { it.jsonPrimitive.content }.getOrNull() }
                ?: emptyList()

            return ScanMatchItem(
                name = name,
                genericName = generic,
                dosage = dosage,
                confidence = if (conf > 1.0) (conf / 100.0).coerceIn(0.01, 0.99) else conf.coerceIn(0.01, 0.99),
                indications = indications,
                description = desc,
                boxedWarning = boxed,
                ndcValidated = ndcValidated,
                deaSchedule = deaSchedule,
                unverifiedNotice = unverifiedNotice,
                storageWarning = storageWarning,
                warnings = warnings,
                rxcui = m.str("rxcui"),
                source = "Cloud Vision AI",
            )
        }

        (obj["matches"] as? JsonArray)?.forEach { el ->
            runCatching { mapObj(el.jsonObject) }.getOrNull()?.let { out += it }
        }
        obj["medicine"]?.let { el ->
            runCatching { mapObj(el.jsonObject) }.getOrNull()?.let { out += it }
        }
        (obj["alternatives"] as? JsonArray)?.forEach { el ->
            runCatching { mapObj(el.jsonObject) }.getOrNull()?.let { out += it }
        }
        return out to summary
    }

    private fun encodeDownscaledJpegBase64(src: Bitmap, maxSide: Int, quality: Int): String {
        val longest = max(src.width, src.height)
        val scaled = if (longest > maxSide) {
            val ratio = maxSide.toFloat() / longest.toFloat()
            Bitmap.createScaledBitmap(
                src,
                (src.width * ratio).toInt().coerceAtLeast(1),
                (src.height * ratio).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            src
        }
        val bos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, bos)
        if (scaled !== src) scaled.recycle()
        return Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
    }

    fun addScannedMedicineToCabinet(match: ScanMatchItem) {
        val pack = _uiState.value.gs1PackInfo
        viewModelScope.launch {
            repository.addMedicine(
                Medicine(
                    id = "",
                    name = match.name,
                    genericName = match.genericName.ifBlank { null },
                    dosage = match.dosage,
                    rxcui = match.rxcui,
                    expiryDate = match.expiryDate ?: pack?.expiryDate,
                    batchNumber = match.batchNumber ?: pack?.batchNumber,
                    notes = match.indications.ifBlank { match.description }.ifBlank { null },
                )
            )
            _uiState.update {
                it.copy(
                    savedMedicineName = match.name,
                    savedMedicineNames = it.savedMedicineNames + match.name,
                    showSavedToast = true,
                )
            }
            delay(2500L)
            _uiState.update { it.copy(showSavedToast = false) }
        }
    }
}
