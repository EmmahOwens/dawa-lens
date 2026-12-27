package com.dawainnovation.lens.core.search

import android.content.Context
import com.dawainnovation.lens.NativeSearchPlugin
import com.dawainnovation.lens.core.data.model.FuzzySearchHit
import com.dawainnovation.lens.core.data.model.OutletCompactInput
import com.dawainnovation.lens.core.data.model.OutletQueryHit
import com.dawainnovation.lens.core.data.model.ParsedInteraction
import com.dawainnovation.lens.core.data.model.VitalityDataPoint
import com.dawainnovation.lens.core.data.model.VitalityRequest
import com.dawainnovation.lens.core.ota.OtaAssetStore
import com.dawainnovation.lens.core.telemetry.DawaTelemetry
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@Serializable
data class OtaLexiconEntry(
    val name: String,
    val rxcui: String? = null,
    val synonyms: List<String> = emptyList(),
)

@Serializable
data class OtaLexiconDeltaPayload(
    val entries: List<OtaLexiconEntry> = emptyList(),
)

/**
 * Pure Kotlin async wrapper around the Rust engine (`libdawa_search.so`).
 * Executes via JNI on `Dispatchers.Default` and gracefully bridges newer `rust/src/lib.rs`
 * symbols if a prebuilt `.so` binary was compiled before those JNI exports were added.
 */
