package com.dawainnovation.lens.core.util

import com.dawainnovation.lens.adherence.NativeAlarmManager
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.data.model.Reminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class SpecialDayResolverTest {

    private fun dateMillis(year: Int, month1Based: Int, day: Int): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, month1Based - 1, day, 9, 0, 0)
        }.timeInMillis

    @Test
    fun `computeEasterSunday matches known Gregorian dates`() {
        assertEquals(4 to 20, SpecialDayResolver.computeEasterSunday(2025))
        assertEquals(4 to 5, SpecialDayResolver.computeEasterSunday(2026))
        assertEquals(3 to 28, SpecialDayResolver.computeEasterSunday(2027))
    }

    @Test
    fun `resolves fixed and movable holidays`() {
        val christmas = SpecialDayResolver.resolveForDate(
            dateMillis = dateMillis(2026, 12, 25),
            userFirstName = "Alex",
        )
        assertNotNull(christmas)
        assertEquals("Christmas Day", christmas?.title)
        assertTrue(christmas?.isPublicHolidayClosure == true)

        val thanksgiving = SpecialDayResolver.resolveForDate(
            dateMillis = dateMillis(2026, 11, 26),
            region = SpecialDayRegion.US,
        )
        assertEquals("Thanksgiving", thanksgiving?.title)

        val ugIndep = SpecialDayResolver.resolveForDate(
            dateMillis = dateMillis(2026, 10, 9),
            region = SpecialDayRegion.UG,
        )
        assertEquals("Independence Day", ugIndep?.title)
        assertTrue(ugIndep?.isPublicHolidayClosure == true)
    }

    @Test
    fun `user birthday takes priority over christmas and combines secondary label`() {
        val ev = SpecialDayResolver.resolveForDate(
            dateMillis = dateMillis(2026, 12, 25),
            userFirstName = "Maria",
            userDateOfBirth = "1996-12-25",
        )
        assertNotNull(ev)
        assertEquals(SpecialDayCategory.USER_BIRTHDAY, ev?.category)
        assertTrue(ev?.shortGreeting?.contains("Happy Birthday, Maria") == true)
        assertTrue(ev?.secondaryTag?.contains("Christmas Day") == true)
        assertTrue(ev?.isPublicHolidayClosure == true)
    }

    @Test
    fun `leap year birthday falls on feb 28 in non leap years`() {
        assertTrue(SpecialDayResolver.isBirthdayToday("2000-02-29", dateMillis(2026, 2, 28)))
        assertTrue(SpecialDayResolver.isBirthdayToday("2000-02-29", dateMillis(2028, 2, 29)))
    }

    @Test
    fun `condition matched health awareness day appears only when relevant`() {
        val hidden = SpecialDayResolver.resolveForDate(
            dateMillis = dateMillis(2026, 11, 14),
            region = SpecialDayRegion.GLOBAL,
        )
        assertNull(hidden)

        val shown = SpecialDayResolver.resolveForDate(
            dateMillis = dateMillis(2026, 11, 14),
            conditions = listOf("Type 2 Diabetes"),
            region = SpecialDayRegion.GLOBAL,
        )
        assertEquals("World Diabetes Day", shown?.title)
    }

    @Test
    fun `computeHolidayRefillAdvisory warns when stock runs low before holiday closure`() {
        val med = Medicine(
            id = "m1",
            name = "Metformin",
            currentQuantity = 6.0,
            dosagePerDose = 1.0,
            frequencyPerDay = 2.0, // 3 days remaining
        )
        val rem = Reminder(
            id = "r1",
            medicineId = "m1",
            medicineName = "Metformin",
            time = "08:00, 20:00",
            enabled = true,
        )
        val advisory = SpecialDayResolver.computeHolidayRefillAdvisory(
            nowMillis = dateMillis(2026, 12, 22), // 3 days before Christmas
            medicines = listOf(med),
            reminders = listOf(rem),
            region = SpecialDayRegion.UG,
        )
        assertNotNull(advisory)
        assertEquals("Christmas Day", advisory?.holidayTitle)
        assertEquals(3, advisory?.daysUntilHoliday)
        assertEquals(listOf("Metformin"), advisory?.affectedMedicines)
    }

    @Test
    fun `buildEngagementSlotsForDay replaces slot 1 when special day is provided`() {
        val special = SpecialDayResolver.resolveForDate(
            dateMillis = dateMillis(2026, 12, 25),
            userFirstName = "Sam",
        )
        val slots = NativeAlarmManager.buildEngagementSlotsForDay(
            dayOfYear = 359,
            dayTimeMillis = dateMillis(2026, 12, 25),
            hasActiveReminders = true,
            specialDay = special,
        )
        val slot1 = slots.first { it.slotIdx == 1 }
        assertTrue(slot1.title.contains("Merry Christmas"))
        assertTrue(slot1.body.contains("Sam"))
    }
}
