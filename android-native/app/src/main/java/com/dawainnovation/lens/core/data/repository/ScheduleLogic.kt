package com.dawainnovation.lens.core.data.repository

import com.dawainnovation.lens.core.data.model.DoseLog
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.data.model.Reminder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.ceil

data class RefillStatus(
    val daysRemaining: Int,
    val isLow: Boolean,
    val isWarning: Boolean,
    val isOutOfStock: Boolean,
    val dosesRemaining: Int,
    val percentageLeft: Int,
)

data class DynamicScheduleResult(
    val newTimes: List<String>,
    val newTimeStr: String,
    val hasChanges: Boolean,
)

object ScheduleLogic {

    private val isoUtcFormat: SimpleDateFormat
        get() = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

    fun nowIso(): String = isoUtcFormat.format(Date())

    fun parseIsoToDate(iso: String?): Date? {
        if (iso.isNullOrBlank()) return null
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd",
        )
        for (p in patterns) {
            runCatching {
                val fmt = SimpleDateFormat(p, Locale.US).apply {
                    if (p.endsWith("'Z'")) timeZone = TimeZone.getTimeZone("UTC")
                }
                return fmt.parse(iso)
            }
        }
        return iso.toLongOrNull()?.let { Date(it) }
    }

    fun parseReminderTimes(timeStr: String): List<String> =
        timeStr.split(",")
            .map { it.trim() }
            .filter { part ->
                val pieces = part.split(":")
                if (pieces.size != 2) return@filter false
                val h = pieces[0].toIntOrNull() ?: return@filter false
                val m = pieces[1].toIntOrNull() ?: return@filter false
                h in 0..23 && m in 0..59
            }
            .map { part ->
                val (h, m) = part.split(":").map { it.toInt() }
                String.format(Locale.US, "%02d:%02d", h, m)
            }
            .sorted()

    fun hasOverlapConflict(
        proposedTimes: List<String>,
        reminderId: String?,
        patientId: String?,
        allReminders: List<Reminder>,
    ): Boolean {
        fun toMins(t: String): Int {
            val (h, m) = t.split(":").map { it.toInt() }
            return h * 60 + m
        }

        val proposedMins = proposedTimes.mapNotNull { runCatching { toMins(it) }.getOrNull() }
        val others = allReminders.filter {
            it.enabled && it.id != reminderId && (it.patientId ?: "") == (patientId ?: "")
        }

        for (other in others) {
            val otherMins = parseReminderTimes(other.time).map { toMins(it) }
            for (p in proposedMins) {
                for (o in otherMins) {
                    var diff = abs(p - o)
                    if (diff > 12 * 60) diff = 24 * 60 - diff
                    if (diff < 10) return true
                }
            }
        }
        return false
    }

    fun findSlotIndexForTime(times: List<String>, scheduledDate: Date): Int {
        if (times.isEmpty()) return -1
        val cal = Calendar.getInstance().apply { time = scheduledDate }
        val targetMins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        var bestIdx = 0
        var bestDiff = Int.MAX_VALUE
        times.forEachIndexed { idx, t ->
            val (h, m) = t.split(":").map { it.toInt() }
            var diff = abs((h * 60 + m) - targetMins)
            if (diff > 12 * 60) diff = 24 * 60 - diff
            if (diff < bestDiff) {
                bestDiff = diff
                bestIdx = idx
            }
        }
        return bestIdx
    }

    fun calculateDynamicSchedule(
        times: List<String>,
        slotIndex: Int,
        actualTakeTime: Date,
    ): DynamicScheduleResult {
        if (times.isEmpty() || slotIndex !in times.indices) {
            return DynamicScheduleResult(times, times.joinToString(", "), false)
        }

        fun toMins(t: String): Int {
            val (h, m) = t.split(":").map { it.toInt() }
            return h * 60 + m
        }

        val actCal = Calendar.getInstance().apply { time = actualTakeTime }
        val actualMins = actCal.get(Calendar.HOUR_OF_DAY) * 60 + actCal.get(Calendar.MINUTE)

        val newTimes = times.toMutableList()
        newTimes[slotIndex] = String.format(Locale.US, "%02d:%02d", actualMins / 60, actualMins % 60)

        var cumulative = 0
        for (i in (slotIndex + 1) until times.size) {
            var interval = toMins(times[i]) - toMins(times[i - 1])
            if (interval <= 0) interval += 24 * 60
            cumulative += interval
            val shifted = (actualMins + cumulative) % (24 * 60)
            newTimes[i] = String.format(Locale.US, "%02d:%02d", shifted / 60, shifted % 60)
        }

        val newStr = newTimes.joinToString(", ")
        return DynamicScheduleResult(
            newTimes = newTimes,
            newTimeStr = newStr,
            hasChanges = newStr != times.joinToString(", "),
        )
    }

    fun calculateRefillStatus(medicine: Medicine, reminders: List<Reminder>): RefillStatus? {
        val current = medicine.currentQuantity ?: return null
        val total = (medicine.totalQuantity ?: current).coerceAtLeast(1.0)
        val dosePerDose = (medicine.dosagePerDose ?: 1.0).coerceAtLeast(0.1)

        val linkedReminders = reminders.filter {
            it.enabled && (it.medicineId == medicine.id ||
                it.medicineName.equals(medicine.name, ignoreCase = true))
        }
        val dailySlots = linkedReminders.sumOf { parseReminderTimes(it.time).size }
        val freq = (if (dailySlots > 0) dailySlots.toDouble() else (medicine.frequencyPerDay ?: 1.0))
            .coerceAtLeast(0.25)

        val dailyConsumption = freq * dosePerDose
        val daysLeft = ceil(current / dailyConsumption).toInt().coerceAtLeast(0)
        val dosesLeft = (current / dosePerDose).toInt().coerceAtLeast(0)
        val pct = ((current / total) * 100.0).toInt().coerceIn(0, 100)

        return RefillStatus(
            daysRemaining = if (current <= 0.0) 0 else daysLeft,
            isOutOfStock = current <= 0.0,
            isLow = current > 0.0 && daysLeft <= 2,
            isWarning = daysLeft in 3..5,
            dosesRemaining = dosesLeft,
            percentageLeft = pct,
        )
    }

    fun computeCurrentStreak(logs: List<DoseLog>): Int {
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val takenDays = logs
            .filter { it.action == "taken" }
            .mapNotNull { parseIsoToDate(it.actionTime)?.let { d -> dayFmt.format(d) } }
            .toSet()
        if (takenDays.isEmpty()) return 0

        val cal = Calendar.getInstance()
        var streak = 0
        if (!takenDays.contains(dayFmt.format(cal.time))) {
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        while (takenDays.contains(dayFmt.format(cal.time))) {
            streak++
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        return streak
    }

    /**
     * Auto-healing: identifies phantom "missed" dose logs created on off-days
     * for weekly/custom/once reminders (matching `filterInvalidMissedLogs` in `AppContext.tsx`).
     */
    fun findInvalidMissedLogIds(logs: List<DoseLog>, allReminders: List<Reminder>): List<String> {
        val invalid = mutableListOf<String>()
        val remMap = allReminders.associateBy { it.id }
        for (log in logs) {
            if (log.action != "missed") continue
            val rem = remMap[log.reminderId] ?: continue
            val logDate = parseIsoToDate(log.scheduledTime.ifBlank { log.actionTime }) ?: continue
            val logCal = Calendar.getInstance().apply { time = logDate }
            val scheduledDay = logCal.get(Calendar.DAY_OF_WEEK) - 1 // 0=Sun..6=Sat

            if (rem.repeatSchedule == "custom" && !rem.repeatDays.isNullOrEmpty()) {
                if (!rem.repeatDays.contains(scheduledDay)) {
                    invalid += log.id
                    continue
                }
            }
            if (rem.repeatSchedule == "weekly") {
                if (!rem.repeatDays.isNullOrEmpty()) {
                    if (!rem.repeatDays.contains(scheduledDay)) {
                        invalid += log.id
                        continue
                    }
                } else {
                    val createdDate = parseIsoToDate(rem.createdAt)
                    if (createdDate != null) {
                        val cCal = Calendar.getInstance().apply { time = createdDate }
                        if (scheduledDay != cCal.get(Calendar.DAY_OF_WEEK) - 1) {
                            invalid += log.id
                            continue
                        }
                    }
                }
            }
            if (rem.repeatSchedule == "once") {
                val createdDate = parseIsoToDate(rem.createdAt)
                if (createdDate != null) {
                    val cCal = Calendar.getInstance().apply { time = createdDate }
                    val sameDay = logCal.get(Calendar.YEAR) == cCal.get(Calendar.YEAR) &&
                        logCal.get(Calendar.DAY_OF_YEAR) == cCal.get(Calendar.DAY_OF_YEAR)
                    if (!sameDay) invalid += log.id
                }
            }
        }
        return invalid
    }
}
