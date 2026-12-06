package com.dawainnovation.lens.core.search

import com.dawainnovation.lens.NativeSearchPlugin
import com.dawainnovation.lens.core.data.model.FuzzySearchHit
import com.dawainnovation.lens.core.data.model.OutletCompactInput
import com.dawainnovation.lens.core.data.model.OutletQueryHit
import com.dawainnovation.lens.core.data.model.ParsedInteraction
import com.dawainnovation.lens.core.data.model.VitalityDataPoint
import com.dawainnovation.lens.core.data.model.VitalityRequest
import com.dawainnovation.lens.core.telemetry.DawaTelemetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin async wrapper around the Rust engine (`libdawa_search.so`).
 * All heavy searches, interaction checks, Haversine filtering, vitality analytics, and SHA-256
 * audit hashes execute via JNI on `Dispatchers.Default` with 1:1 Rust struct serialization parity.
 */
@Singleton
class NativeSearchEngine @Inject constructor(
    private val json: Json,
) {
    fun isAvailable(): Boolean =
        NativeSearchPlugin.isLibraryLoaded &&
            runCatching { NativeSearchPlugin.nativeIsAvailable() == 1 }.getOrDefault(false)

    suspend fun fuzzySearch(query: String, limit: Int = 8): List<FuzzySearchHit> =
        withContext(Dispatchers.Default) {
            val clean = query.trim()
            if (clean.isEmpty() || !isAvailable()) return@withContext emptyList()
            DawaTelemetry.traceSync("rust_jni_fuzzy_search") { trace ->
                runCatching {
                    val raw = NativeSearchPlugin.nativeFuzzySearch(clean, limit.coerceIn(1, 20))
                    val list = json.decodeFromString<List<FuzzySearchHit>>(raw)
                    trace?.putMetric("hits", list.size.toLong())
                    list
                }.getOrDefault(emptyList())
            }
        }

    suspend fun checkInteractions(drugs: List<String>): List<ParsedInteraction> =
        withContext(Dispatchers.Default) {
            if (drugs.size < 2 || !isAvailable()) return@withContext emptyList()
            DawaTelemetry.traceSync("rust_jni_interactions") { trace ->
                runCatching {
                    trace?.putMetric("drug_count", drugs.size.toLong())
                    val payload = json.encodeToString(drugs)
                    val raw = NativeSearchPlugin.nativeCheckInteractions(payload)
                    val list = json.decodeFromString<List<ParsedInteraction>>(raw)
                    trace?.putMetric("alerts", list.size.toLong())
                    list
                }.getOrDefault(emptyList())
            }
        }

    suspend fun evaluateInteraction(medA: String, medB: String): ParsedInteraction? =
        withContext(Dispatchers.Default) {
            if (medA.isBlank() || medB.isBlank() || !isAvailable()) return@withContext null
            runCatching {
                val raw = NativeSearchPlugin.nativeEvaluateInteraction(medA, medB)
                if (raw.isBlank()) null else json.decodeFromString<ParsedInteraction>(raw)
            }.getOrNull()
        }

    suspend fun isSameDrugSubstance(medA: String, medB: String): Boolean =
        withContext(Dispatchers.Default) {
            if (!isAvailable()) {
                return@withContext medA.trim().equals(medB.trim(), ignoreCase = true)
            }
            runCatching { NativeSearchPlugin.nativeIsSameDrugSubstance(medA, medB) }
                .getOrDefault(false)
        }

    fun haversineDistanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        if (isAvailable()) {
            val res = runCatching {
                NativeSearchPlugin.nativeHaversineDistance(lat1, lon1, lat2, lon2)
            }.getOrNull()
            if (res != null && !res.isNaN()) return res
        }
        // Fallback only for JVM unit tests where .so is not loaded
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return ((6371.0 * 2.0 * atan2(sqrt(a), sqrt(1.0 - a))) * 100.0).toInt() / 100.0
    }

    suspend fun computeAuditHash(prevHash: String, payload: String): String =
        withContext(Dispatchers.Default) {
            if (!isAvailable()) return@withContext ""
            runCatching { NativeSearchPlugin.nativeComputeAuditHash(prevHash, payload) }
                .getOrDefault("")
        }

    suspend fun loadOutlets(datasetId: Int, outlets: List<OutletCompactInput>): Int =
        withContext(Dispatchers.Default) {
            if (!isAvailable() || outlets.isEmpty()) return@withContext -1
            runCatching {
                val compactJson = json.encodeToString(outlets)
                NativeSearchPlugin.nativeLoadOutlets(datasetId, compactJson)
            }.getOrDefault(-1)
        }

    /**
     * Queries pre-indexed NDA outlets in Rust (`pharmacy::OutletQuery`: `datasetId`, `userLat`,
     * `userLng`, `radiusKm`, `district`, `query`, `onlyRetail`, `limit`, `ignoreRadius`).
     */
    suspend fun queryOutlets(
        datasetId: Int,
        userLat: Double,
        userLng: Double,
        radiusKm: Double = 25.0,
        query: String = "",
        district: String = "",
        onlyRetail: Boolean = false,
        limit: Int = 50,
        ignoreRadius: Boolean = false,
    ): List<OutletQueryHit> = withContext(Dispatchers.Default) {
        if (!isAvailable()) return@withContext emptyList()
        DawaTelemetry.traceSync("rust_jni_nda_outlets") { trace ->
            runCatching {
                val req = buildJsonObject {
                    put("datasetId", datasetId)
                    put("userLat", userLat)
                    put("userLng", userLng)
                    put("radiusKm", radiusKm)
                    put("district", district)
                    put("query", query)
                    put("onlyRetail", onlyRetail)
                    put("limit", limit)
                    put("ignoreRadius", ignoreRadius)
                }.toString()
                val raw = NativeSearchPlugin.nativeQueryOutlets(req)
                val hits = json.decodeFromString<List<OutletQueryHit>>(raw)
                trace?.putMetric("hits", hits.size.toLong())
                hits
            }.getOrDefault(emptyList())
        }
    }

    suspend fun computeVitalitySummary(request: VitalityRequest): List<VitalityDataPoint> =
        withContext(Dispatchers.Default) {
            if (!isAvailable()) return@withContext emptyList()
            runCatching {
                val reqJson = json.encodeToString(request)
                val raw = NativeSearchPlugin.nativeComputeVitality(reqJson)
                json.decodeFromString<List<VitalityDataPoint>>(raw)
            }.getOrDefault(emptyList())
        }
}
