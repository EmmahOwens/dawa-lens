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
 * keyless OpenFreeMap vector styles when online without a local pack).
 */
object OfflineUgandaMapManager {

    const val OPENFREEMAP_LIGHT_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
    const val OPENFREEMAP_DARK_STYLE_URL = "https://tiles.openfreemap.org/styles/dark"
    const val ESRI_SATELLITE_TILES_URL =
        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"
    const val ESRI_SATELLITE_LABELS_TILES_URL =
        "https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/{z}/{y}/{x}"

    private const val MAPS_DIR_NAME = "maps"
    private const val PMTILES_FILE_NAME = "uganda.pmtiles"
    private const val MIN_VALID_BYTES = 1024L

    fun resolveOnlineStyleUri(isDark: Boolean): String =
        if (isDark) OPENFREEMAP_DARK_STYLE_URL else OPENFREEMAP_LIGHT_STYLE_URL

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

    fun buildSatelliteStyleJson(): String = """
        {
          "version": 8,
          "sources": {
            "satellite-source": {
              "type": "raster",
              "tiles": ["$ESRI_SATELLITE_TILES_URL"],
              "tileSize": 256,
              "maxzoom": 17,
              "attribution": "Esri, Maxar, Earthstar Geographics"
            },
            "satellite-labels-source": {
              "type": "raster",
              "tiles": ["$ESRI_SATELLITE_LABELS_TILES_URL"],
              "tileSize": 256,
              "maxzoom": 19,
              "attribution": "Esri, HERE, Garmin, © OpenStreetMap contributors"
            }
          },
          "layers": [
            {
              "id": "bg-layer",
              "type": "background",
              "paint": { "background-color": "#0D1527" }
            },
            {
              "id": "satellite-layer",
              "type": "raster",
              "source": "satellite-source",
              "minzoom": 0,
              "maxzoom": 22
            },
            {
              "id": "satellite-labels-layer",
              "type": "raster",
              "source": "satellite-labels-source",
              "minzoom": 0,
              "maxzoom": 22
            }
          ]
        }
    """.trimIndent()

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

        return """
        {
          "version": 8,
          "sources": {},
          "layers": [
            {
              "id": "bg-layer",
              "type": "background",
              "paint": { "background-color": "$bgHex" }
            }
          ]
        }
        """.trimIndent()
    }
}
