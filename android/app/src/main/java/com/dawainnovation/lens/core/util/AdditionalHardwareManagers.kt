package com.dawainnovation.lens.core.util

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.location.Geocoder
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.FileProvider
import com.dawainnovation.lens.BuildConfig
import com.dawainnovation.lens.core.network.GitHubReleaseResponse
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float = 0f,
    val city: String? = null,
    val countryName: String? = null,
    val countryCode: String? = null,
)

@Singleton
class NativeLocationManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val fusedClient by lazy { LocationServices.getFusedLocationProviderClient(context) }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(): LocationFix? = withContext(Dispatchers.IO) {
        runCatching {
            val cts = CancellationTokenSource()
            val loc = fusedClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token).await()
                ?: fusedClient.lastLocation.await()
                ?: return@runCatching null

            val geocoder = Geocoder(context, Locale.getDefault())
            val addr = runCatching {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(loc.latitude, loc.longitude, 1)?.firstOrNull()
            }.getOrNull()

            LocationFix(
                latitude = loc.latitude,
                longitude = loc.longitude,
                accuracyMeters = loc.accuracy,
                city = addr?.locality ?: addr?.subAdminArea,
                countryName = addr?.countryName,
                countryCode = addr?.countryCode,
            )
        }.getOrNull()
    }
}

@Singleton
class NativeMapsNavigationManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun launchExternalNavigation(lat: Double, lng: Double, label: String, mode: String = "d") {
        val navMode = when (mode) {
            "walking" -> "w"
            "boda_boda" -> "l"
            else -> "d"
        }
        val uri = Uri.parse("google.navigation:q=$lat,$lng&mode=$navMode")
        val mapIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.apps.maps")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val fallbackIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("geo:$lat,$lng?q=$lat,$lng(${Uri.encode(label)})"),
        ).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }

        val started = runCatching {
            context.startActivity(mapIntent)
            true
        }.getOrDefault(false)
        if (!started) {
            runCatching { context.startActivity(fallbackIntent) }
        }
    }

    fun dialPhone(phone: String) {
        val clean = phone.trim()
        if (clean.isEmpty()) return
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            )
        }
    }
}

@Singleton
class NativePdfReportGenerator @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    suspend fun generateAndShareCareReport(
        title: String,
        patientLabel: String,
        summaryLines: List<String>,
        fileNamePrefix: String = "DawaLens_CareReport",
    ): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            var page = doc.startPage(pageInfo)
            var canvas = page.canvas

            val titlePaint = Paint().apply { textSize = 18f; isFakeBoldText = true; isAntiAlias = true }
            val subPaint = Paint().apply { textSize = 11f; isAntiAlias = true; color = android.graphics.Color.DKGRAY }
            val bodyPaint = Paint().apply { textSize = 11f; isAntiAlias = true; color = android.graphics.Color.BLACK }

            var y = 52f
            canvas.drawText(title, 40f, y, titlePaint)
            y += 22f
            canvas.drawText("Patient: $patientLabel", 40f, y, subPaint)
            y += 18f
            canvas.drawLine(40f, y, 555f, y, subPaint)
            y += 24f

            var pageNumber = 1
            for (line in summaryLines) {
                val wrapped = wrapLine(line, 78)
                for (chunk in wrapped) {
                    if (y > 790f) {
                        doc.finishPage(page)
                        pageNumber++
                        page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
                        canvas = page.canvas
                        y = 52f
                    }
                    canvas.drawText(chunk, 40f, y, bodyPaint)
                    y += 16f
                }
                y += 4f
            }
            doc.finishPage(page)

            val outDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val outFile = File(outDir, "${fileNamePrefix}_${System.currentTimeMillis()}.pdf")
            FileOutputStream(outFile).use { doc.writeTo(it) }
            doc.close()

            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        }.getOrNull()
    }

    private fun wrapLine(text: String, maxChars: Int): List<String> {
        if (text.length <= maxChars) return listOf(text)
        val out = mutableListOf<String>()
        var idx = 0
        while (idx < text.length) {
            val end = (idx + maxChars).coerceAtMost(text.length)
            out.add(text.substring(idx, end))
            idx = end
        }
        return out
    }
}

sealed interface AppUpdateProgress {
    data class Downloading(val percent: Int) : AppUpdateProgress
    data class ReadyToInstall(val uri: Uri) : AppUpdateProgress
    data class Error(val message: String) : AppUpdateProgress
}

