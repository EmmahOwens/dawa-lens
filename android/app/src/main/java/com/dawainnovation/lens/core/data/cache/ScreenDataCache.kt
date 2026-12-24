package com.dawainnovation.lens.core.data.cache

import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lightweight, process-scoped in-memory cache for expensive clinical screen snapshots
 * (openFDA monographs, RxNorm interaction checks, wellness insights, report assessments,
 * and nearby NDA pharmacy search results).
 *
 * Cleared automatically on `DawaRepository.logout()` and `DawaRepository.clearAllData()`.
 */
@Singleton
class ScreenDataCache @Inject constructor() {

    private data class CacheEntry(
        val value: Any,
        val timestampMs: Long,
    )

    private val entries = ConcurrentHashMap<String, CacheEntry>()
    private val flags = ConcurrentHashMap<String, Boolean>()

    @Suppress("UNCHECKED_CAST")
    fun <T : Any> get(key: String, maxAgeMs: Long = DEFAULT_TTL_MS): T? {
        val entry = entries[key] ?: return null
        if (System.currentTimeMillis() - entry.timestampMs > maxAgeMs) {
            entries.remove(key)
            return null
        }
        return entry.value as? T
    }

    fun put(key: String, value: Any) {
        if (entries.size >= MAX_ENTRIES && !entries.containsKey(key)) {
            evictOldest()
        }
        entries[key] = CacheEntry(value = value, timestampMs = System.currentTimeMillis())
    }

    fun getFlag(key: String): Boolean = flags[key] == true

    fun setFlag(key: String, value: Boolean) {
        flags[key] = value
    }

    fun clearAll() {
        entries.clear()
        flags.clear()
    }

    private fun evictOldest() {
        val oldestKeys = entries.entries
            .sortedBy { it.value.timestampMs }
            .take((entries.size - MAX_ENTRIES + 8).coerceAtLeast(1))
            .map { it.key }
        for (k in oldestKeys) {
            entries.remove(k)
        }
    }

    companion object {
        const val DEFAULT_TTL_MS = 10 * 60_000L
        private const val MAX_ENTRIES = 64
    }
}
