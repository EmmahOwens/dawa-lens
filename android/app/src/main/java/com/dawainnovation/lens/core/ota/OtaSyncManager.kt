package com.dawainnovation.lens.core.ota

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.dawainnovation.lens.BuildConfig
import com.dawainnovation.lens.adherence.EngagementQuotesCatalog
import com.dawainnovation.lens.core.data.cache.MapAssetCache
import com.dawainnovation.lens.core.ml.EastAfricanDosageParser
import com.dawainnovation.lens.core.ml.EdgeHtrEngine
import com.dawainnovation.lens.core.search.NativeSearchEngine
import com.dawainnovation.lens.core.telemetry.DawaTelemetry
import com.dawainnovation.lens.core.util.SpecialDayResolver
import com.dawainnovation.lens.feature.clinical.FoodDrugCsvEngine
import com.dawainnovation.lens.feature.clinical.TravelDraRegistry
import com.dawainnovation.lens.feature.dashboard.WellnessPulseQuoteStore
import com.dawainnovation.lens.feature.dawagpt.DawaGPTContextualSuggestions
import com.dawainnovation.lens.feature.pharmacy.NdaPharmacyService
import com.dawainnovation.lens.ui.components.invalidateDawaAssetBitmapCache
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates OTA manifest checks, remote config updates, SHA-256 verified dataset/model
 * downloads, and in-memory cache invalidation without blocking app startup.
 */
