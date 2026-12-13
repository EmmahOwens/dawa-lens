package com.dawainnovation.lens.feature.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.data.model.Reminder
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.network.DawaApiService
import com.dawainnovation.lens.core.network.PillIdRequest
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
import java.time.LocalDate
import java.time.Period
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
    val source: String = "ML Kit + Rust Engine",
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
    val showSavedToast: Boolean = false,
)

@HiltViewModel
class ScanViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val repository: DawaRepository,
    private val searchEngine: NativeSearchEngine,
    private val apiService: DawaApiService,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScanUiState())
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()
    val scopedReminders: StateFlow<List<Reminder>> = repository.scopedReminders

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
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
                    appContext.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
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
                val dob = LocalDate.parse(dobRaw.take(10))
                val years = Period.between(dob, LocalDate.now()).years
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
        // 1. On-device ML Kit OCR directly on Bitmap (non-fatal)
        val ocrText = runCatching {
            val image = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(image).await().text.orEmpty().trim()
        }.getOrDefault("")

        // 2. Local Rust JNI Jaro-Winkler fuzzy search over OCR tokens (< 1ms offline fallback)
        val localMatches = extractOfflineMatches(ocrText)

        // 3. Compress JPEG max 800px @ 75% and strip data URL prefix (raw Base64 per pillIdService.ts)
        val cleanBase64 = withContext(Dispatchers.Default) {
            encodeDownscaledJpegBase64(bitmap, maxSide = 800, quality = 75)
        }

        val patientAge = resolveActivePatientAge()
        var cloudMatches = emptyList<ScanMatchItem>()
        var cloudSummary = ""
        var apiFailure: Pair<String, String?>? = null

        if (repository.isOnline.value && (cleanBase64.length > 50 || ocrText.isNotBlank())) {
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

        val resolvedError: Pair<String, String?>? = when {
            finalMatches.isNotEmpty() -> null
            apiFailure != null -> apiFailure
            else -> "No medication label or imprint detected. Position the blister strip or bottle label under bright light and rescan." to "NO_INPUT_DETECTED"
        }

        _uiState.update {
            it.copy(
                loading = false,
                ocrRawText = ocrText,
                summary = cloudSummary.ifBlank {
                    if (finalMatches.isNotEmpty() && cloudMatches.isEmpty()) {
                        "Identified offline via **on-device ML Kit OCR** and the **Dawa Lens Rust Clinical Formulary**."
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

    private suspend fun extractOfflineMatches(ocrText: String): List<ScanMatchItem> {
        if (ocrText.isBlank()) return emptyList()
        val dosageRegex = Regex(
            """\b(\d+(?:\.\d+)?\s*(?:mg|mcg|g|ml|iu)(?:/\d+(?:\.\d+)?\s*(?:mg|ml))?)\b""",
            RegexOption.IGNORE_CASE,
        )
        val detectedDosage = dosageRegex.find(ocrText)?.value.orEmpty()

        val candidateWords = ocrText
            .split(Regex("""[\s,;/()\[\]\n\r]+"""))
            .map { it.trim() }
            .filter { it.length >= 4 && it.any { c -> c.isLetter() } }
            .distinct()
            .take(16)

        val hits = mutableListOf<ScanMatchItem>()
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
                    )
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
        return Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
    }

    fun addScannedMedicineToCabinet(match: ScanMatchItem) {
        viewModelScope.launch {
            repository.addMedicine(
                Medicine(
                    id = "",
                    name = match.name,
                    genericName = match.genericName.ifBlank { null },
                    dosage = match.dosage,
                    rxcui = match.rxcui,
                    notes = match.indications.ifBlank { match.description }.ifBlank { null },
                )
            )
            _uiState.update {
                it.copy(savedMedicineName = match.name, showSavedToast = true)
            }
            delay(2500L)
            _uiState.update { it.copy(showSavedToast = false) }
        }
    }
}
