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
    fun `builds native PMTiles vector style when local pack path provided and OpenFreeMap otherwise`() {
        val offlineStyle = OfflineUgandaMapManager.buildMapStyleJson(
            isDark = true,
            localPmtilesAbsolutePath = "/data/user/0/com.dawainnovation.lens/files/maps/uganda.pmtiles",
        )
        assertTrue(offlineStyle.contains("pmtiles://file:///data/user/0/com.dawainnovation.lens/files/maps/uganda.pmtiles"))
        assertTrue(offlineStyle.contains("\"type\": \"vector\""))

        assertEquals(
            "https://tiles.openfreemap.org/styles/liberty",
            OfflineUgandaMapManager.resolveOnlineStyleUri(isDark = false),
        )
        assertEquals(
            "https://tiles.openfreemap.org/styles/dark",
            OfflineUgandaMapManager.resolveOnlineStyleUri(isDark = true),
        )

        val fallbackStyle = OfflineUgandaMapManager.buildMapStyleJson(
            isDark = false,
            localPmtilesAbsolutePath = null,
        )
        assertTrue(fallbackStyle.contains("\"bg-layer\""))
        assertFalse(fallbackStyle.contains("basemaps.cartocdn.com"))
        assertFalse(fallbackStyle.contains("tile.openstreetmap.org"))
    }

    @Test
    fun `computes offline fallback ETAs ordered car faster than boda faster than walk`() {
        for (distanceKm in listOf(0.5, 3.0, 10.0)) {
            val car = computeModeEtaMinutes(distanceKm, "driving", null)
            val boda = computeModeEtaMinutes(distanceKm, "boda_boda", null)
            val walk = computeModeEtaMinutes(distanceKm, "walking", null)
            assertTrue("Expected car ($car) < boda ($boda) at ${distanceKm}km", car < boda)
            assertTrue("Expected boda ($boda) < walk ($walk) at ${distanceKm}km", boda < walk)
        }

        // Sanity check realistic magnitudes (3 km: ~5 min car, ~7 min boda, ~38 min walk)
        assertEquals(5, computeModeEtaMinutes(3.0, "driving", null))
        assertEquals(7, computeModeEtaMinutes(3.0, "boda_boda", null))
        assertEquals(38, computeModeEtaMinutes(3.0, "walking", null))
    }

    @Test
    fun `computes online OSRM ETAs ordered car faster than boda faster than walk`() {
        // Fast open-road route: 10 km in 15 min (900s) by car
        val fastCar = computeModeEtaMinutes(10.0, "driving", 900.0)
        val fastBoda = computeModeEtaMinutes(10.0, "boda_boda", 900.0)
        val fastWalk = computeModeEtaMinutes(10.0, "walking", 900.0)
        assertEquals(15, fastCar)
        assertTrue("Expected car ($fastCar) < boda ($fastBoda)", fastCar < fastBoda)
        assertTrue("Expected boda ($fastBoda) < walk ($fastWalk)", fastBoda < fastWalk)

        // Slower urban route: 2 km in 6 min (360s) by car
        val urbanCar = computeModeEtaMinutes(2.0, "driving", 360.0)
        val urbanBoda = computeModeEtaMinutes(2.0, "boda_boda", 360.0)
        val urbanWalk = computeModeEtaMinutes(2.0, "walking", 360.0)
        assertEquals(6, urbanCar)
        assertTrue("Expected car ($urbanCar) < boda ($urbanBoda)", urbanCar < urbanBoda)
        assertTrue("Expected boda ($urbanBoda) < walk ($urbanWalk)", urbanBoda < urbanWalk)
    }

    @Test
    fun `builds Esri hybrid satellite style capped at maxzoom 17 with labels`() {
        val satelliteStyle = OfflineUgandaMapManager.buildSatelliteStyleJson()
        assertTrue(satelliteStyle.contains("\"version\": 8"))
        assertTrue(satelliteStyle.contains("World_Imagery/MapServer/tile/{z}/{y}/{x}"))
        assertTrue(satelliteStyle.contains("\"maxzoom\": 17"))
        assertTrue(satelliteStyle.contains("World_Boundaries_and_Places/MapServer/tile/{z}/{y}/{x}"))
        assertTrue(satelliteStyle.contains("\"satellite-layer\""))
        assertTrue(satelliteStyle.contains("\"satellite-labels-layer\""))
    }

    @Test
    fun `returns 1 minute for very short distances across all modes`() {
        assertEquals(1, computeModeEtaMinutes(0.02, "driving", null))
        assertEquals(1, computeModeEtaMinutes(0.02, "boda_boda", null))
        assertEquals(1, computeModeEtaMinutes(0.02, "walking", null))
    }
}
