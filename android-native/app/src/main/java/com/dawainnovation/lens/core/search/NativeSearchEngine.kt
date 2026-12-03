package com.dawainnovation.lens.core.search

import com.dawainnovation.lens.NativeSearchPlugin
import com.dawainnovation.lens.core.data.model.FuzzySearchHit
import com.dawainnovation.lens.core.data.model.OutletQueryHit
import com.dawainnovation.lens.core.data.model.ParsedInteraction
import com.dawainnovation.lens.core.data.model.VitalityDaySummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pure Kotlin async wrapper around the Rust engine (`libdawa_search.so`).
 * All heavy searches, interaction checks, Haversine filtering, and SHA-256 audit hashes execute
 * via JNI on `Dispatchers.Default` without touching the main UI thread.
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
            runCatching {
                val raw = NativeSearchPlugin.nativeFuzzySearch(clean, limit.coerceIn(1, 20))
                json.decodeFromString<List<FuzzySearchHit>>(raw)
            }.getOrDefault(emptyList())
        }

    suspend fun checkInteractions(drugs: List<String>): List<ParsedInteraction> =
        withContext(Dispatchers.Default) {
            if (drugs.size < 2 || !isAvailable()) return@withContext emptyList()
            runCatching {
                val payload = json.encodeToString(drugs)
                val raw = NativeSearchPlugin.nativeCheckInteractions(payload)
                json.decodeFromString<List<ParsedInteraction>>(raw)
            }.getOrDefault(emptyList())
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
        return 0.0
    }

    suspend fun computeAuditHash(prevHash: String, payload: String): String =
        withContext(Dispatchers.Default) {
            if (!isAvailable()) return@withContext ""
            runCatching { NativeSearchPlugin.nativeComputeAuditHash(prevHash, payload) }
                .getOrDefault("")
        }

    suspend fun loadOutlets(datasetId: Int, compactOutletsJson: String): Int =
        withContext(Dispatchers.Default) {
            if (!isAvailable()) return@withContext -1
            runCatching { NativeSearchPlugin.nativeLoadOutlets(datasetId, compactOutletsJson) }
                .getOrDefault(-1)
        }

    suspend fun queryOutlets(
        datasetId: Int,
        lat: Double,
        lon: Double,
        radiusKm: Double,
        query: String? = null,
        district: String? = null,
        onlyRetail: Boolean = false,
        limit: Int = 50,
    ): List<OutletQueryHit> = withContext(Dispatchers.Default) {
        if (!isAvailable()) return@withContext emptyList()
        runCatching {
            val req = buildJsonObject {
                put("datasetId", datasetId)
                put("lat", lat)
                put("lon", lon)
                put("radiusKm", radiusKm)
                if (!query.isNullOrBlank()) put("query", query)
                if (!district.isNullOrBlank()) put("district", district)
                put("onlyRetail", onlyRetail)
                put("limit", limit)
            }.toString()
            val raw = NativeSearchPlugin.nativeQueryOutlets(req)
            json.decodeFromString<List<OutletQueryHit>>(raw)
        }.getOrDefault(emptyList())
    }

    suspend fun computeVitalitySummary(requestJson: String): List<VitalityDaySummary> =
        withContext(Dispatchers.Default) {
            if (!isAvailable()) return@withContext emptyList()
            runCatching {
                val raw = NativeSearchPlugin.nativeComputeVitality(requestJson)
                json.decodeFromString<List<VitalityDaySummary>>(raw)
            }.getOrDefault(emptyList())
        }
}
