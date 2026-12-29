package com.dawainnovation.lens.core.updater

import android.content.Intent
import java.io.File

data class AppUpdateRelease(
    val currentVersion: String,
    val latestVersion: String,
    val assetName: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val sha256: String?,
    val releaseNotes: String?,
    val releasePageUrl: String?,
    val matchedAbi: String?,
)

sealed interface AppUpdateProgress {
    data class Downloading(
        val percent: Int?,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : AppUpdateProgress

    data object Verifying : AppUpdateProgress
    data class ReadyToInstall(val apkFile: File) : AppUpdateProgress
    data class Error(val message: String) : AppUpdateProgress
}

sealed interface AppInstallEvent {
    data class ConfirmRequired(val confirmIntent: Intent, val sessionId: Int) : AppInstallEvent
    data object Succeeded : AppInstallEvent
    data class Cancelled(val sessionId: Int) : AppInstallEvent
    data class Failed(
        val status: Int,
        val message: String,
        val canFallbackToActionView: Boolean,
    ) : AppInstallEvent
}

sealed interface AppUpdateUiState {
    data object Hidden : AppUpdateUiState

    data class Available(val release: AppUpdateRelease) : AppUpdateUiState

    data class Downloading(
        val release: AppUpdateRelease,
        val percent: Int?,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : AppUpdateUiState

    data class Verifying(val release: AppUpdateRelease) : AppUpdateUiState

    data class NeedsInstallPermission(
        val release: AppUpdateRelease,
        val apkFile: File,
        val hint: String? = null,
    ) : AppUpdateUiState

    data class ReadyToInstall(
        val release: AppUpdateRelease,
        val apkFile: File,
        val message: String? = null,
    ) : AppUpdateUiState

    data class Installing(
        val release: AppUpdateRelease,
        val apkFile: File,
    ) : AppUpdateUiState

    data class Error(
        val release: AppUpdateRelease,
        val message: String,
        val cachedApkFile: File? = null,
        val isSignatureConflict: Boolean = false,
    ) : AppUpdateUiState
}
