package com.dawainnovation.lens.core.ota

import com.dawainnovation.lens.core.ml.EastAfricanDosageParser
import com.dawainnovation.lens.core.ml.OtaShorthandRule
import com.dawainnovation.lens.core.util.OtaSpecialDayRule
import com.dawainnovation.lens.core.util.SpecialDayRegion
import com.dawainnovation.lens.core.util.SpecialDayResolver
import com.dawainnovation.lens.feature.dawagpt.DawaGPTContextualSuggestions
import com.dawainnovation.lens.feature.dawagpt.OtaSuggestionTopic
import kotlinx.serialization.json.Json
import java.util.Calendar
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

    @Test
    fun `SpecialDayResolver evaluates OTA special day rules`() {
        try {
            SpecialDayResolver.setOtaRulesForTest(
                listOf(
                    OtaSpecialDayRule(
                        id = "ug_immunization_drive",
                        month = 7,
                        day = 15,
                        year = 2026,
                        region = "UG",
                        title = "National Immunization Drive",
                        emoji = "💉",
                        category = "HEALTH_AWARENESS",
                        tone = "EMERALD",
                        shortGreeting = "Immunization Drive",
                        bannerMessage = "Visit your nearest NDA facility.",
                        notificationBody = "National Immunization Drive is today.",
                    ),
                    OtaSpecialDayRule(
                        id = "keyword_only_campaign",
                        month = 7,
                        day = 15,
                        region = "GLOBAL",
                        title = "Asthma Care Check",
                        shortGreeting = "Asthma Check",
                        bannerMessage = "Check inhaler count.",
                        notificationBody = "Asthma Care Check.",
                        matchKeywordsRegex = "asthma|salbutamol",
                    ),
                ),
            )
            val july15 = Calendar.getInstance().apply {
                set(2026, Calendar.JULY, 15, 9, 0, 0)
            }.timeInMillis

            val unmatched = SpecialDayResolver.collectAllEventsForDate(
                dateMillis = july15,
                region = SpecialDayRegion.UG,
                conditions = emptyList(),
                medicineNames = listOf("Paracetamol"),
            )
            assertTrue(unmatched.any { it.id == "ug_immunization_drive_2026" })
            assertFalse(unmatched.any { it.id == "keyword_only_campaign_2026" })

            val matched = SpecialDayResolver.collectAllEventsForDate(
                dateMillis = july15,
                region = SpecialDayRegion.UG,
                conditions = listOf("Asthma"),
                medicineNames = listOf("Salbutamol"),
            )
            assertTrue(matched.any { it.id == "keyword_only_campaign_2026" })
        } finally {
            SpecialDayResolver.invalidateOtaOverrides()
        }
    }

    @Test
    fun `EastAfricanDosageParser applies OTA custom shorthand rules and keeps confirmation`() {
        try {
            EastAfricanDosageParser.setOtaRulesForTest(
                listOf(
                    OtaShorthandRule(
                        code = "EOD",
                        timesPerDay = 1,
                        intervalHours = 48,
                        slots = listOf("morning"),
                        label = "every other day",
                    ),
                ),
            )
            val parsed = EastAfricanDosageParser.parse("Warfarin 5mg EOD")
            assertEquals("5mg", parsed.strength)
            assertEquals("EOD", parsed.shorthandCode)
            assertEquals(48, parsed.intervalHours)
            assertEquals("EOD (every other day)", parsed.frequencyLabel)
            assertTrue(parsed.requiresConfirmation)
        } finally {
            EastAfricanDosageParser.invalidateOtaOverrides()
        }
    }

    @Test
    fun `DawaGPTContextualSuggestions prioritizes OTA topic rules`() {
        try {
            DawaGPTContextualSuggestions.setOtaTopicsForTest(
                listOf(
                    OtaSuggestionTopic(
                        regex = "\\btyphoid\\b",
                        suggestions = listOf(
                            "How long is typhoid treatment?",
                            "Best hygiene tips during typhoid recovery",
                        ),
                    ),
                ),
            )
            val chips = DawaGPTContextualSuggestions.generate(
                userQuery = "I was diagnosed with typhoid today",
                assistantText = "Complete your full antibiotic course.",
                medicines = emptyList(),
                currentRoute = "dashboard",
            )
            assertTrue(chips.any { it.contains("typhoid", ignoreCase = true) })
        } finally {
            DawaGPTContextualSuggestions.invalidateOtaOverrides()
        }
    }
}