@Singleton
class NativeAppUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
) {
    private val allowedHosts = setOf(
        "github.com",
        "api.github.com",
        "objects.githubusercontent.com",
        "raw.githubusercontent.com",
        "release-assets.githubusercontent.com",
    )

    fun primaryAbi(): String =
        if (Build.SUPPORTED_ABIS.isNotEmpty()) Build.SUPPORTED_ABIS[0] else "arm64-v8a"

    private fun isAllowedHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val lower = host.lowercase(Locale.ROOT)
        if (lower.endsWith(".githubusercontent.com") || lower == "githubusercontent.com") return true
        if (lower == "github-cloud.s3.amazonaws.com" ||
            (lower.startsWith("github-production-release-asset-") && lower.endsWith(".s3.amazonaws.com"))
        ) return true
        return allowedHosts.contains(lower)
    }

    suspend fun fetchLatestRelease(): GitHubReleaseResponse? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(BuildConfig.GITHUB_RELEASES_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "DawaLens-AndroidNative")
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string() ?: return@runCatching null
                json.decodeFromString<GitHubReleaseResponse>(body)
            }
        }.getOrNull()
    }

    /**
     * Resolves SHA-256 checksum for a release APK asset via:
     * 1. GitHub native `asset.digest` (`sha256:...`)
     * 2. Sibling checksum asset (`<apk>.sha256`, `SHA256SUMS.txt`, or `checksums.txt`)
     * 3. Release notes body text
     */
    suspend fun resolveAssetSha256(
        release: GitHubReleaseResponse,
        apkAsset: com.dawainnovation.lens.core.network.GitHubReleaseAsset,
    ): String? = withContext(Dispatchers.IO) {
        val rawDigest = apkAsset.digest?.trim()
        if (!rawDigest.isNullOrEmpty() && rawDigest.lowercase(Locale.ROOT).startsWith("sha256:")) {
            val hex = rawDigest.substring(7).trim()
            if (hex.length == 64) return@withContext hex
        }

        val checksumAsset = release.assets.firstOrNull { a ->
            a.name.equals("${apkAsset.name}.sha256", ignoreCase = true) ||
                a.name.equals("SHA256SUMS.txt", ignoreCase = true) ||
                a.name.equals("checksums.txt", ignoreCase = true)
        }
        if (checksumAsset != null && checksumAsset.browser_download_url.isNotBlank()) {
            val fromAsset = runCatching {
                val req = Request.Builder()
                    .url(checksumAsset.browser_download_url)
                    .header("User-Agent", "DawaLens-AndroidNative")
                    .build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val text = resp.body?.string().orEmpty()
                    val lines = text.lines().filter { it.isNotBlank() }
                    for (line in lines) {
                        if (line.contains(apkAsset.name, ignoreCase = true) || lines.size == 1) {
                            val match = Regex("\\b([a-fA-F0-9]{64})\\b").find(line)
                            if (match != null) return@use match.groupValues[1]
                        }
                    }
                    null
                }
            }.getOrNull()
            if (!fromAsset.isNullOrBlank()) return@withContext fromAsset
        }

        if (release.body.isNotBlank()) {
            val escaped = Regex.escape(apkAsset.name)
            val bodyMatch = Regex("([a-fA-F0-9]{64})\\s+\\*?$escaped").find(release.body)
                ?: Regex("$escaped[^a-fA-F0-9\\n]*([a-fA-F0-9]{64})").find(release.body)
            if (bodyMatch != null) return@withContext bodyMatch.groupValues[1]
        }

        null
    }

    fun isNewerVersion(remote: String, local: String = BuildConfig.VERSION_NAME): Boolean {
        val rParts = remote.replace(Regex("^[^\\d]+"), "").split(".", "-").mapNotNull { it.toIntOrNull() }
        val lParts = local.replace(Regex("^[^\\d]+"), "").split(".", "-").mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    fun downloadApk(downloadUrl: String, expectedSha256: String? = null): Flow<AppUpdateProgress> = flow {
        var currentUrl = downloadUrl.trim()
        val initialUri = URI(currentUrl)
        if (!initialUri.scheme.equals("https", ignoreCase = true) || !isAllowedHost(initialUri.host)) {
            emit(AppUpdateProgress.Error("Untrusted release download URL."))
            return@flow
        }

        var conn: HttpURLConnection? = null
        var redirects = 0
        while (redirects < 5) {
            val url = URL(currentUrl)
            conn = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("Accept", "application/vnd.android.package-archive, application/octet-stream")
                setRequestProperty("User-Agent", "DawaLens-AppUpdater")
                connect()
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 307, 308)) {
                val loc = conn.getHeaderField("Location") ?: break
                val nextUri = URI(currentUrl).resolve(loc)
                if (!nextUri.scheme.equals("https", ignoreCase = true) || !isAllowedHost(nextUri.host)) {
                    emit(AppUpdateProgress.Error("Blocked untrusted redirect host: ${nextUri.host}"))
                    return@flow
                }
                currentUrl = nextUri.toString()
                redirects++
            } else {
                break
            }
        }

        val activeConn = conn ?: run {
            emit(AppUpdateProgress.Error("Failed to connect to release server"))
            return@flow
        }
        val totalBytes = activeConn.contentLengthLong
        val outFile = File(context.cacheDir, "update_${System.currentTimeMillis()}.apk")
        val digest = MessageDigest.getInstance("SHA-256")

        activeConn.inputStream.use { input ->
            FileOutputStream(outFile).use { output ->
                val buf = ByteArray(16 * 1024)
                var downloaded = 0L
                var lastPct = -1
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    output.write(buf, 0, read)
                    digest.update(buf, 0, read)
                    downloaded += read
                    if (downloaded > 150L * 1024L * 1024L) {
                        outFile.delete()
                        emit(AppUpdateProgress.Error("APK exceeds maximum allowed size"))
                        return@flow
                    }
                    if (totalBytes > 0) {
                        val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                        if (pct != lastPct) {
                            lastPct = pct
                            emit(AppUpdateProgress.Downloading(pct))
                        }
                    }
                }
            }
        }

        if (!expectedSha256.isNullOrBlank()) {
            val actualHex = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actualHex.equals(expectedSha256.trim(), ignoreCase = true)) {
                outFile.delete()
                emit(AppUpdateProgress.Error("APK SHA-256 verification failed"))
                return@flow
            }
        }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        emit(AppUpdateProgress.ReadyToInstall(uri))
    }.flowOn(Dispatchers.IO)

    fun launchInstaller(apkUri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
        }
        runCatching { context.startActivity(intent) }
    }
}
