package com.dawainnovation.lens.core.ota

import com.dawainnovation.lens.core.updater.UpdateReleaseMatcher
import java.net.URI
import java.util.Locale

/**
 * Pure Kotlin validation rules for OTA asset paths, download origins, checksums,
 * and app-version compatibility (unit tested on the JVM without Android runtime).
 */
object OtaPolicy {
    private val SHA256_REGEX = Regex("^[a-fA-F0-9]{64}$")

    private val TRUSTED_ASSET_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "raw.githubusercontent.com",
        "firebasestorage.googleapis.com",
        "storage.googleapis.com",
    )

    private val LOCALHOST_HOSTS = setOf("localhost", "127.0.0.1", "10.0.2.2")

    fun isSafeRelativePath(relativePath: String): Boolean {
        val trimmed = relativePath.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.startsWith("/") || trimmed.startsWith("\\")) return false
        if (trimmed.contains("\\") || trimmed.contains("..")) return false
        if (trimmed.contains('\u0000')) return false
        return trimmed.split('/').none { it.isEmpty() || it == "." || it == ".." }
    }

    fun isValidSha256Hex(hash: String): Boolean = SHA256_REGEX.matches(hash.trim())

    fun isAllowedAssetUrl(
        url: String,
        apiBaseUrl: String,
        allowHttpLocalhost: Boolean = false,
    ): Boolean {
        val parsed = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        val scheme = parsed.scheme?.lowercase(Locale.US) ?: return false
        val host = parsed.host?.lowercase(Locale.US) ?: return false

        if (scheme == "http") {
            return allowHttpLocalhost && host in LOCALHOST_HOSTS
        }
        if (scheme != "https") return false

        val apiHost = runCatching { URI(apiBaseUrl.trim()).host?.lowercase(Locale.US) }.getOrNull()
        if (apiHost != null && host == apiHost) return true
        if (host in TRUSTED_ASSET_HOSTS) return true
        return TRUSTED_ASSET_HOSTS.any { trusted -> host.endsWith(".$trusted") }
    }

    fun isCompatibleWithAppVersion(
        minAppVersion: String?,
        currentAppVersion: String,
    ): Boolean {
        val required = minAppVersion?.trim().orEmpty()
        if (required.isEmpty()) return true
        return !UpdateReleaseMatcher.isNewerVersion(required, currentAppVersion)
    }
}
