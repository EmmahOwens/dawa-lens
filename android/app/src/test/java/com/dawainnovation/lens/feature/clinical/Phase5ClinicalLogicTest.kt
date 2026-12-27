package com.dawainnovation.lens.feature.clinical

import com.dawainnovation.lens.core.data.model.Reminder
import com.dawainnovation.lens.core.util.EncryptedBackupManager
import com.dawainnovation.lens.core.util.TravelTimezoneCalculator
import com.dawainnovation.lens.core.util.VitalTone
import com.dawainnovation.lens.core.util.VitalsLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class Phase5ClinicalLogicTest {

    @Test
    fun vitalsConversionsAndClassificationsMatchClinicalThresholds() {
        assertEquals(99, VitalsLogic.mmolToMgDl(5.5))
        assertEquals(6.0, VitalsLogic.mgDlToMmol(108.0), 0.05)
        assertEquals(22.9, VitalsLogic.calculateBmi(70.0, 175.0)!!, 0.05)
        assertEquals(VitalTone.SUCCESS, VitalsLogic.classifyBloodPressure(118, 76).tone)
        assertEquals(VitalTone.DANGER, VitalsLogic.classifyBloodPressure(145, 92).tone)
        assertEquals("High", VitalsLogic.classifyGlucose(130.0, "mg/dL").label)
        assertEquals("Fever", VitalsLogic.classifyTemperature(38.5).label)
    }

    @Test
    fun travelTimezoneCalculatorHandlesDstAndMidnightWrap() {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val winterMs = fmt.parse("2026-01-15T12:00:00Z")!!.time
        val summerMs = fmt.parse("2026-07-15T12:00:00Z")!!.time
        val reminders = listOf(
            Reminder(id = "r1", medicineName = "Metformin", dose = "500mg", time = "01:00, 20:00", repeatSchedule = "daily", enabled = true),
        )
        val winter = TravelTimezoneCalculator.computePlan(reminders, "Africa/Kampala", "Europe/London", winterMs)
        val summer = TravelTimezoneCalculator.computePlan(reminders, "Africa/Kampala", "Europe/London", summerMs)

        assertEquals(-3.0, winter.deltaHours, 0.01)
        assertEquals(-2.0, summer.deltaHours, 0.01)
        assertEquals("22:00, 17:00", winter.items.first().shiftedTime)
        assertEquals("23:00, 18:00", summer.items.first().shiftedTime)
    }

    @Test
    fun encryptedBackupRoundTripAndWrongPassphraseRejection() {
        val payload = """{"app":"Dawa Lens","medicines":[{"name":"Coartem"}]}"""
        val encrypted = EncryptedBackupManager.encrypt(payload, "SecurePass99!", "2026-12-27T18:00:00Z")
        assertTrue(encrypted.contains("dawa-lens-backup-v1"))
        assertFalse(encrypted.contains("Coartem"))

        val decrypted = EncryptedBackupManager.decrypt(encrypted, "SecurePass99!")
        assertEquals(payload, decrypted)

        val wrongResult = runCatching { EncryptedBackupManager.decrypt(encrypted, "BadPassword!") }
        assertTrue(wrongResult.isFailure)
    }
}
