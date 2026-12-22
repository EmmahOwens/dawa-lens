package com.dawainnovation.lens.feature.dashboard

import com.dawainnovation.lens.core.data.model.DoseLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class WellnessPulseLogicTest {

    private fun isoAtDaysAgo(daysAgo: Int, hour: Int = 9, minute: Int = 0): String {
        val cal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -daysAgo)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(cal.time)
    }

    private fun log(id: String, daysAgo: Int, action: String, hour: Int = 9): DoseLog {
        val iso = isoAtDaysAgo(daysAgo, hour)
        return DoseLog(
            id = id,
            reminderId = "rem-1",
            medicineName = "Metformin",
            dose = "500mg",
            scheduledTime = iso,
            actionTime = iso,
            action = action,
        )
    }

    @Test
    fun quotesCatalogHasAll75EntriesAndFormatsName() {
        assertEquals(75, WELLNESS_PULSE_QUOTES.size)
        assertTrue(WELLNESS_PULSE_QUOTES.all { it.contains("{name}") })
        assertEquals(
            "Consistency is your greatest superpower, Amina.",
            formatWellnessPulseQuote(WELLNESS_PULSE_QUOTES[0], "  Amina  "),
        )
        assertEquals(
            "Consistency is your greatest superpower, friend.",
            formatWellnessPulseQuote(WELLNESS_PULSE_QUOTES[0], "   "),
        )
        assertEquals(
            "Consistency is your greatest superpower, friend.",
            formatWellnessPulseQuote(WELLNESS_PULSE_QUOTES[0], null),
        )
    }

    @Test
    fun sevenDayConsistencyTreatsEmptyDaysAs100Percent() {
        assertEquals(100, calculateSevenDayConsistency(emptyList()))

        // Today has 1 taken + 1 missed (50%), remaining 6 days empty (100% each)
        // Average = (50 + 600) / 7 = 92.857 -> 93%
        val logs = listOf(
            log("1", daysAgo = 0, action = "taken", hour = 8),
            log("2", daysAgo = 0, action = "missed", hour = 14),
        )
        assertEquals(93, calculateSevenDayConsistency(logs))
    }

    @Test
    fun successStreakReturnsZeroWhenEmpty() {
        assertEquals(0, calculateSuccessStreak(emptyList()))
    }

    @Test
    fun successStreakCountsAllTakenAndEmptyDaysUntilFailure() {
        val logs = listOf(
            log("1", daysAgo = 0, action = "taken"),
            log("2", daysAgo = 1, action = "taken"),
            // daysAgo = 2 has no logs -> still counts
            log("3", daysAgo = 3, action = "taken"),
            log("4", daysAgo = 4, action = "skipped"),
            log("5", daysAgo = 5, action = "taken"),
        )
        // Days 0, 1, 2, 3 count; day 4 breaks streak -> 4
        assertEquals(4, calculateSuccessStreak(logs))
    }

    @Test
    fun successStreakAllowsPendingDayZeroWithoutBreaking() {
        val logs = listOf(
            log("1", daysAgo = 0, action = "snoozed"),
            log("2", daysAgo = 1, action = "taken"),
            log("3", daysAgo = 2, action = "taken"),
        )
        assertEquals(3, calculateSuccessStreak(logs))
    }

    @Test
    fun successStreakBreaksOnMissedToday() {
        val logs = listOf(
            log("1", daysAgo = 0, action = "missed"),
            log("2", daysAgo = 1, action = "taken"),
        )
        assertEquals(0, calculateSuccessStreak(logs))
    }
}
