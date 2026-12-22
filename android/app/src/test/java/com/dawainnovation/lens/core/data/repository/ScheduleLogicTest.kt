package com.dawainnovation.lens.core.data.repository

import com.dawainnovation.lens.core.data.model.DoseLog
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.data.model.Reminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Date

class ScheduleLogicTest {

    private fun localDate(year: Int, month1Based: Int, day: Int, hour: Int, minute: Int): Date {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month1Based - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.time
    }

    private fun hhmm(date: Date): String {
        val cal = Calendar.getInstance().apply { time = date }
        return String.format("%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
    }

    // ─── Low Stock / Refill Parity (`refillService.test.ts`) ─────────────────

    @Test
    fun refill_panadolMultiTimeDailyThresholdsAndFloorRounding() {
        val panadol = Medicine(
            id = "panadol-1",
            name = "Panadol Extra",
            dosage = "500mg",
            dosagePerDose = 2.0,
            currentQuantity = 30.0,
            totalQuantity = 60.0,
            unit = "tablets",
            addedAt = ScheduleLogic.nowIso(),
        )
        val reminder = Reminder(
            id = "rem-panadol",
            medicineId = "panadol-1",
            medicineName = "Panadol Extra",
            dose = "2 tablets",
            time = "08:00, 14:00, 20:00",
            repeatSchedule = "daily",
            enabled = true,
            createdAt = ScheduleLogic.nowIso(),
        )

        // Daily dose rate: 2 pills * 3 times = 6 pills/day
        assertEquals(6.0, ScheduleLogic.getDailyDoseRate(panadol, listOf(reminder)), 0.001)

        // 30 pills / 6 = 5 days left (In stock)
        val s30 = ScheduleLogic.calculateRefillStatus(panadol, listOf(reminder))!!
        assertEquals(5, s30.daysRemaining)
        assertFalse(s30.isLow)
        assertFalse(s30.isWarning)

        // 24 pills / 6 = 4 days left (In stock — confirms warning threshold is 3, NOT 5)
        val s24 = ScheduleLogic.calculateRefillStatus(panadol.copy(currentQuantity = 24.0), listOf(reminder))!!
        assertEquals(4, s24.daysRemaining)
        assertFalse(s24.isLow)
        assertFalse(s24.isWarning)

        // 18 pills / 6 = 3 days left (Warning — amber)
        val s18 = ScheduleLogic.calculateRefillStatus(panadol.copy(currentQuantity = 18.0), listOf(reminder))!!
        assertEquals(3, s18.daysRemaining)
        assertFalse(s18.isLow)
        assertTrue(s18.isWarning)

        // 13 pills / 6 = floor(2.166) = 2 days left (Critical — verifies floor, NOT ceil)
        val s13 = ScheduleLogic.calculateRefillStatus(panadol.copy(currentQuantity = 13.0), listOf(reminder))!!
        assertEquals(2, s13.daysRemaining)
        assertTrue(s13.isLow)
        assertFalse(s13.isWarning)

        // 12 pills / 6 = 2 days left (Critical — red)
        val s12 = ScheduleLogic.calculateRefillStatus(panadol.copy(currentQuantity = 12.0), listOf(reminder))!!
        assertEquals(2, s12.daysRemaining)
        assertTrue(s12.isLow)
        assertFalse(s12.isWarning)

        // 6 pills / 6 = 1 day left (Critical)
        val s6 = ScheduleLogic.calculateRefillStatus(panadol.copy(currentQuantity = 6.0), listOf(reminder))!!
        assertEquals(1, s6.daysRemaining)
        assertTrue(s6.isLow)

        // 0 pills = Out of stock AND isLow == true
        val s0 = ScheduleLogic.calculateRefillStatus(panadol.copy(currentQuantity = 0.0), listOf(reminder))!!
        assertEquals(0, s0.daysRemaining)
        assertTrue(s0.isOutOfStock)
        assertTrue(s0.isLow)
        assertFalse(s0.isWarning)
    }

    @Test
    fun refill_multipleSeparateRemindersForSameMedicine() {
        val med = Medicine(
            id = "med-multi",
            name = "Amoxicillin",
            dosage = "250mg",
            dosagePerDose = 1.0,
            currentQuantity = 14.0,
            totalQuantity = 28.0,
            unit = "capsules",
        )
        val r1 = Reminder(
            id = "r1", medicineId = "med-multi", medicineName = "Amoxicillin",
            dose = "1 capsule", time = "08:00", repeatSchedule = "daily", enabled = true,
        )
        val r2 = Reminder(
            id = "r2", medicineId = "med-multi", medicineName = "Amoxicillin",
            dose = "1 capsule", time = "20:00", repeatSchedule = "daily", enabled = true,
        )

        assertEquals(2.0, ScheduleLogic.getDailyDoseRate(med, listOf(r1, r2)), 0.001)
        val status = ScheduleLogic.calculateRefillStatus(med, listOf(r1, r2))!!
        assertEquals(7, status.daysRemaining)
        assertFalse(status.isLow)
        assertFalse(status.isWarning)
    }

    @Test
    fun refill_fallbackWhenNoActiveRemindersExist() {
        val med = Medicine(
            id = "med-no-rem",
            name = "Vitamin C",
            dosage = "1000mg",
            dosagePerDose = 2.0,
            currentQuantity = 6.0,
            totalQuantity = 30.0,
            unit = "tablets",
        )
        assertEquals(2.0, ScheduleLogic.getDailyDoseRate(med, emptyList()), 0.001)
        val status = ScheduleLogic.calculateRefillStatus(med, emptyList())!!
        assertEquals(3, status.daysRemaining)
        assertTrue(status.isWarning)
        assertFalse(status.isLow)
    }

    @Test
    fun refill_unlinkedReminderMatchesByNameAndParsesDoseWhenDosagePerDoseNull() {
        val med = Medicine(
            id = "med-unlinked",
            name = "Metformin",
            dosage = "500mg",
            dosagePerDose = null,
            currentQuantity = 60.0,
            totalQuantity = 100.0,
            unit = "tablets",
        )
        val rem = Reminder(
            id = "rem-unlinked",
            medicineId = null,
            medicineName = "Metformin",
            dose = "2 tablets",
            time = "09:00, 21:00",
            repeatSchedule = "daily",
            enabled = true,
        )

        assertEquals(4.0, ScheduleLogic.getDailyDoseRate(med, listOf(rem)), 0.001)
        val status = ScheduleLogic.calculateRefillStatus(med, listOf(rem))!!
        assertEquals(15, status.daysRemaining)
    }

    @Test
    fun refill_linkedReminderWithDifferentMedicineIdDoesNotMatchByName() {
        val med = Medicine(
            id = "med-a",
            name = "Metformin",
            dosage = "500mg",
            dosagePerDose = 1.0,
            frequencyPerDay = 1.0,
            currentQuantity = 10.0,
            totalQuantity = 30.0,
        )
        val otherRem = Reminder(
            id = "rem-other",
            medicineId = "med-b",
            medicineName = "Metformin",
            dose = "2 tablets",
            time = "08:00, 14:00, 20:00",
            repeatSchedule = "daily",
            enabled = true,
        )
        // Must ignore otherRem because it's explicitly linked to med-b
        assertEquals(1.0, ScheduleLogic.getDailyDoseRate(med, listOf(otherRem)), 0.001)
        assertEquals(10, ScheduleLogic.calculateRefillStatus(med, listOf(otherRem))!!.daysRemaining)
    }

    @Test
    fun refill_customRepeatDaysSchedule() {
        val med = Medicine(
            id = "med-custom",
            name = "Methotrexate",
            dosage = "2.5mg",
            dosagePerDose = 4.0,
            currentQuantity = 12.0,
            totalQuantity = 24.0,
            unit = "tablets",
        )
        val rem = Reminder(
            id = "rem-custom",
            medicineId = "med-custom",
            medicineName = "Methotrexate",
            dose = "4 tablets",
            time = "08:00",
            repeatSchedule = "custom",
            repeatDays = listOf(1, 4),
            enabled = true,
        )

        assertEquals(8.0 / 7.0, ScheduleLogic.getDailyDoseRate(med, listOf(rem)), 0.001)
        val status = ScheduleLogic.calculateRefillStatus(med, listOf(rem))!!
        assertEquals(10, status.daysRemaining)
        assertFalse(status.isLow)
        assertFalse(status.isWarning)
    }

    @Test
    fun refill_weeklyScheduleWithAndWithoutRepeatDays() {
        val med = Medicine(
            id = "med-weekly",
            name = "Alendronate",
            dosage = "70mg",
            dosagePerDose = 1.0,
            currentQuantity = 4.0,
            totalQuantity = 4.0,
        )
        val weeklyDefault = Reminder(
            id = "rw1", medicineId = "med-weekly", medicineName = "Alendronate",
            dose = "1 tablet", time = "08:00", repeatSchedule = "weekly", enabled = true,
        )
        assertEquals(1.0 / 7.0, ScheduleLogic.getDailyDoseRate(med, listOf(weeklyDefault)), 0.001)
        assertEquals(28, ScheduleLogic.calculateRefillStatus(med, listOf(weeklyDefault))!!.daysRemaining)

        val weeklyTwoDays = weeklyDefault.copy(repeatDays = listOf(0, 3))
        assertEquals(2.0 / 7.0, ScheduleLogic.getDailyDoseRate(med, listOf(weeklyTwoDays)), 0.001)
        assertEquals(14, ScheduleLogic.calculateRefillStatus(med, listOf(weeklyTwoDays))!!.daysRemaining)
    }

    @Test
    fun refill_differentiatesDosesRemainingFromDaysRemaining() {
        val amox = Medicine(
            id = "med-freq-test",
            name = "Amoxicillin 500mg",
            dosage = "500mg",
            dosagePerDose = 2.0,
            frequencyPerDay = 3.0,
            currentQuantity = 30.0,
            totalQuantity = 60.0,
        )
        assertEquals(6.0, ScheduleLogic.getDailyDoseRate(amox, emptyList()), 0.001)
        val stAmox = ScheduleLogic.calculateRefillStatus(amox, emptyList())!!
        assertEquals(15, stAmox.dosesRemaining)
        assertEquals(5, stAmox.daysRemaining)
        assertEquals(3.0, stAmox.frequencyPerDay, 0.001)
        assertEquals(2.0, stAmox.dosagePerDose, 0.001)
        assertFalse(stAmox.isLow)
        assertFalse(stAmox.isWarning)

        val ibu = Medicine(
            id = "med-freq-4x",
            name = "Ibuprofen",
            dosage = "400mg",
            dosagePerDose = 1.0,
            frequencyPerDay = 4.0,
            currentQuantity = 20.0,
            totalQuantity = 40.0,
        )
        assertEquals(4.0, ScheduleLogic.getDailyDoseRate(ibu, emptyList()), 0.001)
        val stIbu = ScheduleLogic.calculateRefillStatus(ibu, emptyList())!!
        assertEquals(20, stIbu.dosesRemaining)
        assertEquals(5, stIbu.daysRemaining)
    }

    // ─── Dynamic Schedule Parity (`reminderService.test.ts`) ─────────────────

    @Test
    fun parseReminderTimes_preservesOriginalOrderAcrossMidnight() {
        assertEquals(
            listOf("08:00", "16:00", "00:00"),
            ScheduleLogic.parseReminderTimes("08:00, 16:00, 00:00"),
        )
        assertEquals(
            listOf("22:00", "07:00"),
            ScheduleLogic.parseReminderTimes("22:00,07:00"),
        )
    }

    @Test
    fun calculateDynamicSchedule_preservesEqualSpacingForAllRegimens() {
        // 2-dose early morning
        val r1 = ScheduleLogic.calculateDynamicSchedule(listOf("08:00", "20:00"), 0, localDate(2026, 8, 22, 6, 30))
        assertTrue(r1.hasChanges)
        assertEquals(listOf("06:30", "18:30"), r1.newTimes)
        assertEquals("06:30,18:30", r1.newTimeStr)
        assertEquals(1, r1.adjustedSubsequentCount)

        // 2-dose late morning
        val r2 = ScheduleLogic.calculateDynamicSchedule(listOf("08:00", "20:00"), 0, localDate(2026, 8, 22, 9, 30))
        assertTrue(r2.hasChanges)
        assertEquals(listOf("09:30", "21:30"), r2.newTimes)
        assertEquals("09:30,21:30", r2.newTimeStr)

        // 3-dose 8h spacing slot 0 late
        val r3 = ScheduleLogic.calculateDynamicSchedule(listOf("08:00", "16:00", "00:00"), 0, localDate(2026, 8, 22, 9, 0))
        assertEquals(listOf("09:00", "17:00", "01:00"), r3.newTimes)

        // 3-dose 8h spacing slot 1 late (adjusts ALL slots including slot 0)
        val r4 = ScheduleLogic.calculateDynamicSchedule(listOf("08:00", "16:00", "00:00"), 1, localDate(2026, 8, 22, 17, 15))
        assertEquals(listOf("09:15", "17:15", "01:15"), r4.newTimes)

        // 2-dose slot 1 early (shifts slot 0 earlier too)
        val r5 = ScheduleLogic.calculateDynamicSchedule(listOf("08:00", "20:00"), 1, localDate(2026, 8, 22, 18, 0))
        assertEquals(listOf("06:00", "18:00"), r5.newTimes)
        assertEquals("06:00,18:00", r5.newTimeStr)

        // 3-dose slot 1 early
        val r6 = ScheduleLogic.calculateDynamicSchedule(listOf("08:00", "16:00", "00:00"), 1, localDate(2026, 8, 22, 14, 0))
        assertEquals(listOf("06:00", "14:00", "22:00"), r6.newTimes)

        // 3-dose slot 2 early
        val r7 = ScheduleLogic.calculateDynamicSchedule(listOf("08:00", "16:00", "00:00"), 2, localDate(2026, 8, 22, 22, 0))
        assertEquals(listOf("06:00", "14:00", "22:00"), r7.newTimes)

        // 4-dose slot 2 early
        val r8 = ScheduleLogic.calculateDynamicSchedule(
            listOf("08:00", "14:00", "20:00", "02:00"), 2, localDate(2026, 8, 22, 18, 0),
        )
        assertEquals(listOf("06:00", "12:00", "18:00", "00:00"), r8.newTimes)

        // Unchanged
        val r9 = ScheduleLogic.calculateDynamicSchedule(listOf("08:00", "20:00"), 0, localDate(2026, 8, 22, 8, 0))
        assertFalse(r9.hasChanges)
    }

    @Test
    fun computeShiftOffset_matchesWebRules() {
        val rem = Reminder(id = "rem-1", medicineName = "Paracetamol", time = "08:00,20:00")
        val now = localDate(2026, 8, 22, 12, 0)

        assertEquals(0, ScheduleLogic.computeShiftOffset(rem, emptyList(), now))

        val exact = DoseLog(
            id = "l1", reminderId = "rem-1", medicineName = "Paracetamol",
            scheduledTime = ScheduleLogic.formatIsoUtc(localDate(2026, 8, 22, 8, 0)),
            actionTime = ScheduleLogic.formatIsoUtc(localDate(2026, 8, 22, 8, 0)),
            action = "taken",
        )
        assertEquals(0, ScheduleLogic.computeShiftOffset(rem, listOf(exact), now))

        val late = exact.copy(actionTime = ScheduleLogic.formatIsoUtc(localDate(2026, 8, 22, 8, 45)))
        assertEquals(45, ScheduleLogic.computeShiftOffset(rem, listOf(late), now))

        val early = exact.copy(actionTime = ScheduleLogic.formatIsoUtc(localDate(2026, 8, 22, 7, 30)))
        assertEquals(-30, ScheduleLogic.computeShiftOffset(rem, listOf(early), now))

        val veryEarly = exact.copy(
            scheduledTime = ScheduleLogic.formatIsoUtc(localDate(2026, 8, 22, 20, 0)),
            actionTime = ScheduleLogic.formatIsoUtc(localDate(2026, 8, 22, 9, 0)),
        )
        assertEquals(-660, ScheduleLogic.computeShiftOffset(rem, listOf(veryEarly), now))

        val over24h = exact.copy(
            scheduledTime = ScheduleLogic.formatIsoUtc(localDate(2026, 8, 20, 8, 0)),
            actionTime = ScheduleLogic.formatIsoUtc(localDate(2026, 8, 22, 10, 0)),
        )
        assertEquals(0, ScheduleLogic.computeShiftOffset(rem, listOf(over24h), now))
    }

    @Test
    fun hasOverlapConflict_handlesMidnightWrapping() {
        val others = listOf(
            Reminder(id = "r1", medicineName = "Med A", time = "08:00", enabled = true),
            Reminder(id = "r2", medicineName = "Med B", time = "23:55", enabled = true),
        )
        assertFalse(ScheduleLogic.hasOverlapConflict(listOf("12:00"), "new", null, others))
        assertTrue(ScheduleLogic.hasOverlapConflict(listOf("08:00"), "new", null, others))
        assertTrue(ScheduleLogic.hasOverlapConflict(listOf("08:07"), "new", null, others))
        assertTrue(ScheduleLogic.hasOverlapConflict(listOf("00:02"), "new", null, others))
    }

    @Test
    fun isShiftIntoPast_checksSubsequentSlots() {
        val rem = Reminder(id = "r1", medicineName = "Med A", time = "08:00,20:00", enabled = true)
        val now = localDate(2026, 8, 22, 10, 0)

        assertFalse(ScheduleLogic.isShiftIntoPast(rem, 0, localDate(2026, 8, 22, 8, 0), now))
        assertFalse(ScheduleLogic.isShiftIntoPast(rem, 0, localDate(2026, 8, 22, 6, 0), now))
        assertFalse(ScheduleLogic.isShiftIntoPast(rem, 0, localDate(2026, 8, 22, 11, 0), now))

        val laterNow = localDate(2026, 8, 22, 23, 0)
        assertTrue(ScheduleLogic.isShiftIntoPast(rem, 0, localDate(2026, 8, 22, 10, 0), laterNow))
    }

    @Test
    fun isReminderScheduledOnDate_customWeeklyAndOnce() {
        val mon = localDate(2026, 8, 24, 9, 0) // Monday (DAY_OF_WEEK=2 -> jsDay=1)
        val tue = localDate(2026, 8, 25, 9, 0) // Tuesday (DAY_OF_WEEK=3 -> jsDay=2)
        val wed = localDate(2026, 8, 26, 9, 0) // Wednesday (DAY_OF_WEEK=4 -> jsDay=3)

        val customRem = Reminder(
            id = "rc", medicineName = "Custom", time = "08:00",
            repeatSchedule = "custom", repeatDays = listOf(1, 3), enabled = true,
            createdAt = ScheduleLogic.formatIsoUtc(mon),
        )
        assertTrue(ScheduleLogic.isReminderScheduledOnDate(customRem, mon))
        assertFalse(ScheduleLogic.isReminderScheduledOnDate(customRem, tue))
        assertTrue(ScheduleLogic.isReminderScheduledOnDate(customRem, wed))

        val onceRem = Reminder(
            id = "ro", medicineName = "Once", time = "08:00",
            repeatSchedule = "once", enabled = true,
            createdAt = ScheduleLogic.formatIsoUtc(mon),
        )
        assertTrue(ScheduleLogic.isReminderScheduledOnDate(onceRem, mon))
        assertFalse(ScheduleLogic.isReminderScheduledOnDate(onceRem, tue))
        val takenOnceLog = DoseLog(
            id = "lo", reminderId = "ro", medicineName = "Once",
            scheduledTime = ScheduleLogic.formatIsoUtc(mon),
            actionTime = ScheduleLogic.formatIsoUtc(mon),
            action = "taken",
        )
        assertFalse(ScheduleLogic.isReminderScheduledOnDate(onceRem, mon, listOf(takenOnceLog)))
    }

    @Test
    fun calculateNextDose_shiftedEarlyLateTomorrowAndYesterdayMissed() {
        val now = localDate(2026, 8, 22, 10, 0)
        val rem = Reminder(
            id = "rem-multi", medicineName = "Amoxicillin", dose = "500mg",
            time = "08:00,20:00", repeatSchedule = "daily", enabled = true,
            createdAt = ScheduleLogic.formatIsoUtc(now),
        )

        // Taken early at 06:30 -> next dose today at 18:30
        val earlyLog = DoseLog(
            id = "log-1", reminderId = "rem-multi", medicineName = "Amoxicillin",
            scheduledTime = ScheduleLogic.formatIsoUtc(localDate(2026, 8, 22, 8, 0)),
            actionTime = ScheduleLogic.formatIsoUtc(localDate(2026, 8, 22, 6, 30)),
            action = "taken",
        )
        val nextEarly = ScheduleLogic.calculateNextDose(listOf(rem), listOf(earlyLog), now)
        assertNotNull(nextEarly)
        assertEquals("18:30", hhmm(nextEarly!!.scheduledAt))

        // Taken late at 09:30 -> next dose today at 21:30
        val lateLog = earlyLog.copy(actionTime = ScheduleLogic.formatIsoUtc(localDate(2026, 8, 22, 9, 30)))
        val nextLate = ScheduleLogic.calculateNextDose(listOf(rem), listOf(lateLog), now)
        assertNotNull(nextLate)
        assertEquals("21:30", hhmm(nextLate!!.scheduledAt))

        // Daily single-slot taken today -> next dose tomorrow at 08:00
        val dailyRem = rem.copy(id = "rem-daily", time = "08:00")
        val dailyLog = DoseLog(
            id = "log-d", reminderId = "rem-daily", medicineName = "Amoxicillin",
            scheduledTime = ScheduleLogic.formatIsoUtc(localDate(2026, 8, 22, 8, 0)),
            actionTime = ScheduleLogic.formatIsoUtc(localDate(2026, 8, 22, 8, 5)),
            action = "taken",
        )
        val nextTomorrow = ScheduleLogic.calculateNextDose(listOf(dailyRem), listOf(dailyLog), now)
        assertNotNull(nextTomorrow)
        assertEquals("08:00", hhmm(nextTomorrow!!.scheduledAt))
        val tomorrowCal = Calendar.getInstance().apply { time = nextTomorrow.scheduledAt }
        assertEquals(23, tomorrowCal.get(Calendar.DAY_OF_MONTH))

        // Yesterday's missed dose recorded today must NOT suppress today's 20:00 slot
        val afternoonNow = localDate(2026, 8, 22, 15, 0)
        val eveningRem = rem.copy(id = "rem-eve", time = "20:00")
        val yesterdayMissed = DoseLog(
            id = "log-ym", reminderId = "rem-eve", medicineName = "Amoxicillin",
            scheduledTime = ScheduleLogic.formatIsoUtc(localDate(2026, 8, 21, 20, 0)),
            actionTime = ScheduleLogic.formatIsoUtc(localDate(2026, 8, 22, 10, 0)),
            action = "missed",
        )
        val nextEve = ScheduleLogic.calculateNextDose(listOf(eveningRem), listOf(yesterdayMissed), afternoonNow)
        assertNotNull(nextEve)
        val eve = nextEve!!
        val eveCal = Calendar.getInstance().apply { time = eve.scheduledAt }
        assertEquals(22, eveCal.get(Calendar.DAY_OF_MONTH))
        assertEquals("20:00", hhmm(eve.scheduledAt))
    }

    // ─── Timeline Schedule Parity (`timelineSchedule.test.ts`) ───────────────

    @Test
    fun computeDailyTimelineSlots_midnightCrossingAndDynamicShift() {
        val now = localDate(2026, 9, 21, 17, 16)
        val rem = Reminder(
            id = "rem-panadol", medicineName = "Panadol", dose = "2 tablets",
            time = "17:00, 01:00, 09:00", repeatSchedule = "daily", enabled = true,
            createdAt = ScheduleLogic.formatIsoUtc(localDate(2026, 9, 21, 8, 0)),
        )
        val log = DoseLog(
            id = "log-1", reminderId = "rem-panadol", medicineName = "Panadol", dose = "2 tablets",
            scheduledTime = ScheduleLogic.formatIsoUtc(localDate(2026, 9, 21, 17, 0)),
            actionTime = ScheduleLogic.formatIsoUtc(localDate(2026, 9, 21, 17, 1)),
            action = "taken",
        )

        val result = ScheduleLogic.computeDailyTimelineSlots(listOf(rem), listOf(log), now)
        assertEquals(3, result.slots.size)
        assertTrue(result.slots[0].isActioned)
        assertEquals("17:00", result.slots[0].baseTime)
        assertNotNull(result.overallNextSlot)
        assertEquals("Panadol", result.overallNextSlot!!.reminder.medicineName)
        assertEquals(1, result.overallNextSlot!!.slotIndex)
        assertEquals("01:00", result.overallNextSlot!!.baseTime)
        assertEquals("01:01", result.overallNextSlot!!.displayTime)
        assertEquals(1, result.overallNextSlot!!.offsetMinutes)
        assertEquals(result.overallNextSlot, result.activeSlotPerReminder["rem-panadol"])
    }

    @Test
    fun computeDailyTimelineSlots_returnsNullNextSlotWhenAllActioned() {
        val now = localDate(2026, 9, 21, 17, 16)
        val rem = Reminder(
            id = "rem-1", medicineName = "Aspirin", dose = "1 pill",
            time = "08:00", repeatSchedule = "daily", enabled = true,
            createdAt = ScheduleLogic.formatIsoUtc(localDate(2026, 9, 21, 7, 0)),
        )
        val log = DoseLog(
            id = "log-done", reminderId = "rem-1", medicineName = "Aspirin", dose = "1 pill",
            scheduledTime = ScheduleLogic.formatIsoUtc(localDate(2026, 9, 21, 8, 0)),
            actionTime = ScheduleLogic.formatIsoUtc(localDate(2026, 9, 21, 8, 5)),
            action = "taken",
        )

        val result = ScheduleLogic.computeDailyTimelineSlots(listOf(rem), listOf(log), now)
        assertEquals(1, result.slots.size)
        assertTrue(result.slots[0].isActioned)
        assertNull(result.overallNextSlot)
    }

    // ─── Schedule Distribution & 12h Formatting ──────────────────────────────

    @Test
    fun distributeScheduleTimes_autoFillsEvenlyAndPreservesStartSlot() {
        assertEquals(listOf("08:00"), ScheduleLogic.distributeScheduleTimes("08:00", 1))
        assertEquals(listOf("08:00", "20:00"), ScheduleLogic.distributeScheduleTimes("08:00", 2))
        assertEquals(listOf("08:00", "16:00", "00:00"), ScheduleLogic.distributeScheduleTimes("08:00", 3))
        assertEquals(listOf("07:30", "13:30", "19:30", "01:30"), ScheduleLogic.distributeScheduleTimes("07:30", 4))
        assertEquals(
            listOf("08:00", "12:48", "17:36", "22:24", "03:12"),
            ScheduleLogic.distributeScheduleTimes("08:00", 5),
        )
        assertEquals(
            listOf("06:00", "10:00", "14:00", "18:00", "22:00", "02:00"),
            ScheduleLogic.distributeScheduleTimes("06:00", 6),
        )
        // Wrap-around preserves start time at index 0 rather than sorting
        assertEquals(listOf("22:00", "10:00"), ScheduleLogic.distributeScheduleTimes("22:00", 2))
        // Blank/invalid input falls back to 08:00
        assertEquals(listOf("08:00", "20:00"), ScheduleLogic.distributeScheduleTimes("", 2))
        assertEquals(listOf("08:00", "20:00"), ScheduleLogic.distributeScheduleTimes("99:99", 2))
    }

    @Test
    fun formatTime12Hour_converts24hToDisplayFormat() {
        assertEquals("12:00 AM", ScheduleLogic.formatTime12Hour("00:00"))
        assertEquals("08:00 AM", ScheduleLogic.formatTime12Hour("08:00"))
        assertEquals("12:00 PM", ScheduleLogic.formatTime12Hour("12:00"))
        assertEquals("04:30 PM", ScheduleLogic.formatTime12Hour("16:30"))
        assertEquals("11:59 PM", ScheduleLogic.formatTime12Hour("23:59"))
        assertEquals("08:00 AM", ScheduleLogic.formatTime12Hour(""))
    }

    @Test
    fun formatIntervalSummary_returnsReadableDuration() {
        assertEquals("12h", ScheduleLogic.formatIntervalSummary(2))
        assertEquals("8h", ScheduleLogic.formatIntervalSummary(3))
        assertEquals("6h", ScheduleLogic.formatIntervalSummary(4))
        assertEquals("4h 48m", ScheduleLogic.formatIntervalSummary(5))
        assertEquals("4h", ScheduleLogic.formatIntervalSummary(6))
    }
}
