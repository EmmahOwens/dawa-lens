package com.dawainnovation.lens.adherence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EngagementNotificationReliabilityTest {

    @Test
    fun engagementNotificationIdsDoNotCollideAcrossConsecutiveDaysOrSlots() {
        val seen = mutableSetOf<Int>()
        for (dayOfYear in 1..14) {
            val dayIds = (0..15).map { slot ->
                NativeAlarmManager.engagementNotificationId(dayOfYear, slot)
            }
            // All slots within a day are distinct
            assertEquals(16, dayIds.toSet().size)
            // Across any 7-day rolling window, no two days share an ID
            if (dayOfYear <= 7) {
                for (id in dayIds) {
                    assertTrue("Duplicate engagement ID $id on day $dayOfYear", seen.add(id))
                }
            }
        }
        // Explicitly verify day N and day N+1 have disjoint slot IDs
        val todayIds = (0..8).map { NativeAlarmManager.engagementNotificationId(100, it) }.toSet()
        val tomorrowIds = (0..8).map { NativeAlarmManager.engagementNotificationId(101, it) }.toSet()
        assertTrue(todayIds.intersect(tomorrowIds).isEmpty())
    }

    @Test
    fun buildEngagementSlotsIncludesHydrationQuoteAndWindDown() {
        val now = 1_766_390_400_000L // Deterministic timestamp
        val evenDaySlots = NativeAlarmManager.buildEngagementSlotsForDay(
            dayOfYear = 100,
            dayTimeMillis = now,
            hasActiveReminders = true,
        )
        val bySlot = evenDaySlots.associateBy { it.slotIdx }

        assertEquals("hydration", bySlot[0]?.type)
        assertEquals(8, bySlot[0]?.hour)
        assertEquals(0, bySlot[0]?.minute)

        assertEquals("daily_quote", bySlot[1]?.type)
        assertEquals(9, bySlot[1]?.hour)

        assertEquals("hydration", bySlot[6]?.type)
        assertEquals(18, bySlot[6]?.hour)

        assertEquals("evening_checkin", bySlot[7]?.type)
        assertEquals(20, bySlot[7]?.hour)

        assertEquals("wind_down", bySlot[8]?.type)
        assertEquals(21, bySlot[8]?.hour)
        assertEquals(30, bySlot[8]?.minute)

        assertTrue(evenDaySlots.all { it.title.isNotBlank() && it.body.isNotBlank() })
    }

    @Test
    fun buildEngagementSlotsGatesEveningCheckInOnActiveReminders() {
        val now = 1_766_390_400_000L
        val withoutReminders = NativeAlarmManager.buildEngagementSlotsForDay(
            dayOfYear = 101,
            dayTimeMillis = now,
            hasActiveReminders = false,
        )
        assertFalse(withoutReminders.any { it.type == "evening_checkin" })
        assertTrue(withoutReminders.any { it.type == "hydration" })
        assertTrue(withoutReminders.any { it.type == "movement" && it.hour == 18 })
        assertTrue(withoutReminders.any { it.type == "outdoor_reset" && it.hour == 10 })
    }

    @Test
    fun skipAndPostDoseEncouragementQuotesAreNonBlankAndRotate() {
        val firstSkip = EngagementQuotesCatalog.getSkipEncouragementQuote()
        val secondSkip = EngagementQuotesCatalog.getSkipEncouragementQuote()
        assertTrue(firstSkip.isNotBlank())
        assertTrue(secondSkip.isNotBlank())
        assertNotEquals("Skip encouragement quote should not repeat immediately", firstSkip, secondSkip)

        val encouragements = (1..20).map { EngagementQuotesCatalog.getEncouragementQuote() }
        assertTrue(encouragements.all { it.isNotBlank() })
        assertTrue("Expected encouragement quotes to rotate across calls", encouragements.toSet().size > 1)
    }

    @Test
    fun soundPrefsReaderMapsSkipEncouragementAndHydrationCategories() {
        assertEquals("skipped", SoundPrefsReader.TYPE_TO_CATEGORY["skipped"])
        assertEquals("skipped", SoundPrefsReader.TYPE_TO_CATEGORY["skip_encouragement"])
        assertEquals("taken", SoundPrefsReader.TYPE_TO_CATEGORY["encouragement"])
        assertEquals("taken", SoundPrefsReader.TYPE_TO_CATEGORY["streak"])
        assertEquals("hydration", SoundPrefsReader.TYPE_TO_CATEGORY["hydration"])
        assertEquals("quotes", SoundPrefsReader.TYPE_TO_CATEGORY["daily_quote"])
        assertEquals("quotes", SoundPrefsReader.TYPE_TO_CATEGORY["wind_down"])
    }

    @Test
    fun guardianChannelUsesV2AndFormatsCountdownAccurately() {
        assertEquals("dawa_guardian_v2", AdherenceGuardianService.CHANNEL_ID)
        assertEquals("1m", AdherenceGuardianService.formatCountdown(10_000L))
        assertEquals("42m", AdherenceGuardianService.formatCountdown(42 * 60_000L))
        assertEquals("2h 15m", AdherenceGuardianService.formatCountdown((2 * 60 + 15) * 60_000L))
        assertEquals("1d 3h", AdherenceGuardianService.formatCountdown((27 * 60) * 60_000L))
    }

    @Test
    fun guardianSelectsAuthoritativeFutureTriggerOrFallsBackToEngine() {
        val now = 1_766_390_400_000L
        val futureTrigger = now + 30 * 60_000L
        val storedWithFuture = NativeRecurrenceStore.StoredReminder(
            id = "rem-1",
            time = "08:00",
            repeatSchedule = "daily",
            repeatDays = null,
            enabled = true,
            createdAt = now - 86_400_000L,
            lastScheduledTrigger = futureTrigger,
        )
        assertEquals(
            futureTrigger,
            AdherenceGuardianService.selectNextTriggerMs(storedWithFuture, now),
        )

        val storedWithStale = storedWithFuture.copy(lastScheduledTrigger = now - 60_000L)
        val fallbackTrigger = AdherenceGuardianService.selectNextTriggerMs(storedWithStale, now)
        assertTrue(fallbackTrigger != null && fallbackTrigger > now)

        val disabled = storedWithFuture.copy(enabled = false)
        assertEquals(null, AdherenceGuardianService.selectNextTriggerMs(disabled, now))
    }

    @Test
    fun shouldPromptBackgroundSetupHandlesAggressiveOemCompletionSnoozeAndCorePermissions() {
        val now = 1_766_390_400_000L
        val infinixUnconfigured = OemReliabilityInfo(
            brand = "Infinix",
            manufacturer = "INFINIX MOBILITY LIMITED",
            isAggressiveOem = true,
            batteryOptimizationExempt = false,
            canExactAlarms = true,
            notificationsEnabled = true,
            guidanceText = "",
        )
        assertTrue(
            NativeAlarmManager.shouldPromptBackgroundSetup(
                info = infinixUnconfigured,
                completedVersion = 0,
                lastDismissedMs = 0L,
                nowMs = now,
            )
        )
        // Completed version suppresses prompt when core permissions remain enabled
        assertFalse(
            NativeAlarmManager.shouldPromptBackgroundSetup(
                info = infinixUnconfigured,
                completedVersion = NativeAlarmManager.CURRENT_OEM_SETUP_VERSION,
                lastDismissedMs = 0L,
                nowMs = now,
            )
        )
        // 7-day snooze suppresses within window and re-prompts after window
        assertFalse(
            NativeAlarmManager.shouldPromptBackgroundSetup(
                info = infinixUnconfigured,
                completedVersion = 0,
                lastDismissedMs = now - 3L * 24L * 3_600_000L,
                nowMs = now,
            )
        )
        assertTrue(
            NativeAlarmManager.shouldPromptBackgroundSetup(
                info = infinixUnconfigured,
                completedVersion = 0,
                lastDismissedMs = now - (NativeAlarmManager.OEM_SETUP_SNOOZE_MS + 1_000L),
                nowMs = now,
            )
        )
        // Revoked notifications or exact alarms re-prompt daily even if previously completed
        val notificationsOff = infinixUnconfigured.copy(notificationsEnabled = false)
        assertFalse(
            NativeAlarmManager.shouldPromptBackgroundSetup(
                info = notificationsOff,
                completedVersion = NativeAlarmManager.CURRENT_OEM_SETUP_VERSION,
                lastDismissedMs = now - 6L * 3_600_000L,
                nowMs = now,
            )
        )
        assertTrue(
            NativeAlarmManager.shouldPromptBackgroundSetup(
                info = notificationsOff,
                completedVersion = NativeAlarmManager.CURRENT_OEM_SETUP_VERSION,
                lastDismissedMs = now - 25L * 3_600_000L,
                nowMs = now,
            )
        )
        // Standard Android triggers only when restricted/unexempt
        val standardOk = OemReliabilityInfo(
            brand = "Google",
            manufacturer = "Google",
            isAggressiveOem = false,
            batteryOptimizationExempt = true,
            canExactAlarms = true,
            notificationsEnabled = true,
            guidanceText = "",
            isBackgroundDataRestricted = false,
            isPowerSaveModeActive = false,
        )
        assertFalse(
            NativeAlarmManager.shouldPromptBackgroundSetup(standardOk, 0, 0L, now)
        )
        assertTrue(
            NativeAlarmManager.shouldPromptBackgroundSetup(
                standardOk.copy(isBackgroundDataRestricted = true),
                0,
                0L,
                now,
            )
        )
        assertTrue(
            NativeAlarmManager.shouldPromptBackgroundSetup(
                standardOk.copy(isPowerSaveModeActive = true),
                0,
                0L,
                now,
            )
        )
    }
}
