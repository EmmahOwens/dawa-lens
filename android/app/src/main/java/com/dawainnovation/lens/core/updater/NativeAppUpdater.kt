package com.dawainnovation.lens.core.updater

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.dawainnovation.lens.BuildConfig
import com.dawainnovation.lens.core.network.GitHubReleaseAsset
import com.dawainnovation.lens.core.network.GitHubReleaseResponse
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Self-contained GitHub Releases OTA updater for the native Kotlin app.
 *
 * Uses a dedicated [OkHttpClient] isolated from `FirebaseAuthInterceptor` so Firebase JWTs
 * are never attached to GitHub API or release asset requests, conditional `If-None-Match`
 * ETag caching to avoid unauthenticated rate limits, SHA-256 verification, and Android
 * `PackageInstaller.Session` installation with an explicit `ACTION_VIEW` fallback.
 */
@Singleton
class NativeAppUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
) {
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val updatesDir: File
        get() = File(context.cacheDir, UPDATES_DIR_NAME).apply { mkdirs() }

    /**
     * Deletes stale APK/partial files from `cacheDir/updates` (except [keepFileName]) and
     * cleans up any legacy `update_*.apk` files left directly in `cacheDir`.
     */
    fun cleanupStaleApks(keepFileName: String? = null) {
        runCatching {
            updatesDir.listFiles()?.forEach { file ->
                if (!file.isFile) return@forEach
                val isUpdateArtifact = file.name.endsWith(".apk", ignoreCase = true) ||
                    file.name.endsWith(".part", ignoreCase = true)
                if (isUpdateArtifact && file.name != keepFileName) {
                    file.delete()
                }
            }
            context.cacheDir.listFiles { file ->
                file.isFile &&
                    file.name.startsWith("update_") &&
                    file.name.endsWith(".apk", ignoreCase = true)
            }?.forEach { it.delete() }
        }
    }

    suspend fun checkForUpdate(
        currentVersion: String = BuildConfig.VERSION_NAME,
    ): AppUpdateRelease? = withContext(Dispatchers.IO) {
        val release = fetchLatestRelease(currentVersion) ?: return@withContext null
        if (release.draft || release.prerelease) return@withContext null

        val latestVersion = release.tag_name.removePrefix("v").removePrefix("V").trim()
        if (latestVersion.isBlank() || !UpdateReleaseMatcher.isNewerVersion(latestVersion, currentVersion)) {
            return@withContext null
        }

        val supportedAbis = Build.SUPPORTED_ABIS.toList()
        val matchedAsset = UpdateReleaseMatcher.selectBestApkAsset(release.assets, supportedAbis)
            ?: return@withContext null
        if (!UpdateReleaseMatcher.isAllowedDownloadUrl(matchedAsset.browser_download_url)) {
            return@withContext null
        }

        val matchedAbi = supportedAbis.firstOrNull { abi ->
            matchedAsset.name.contains(abi, ignoreCase = true)
        } ?: if (matchedAsset.name.contains("universal", ignoreCase = true)) "universal" else null

        val sha256 = resolveAssetSha256(release, matchedAsset)

        AppUpdateRelease(
            currentVersion = currentVersion,
            latestVersion = latestVersion,
            assetName = matchedAsset.name,
            downloadUrl = matchedAsset.browser_download_url,
            sizeBytes = matchedAsset.size,
            sha256 = sha256,
            releaseNotes = release.body.trim().takeIf { it.isNotEmpty() },
            releasePageUrl = release.html_url.trim().takeIf { it.isNotEmpty() },
            matchedAbi = matchedAbi,
        )
    }

    private fun fetchLatestRelease(currentVersion: String): GitHubReleaseResponse? = runCatching {
        val cachedEtag = prefs.getString(KEY_ETAG, null)
        val cachedJson = prefs.getString(KEY_CACHED_RELEASE_JSON, null)

        val requestBuilder = Request.Builder()
            .url(BuildConfig.GITHUB_RELEASES_URL)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "DawaLens-AndroidNative/$currentVersion")

        if (!cachedEtag.isNullOrBlank() && !cachedJson.isNullOrBlank()) {
            requestBuilder.header("If-None-Match", cachedEtag)
        }

        executeWithValidatedRedirects(requestBuilder.build()).use { resp ->
            when (resp.code) {
                304 -> {
                    if (cachedJson.isNullOrBlank()) return@use null
                    json.decodeFromString<GitHubReleaseResponse>(cachedJson)
                }

                in 200..299 -> {
                    val body = resp.body?.string()?.takeIf { it.isNotBlank() } ?: return@use null
                    val parsed = json.decodeFromString<GitHubReleaseResponse>(body)
                    val etag = resp.header("ETag")
                    prefs.edit()
                        .putString(KEY_CACHED_RELEASE_JSON, body)
                        .apply {
                            if (!etag.isNullOrBlank()) putString(KEY_ETAG, etag)
                            else remove(KEY_ETAG)
                        }
                        .apply()
                    parsed
                }

                else -> null
            }
        }
    }.getOrNull()

    private suspend fun resolveAssetSha256(
        release: GitHubReleaseResponse,
        apkAsset: GitHubReleaseAsset,
    ): String? = withContext(Dispatchers.IO) {
        val rawDigest = apkAsset.digest?.trim()
        if (!rawDigest.isNullOrEmpty() && rawDigest.lowercase(Locale.ROOT).startsWith("sha256:")) {
            val hex = rawDigest.substring(7).trim()
            if (hex.length == 64 && hex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
                return@withContext hex.lowercase(Locale.ROOT)
            }
        }

        val checksumAsset = release.assets.firstOrNull { asset ->
            asset.name.equals("${apkAsset.name}.sha256", ignoreCase = true) ||
                asset.name.equals("SHA256SUMS.txt", ignoreCase = true) ||
                asset.name.equals("checksums.txt", ignoreCase = true)
        }
        if (checksumAsset != null &&
            UpdateReleaseMatcher.isAllowedDownloadUrl(checksumAsset.browser_download_url)
        ) {
            val fromAsset = runCatching {
                val req = Request.Builder()
                    .url(checksumAsset.browser_download_url)
                    .header("User-Agent", "DawaLens-AndroidNative/${BuildConfig.VERSION_NAME}")
                    .build()
                executeWithValidatedRedirects(req).use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val text = resp.body?.string().orEmpty()
                    UpdateReleaseMatcher.extractSha256FromChecksumText(text, apkAsset.name)
                }
            }.getOrNull()
            if (!fromAsset.isNullOrBlank()) return@withContext fromAsset
        }

        UpdateReleaseMatcher.extractSha256FromReleaseBody(release.body, apkAsset.name)
    }

    suspend fun findVerifiedCachedApk(release: AppUpdateRelease): File? = withContext(Dispatchers.IO) {
        val safeName = UpdateReleaseMatcher.sanitizeApkFileName(release.assetName)
        val file = File(updatesDir, safeName)
        if (!file.isFile || file.length() <= 0L) return@withContext null

        if (release.sizeBytes > 0L && file.length() != release.sizeBytes) {
            file.delete()
            return@withContext null
        }

        val expectedSha = release.sha256?.trim()
        if (expectedSha.isNullOrEmpty()) {
            // Fail-closed: never reuse an unverified cached APK without a published SHA-256 digest.
            file.delete()
            return@withContext null
        }
        val actualSha = runCatching { computeFileSha256(file) }.getOrNull()
        if (actualSha == null || !actualSha.equals(expectedSha, ignoreCase = true)) {
            file.delete()
            return@withContext null
        }

        file
    }

    fun downloadApk(release: AppUpdateRelease): Flow<AppUpdateProgress> = flow {
        val cached = findVerifiedCachedApk(release)
        if (cached != null) {
            emit(AppUpdateProgress.ReadyToInstall(cached))
            return@flow
        }

        if (!UpdateReleaseMatcher.isAllowedDownloadUrl(release.downloadUrl)) {
            emit(AppUpdateProgress.Error("Untrusted release download URL."))
            return@flow
        }

        val safeFileName = UpdateReleaseMatcher.sanitizeApkFileName(release.assetName)
        cleanupStaleApks(keepFileName = safeFileName)

        val finalFile = File(updatesDir, safeFileName)
        val partFile = File(updatesDir, "$safeFileName.part")
        if (partFile.exists()) partFile.delete()

        val request = Request.Builder()
            .url(release.downloadUrl.trim())
            .header("Accept", "application/vnd.android.package-archive, application/octet-stream")
            .header("User-Agent", "DawaLens-AppUpdater/${release.currentVersion}")
            .build()

        var completed = false
        try {
            executeWithValidatedRedirects(request).use { response ->
                if (!response.isSuccessful) {
                    emit(AppUpdateProgress.Error("Download failed (HTTP ${response.code}). Please try again."))
                    return@flow
                }
                val body = response.body ?: run {
                    emit(AppUpdateProgress.Error("Release server returned an empty response."))
                    return@flow
                }

                val reportedTotal = body.contentLength().takeIf { it > 0L } ?: release.sizeBytes.coerceAtLeast(0L)
                val digest = MessageDigest.getInstance("SHA-256")
                var downloadedBytes = 0L
                var lastPct = -1
                var lastEmitTimeMs = 0L

                emit(AppUpdateProgress.Downloading(if (reportedTotal > 0L) 0 else null, 0L, reportedTotal))

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloadedBytes += read

                            if (downloadedBytes > MAX_APK_BYTES) {
                                emit(AppUpdateProgress.Error("Update file exceeds the maximum allowed size."))
                                return@flow
                            }

                            val now = System.currentTimeMillis()
                            if (reportedTotal > 0L) {
                                val pct = ((downloadedBytes * 100L) / reportedTotal).toInt().coerceIn(0, 100)
                                if (pct != lastPct && (now - lastEmitTimeMs >= 80L || pct == 100)) {
                                    lastPct = pct
                                    lastEmitTimeMs = now
                                    emit(AppUpdateProgress.Downloading(pct, downloadedBytes, reportedTotal))
                                }
                            } else if (now - lastEmitTimeMs >= 150L) {
                                lastEmitTimeMs = now
                                emit(AppUpdateProgress.Downloading(null, downloadedBytes, 0L))
                            }
                        }
                        output.flush()
                    }
                }

                emit(AppUpdateProgress.Verifying)

                val expectedSha = release.sha256?.trim()
                if (expectedSha.isNullOrEmpty()) {
                    emit(AppUpdateProgress.Error("Update integrity digest (SHA-256) is missing. Install aborted for security."))
                    return@flow
                }
                val actualHex = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actualHex.equals(expectedSha, ignoreCase = true)) {
                    emit(AppUpdateProgress.Error("Update integrity check (SHA-256) failed. Please retry."))
                    return@flow
                }

                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }

                completed = true
                emit(AppUpdateProgress.ReadyToInstall(finalFile))
            }
        } finally {
            if (!completed && partFile.exists()) {
                partFile.delete()
            }
        }
    }.catch { throwable ->
        if (throwable is CancellationException) throw throwable
        val msg = throwable.message?.takeIf { it.isNotBlank() }
            ?: "Couldn't download the update. Please check your internet connection."
        emit(AppUpdateProgress.Error(msg))
    }.flowOn(Dispatchers.IO)

    fun canRequestPackageInstalls(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun createUnknownAppSourcesIntent(): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manageIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            )
            if (manageIntent.resolveActivity(context.packageManager) != null) {
                return manageIntent
            }
        }
        return Intent(Settings.ACTION_SECURITY_SETTINGS)
    }

    suspend fun installViaPackageInstaller(apkFile: File): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            require(apkFile.isFile && apkFile.length() > 0L) {
                "Update APK file is missing or empty."
            }

            val installer = context.packageManager.packageInstaller
            runCatching {
                installer.mySessions.forEach { info ->
                    runCatching { installer.abandonSession(info.sessionId) }
                }
            }

            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                setSize(apkFile.length())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
            }

            val sessionId = installer.createSession(params)
            var committed = false
            try {
                installer.openSession(sessionId).use { session ->
                    session.openWrite("dawa_lens_update.apk", 0L, apkFile.length()).use { out ->
                        FileInputStream(apkFile).use { input ->
                            val buf = ByteArray(32 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read == -1) break
                                out.write(buf, 0, read)
                            }
                        }
                        session.fsync(out)
                    }

                    // Explicit Intent is mandatory with FLAG_MUTABLE on Android 14+ (targetSdk 36).
                    val callbackIntent = Intent(context, AppUpdateInstallReceiver::class.java).apply {
                        action = AppUpdateInstallReceiver.ACTION_INSTALL_RESULT
                    }
                    val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                    } else {
                        PendingIntent.FLAG_UPDATE_CURRENT
                    }
                    val pendingIntent = PendingIntent.getBroadcast(context, sessionId, callbackIntent, flags)
                    session.commit(pendingIntent.intentSender)
                    committed = true
                }
                sessionId
            } finally {
                if (!committed) {
                    runCatching { installer.abandonSession(sessionId) }
                }
            }
        }
    }

    fun createActionViewInstallIntent(apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun executeWithValidatedRedirects(initialRequest: Request): Response {
        var currentUrl = initialRequest.url.toString()
        if (!UpdateReleaseMatcher.isAllowedDownloadUrl(currentUrl)) {
            throw SecurityException("Untrusted update host.")
        }

        var redirects = 0
        while (redirects < MAX_REDIRECTS) {
            val req = initialRequest.newBuilder().url(currentUrl).build()
            val response = httpClient.newCall(req).execute()
            if (response.code in REDIRECT_CODES) {
                val location = response.header("Location")
                response.close()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect missing Location header.")
                }
                val resolved = URI(currentUrl).resolve(location).toString()
                if (!UpdateReleaseMatcher.isAllowedDownloadUrl(resolved)) {
                    val host = runCatching { URI(resolved).host }.getOrNull() ?: "unknown"
                    throw SecurityException("Blocked untrusted redirect host: $host")
                }
                currentUrl = resolved
                redirects++
            } else {
                return response
            }
        }
        throw IllegalStateException("Too many redirects while fetching update.")
    }

    private fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(32 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read == -1) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val PREFS_NAME = "dawa_app_updater"
        private const val KEY_ETAG = "etag"
        private const val KEY_CACHED_RELEASE_JSON = "cached_release_json"
        private const val UPDATES_DIR_NAME = "updates"
        private const val MAX_APK_BYTES = 200L * 1024L * 1024L
        private const val MAX_REDIRECTS = 5
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    }
}