@Singleton
class OtaSyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
    private val remoteConfigStore: RemoteConfigStore,
    private val edgeHtrEngine: EdgeHtrEngine,
    private val ndaPharmacyService: NdaPharmacyService,
    private val nativeSearchEngine: NativeSearchEngine,
) {
    private val syncMutex = Mutex()

    // Dedicated client without FirebaseAuthInterceptor; disable automatic redirects so
    // redirect destinations are validated against OtaPolicy.isAllowedAssetUrl().
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    suspend fun syncNow(
        force: Boolean = false,
        allowMeteredForModels: Boolean = false,
    ): OtaSyncResult = withContext(Dispatchers.IO) {
        if (!syncMutex.tryLock()) return@withContext OtaSyncResult.SkippedCooldown
        try {
            val now = System.currentTimeMillis()
            val lastChecked = prefs.getLong(KEY_LAST_CHECKED_MS, 0L)
            if (!force && lastChecked > 0L && (now - lastChecked) < COOLDOWN_MS) {
                return@withContext OtaSyncResult.SkippedCooldown
            }

            // Clear stale OTA overrides whenever the APK VERSION_CODE upgrades so newer bundled
            // assets aren't shadowed by an older OTA download.
            val lastVersionCode = prefs.getInt("last_app_version_code", -1)
            if (lastVersionCode != BuildConfig.VERSION_CODE) {
                runCatching {
                    val otaDir = java.io.File(context.filesDir, "ota_assets")
                    if (otaDir.exists()) otaDir.deleteRecursively()
                }
                context.getSharedPreferences("dawa_ota_assets_v1", Context.MODE_PRIVATE).edit().clear().apply()
                prefs.edit()
                    .putInt("last_app_version_code", BuildConfig.VERSION_CODE)
                    .remove(KEY_MANIFEST_ETAG)
                    .apply()
            }

            val manifestUrl = "${BuildConfig.API_BASE_URL.trimEnd('/')}/ota/manifest"
            val reqBuilder = Request.Builder().url(manifestUrl).get()
            if (!force) {
                prefs.getString(KEY_MANIFEST_ETAG, null)?.takeIf { it.isNotBlank() }?.let { etag ->
                    reqBuilder.header("If-None-Match", etag)
                }
            }

            var candidateEtag: String? = null
            val manifest = httpClient.newCall(reqBuilder.build()).execute().use { response ->
                when {
                    response.code == 304 -> {
                        prefs.edit().putLong(KEY_LAST_CHECKED_MS, now).apply()
                        return@withContext OtaSyncResult.UpToDate
                    }
                    !response.isSuccessful -> {
                        return@withContext OtaSyncResult.Error("Manifest HTTP ${response.code}")
                    }
                    else -> {
                        val body = response.body?.string().orEmpty()
                        val decoded = json.decodeFromString<OtaManifest>(body)
                        candidateEtag = response.header("ETag")
                            ?: decoded.manifestHash.takeIf { it.isNotBlank() }?.let { "\"$it\"" }
                        decoded
                    }
                }
            }

            val configUpdated = remoteConfigStore.update(manifest.config)
            val updatedKeys = mutableListOf<String>()
            val wifiOnlyForModels = manifest.config.features.otaModelAutoDownloadOnWifiOnly
            val unmetered = isUnmeteredNetwork()
            var allEligibleSucceeded = true

            for (asset in manifest.assets) {
                if (!OtaPolicy.isCompatibleWithAppVersion(asset.minAppVersion, BuildConfig.VERSION_NAME)) {
                    continue
                }
                if (!OtaPolicy.isAllowedAssetUrl(asset.url, BuildConfig.API_BASE_URL, BuildConfig.DEBUG)) {
                    continue
                }
                val installedSha = OtaAssetStore.getInstalledSha256(context, asset.key)
                if (installedSha != null &&
                    installedSha.equals(asset.sha256, ignoreCase = true) &&
                    OtaAssetStore.hasOtaOverride(context, asset.relativePath)
                ) {
                    continue
                }
                if (asset.wifiOnly && !allowMeteredForModels && wifiOnlyForModels && !unmetered) {
                    allEligibleSucceeded = false
                    continue
                }

                val committed = downloadAndCommit(asset)
                if (committed) {
                    updatedKeys += asset.key
                } else {
                    allEligibleSucceeded = false
                }
            }

            // Persist manifest ETag ONLY when all eligible assets succeeded so skipped/failed
            // assets (e.g., wifiOnly on cellular) are retried on the next sync.
            prefs.edit()
                .putLong(KEY_LAST_CHECKED_MS, now)
                .apply {
                    if (allEligibleSucceeded && !candidateEtag.isNullOrBlank()) {
                        putString(KEY_MANIFEST_ETAG, candidateEtag)
                    }
                }
                .apply()

            invalidateUpdatedCaches(updatedKeys)

            if (updatedKeys.isEmpty() && !configUpdated) {
                OtaSyncResult.UpToDate
            } else {
                OtaSyncResult.Updated(updatedKeys = updatedKeys, configUpdated = configUpdated)
            }
        } catch (err: Exception) {
            DawaTelemetry.recordNonFatal("ota_sync", err)
            OtaSyncResult.Error(err.message ?: "OTA sync failed")
        } finally {
            syncMutex.unlock()
        }
    }

    private fun downloadAndCommit(asset: OtaAssetDescriptor): Boolean {
        return runCatching {
            var currentUrl = asset.url
            var redirects = 0
            while (redirects < 5) {
                if (!OtaPolicy.isAllowedAssetUrl(currentUrl, BuildConfig.API_BASE_URL, BuildConfig.DEBUG)) {
                    return@runCatching false
                }
                val request = Request.Builder().url(currentUrl).get().build()
                httpClient.newCall(request).execute().use { response ->
                    if (response.code in 301..308) {
                        val location = response.header("Location") ?: return@runCatching false
                        currentUrl = response.request.url.resolve(location)?.toString() ?: return@runCatching false
                        redirects++
                    } else {
                        if (!response.isSuccessful) return@runCatching false
                        val stream = response.body?.byteStream() ?: return@runCatching false
                        return@runCatching OtaAssetStore.stageAndCommitAsset(context, asset, stream)
                    }
                }
            }
            false
        }.onFailure { err ->
            DawaTelemetry.recordNonFatal("ota_asset_download_${asset.key}", err)
        }.getOrDefault(false)
    }

    private suspend fun invalidateUpdatedCaches(updatedKeys: List<String>) {
        if ("nda_pharmacies" in updatedKeys) {
            ndaPharmacyService.invalidateCache(0)
        }
        if ("nda_drug_shops" in updatedKeys) {
            ndaPharmacyService.invalidateCache(1)
        }
        if ("food_drug_interactions" in updatedKeys) {
            FoodDrugCsvEngine.invalidateCache()
        }
        if ("travel_dra_database" in updatedKeys) {
            TravelDraRegistry.invalidateCache()
        }
        if ("htr_model_onnx" in updatedKeys || "htr_model_meta" in updatedKeys) {
            edgeHtrEngine.invalidateSession()
        }
        if ("map_uganda_boundary" in updatedKeys || "map_world_land" in updatedKeys) {
            MapAssetCache.invalidateCache()
        }
        if (updatedKeys.any { it.startsWith("img_") }) {
            invalidateDawaAssetBitmapCache()
        }
        if ("engagement_quotes" in updatedKeys) {
            EngagementQuotesCatalog.invalidateOtaOverrides()
            EngagementQuotesCatalog.loadOtaOverrides(context)
        }
        if ("wellness_pulse_quotes" in updatedKeys) {
            WellnessPulseQuoteStore.invalidateOtaOverrides()
            WellnessPulseQuoteStore.loadOtaOverrides(context)
        }
        if ("special_days_extra" in updatedKeys) {
            SpecialDayResolver.invalidateOtaOverrides()
            SpecialDayResolver.loadOtaOverrides(context)
        }
        if ("dawagpt_suggestions" in updatedKeys) {
            DawaGPTContextualSuggestions.invalidateOtaOverrides()
            DawaGPTContextualSuggestions.loadOtaOverrides(context)
        }
        if ("dosage_shorthand_extra" in updatedKeys) {
            EastAfricanDosageParser.invalidateOtaOverrides()
            EastAfricanDosageParser.loadOtaOverrides(context)
        }
        if ("emlu_lexicon_delta" in updatedKeys) {
            nativeSearchEngine.invalidateOtaLexicon()
        }
    }

    private fun isUnmeteredNetwork(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private companion object {
        const val PREFS_NAME = "dawa_ota_sync_state_v1"
        const val KEY_LAST_CHECKED_MS = "last_checked_ms"
        const val KEY_MANIFEST_ETAG = "manifest_etag"
        const val COOLDOWN_MS = 30L * 60L * 1000L
    }
}
