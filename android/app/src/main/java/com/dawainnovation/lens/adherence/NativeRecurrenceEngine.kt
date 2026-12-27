package com.dawainnovation.lens.adherence

import java.util.Calendar

object NativeRecurrenceEngine {

    data class ReminderSchedule(
        val id: String,
        val time: String,
        val repeatSchedule: String,
        val repeatDays: List<Int>? = null,
        val enabled: Boolean = true,
        val createdAt: Long = System.currentTimeMillis(),
        val startDate: String? = null,
        val endDate: String? = null,
        val intervalDays: Int? = null,
        val cycleOnDays: Int? = null,
        val cycleOffDays: Int? = null,
        val cycleStartDate: String? = null,
    )

    internal fun parseLocalDateMillis(dateStr: String?): Long? {
        if (dateStr.isNullOrBlank()) return null
        val clean = dateStr.trim().take(10)
        val parts = clean.split("-")
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null
        return Calendar.getInstance().apply {
            set(y, m - 1, d, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    internal fun startOfDayMillis(millis: Long): Long =
        Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    internal fun daysBetweenLocalDays(startMillis: Long, targetMillis: Long): Int {
        val diff = startOfDayMillis(targetMillis) - startOfDayMillis(startMillis)
        return kotlin.math.round(diff / 86_400_000.0).toInt()
    }

    data class TimeSlot(val hour: Int, val minute: Int)

    fun parseTimeSlots(timeString: String): List<TimeSlot> {
        if (timeString.isBlank()) return emptyList()
        return timeString.split(",")
            .map { it.trim() }
            .filter { it.contains(":") }
            .mapNotNull { part ->
                val pieces = part.split(":")
                if (pieces.size >= 2) {
                    val h = pieces[0].toIntOrNull()
                    val m = pieces[1].toIntOrNull()
                    if (h != null && m != null && h in 0..23 && m in 0..59) TimeSlot(h, m) else null
                } else null
            }
            .sortedWith(compareBy({ it.hour }, { it.minute }))
    }

    fun computeNextOccurrence(reminder: ReminderSchedule, fromMillis: Long): Long? {
        if (!reminder.enabled) return null
        val scheduleType = reminder.repeatSchedule.lowercase().trim().ifEmpty { "daily" }
        if (scheduleType == "as_needed") return null

        val timeSlots = parseTimeSlots(reminder.time)
        if (timeSlots.isEmpty()) return null

        val startMillis = parseLocalDateMillis(reminder.startDate)
        val endMillis = parseLocalDateMillis(reminder.endDate)
        val cycleAnchorMillis = parseLocalDateMillis(reminder.cycleStartDate)
            ?: startMillis
            ?: startOfDayMillis(if (reminder.createdAt > 0L) reminder.createdAt else fromMillis)
        val intervalAnchorMillis = startMillis
            ?: startOfDayMillis(if (reminder.createdAt > 0L) reminder.createdAt else fromMillis)

        val safeInterval = (reminder.intervalDays ?: 0).coerceAtLeast(1)
        val safeOn = (reminder.cycleOnDays ?: 0).coerceAtLeast(0)
        val safeOff = (reminder.cycleOffDays ?: 0).coerceAtLeast(0)
        val cycleLen = safeOn + safeOff

        val searchHorizonDays = when (scheduleType) {
            "once" -> 2
            "weekly" -> 21
            "interval" -> maxOf(35, safeInterval * 2 + 2)
            "cyclic" -> maxOf(45, cycleLen + 14)
            else -> 14
        }

        var earliestCandidate: Long? = null

        for (dayOffset in 0..searchHorizonDays) {
            val dayCal = Calendar.getInstance().apply {
                timeInMillis = fromMillis
                add(Calendar.DAY_OF_YEAR, dayOffset)
            }
            val dayStart = startOfDayMillis(dayCal.timeInMillis)
            if (startMillis != null && dayStart < startMillis) continue
            if (endMillis != null && dayStart > endMillis) break
            val jsDayOfWeek = dayCal.get(Calendar.DAY_OF_WEEK) - 1

            when (scheduleType) {
                "once" -> {
                    // Allow one-time reminders created for later today OR tomorrow morning (dayOffset 0 or 1).
                    // Reject dates older than yesterday to avoid resurrecting stale historical one-time alarms.
                    if (dayOffset > 1) continue
                }
                "weekly" -> {
                    val targetDays = if (!reminder.repeatDays.isNullOrEmpty()) {
                        reminder.repeatDays
                    } else {
                        val createdCal = Calendar.getInstance().apply {
                            timeInMillis = if (reminder.createdAt > 0L) reminder.createdAt else fromMillis
                        }
                        listOf(createdCal.get(Calendar.DAY_OF_WEEK) - 1)
                    }
                    if (!targetDays.contains(jsDayOfWeek)) continue
                }
                "custom" -> {
                    if (!reminder.repeatDays.isNullOrEmpty() && !reminder.repeatDays.contains(jsDayOfWeek)) {
                        continue
                    }
                }
                "interval" -> {
                    if (reminder.intervalDays == null || reminder.intervalDays < 1) continue
                    val deltaDays = daysBetweenLocalDays(intervalAnchorMillis, dayStart)
                    if (deltaDays < 0 || deltaDays % safeInterval != 0) continue
                }
                "cyclic" -> {
                    if (safeOn <= 0 || cycleLen <= 0) continue
                    val deltaDays = daysBetweenLocalDays(cycleAnchorMillis, dayStart)
                    if (deltaDays < 0) continue
                    val pos = deltaDays % cycleLen
                    if (pos >= safeOn) continue
                }
            }

            for (slot in timeSlots) {
                val candidateCal = Calendar.getInstance().apply {
                    set(Calendar.ERA, dayCal.get(Calendar.ERA))
                    set(Calendar.YEAR, dayCal.get(Calendar.YEAR))
                    set(Calendar.DAY_OF_YEAR, dayCal.get(Calendar.DAY_OF_YEAR))
                    set(Calendar.HOUR_OF_DAY, slot.hour)
                    set(Calendar.MINUTE, slot.minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val candidateMillis = candidateCal.timeInMillis
                if (candidateMillis > fromMillis) {
                    if (earliestCandidate == null || candidateMillis < earliestCandidate) {
                        earliestCandidate = candidateMillis
                    }
                }
            }

            if (earliestCandidate != null && earliestCandidate <= dayCal.timeInMillis + 86_400_000L) {
                return earliestCandidate
            }
        }
        return earliestCandidate
    }
}
