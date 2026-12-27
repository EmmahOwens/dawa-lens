package com.dawainnovation.lens.core.data.repository

import com.dawainnovation.lens.adherence.NativeRecurrenceEngine
import com.dawainnovation.lens.core.data.model.DoseLog
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.data.model.Reminder
import com.dawainnovation.lens.core.data.prefs.AdherencePrefsMirror
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Date

class ComplexRegimenScheduleTest {

    private fun localDate(year: Int, month1: Int, day: Int, hour: Int = 9): Date =
        Calendar.getInstance().apply {
            set(year, month1 - 1, day, hour, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.time

    private val base = Reminder(
        id = "rem-1",
        medicineName = "Amoxicillin",
        dose = "500mg",
        time = "08:00",
        repeatSchedule = "daily",
        enabled = true,
        createdAt = "2026-12-01T00:00:00.000Z",
    )

    @Test
    fun `respects startDate and endDate course bounds`() {
        val rem = base.copy(startDate = "2026-12-10", endDate = "2026-12-14")
        assertFalse(ScheduleLogic.isReminderScheduledOnDate(rem, localDate(2026, 12, 9)))
        assertTrue(ScheduleLogic.isReminderScheduledOnDate(rem, localDate(2026, 12, 10)))
        assertTrue(ScheduleLogic.isReminderScheduledOnDate(rem, localDate(2026, 12, 14)))
        assertFalse(ScheduleLogic.isReminderScheduledOnDate(rem, localDate(2026, 12, 15)))
    }

    @Test
    fun `supports interval days scheduling`() {
        val rem = base.copy(repeatSchedule = "interval", intervalDays = 3, startDate = "2026-12-01")
        assertTrue(ScheduleLogic.isReminderScheduledOnDate(rem, localDate(2026, 12, 1)))
        assertFalse(ScheduleLogic.isReminderScheduledOnDate(rem, localDate(2026, 12, 2)))
        assertTrue(ScheduleLogic.isReminderScheduledOnDate(rem, localDate(2026, 12, 4)))
        val rate = ScheduleLogic.getDailyDoseRate(
            Medicine(id = "m1", name = "Amoxicillin", dosagePerDose = 1.0),
            listOf(rem),
        )
        assertEquals(1.0 / 3.0, rate, 0.001)
    }

    @Test
    fun `supports cyclic 21 on 7 off scheduling`() {
        val rem = base.copy(
            repeatSchedule = "cyclic",
            cycleOnDays = 21,
            cycleOffDays = 7,
            cycleStartDate = "2026-12-01",
        )
        assertTrue(ScheduleLogic.isReminderScheduledOnDate(rem, localDate(2026, 12, 1)))
        assertTrue(ScheduleLogic.isReminderScheduledOnDate(rem, localDate(2026, 12, 21)))
        assertFalse(ScheduleLogic.isReminderScheduledOnDate(rem, localDate(2026, 12, 22)))
        assertFalse(ScheduleLogic.isReminderScheduledOnDate(rem, localDate(2026, 12, 28)))
        assertTrue(ScheduleLogic.isReminderScheduledOnDate(rem, localDate(2026, 12, 29)))
    }

    @Test
    fun `PRN returns null next alarm and evaluates cooldown and daily cap`() {
        val prn = base.copy(
            id = "prn-1",
            repeatSchedule = "as_needed",
            time = "",
            prnMaxDailyDoses = 2,
            prnMinIntervalHours = 4.0,
        )
        assertFalse(ScheduleLogic.isReminderScheduledOnDate(prn, localDate(2026, 12, 27)))
        assertNull(
            NativeRecurrenceEngine.computeNextOccurrence(
                NativeRecurrenceEngine.ReminderSchedule(
                    id = "prn-1",
                    time = "08:00",
                    repeatSchedule = "as_needed",
                ),
                localDate(2026, 12, 27, 7).time,
            )
        )

        val now = localDate(2026, 12, 27, 14)
        val recentLog = DoseLog(
            id = "d1",
            reminderId = "prn-1",
            medicineName = "Paracetamol",
            scheduledTime = ScheduleLogic.formatIsoUtc(localDate(2026, 12, 27, 12)),
            actionTime = ScheduleLogic.formatIsoUtc(localDate(2026, 12, 27, 12)),
            action = "taken",
        )
        val status = ScheduleLogic.evaluatePrnStatus(prn, listOf(recentLog), now)
        assertEquals(1, status.dosesTakenToday)
        assertFalse(status.canTakeNow)
        assertNotNull(status.nextAllowedAtMillis)
    }

    @Test
    fun `quiet hours handles overnight wraparound`() {
        assertTrue(AdherencePrefsMirror.isTimeInQuietWindow(22 * 60, "22:00", "07:00"))
        assertTrue(AdherencePrefsMirror.isTimeInQuietWindow(3 * 60, "22:00", "07:00"))
        assertFalse(AdherencePrefsMirror.isTimeInQuietWindow(7 * 60, "22:00", "07:00"))
        assertFalse(AdherencePrefsMirror.isTimeInQuietWindow(14 * 60, "22:00", "07:00"))
    }

    @Test
    fun `keeps 23-00 today as Next Dose over 07-00 tomorrow before due, during grace window, and advances after taken`() {
        val rem = base.copy(
            id = "rem-overnight",
            time = "23:00, 07:00",
            createdAt = ScheduleLogic.formatIsoUtc(localDate(2026, 12, 27, 8)),
        )

        // 1. At 19:49 today: slot 0 = Dec 27 23:00, slot 1 = Dec 28 07:00 -> Next = Dec 27 23:00
        val beforeDue = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 27, 19, 49, 0); set(Calendar.MILLISECOND, 0) }.time
        val tlBefore = ScheduleLogic.computeDailyTimelineSlots(listOf(rem), emptyList(), beforeDue)
        assertEquals(2, tlBefore.slots.size)
        assertEquals("23:00", tlBefore.slots[0].baseTime)
        assertEquals(27, Calendar.getInstance().apply { time = tlBefore.slots[0].scheduledDate }.get(Calendar.DAY_OF_MONTH))
        assertEquals("07:00", tlBefore.slots[1].baseTime)
        assertEquals(28, Calendar.getInstance().apply { time = tlBefore.slots[1].scheduledDate }.get(Calendar.DAY_OF_MONTH))
        assertEquals("23:00", tlBefore.overallNextSlot!!.baseTime)
        assertEquals(27, Calendar.getInstance().apply { time = tlBefore.overallNextSlot!!.scheduledDate }.get(Calendar.DAY_OF_MONTH))

        val nextDoseBefore = ScheduleLogic.calculateNextDose(listOf(rem), emptyList(), beforeDue)
        assertNotNull(nextDoseBefore)
        assertEquals(27, Calendar.getInstance().apply { time = nextDoseBefore!!.scheduledAt }.get(Calendar.DAY_OF_MONTH))
        assertEquals(23, Calendar.getInstance().apply { time = nextDoseBefore!!.scheduledAt }.get(Calendar.HOUR_OF_DAY))

        // 2. At 23:05 today (untaken): STILL Dec 27 23:00 (inside 2h due grace window)
        val justPastDue = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 27, 23, 5, 0); set(Calendar.MILLISECOND, 0) }.time
        val tlDue = ScheduleLogic.computeDailyTimelineSlots(listOf(rem), emptyList(), justPastDue)
        assertEquals("23:00", tlDue.overallNextSlot!!.baseTime)
        assertEquals(27, Calendar.getInstance().apply { time = tlDue.overallNextSlot!!.scheduledDate }.get(Calendar.DAY_OF_MONTH))

        // 3. After 23:00 today is taken: advances to Dec 28 07:00
        val taken2300 = DoseLog(
            id = "log-2300",
            reminderId = "rem-overnight",
            medicineName = "Amoxicillin",
            dose = "500mg",
            scheduledTime = ScheduleLogic.formatIsoUtc(localDate(2026, 12, 27, 23)),
            actionTime = ScheduleLogic.formatIsoUtc(Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 27, 23, 6, 0); set(Calendar.MILLISECOND, 0) }.time),
            action = "taken",
        )
        val afterTaken = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 27, 23, 6, 0); set(Calendar.MILLISECOND, 0) }.time
        val tlAfter = ScheduleLogic.computeDailyTimelineSlots(listOf(rem), listOf(taken2300), afterTaken)
        assertEquals("07:00", tlAfter.overallNextSlot!!.baseTime)
        assertEquals(28, Calendar.getInstance().apply { time = tlAfter.overallNextSlot!!.scheduledDate }.get(Calendar.DAY_OF_MONTH))
    }
}
