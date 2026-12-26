package com.dawainnovation.lens.core.ota

import kotlinx.serialization.Serializable

@Serializable
data class RemoteFeatureFlags(
    val edgeHtrEnabled: Boolean = true,
    val cloudVisionFallbackEnabled: Boolean = true,
    val dawaGptEnabled: Boolean = true,
    val pharmacyFinderEnabled: Boolean = true,
    val travelCompanionEnabled: Boolean = true,
    val otaModelAutoDownloadOnWifiOnly: Boolean = true,
)

@Serializable
data class RemoteTunables(
    val emluSnapThreshold: Double = 0.78,
    val otaSyncIntervalHours: Int = 12,
    val aiRequestTimeoutSec: Int = 60,
)

@Serializable
data class RemoteAppConfig(
    val configVersion: Int = 1,
    val minSupportedAppVersion: String? = null,
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String? = null,
    val announcementBanner: String? = null,
    val announcementUrl: String? = null,
    val features: RemoteFeatureFlags = RemoteFeatureFlags(),
    val tunables: RemoteTunables = RemoteTunables(),
)

@Serializable
data class OtaAssetDescriptor(
    val key: String,
    val relativePath: String,
    val version: String = "",
    val sha256: String,
    val sizeBytes: Long = 0L,
    val url: String,
    val wifiOnly: Boolean = false,
    val minAppVersion: String? = null,
)

@Serializable
data class OtaManifest(
    val schemaVersion: Int = 1,
    val generatedAt: String = "",
    val manifestHash: String = "",
    val config: RemoteAppConfig = RemoteAppConfig(),
    val assets: List<OtaAssetDescriptor> = emptyList(),
)

sealed class OtaSyncResult {
    data object UpToDate : OtaSyncResult()
    data class Updated(
        val updatedKeys: List<String>,
        val configUpdated: Boolean,
    ) : OtaSyncResult()
    data object SkippedCooldown : OtaSyncResult()
    data class Error(val message: String) : OtaSyncResult()
}
