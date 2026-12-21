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
    )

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
        val timeSlots = parseTimeSlots(reminder.time)
        if (timeSlots.isEmpty()) return null

        val scheduleType = reminder.repeatSchedule.lowercase().trim().ifEmpty { "daily" }
        val searchHorizonDays = when (scheduleType) {
            "once" -> 2
            "weekly" -> 21
            else -> 14
        }

        var earliestCandidate: Long? = null

        for (dayOffset in 0..searchHorizonDays) {
            val dayCal = Calendar.getInstance().apply {
                timeInMillis = fromMillis
                add(Calendar.DAY_OF_YEAR, dayOffset)
            }
            val jsDayOfWeek = dayCal.get(Calendar.DAY_OF_WEEK) - 1

            when (scheduleType) {
                "once" -> {
                    val createdCal = Calendar.getInstance().apply {
                        timeInMillis = if (reminder.createdAt > 0L) reminder.createdAt else fromMillis
                    }
                    val sameDay = dayCal.get(Calendar.ERA) == createdCal.get(Calendar.ERA) &&
                        dayCal.get(Calendar.YEAR) == createdCal.get(Calendar.YEAR) &&
                        dayCal.get(Calendar.DAY_OF_YEAR) == createdCal.get(Calendar.DAY_OF_YEAR)
                    if (!sameDay && dayOffset > 0) continue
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
