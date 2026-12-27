package com.dawainnovation.lens.core.maps

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

/**
 * Manages optional offline Uganda Protomaps (`.pmtiles`) vector map packs stored in internal app
 * storage and builds MapLibre Android 11.8+ styles (`pmtiles://file://...` when installed, or
 * CARTO CDN raster basemaps when online without a local pack).
 */
object OfflineUgandaMapManager {

    private const val MAPS_DIR_NAME = "maps"
    private const val PMTILES_FILE_NAME = "uganda.pmtiles"
    private const val MIN_VALID_BYTES = 1024L

    fun getLocalPmtilesFile(context: Context): File {
        val dir = File(context.filesDir, MAPS_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, PMTILES_FILE_NAME)
    }

    fun isPackInstalled(context: Context): Boolean {
        val file = File(File(context.filesDir, MAPS_DIR_NAME), PMTILES_FILE_NAME)
        return file.exists() && file.length() > MIN_VALID_BYTES
    }

    fun packSizeBytes(context: Context): Long {
        val file = File(File(context.filesDir, MAPS_DIR_NAME), PMTILES_FILE_NAME)
        return if (file.exists()) file.length() else 0L
    }

    suspend fun downloadPack(
        context: Context,
        okHttpClient: OkHttpClient,
        url: String,
        onProgress: (Int) -> Unit = {},
    ): Boolean = withContext(Dispatchers.IO) {
        if (url.isBlank() || (!url.startsWith("https://") && !url.startsWith("http://"))) {
            return@withContext false
        }
        val target = getLocalPmtilesFile(context)
        val tmp = File(target.parentFile, "$PMTILES_FILE_NAME.tmp")
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "DawaLens-Android")
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching false
                val body = resp.body ?: return@runCatching false
                val total = body.contentLength()
                var readTotal = 0L
                var lastPct = -1
                body.byteStream().use { input ->
                    FileOutputStream(tmp).use { output ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            output.write(buf, 0, n)
                            readTotal += n
                            if (total > 0L) {
                                val pct = ((readTotal * 100L) / total).toInt().coerceIn(0, 100)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    onProgress(pct)
                                }
                            }
                        }
                    }
                }
                if (tmp.length() <= MIN_VALID_BYTES) {
                    tmp.delete()
                    return@runCatching false
                }
                if (target.exists()) target.delete()
                tmp.renameTo(target)
            }
        }.onFailure {
            runCatching { tmp.delete() }
        }.getOrDefault(false)
    }

    fun deletePack(context: Context): Boolean {
        val file = File(File(context.filesDir, MAPS_DIR_NAME), PMTILES_FILE_NAME)
        return if (file.exists()) file.delete() else true
    }

    fun buildMapStyleJson(
        isDark: Boolean,
        localPmtilesAbsolutePath: String?,
    ): String {
        val bgHex = if (isDark) "#0E1525" else "#EDF2F7"
        if (!localPmtilesAbsolutePath.isNullOrBlank()) {
            val safePath = localPmtilesAbsolutePath.replace("\\", "\\\\").replace("\"", "\\\"")
            val waterColor = if (isDark) "#142B47" else "#AED5F0"
            val landColor = if (isDark) "#102033" else "#E6ECEF"
            val roadColor = if (isDark) "#334E6F" else "#CBD5E1"
            val majorRoadColor = if (isDark) "#53749C" else "#94A3B8"
            return """
            {
              "version": 8,
              "sources": {
                "uganda": {
                  "type": "vector",
                  "url": "pmtiles://file://$safePath"
                }
              },
              "layers": [
                {
                  "id": "bg-layer",
                  "type": "background",
                  "paint": { "background-color": "$bgHex" }
                },
                {
                  "id": "landuse-layer",
                  "type": "fill",
                  "source": "uganda",
                  "source-layer": "landuse",
                  "paint": { "fill-color": "$landColor", "fill-opacity": 0.9 }
                },
                {
                  "id": "water-layer",
                  "type": "fill",
                  "source": "uganda",
                  "source-layer": "water",
                  "paint": { "fill-color": "$waterColor" }
                },
                {
                  "id": "roads-minor",
                  "type": "line",
                  "source": "uganda",
                  "source-layer": "roads",
                  "paint": { "line-color": "$roadColor", "line-width": 1.1, "line-opacity": 0.75 }
                },
                {
                  "id": "roads-major",
                  "type": "line",
                  "source": "uganda",
                  "source-layer": "roads",
                  "filter": ["in", "pmap:kind", "highway", "major_road"],
                  "paint": { "line-color": "$majorRoadColor", "line-width": 2.0, "line-opacity": 0.9 }
                }
              ]
            }
            """.trimIndent()
        }

        val cartoVariant = if (isDark) "dark_all" else "voyager"
        return """
        {
          "version": 8,
          "sources": {
            "carto": {
              "type": "raster",
              "tiles": [
                "https://a.basemaps.cartocdn.com/rastertiles/$cartoVariant/{z}/{x}/{y}@2x.png",
                "https://b.basemaps.cartocdn.com/rastertiles/$cartoVariant/{z}/{x}/{y}@2x.png",
                "https://c.basemaps.cartocdn.com/rastertiles/$cartoVariant/{z}/{x}/{y}@2x.png"
              ],
              "tileSize": 256,
              "attribution": "© OpenStreetMap contributors, © CARTO"
            }
          },
          "layers": [
            {
              "id": "bg-layer",
              "type": "background",
              "paint": { "background-color": "$bgHex" }
            },
            {
              "id": "carto-layer",
              "type": "raster",
              "source": "carto",
              "minzoom": 0,
              "maxzoom": 19,
              "paint": {
                "raster-opacity": ${if (isDark) "0.92" else "1.0"}
              }
            }
          ]
        }
        """.trimIndent()
    }
}
