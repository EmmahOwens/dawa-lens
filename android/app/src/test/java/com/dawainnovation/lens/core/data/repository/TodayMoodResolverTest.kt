package com.dawainnovation.lens.core.data.repository

import com.dawainnovation.lens.core.data.model.WellnessLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class TodayMoodResolverTest {

    private fun isoAt(date: Date): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(date)
    }

    private fun localTime(year: Int, month: Int, day: Int, hour: Int, minute: Int): Date =
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.time

    @Test
    fun returnsNullWhenLogsAreEmpty() {
        val ref = localTime(2026, Calendar.DECEMBER, 26, 10, 0)
        assertNull(resolveLatestTodayMood(emptyList(), referenceDate = ref))
    }

    @Test
    fun returnsNullWhenOnlyPastDayMoodExists() {
        val ref = localTime(2026, Calendar.DECEMBER, 26, 10, 0)
        val yesterday = localTime(2026, Calendar.DECEMBER, 25, 22, 0)
        val logs = listOf(
            WellnessLog(
                id = "w1",
                type = "symptom",
                timestamp = isoAt(yesterday),
                mood = 5,
                energy = 4,
            )
        )
        assertNull(resolveLatestTodayMood(logs, referenceDate = ref))
    }

    @Test
    fun returnsNullForFoodOnlyLogToday() {
        val ref = localTime(2026, Calendar.DECEMBER, 26, 10, 0)
        val morning = localTime(2026, Calendar.DECEMBER, 26, 8, 30)
        val logs = listOf(
            WellnessLog(
                id = "f1",
                type = "food",
                timestamp = isoAt(morning),
                mood = 4,
                energy = 4,
            )
        )
        assertNull(resolveLatestTodayMood(logs, referenceDate = ref))
    }

    @Test
    fun returnsMoodForTodaySymptomOrMoodLog() {
        val ref = localTime(2026, Calendar.DECEMBER, 26, 12, 0)
        val morning = localTime(2026, Calendar.DECEMBER, 26, 9, 0)
        val symptomLog = WellnessLog(id = "s1", type = "symptom", timestamp = isoAt(morning), mood = 2)
        val moodLog = WellnessLog(id = "m1", type = "mood", timestamp = isoAt(morning), mood = 4)
        assertEquals(2, resolveLatestTodayMood(listOf(symptomLog), referenceDate = ref))
        assertEquals(4, resolveLatestTodayMood(listOf(moodLog), referenceDate = ref))
    }

    @Test
    fun returnsLatestTimestampMoodWhenMultipleToday() {
        val ref = localTime(2026, Calendar.DECEMBER, 26, 18, 0)
        val early = localTime(2026, Calendar.DECEMBER, 26, 8, 0)
        val late = localTime(2026, Calendar.DECEMBER, 26, 15, 30)
        val logs = listOf(
            WellnessLog(id = "w1", type = "symptom", timestamp = isoAt(early), mood = 1),
            WellnessLog(id = "w2", type = "mood", timestamp = isoAt(late), mood = 5),
        )
        assertEquals(5, resolveLatestTodayMood(logs, referenceDate = ref))
    }
}
