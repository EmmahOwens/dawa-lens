package com.dawainnovation.lens.feature.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dawainnovation.lens.core.data.model.Medicine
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
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import kotlin.math.max

data class ScanMatchItem(
    val name: String,
    val genericName: String = "",
    val dosage: String = "",
    val confidence: Double = 0.85,
    val description: String = "",
    val boxedWarning: String? = null,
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
    val savedMedicineName: String? = null,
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

    private suspend fun processBitmapInternal(bitmap: Bitmap) {
        // 1. On-device ML Kit OCR directly on Bitmap
        val ocrText = runCatching {
            val image = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(image).await().text.orEmpty().trim()
        }.getOrDefault("")

        // 2. Local Rust JNI Jaro-Winkler fuzzy search over OCR tokens (< 1ms offline)
        val localMatches = extractOfflineMatches(ocrText)

        // 3. Compress JPEG max 800px @ 75% for Cloud Vision API
        val base64DataUrl = withContext(Dispatchers.Default) {
            encodeDownscaledJpegDataUrl(bitmap, maxSide = 800, quality = 75)
        }

        val activePatientId = repository.prefsFlow.value.selectedPatientId
        val patientAge = activePatientId?.let { id ->
            repository.patients.value.find { it.id == id }?.age?.toString()
        }

        var cloudMatches = emptyList<ScanMatchItem>()
        var cloudSummary = ""

        if (repository.isOnline.value) {
            runCatching {
                val resp = apiService.identifyPill(
                    PillIdRequest(image = base64DataUrl, patientAge = patientAge, ocrText = ocrText)
                )
                val parsed = parseCloudResponse(resp)
                cloudMatches = parsed.first
                cloudSummary = parsed.second
            }
        }

        val finalMatches = (cloudMatches + localMatches)
            .distinctBy { it.name.lowercase() }
            .sortedByDescending { it.confidence }

        _uiState.update {
            it.copy(
                loading = false,
                ocrRawText = ocrText,
                summary = cloudSummary.ifBlank {
                    if (finalMatches.isNotEmpty()) "Matched via on-device ML Kit OCR & Rust Drug Registry."
                    else ""
                },
                matches = finalMatches,
                errorMessage = if (finalMatches.isEmpty()) {
                    "No clear medication label or imprint matched. Position the blister strip or bottle label under bright light and rescan."
                } else null,
            )
        }
    }

    private suspend fun extractOfflineMatches(ocrText: String): List<ScanMatchItem> {
        if (ocrText.isBlank()) return emptyList()
        val dosageRegex = Regex("""\b(\d+(?:\.\d+)?\s*(?:mg|mcg|g|ml|iu)(?:/\d+(?:\.\d+)?\s*(?:mg|ml))?)\b""", RegexOption.IGNORE_CASE)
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
                        confidence = h.score.coerceIn(0.5, 0.96),
                        description = "Identified offline from package text ('$word').",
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

        fun mapObj(m: JsonObject): ScanMatchItem? {
            val name = m["name"]?.jsonPrimitive?.content
                ?: m["brandName"]?.jsonPrimitive?.content
                ?: return null
            val generic = m["genericName"]?.jsonPrimitive?.content.orEmpty()
            val dosage = m["dosage"]?.jsonPrimitive?.content
                ?: m["strength"]?.jsonPrimitive?.content.orEmpty()
            val conf = m["confidence"]?.jsonPrimitive?.doubleOrNull ?: 0.88
            val desc = m["description"]?.jsonPrimitive?.content
                ?: m["uses"]?.jsonPrimitive?.content.orEmpty()
            val boxed = m["boxedWarning"]?.jsonPrimitive?.content
            val warnings = (m["warnings"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.content } ?: emptyList()
            return ScanMatchItem(
                name = name,
                genericName = generic,
                dosage = dosage,
                confidence = if (conf > 1.0) conf / 100.0 else conf,
                description = desc,
                boxedWarning = boxed,
                warnings = warnings,
                rxcui = m["rxcui"]?.jsonPrimitive?.content,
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

    private fun encodeDownscaledJpegDataUrl(src: Bitmap, maxSide: Int, quality: Int): String {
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
        val b64 = Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
        return "data:image/jpeg;base64,$b64"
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
                    notes = match.description.ifBlank { null },
                )
            )
            _uiState.update { it.copy(savedMedicineName = match.name) }
        }
    }
}
