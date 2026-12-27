package com.dawainnovation.lens.core.updater

import com.dawainnovation.lens.core.network.GitHubReleaseAsset
import java.util.Locale

/**
 * Pure Kotlin release matching, version comparison, checksum extraction, and URL safety helpers
 * used by [NativeAppUpdater] and unit tested without Android runtime dependencies.
 */
object UpdateReleaseMatcher {
    private val KNOWN_ABI_TOKENS = listOf(
        "arm64-v8a",
        "armeabi-v7a",
        "armeabi",
        "x86_64",
        "x86",
    )

    private val ALLOWED_EXACT_HOSTS = setOf(
        "github.com",
        "api.github.com",
        "objects.githubusercontent.com",
        "raw.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "githubusercontent.com",
        "github-cloud.s3.amazonaws.com",
    )

    private val SHA256_REGEX = Regex("\\b([a-fA-F0-9]{64})\\b")

    /**
     * Compares semver-like version tags (e.g., `v2.0.10` vs `2.0.9`, `2.1` vs `2.0.4`,
     * `2.1.0` vs `2.1.0-beta.1`). Returns true strictly when [remote] is newer than [local].
     */
    fun isNewerVersion(remote: String, local: String): Boolean {
        val (remoteCore, remotePre) = parseVersionParts(remote) ?: return false
        val (localCore, localPre) = parseVersionParts(local) ?: return false

        val maxLen = maxOf(remoteCore.size, localCore.size)
        for (i in 0 until maxLen) {
            val r = remoteCore.getOrElse(i) { 0 }
            val l = localCore.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }

        // Same numeric core: stable release > pre-release.
        if (remotePre == null && localPre != null) return true
        if (remotePre != null && localPre == null) return false
        return false
    }

    private fun parseVersionParts(raw: String): Pair<List<Int>, String?>? {
        val stripped = raw.trim().replace(Regex("^[^\\d]+"), "")
        if (stripped.isEmpty()) return null

        val withoutBuild = stripped.substringBefore("+")
        val dashIdx = withoutBuild.indexOf('-')
        val coreStr = if (dashIdx >= 0) withoutBuild.substring(0, dashIdx) else withoutBuild
        val preRelease = if (dashIdx >= 0) {
            withoutBuild.substring(dashIdx + 1).trim().takeIf { it.isNotEmpty() }
        } else {
            null
        }

        val core = coreStr.split(".").map { segment ->
            segment.trim().toIntOrNull() ?: return null
        }
        if (core.isEmpty()) return null
        return core to preRelease
    }

    /**
     * Picks the best APK asset matching [supportedAbis] in priority order.
     * Falls back only to a universal APK (explicitly named `universal` or containing no ABI token).
     * Never selects an incompatible ABI such as `x86_64` on an ARM device.
     */
    fun selectBestApkAsset(
        assets: List<GitHubReleaseAsset>,
        supportedAbis: List<String>,
    ): GitHubReleaseAsset? {
        val apks = assets.filter {
            it.name.endsWith(".apk", ignoreCase = true) && it.browser_download_url.isNotBlank()
        }
        if (apks.isEmpty()) return null

        for (abi in supportedAbis) {
            val needle = abi.trim()
            if (needle.isEmpty()) continue
            val tokenRegex = Regex("(^|[-_.])" + Regex.escape(needle) + "([-_.]|\\.apk$)", RegexOption.IGNORE_CASE)
            val match = apks.firstOrNull { tokenRegex.containsMatchIn(it.name) }
            if (match != null) return match
        }

        return apks.firstOrNull { asset ->
            val lower = asset.name.lowercase(Locale.ROOT)
            lower.contains("universal") || KNOWN_ABI_TOKENS.none { lower.contains(it) }
        }
    }

    /**
     * Extracts a 64-character hex SHA-256 digest from a checksum file (`<apk>.sha256`,
     * `SHA256SUMS.txt`, or `checksums.txt`) matching [assetName].
     */
    fun extractSha256FromChecksumText(text: String, assetName: String): String? {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null

        val escapedName = Regex.escape(assetName)
        val targetedLineRegex = Regex("^([a-fA-F0-9]{64})\\s+\\*?$escapedName$", RegexOption.IGNORE_CASE)
        for (line in lines) {
            val exact = targetedLineRegex.find(line)
            if (exact != null) return exact.groupValues[1].lowercase(Locale.ROOT)
        }

        for (line in lines) {
            if (line.contains(assetName, ignoreCase = true)) {
                val match = SHA256_REGEX.find(line)
                if (match != null) return match.groupValues[1].lowercase(Locale.ROOT)
            }
        }

        if (lines.size == 1) {
            val match = SHA256_REGEX.find(lines[0])
            if (match != null) return match.groupValues[1].lowercase(Locale.ROOT)
        }

        return null
    }

    /**
     * Extracts a 64-character hex SHA-256 digest adjacent to [assetName] in release notes body text.
     */
    fun extractSha256FromReleaseBody(body: String, assetName: String): String? {
        if (body.isBlank()) return null
        val escaped = Regex.escape(assetName)
        val match = Regex("([a-fA-F0-9]{64})\\s+\\*?$escaped", RegexOption.IGNORE_CASE).find(body)
            ?: Regex("$escaped[^a-fA-F0-9\\n]*([a-fA-F0-9]{64})", RegexOption.IGNORE_CASE).find(body)
        return match?.groupValues?.get(1)?.lowercase(Locale.ROOT)
    }

    /**
     * Enforces HTTPS and restricts release/asset/redirect downloads to official GitHub hosts.
     */
    fun isAllowedDownloadUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return false
        val uri = runCatching { java.net.URI(trimmed) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return false
        if (host.isEmpty()) return false
        if (host in ALLOWED_EXACT_HOSTS) return true
        if (host.endsWith(".githubusercontent.com")) return true
        if (host.startsWith("github-production-release-asset-") && host.endsWith(".s3.amazonaws.com")) {
            return true
        }
        return false
    }

    fun sanitizeApkFileName(name: String): String {
        val base = name.substringAfterLast('/').substringAfterLast('\\').trim()
        val cleaned = base.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('_')
        if (cleaned.isEmpty()) return "dawa-lens-update.apk"
        return if (cleaned.endsWith(".apk", ignoreCase = true)) cleaned else "$cleaned.apk"
    }

    fun formatByteSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
    }
}
