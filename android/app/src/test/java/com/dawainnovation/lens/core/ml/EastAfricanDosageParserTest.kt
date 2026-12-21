package com.dawainnovation.lens.core.ml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EastAfricanDosageParserTest {

    @Test
    fun parsesAxbShorthandWithDurationFraction() {
        val res = EastAfricanDosageParser.parse("Paracetamol 500mg 2x3 5/7")
        assertEquals("500mg", res.strength)
        assertEquals("2x3", res.shorthandCode)
        assertEquals(2.0, res.doseQty ?: 0.0, 0.001)
        assertEquals(3, res.timesPerDay)
        assertEquals(8, res.intervalHours)
        assertEquals(5, res.durationDays)
        assertEquals(listOf("morning", "afternoon", "night"), res.slots)
        assertTrue(res.confirmationPrompt.orEmpty().contains("2 tablets, 3 times daily"))
        assertTrue(res.confirmationPrompt.orEmpty().contains("for 5 days"))
        assertTrue(res.requiresConfirmation)
    }

    @Test
    fun parses3x1OnceDailyDosing() {
        val res = EastAfricanDosageParser.parse("Amoxicillin 3x1")
        assertEquals(3.0, res.doseQty ?: 0.0, 0.001)
        assertEquals(1, res.timesPerDay)
        assertEquals(24, res.intervalHours)
        assertEquals(listOf("morning"), res.slots)
    }

    @Test
    fun parsesHalfTabletAndWeekFraction() {
        val res = EastAfricanDosageParser.parse("1/2x2 2/52")
        assertEquals(0.5, res.doseQty ?: 0.0, 0.001)
        assertEquals(2, res.timesPerDay)
        assertEquals(12, res.intervalHours)
        assertEquals(14, res.durationDays)
        assertTrue(res.confirmationPrompt.orEmpty().contains("half a tablet"))
    }

    @Test
    fun parsesLatinAbbreviationsAndPrefixXDuration() {
        val res = EastAfricanDosageParser.parse("Ciprofloxacin 500mg BD x7/7")
        assertEquals("500mg", res.strength)
        assertEquals("BD", res.shorthandCode)
        assertEquals(2, res.timesPerDay)
        assertEquals(12, res.intervalHours)
        assertEquals(7, res.durationDays)
    }

    @Test
    fun parsesMorningAfternoonEveningSlots() {
        val res = EastAfricanDosageParser.parse("Metformin 500mg 1+0+1")
        assertEquals("1+0+1", res.shorthandCode)
        assertEquals(1.0, res.doseQty ?: 0.0, 0.001)
        assertEquals(2, res.timesPerDay)
        assertEquals(listOf("morning", "evening"), res.slots)
    }

    @Test
    fun handlesBlankInputGracefully() {
        val res = EastAfricanDosageParser.parse("   ")
        assertNull(res.strength)
        assertNull(res.shorthandCode)
        assertNull(res.confirmationPrompt)
        assertTrue(res.requiresConfirmation)
    }
}
