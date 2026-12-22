package com.dawainnovation.lens.core.updater

import com.dawainnovation.lens.core.network.GitHubReleaseAsset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateReleaseMatcherTest {

    @Test
    fun isNewerVersion_handlesSemverAndMultiDigitSegments() {
        assertTrue(UpdateReleaseMatcher.isNewerVersion("2.0.10", "2.0.9"))
        assertTrue(UpdateReleaseMatcher.isNewerVersion("v2.1.0", "2.0.4"))
        assertTrue(UpdateReleaseMatcher.isNewerVersion("V.2.1", "2.0.4"))
        assertTrue(UpdateReleaseMatcher.isNewerVersion("3.0.0", "2.9.9"))
        assertTrue(UpdateReleaseMatcher.isNewerVersion("2.1.0", "2.1.0-beta.1"))

        assertFalse(UpdateReleaseMatcher.isNewerVersion("2.0.4", "2.0.4"))
        assertFalse(UpdateReleaseMatcher.isNewerVersion("v2.0.4", "2.0.4"))
        assertFalse(UpdateReleaseMatcher.isNewerVersion("2.0.3", "2.0.4"))
        assertFalse(UpdateReleaseMatcher.isNewerVersion("2.0.4-rc.1", "2.0.4"))
        assertFalse(UpdateReleaseMatcher.isNewerVersion("invalid", "2.0.4"))
        assertFalse(UpdateReleaseMatcher.isNewerVersion("", "2.0.4"))
    }

    @Test
    fun selectBestApkAsset_prefersSupportedAbiThenUniversalAndRejectsIncompatible() {
        val arm64 = GitHubReleaseAsset(
            name = "dawa-lens-2.1.0-arm64-v8a.apk",
            browser_download_url = "https://github.com/EmmahOwens/dawa-lens/releases/download/v2.1.0/dawa-lens-2.1.0-arm64-v8a.apk",
        )
        val armv7 = GitHubReleaseAsset(
            name = "dawa-lens-2.1.0-armeabi-v7a.apk",
            browser_download_url = "https://github.com/EmmahOwens/dawa-lens/releases/download/v2.1.0/dawa-lens-2.1.0-armeabi-v7a.apk",
        )
        val x8664 = GitHubReleaseAsset(
            name = "dawa-lens-2.1.0-x86_64.apk",
            browser_download_url = "https://github.com/EmmahOwens/dawa-lens/releases/download/v2.1.0/dawa-lens-2.1.0-x86_64.apk",
        )
        val universal = GitHubReleaseAsset(
            name = "dawa-lens-2.1.0-universal.apk",
            browser_download_url = "https://github.com/EmmahOwens/dawa-lens/releases/download/v2.1.0/dawa-lens-2.1.0-universal.apk",
        )
        val shaFile = GitHubReleaseAsset(
            name = "dawa-lens-2.1.0-arm64-v8a.apk.sha256",
            browser_download_url = "https://github.com/EmmahOwens/dawa-lens/releases/download/v2.1.0/dawa-lens-2.1.0-arm64-v8a.apk.sha256",
        )

        val assets = listOf(shaFile, x8664, armv7, arm64)
        assertEquals(arm64, UpdateReleaseMatcher.selectBestApkAsset(assets, listOf("arm64-v8a", "armeabi-v7a")))
        assertEquals(armv7, UpdateReleaseMatcher.selectBestApkAsset(listOf(shaFile, x8664, armv7), listOf("arm64-v8a", "armeabi-v7a")))
        assertEquals(universal, UpdateReleaseMatcher.selectBestApkAsset(listOf(shaFile, x8664, universal), listOf("arm64-v8a")))
        assertNull(UpdateReleaseMatcher.selectBestApkAsset(listOf(shaFile, x8664), listOf("arm64-v8a", "armeabi-v7a")))
    }

    @Test
    fun extractSha256_parsesChecksumFilesAndReleaseBodies() {
        val hashA = "a".repeat(64)
        val hashB = "B".repeat(64)
        val checksums = """
            $hashA  dawa-lens-2.1.0-armeabi-v7a.apk
            $hashB *dawa-lens-2.1.0-arm64-v8a.apk
        """.trimIndent()

        assertEquals(
            hashB.lowercase(),
            UpdateReleaseMatcher.extractSha256FromChecksumText(checksums, "dawa-lens-2.1.0-arm64-v8a.apk"),
        )
        assertEquals(
            hashA,
            UpdateReleaseMatcher.extractSha256FromChecksumText("$hashA\n", "dawa-lens-2.1.0-arm64-v8a.apk"),
        )
        assertNull(
            UpdateReleaseMatcher.extractSha256FromChecksumText(checksums, "dawa-lens-2.1.0-x86_64.apk"),
        )

        val body = "Checksums:\n$hashA  dawa-lens-2.1.0-arm64-v8a.apk\nEnjoy!"
        assertEquals(
            hashA,
            UpdateReleaseMatcher.extractSha256FromReleaseBody(body, "dawa-lens-2.1.0-arm64-v8a.apk"),
        )
    }

    @Test
    fun isAllowedDownloadUrl_enforcesHttpsAndGitHubHosts() {
        assertTrue(UpdateReleaseMatcher.isAllowedDownloadUrl("https://api.github.com/repos/EmmahOwens/dawa-lens/releases/latest"))
        assertTrue(UpdateReleaseMatcher.isAllowedDownloadUrl("https://github.com/EmmahOwens/dawa-lens/releases/download/v2.1.0/app.apk"))
        assertTrue(UpdateReleaseMatcher.isAllowedDownloadUrl("https://objects.githubusercontent.com/github-production-release-asset/123"))
        assertTrue(UpdateReleaseMatcher.isAllowedDownloadUrl("https://release-assets.githubusercontent.com/abc"))
        assertTrue(UpdateReleaseMatcher.isAllowedDownloadUrl("https://github-production-release-asset-2e65be.s3.amazonaws.com/xyz"))

        assertFalse(UpdateReleaseMatcher.isAllowedDownloadUrl("http://github.com/EmmahOwens/dawa-lens/releases/download/v2.1.0/app.apk"))
        assertFalse(UpdateReleaseMatcher.isAllowedDownloadUrl("https://evil-github.com/app.apk"))
        assertFalse(UpdateReleaseMatcher.isAllowedDownloadUrl("https://github.com.evil.example/app.apk"))
        assertFalse(UpdateReleaseMatcher.isAllowedDownloadUrl("https://example.com/app.apk"))
    }

    @Test
    fun formatByteSize_andSanitizeFileName() {
        assertEquals("", UpdateReleaseMatcher.formatByteSize(0))
        assertEquals("512 B", UpdateReleaseMatcher.formatByteSize(512))
        assertEquals("640 KB", UpdateReleaseMatcher.formatByteSize(640L * 1024L))
        assertEquals("28.5 MB", UpdateReleaseMatcher.formatByteSize((28.5 * 1024 * 1024).toLong()))

        assertEquals("dawa-lens-2.1.0-arm64-v8a.apk", UpdateReleaseMatcher.sanitizeApkFileName("../dawa-lens-2.1.0-arm64-v8a.apk"))
    }
}