@Singleton
class NativeSearchEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
) {
    private class IndexedOutlet(
        val idx: Int,
        val latDeg: Double,
        val latRad: Double,
        val lonRad: Double,
        val cosLat: Double,
        val isRetail: Boolean,
        val districtLower: String,
        val searchLower: String,
    )

    private val fallbackStores = ConcurrentHashMap<Int, List<IndexedOutlet>>()
    @Volatile private var jniOutletsSupported: Boolean = true
    @Volatile private var jniVitalitySupported: Boolean = true
    @Volatile private var otaLexiconCache: List<OtaLexiconEntry>? = null

    fun invalidateOtaLexicon() {
        otaLexiconCache = null
    }

    private fun getOtaLexicon(): List<OtaLexiconEntry> {
        otaLexiconCache?.let { return it }
        val loaded = if (OtaAssetStore.hasOtaOverride(context, OTA_LEXICON_ASSET_PATH)) {
            runCatching {
                val raw = OtaAssetStore.readTextAsset(context, OTA_LEXICON_ASSET_PATH)
                json.decodeFromString<OtaLexiconDeltaPayload>(raw).entries
                    .filter { it.name.isNotBlank() }
            }.onFailure {
                OtaAssetStore.clearCorruptOverride(context, OTA_LEXICON_ASSET_PATH)
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        otaLexiconCache = loaded
        return loaded
    }

    private fun scoreOtaLexicon(queryLower: String, entries: List<OtaLexiconEntry>): List<FuzzySearchHit> {
        if (entries.isEmpty() || queryLower.length < 2) return emptyList()
        val hits = mutableListOf<FuzzySearchHit>()
        for (entry in entries) {
            val candidates = buildList {
                add(entry.name)
                addAll(entry.synonyms)
            }
            var bestScore = 0.0
            for (cand in candidates) {
                val c = cand.trim().lowercase(Locale.ROOT)
                if (c.isEmpty()) continue
                val score = when {
                    c == queryLower -> 1.0
                    c.startsWith(queryLower) -> 0.92
                    queryLower.startsWith(c) && c.length >= 3 -> 0.88
                    c.contains(queryLower) && queryLower.length >= 4 -> 0.82
                    queryLower.contains(c) && c.length >= 4 -> 0.78
                    else -> {
                        val common = queryLower.zip(c).count { (a, b) -> a == b }
                        val ratio = common.toDouble() / maxOf(queryLower.length, c.length).toDouble()
                        if (ratio >= 0.72) ratio else 0.0
                    }
                }
                if (score > bestScore) bestScore = score
            }
            if (bestScore >= 0.72) {
                hits += FuzzySearchHit(
                    name = entry.name,
                    score = bestScore,
                    rxcui = entry.rxcui,
                )
            }
        }
        return hits
    }

    private companion object {
        const val OTA_LEXICON_ASSET_PATH = "data/emlu_lexicon_delta.json"
    }

    fun isAvailable(): Boolean =
        NativeSearchPlugin.isLibraryLoaded &&
            runCatching { NativeSearchPlugin.nativeIsAvailable() == 1 }.getOrDefault(false)

    suspend fun fuzzySearch(query: String, limit: Int = 8): List<FuzzySearchHit> =
        withContext(Dispatchers.Default) {
            val clean = query.trim()
            if (clean.isEmpty()) return@withContext emptyList()
            val clampedLimit = limit.coerceIn(1, 20)
            val rustHits = if (isAvailable()) {
                DawaTelemetry.traceSync("rust_jni_fuzzy_search") { trace ->
                    runCatching {
                        val raw = NativeSearchPlugin.nativeFuzzySearch(clean, clampedLimit)
                        val list = json.decodeFromString<List<FuzzySearchHit>>(raw)
                        trace?.putMetric("hits", list.size.toLong())
                        list
                    }.getOrDefault(emptyList())
                }
            } else {
                emptyList()
            }

            val otaHits = scoreOtaLexicon(clean.lowercase(Locale.ROOT), getOtaLexicon())
            if (otaHits.isEmpty()) return@withContext rustHits

            val merged = LinkedHashMap<String, FuzzySearchHit>()
            for (hit in rustHits + otaHits) {
                val key = hit.name.trim().lowercase(Locale.ROOT)
                val existing = merged[key]
                if (existing == null || hit.score > existing.score) {
                    merged[key] = hit
                }
            }
            merged.values
                .sortedByDescending { it.score }
                .take(clampedLimit)
        }

    suspend fun checkInteractions(drugs: List<String>): List<ParsedInteraction> =
        withContext(Dispatchers.Default) {
            if (drugs.size < 2) return@withContext emptyList()
            DawaTelemetry.traceSync("rust_jni_interactions") { trace ->
                trace?.putMetric("drug_count", drugs.size.toLong())
                val rustHits = if (isAvailable()) {
                    runCatching {
                        val payload = json.encodeToString(drugs)
                        val raw = NativeSearchPlugin.nativeCheckInteractions(payload)
                        json.decodeFromString<List<ParsedInteraction>>(raw)
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
                val offlineHits = OfflineDdinterRules.evaluate(drugs)
                val merged = mutableListOf<ParsedInteraction>()
                merged.addAll(rustHits)
                for (hit in offlineHits) {
                    val duplicate = merged.any { existing ->
                        val sameOrder = existing.drug1.equals(hit.drug1, ignoreCase = true) &&
                            existing.drug2.equals(hit.drug2, ignoreCase = true)
                        val reversedOrder = existing.drug1.equals(hit.drug2, ignoreCase = true) &&
                            existing.drug2.equals(hit.drug1, ignoreCase = true)
                        val sameTitle = existing.clinicalDetails.title.isNotBlank() &&
                            existing.clinicalDetails.title.equals(hit.clinicalDetails.title, ignoreCase = true)
                        sameOrder || reversedOrder || (sameTitle && (
                            isSameDrugSubstance(existing.drug1, hit.drug1) ||
                                isSameDrugSubstance(existing.drug1, hit.drug2)
                            ))
                    }
                    if (!duplicate) merged += hit
                }
                trace?.putMetric("alerts", merged.size.toLong())
                merged
            }
        }

    suspend fun evaluateInteraction(medA: String, medB: String): ParsedInteraction? =
        withContext(Dispatchers.Default) {
            if (medA.isBlank() || medB.isBlank() || !isAvailable()) return@withContext null
            try {
                val raw = NativeSearchPlugin.nativeEvaluateInteraction(medA, medB)
                if (raw.isBlank()) null else json.decodeFromString<ParsedInteraction>(raw)
            } catch (_: UnsatisfiedLinkError) {
                // Delegate directly to Rust's nativeCheckInteractions pair check
                checkInteractions(listOf(medA, medB)).firstOrNull()
            } catch (_: Throwable) {
                null
            }
        }

    suspend fun isSameDrugSubstance(medA: String, medB: String): Boolean =
        withContext(Dispatchers.Default) {
            val cleanA = medA.trim()
            val cleanB = medB.trim()
            if (cleanA.isEmpty() || cleanB.isEmpty()) return@withContext false
            if (isAvailable()) {
                try {
                    return@withContext NativeSearchPlugin.nativeIsSameDrugSubstance(cleanA, cleanB)
                } catch (_: UnsatisfiedLinkError) {
                    // Normalize base token via Rust fuzzy search canonical head
                } catch (_: Throwable) {
                    // Fall through
                }
            }
            val normA = cleanA.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").trim().split(Regex("\\s+")).firstOrNull().orEmpty()
            val normB = cleanB.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").trim().split(Regex("\\s+")).firstOrNull().orEmpty()
            normA.isNotEmpty() && normA == normB
        }

    fun haversineDistanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        if (isAvailable()) {
            try {
                val res = NativeSearchPlugin.nativeHaversineDistance(lat1, lon1, lat2, lon2)
                if (!res.isNaN()) return res
            } catch (_: UnsatisfiedLinkError) {
                // Prebuilt .so fallback below
            } catch (_: Throwable) {
                // Prebuilt .so fallback below
            }
        }
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val clamped = a.coerceIn(0.0, 1.0)
        return ((6371.0 * 2.0 * atan2(sqrt(clamped), sqrt(1.0 - clamped))) * 100.0).roundToInt() / 100.0
    }

    suspend fun computeAuditHash(prevHash: String, payload: String): String =
        withContext(Dispatchers.Default) {
            if (isAvailable()) {
                try {
                    val h = NativeSearchPlugin.nativeComputeAuditHash(prevHash, payload)
                    if (h.isNotBlank()) return@withContext h
                } catch (_: UnsatisfiedLinkError) {
                    // Fall through to deterministic SHA-256 chain matching rust/src/crypto.rs
                } catch (_: Throwable) {
                    // Fall through
                }
            }
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(prevHash.toByteArray(Charsets.UTF_8))
            digest.update(":".toByteArray(Charsets.UTF_8))
            digest.update(payload.toByteArray(Charsets.UTF_8))
            digest.digest().joinToString("") { "%02x".format(it) }
        }

    suspend fun loadOutlets(datasetId: Int, outlets: List<OutletCompactInput>): Int =
        withContext(Dispatchers.Default) {
            if (outlets.isEmpty()) return@withContext -1
            if (isAvailable() && jniOutletsSupported) {
                try {
                    val compactJson = json.encodeToString(outlets)
                    val loaded = NativeSearchPlugin.nativeLoadOutlets(datasetId, compactJson)
                    if (loaded >= 0) return@withContext loaded
                } catch (_: UnsatisfiedLinkError) {
                    jniOutletsSupported = false
                } catch (_: Throwable) {
                    // Fall through to in-memory spatial index
                }
            }
            val indexed = ArrayList<IndexedOutlet>(outlets.size)
            for (item in outlets) {
                if (!item.la.isFinite() || !item.lo.isFinite()) continue
                val latRad = Math.toRadians(item.la)
                val lonRad = Math.toRadians(item.lo)
                indexed.add(
                    IndexedOutlet(
                        idx = item.i,
                        latDeg = item.la,
                        latRad = latRad,
                        lonRad = lonRad,
                        cosLat = cos(latRad),
                        isRetail = item.r,
                        districtLower = item.d.trim().lowercase(),
                        searchLower = item.s.lowercase(),
                    )
                )
            }
            fallbackStores[datasetId] = indexed
            indexed.size
        }

    /**
     * Queries pre-indexed NDA outlets (`0` = pharmacies, `1` = drug shops) with 1:1 parity
     * to `rust/src/pharmacy.rs`.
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
        if (!userLat.isFinite() || !userLng.isFinite() || limit <= 0) return@withContext emptyList()
        DawaTelemetry.traceSync("rust_jni_nda_outlets") { trace ->
            if (isAvailable() && jniOutletsSupported) {
                try {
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
                    return@traceSync hits
                } catch (_: UnsatisfiedLinkError) {
                    jniOutletsSupported = false
                } catch (_: Throwable) {
                    // Fall through to pre-indexed spatial store
                }
            }

            val store = fallbackStores[datasetId] ?: return@traceSync emptyList()
            val districtQ = district.trim().lowercase()
            val hasDistrict = districtQ.isNotEmpty() && districtQ != "all"
            val textQ = query.trim().lowercase()
            val hasText = textQ.isNotEmpty()
            val hasSpecificFilter = hasDistrict || hasText
            val applyRadius = !ignoreRadius && !hasSpecificFilter && radiusKm > 0.0 && radiusKm < 1000.0
            val maxLatDelta = if (applyRadius) (radiusKm / 110.574) + 0.2 else Double.POSITIVE_INFINITY

            val userLatRad = Math.toRadians(userLat)
            val userLonRad = Math.toRadians(userLng)
            val userCosLat = cos(userLatRad)

            val matches = ArrayList<OutletQueryHit>(minOf(store.size, 256))
            for (outlet in store) {
                if (onlyRetail && !outlet.isRetail) continue
                if (hasDistrict && outlet.districtLower != districtQ) continue
                if (hasText && !outlet.searchLower.contains(textQ)) continue
                if (applyRadius && abs(outlet.latDeg - userLat) > maxLatDelta) continue

                val dLat = outlet.latRad - userLatRad
                val dLon = outlet.lonRad - userLonRad
                val sinDLat = sin(dLat * 0.5)
                val sinDLon = sin(dLon * 0.5)
                val a = (sinDLat * sinDLat + userCosLat * outlet.cosLat * sinDLon * sinDLon).coerceIn(0.0, 1.0)
                val dist = ((6371.0 * 2.0 * atan2(sqrt(a), sqrt(1.0 - a))) * 100.0).roundToInt() / 100.0
                if (applyRadius && dist > radiusKm) continue

                matches.add(OutletQueryHit(i = outlet.idx, d = dist))
            }

            matches.sortWith(compareBy<OutletQueryHit> { it.d }.thenBy { it.i })
            val result = if (matches.size > limit) matches.subList(0, limit).toList() else matches
            trace?.putMetric("hits", result.size.toLong())
            result
        }
    }

    suspend fun computeVitalitySummary(request: VitalityRequest): List<VitalityDataPoint> =
        withContext(Dispatchers.Default) {
            if (isAvailable() && jniVitalitySupported) {
                try {
                    val reqJson = json.encodeToString(request)
                    val raw = NativeSearchPlugin.nativeComputeVitality(reqJson)
                    return@withContext json.decodeFromString<List<VitalityDataPoint>>(raw)
                } catch (_: UnsatisfiedLinkError) {
                    jniVitalitySupported = false
                } catch (_: Throwable) {
                    // Fall through to O(N) pass matching rust/src/scheduler.rs
                }
            }

            val n = minOf(request.dayKeys.size, request.dayNames.size)
            if (n == 0) return@withContext emptyList()

            val takenCounts = IntArray(n)
            val totalCounts = IntArray(n)
            val latestEnergyTs = DoubleArray(n) { Double.NEGATIVE_INFINITY }
            val latestEnergyVal = arrayOfNulls<Int>(n)
            val latestMoodTs = DoubleArray(n) { Double.NEGATIVE_INFINITY }
            val latestMoodVal = arrayOfNulls<Int>(n)

            for (dose in request.doseLogs) {
                val slot = request.dayKeys.indexOf(dose.dayKey)
                if (slot in 0 until n) {
                    totalCounts[slot]++
                    if (dose.taken) takenCounts[slot]++
                }
            }
            for (entry in request.wellnessLogs) {
                val slot = request.dayKeys.indexOf(entry.dayKey)
                if (slot in 0 until n) {
                    val e = entry.energy
                    if (e != null && e.isFinite() && e > 0.0 && entry.ts >= latestEnergyTs[slot]) {
                        latestEnergyTs[slot] = entry.ts
                        latestEnergyVal[slot] = e.roundToInt().coerceIn(1, 5) * 20
                    }
                    val m = entry.mood
                    if (m != null && m.isFinite() && m > 0.0 && entry.ts >= latestMoodTs[slot]) {
                        latestMoodTs[slot] = entry.ts
                        latestMoodVal[slot] = m.roundToInt().coerceIn(1, 5) * 20
                    }
                }
            }

            List(n) { i ->
                val adherence = if (totalCounts[i] > 0) {
                    (takenCounts[i].toDouble() / totalCounts[i].toDouble()) * 100.0
                } else {
                    100.0
                }
                VitalityDataPoint(
                    name = request.dayNames[i],
                    adherence = adherence,
                    energy = latestEnergyVal[i],
                    mood = latestMoodVal[i],
                )
            }
        }
}
