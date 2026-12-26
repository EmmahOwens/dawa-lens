package com.dawainnovation.lens.core.ota

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OtaPolicyAndModelsTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        explicitNulls = false
    }

    @Test
    fun `isSafeRelativePath accepts valid asset paths`() {
        assertTrue(OtaPolicy.isSafeRelativePath("data/ndaPharmacies.json"))
        assertTrue(OtaPolicy.isSafeRelativePath("data/localFoodDrugInteractions.csv"))
        assertTrue(OtaPolicy.isSafeRelativePath("models/dawa_htr_int8.onnx"))
    }

    @Test
    fun `isSafeRelativePath rejects traversal and invalid paths`() {
        assertFalse(OtaPolicy.isSafeRelativePath(""))
        assertFalse(OtaPolicy.isSafeRelativePath("   "))
        assertFalse(OtaPolicy.isSafeRelativePath("/etc/passwd"))
        assertFalse(OtaPolicy.isSafeRelativePath("../secret.json"))
        assertFalse(OtaPolicy.isSafeRelativePath("data/../secret.json"))
        assertFalse(OtaPolicy.isSafeRelativePath("data\\ndaPharmacies.json"))
        assertFalse(OtaPolicy.isSafeRelativePath("data//ndaPharmacies.json"))
        assertFalse(OtaPolicy.isSafeRelativePath("data/./ndaPharmacies.json"))
    }

    @Test
    fun `isValidSha256Hex validates exact 64 hex chars`() {
        assertTrue(OtaPolicy.isValidSha256Hex("a".repeat(64)))
        assertTrue(OtaPolicy.isValidSha256Hex("0123456789abcdefABCDEF".repeat(2) + "0123456789abcdef0123"))
        assertFalse(OtaPolicy.isValidSha256Hex("a".repeat(63)))
        assertFalse(OtaPolicy.isValidSha256Hex("g".repeat(64)))
    }

    @Test
    fun `isAllowedAssetUrl enforces https and trusted hosts`() {
        val apiBase = "https://dawa-lens.onrender.com/api/v1"
        assertTrue(OtaPolicy.isAllowedAssetUrl("https://dawa-lens.onrender.com/api/v1/ota/assets/nda_pharmacies", apiBase))
        assertTrue(OtaPolicy.isAllowedAssetUrl("https://github.com/EmmahOwens/dawa-lens/releases/download/v2.0.8/dawa_htr_int8.onnx", apiBase))
        assertTrue(OtaPolicy.isAllowedAssetUrl("https://firebasestorage.googleapis.com/v0/b/test/o/model.onnx", apiBase))
        assertTrue(OtaPolicy.isAllowedAssetUrl("http://10.0.2.2:5000/api/v1/ota/assets/nda_pharmacies", apiBase, allowHttpLocalhost = true))

        assertFalse(OtaPolicy.isAllowedAssetUrl("http://dawa-lens.onrender.com/api/v1/ota/assets/nda_pharmacies", apiBase))
        assertFalse(OtaPolicy.isAllowedAssetUrl("https://evil.example.com/model.onnx", apiBase))
        assertFalse(OtaPolicy.isAllowedAssetUrl("http://10.0.2.2:5000/api/v1/ota/assets/nda_pharmacies", apiBase, allowHttpLocalhost = false))
    }

    @Test
    fun `isCompatibleWithAppVersion checks minAppVersion`() {
        assertTrue(OtaPolicy.isCompatibleWithAppVersion(null, "2.0.8"))
        assertTrue(OtaPolicy.isCompatibleWithAppVersion("", "2.0.8"))
        assertTrue(OtaPolicy.isCompatibleWithAppVersion("2.0.7", "2.0.8"))
        assertTrue(OtaPolicy.isCompatibleWithAppVersion("2.0.8", "2.0.8"))
        assertFalse(OtaPolicy.isCompatibleWithAppVersion("2.0.9", "2.0.8"))
        assertFalse(OtaPolicy.isCompatibleWithAppVersion("2.1.0", "2.0.8"))
    }

    @Test
    fun `OtaManifest parses partial JSON with unknown future fields and defaults`() {
        val raw = """
            {
              "schemaVersion": 1,
              "manifestHash": "abc123",
              "futureTopLevelField": true,
              "config": {
                "configVersion": 3,
                "maintenanceMode": false,
                "announcementBanner": "New NDA registry live",
                "features": {
                  "edgeHtrEnabled": false,
                  "futureFlag": true
                },
                "tunables": {
                  "emluSnapThreshold": 0.82
                }
              },
              "assets": [
                {
                  "key": "nda_pharmacies",
                  "relativePath": "data/ndaPharmacies.json",
                  "sha256": "${"a".repeat(64)}",
                  "url": "https://dawa-lens.onrender.com/api/v1/ota/assets/nda_pharmacies"
                }
              ]
            }
        """.trimIndent()

        val manifest = json.decodeFromString<OtaManifest>(raw)
        assertEquals(1, manifest.schemaVersion)
        assertEquals("abc123", manifest.manifestHash)
        assertEquals(3, manifest.config.configVersion)
        assertEquals("New NDA registry live", manifest.config.announcementBanner)
        assertFalse(manifest.config.features.edgeHtrEnabled)
        assertTrue(manifest.config.features.dawaGptEnabled)
        assertEquals(0.82, manifest.config.tunables.emluSnapThreshold, 0.0001)
        assertEquals(12, manifest.config.tunables.otaSyncIntervalHours)
        assertEquals(1, manifest.assets.size)
        assertEquals("nda_pharmacies", manifest.assets[0].key)
    }
}
