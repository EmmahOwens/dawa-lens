package com.dawainnovation.lens.feature.pharmacy

import com.dawainnovation.lens.core.data.model.NdaPharmacy
import com.dawainnovation.lens.core.maps.OfflineUgandaMapManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PharmacyPhase4LogicTest {

    @Test
    fun `extracts unique Uganda districts with priority hubs first`() {
        val sample = listOf(
            NdaPharmacy(name = "A", district = "Soroti"),
            NdaPharmacy(name = "B", district = "Kampala"),
            NdaPharmacy(name = "C", district = "Arua"),
            NdaPharmacy(name = "D", district = "kampala"),
            NdaPharmacy(name = "E", district = "Wakiso"),
            NdaPharmacy(name = "F", district = ""),
            NdaPharmacy(name = "G", district = "Mbarara"),
            NdaPharmacy(name = "H", district = "Kabale"),
        )
        assertEquals(
            listOf("All", "Kampala", "Wakiso", "Mbarara", "Arua", "Kabale", "Soroti"),
            extractUgandaDistricts(sample),
        )
    }

    @Test
    fun `uses OSRM foot profile for walking and driving otherwise`() {
        assertEquals("foot", resolveOsrmProfile("walking"))
        assertEquals("driving", resolveOsrmProfile("boda_boda"))
        assertEquals("driving", resolveOsrmProfile("driving"))
    }

    @Test
    fun `formats OSRM turn-by-turn step instructions cleanly`() {
        assertEquals(
            "Turn right onto Kampala Road",
            formatOsrmStepInstruction("turn", "right", "Kampala Road"),
        )
        assertEquals("Arrive", formatOsrmStepInstruction("arrive", null, ""))
    }

    @Test
    fun `builds native PMTiles vector style when local pack path provided and CARTO otherwise`() {
        val offlineStyle = OfflineUgandaMapManager.buildMapStyleJson(
            isDark = true,
            localPmtilesAbsolutePath = "/data/user/0/com.dawainnovation.lens/files/maps/uganda.pmtiles",
        )
        assertTrue(offlineStyle.contains("pmtiles://file:///data/user/0/com.dawainnovation.lens/files/maps/uganda.pmtiles"))
        assertTrue(offlineStyle.contains("\"type\": \"vector\""))

        val onlineStyle = OfflineUgandaMapManager.buildMapStyleJson(
            isDark = false,
            localPmtilesAbsolutePath = null,
        )
        assertTrue(onlineStyle.contains("basemaps.cartocdn.com"))
        assertFalse(onlineStyle.contains("tile.openstreetmap.org"))
    }
}
