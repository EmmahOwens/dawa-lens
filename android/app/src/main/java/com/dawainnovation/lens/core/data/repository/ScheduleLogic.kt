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
import kotlin.math.floor
import kotlin.math.round
import kotlin.math.roundToInt

data class RefillStatus(
    val daysRemaining: Int,
    val isLow: Boolean,           // true if isOutOfStock || daysRemaining <= CRITICAL_STOCK_THRESHOLD (matches refillService.ts)
    val isWarning: Boolean,       // true if !isLow && daysRemaining <= LOW_STOCK_THRESHOLD (matches refillService.ts)
    val isOutOfStock: Boolean,
    val dosesRemaining: Int,
    val percentageLeft: Int,
    val dailyDoseTotal: Double = 0.0,
    val frequencyPerDay: Double = 1.0,
    val dosagePerDose: Double = 1.0,
)

data class DynamicScheduleResult(
    val newTimes: List<String>,
    val newTimeStr: String,
    val hasChanges: Boolean,
    val adjustedSubsequentCount: Int = 0,
)

data class NextDoseInfo(
    val reminder: Reminder,
    val timeUntil: String,
    val scheduledAt: Date,
)

data class TimelineSlotEntry(
    val reminder: Reminder,
    val slotIndex: Int,
    val baseTime: String,
    val displayTime: String,
    val scheduledDate: Date,
    val scheduledISO: String,
    val offsetMinutes: Int,
    val log: DoseLog?,
    val isActioned: Boolean,
)

data class DailyTimelineResult(
    val slots: List<TimelineSlotEntry>,
    val overallNextSlot: TimelineSlotEntry?,
    val activeSlotPerReminder: Map<String, TimelineSlotEntry>,
)

object ScheduleLogic {

    const val LOW_STOCK_THRESHOLD = 3      // Days: amber warning (3 days)
    const val CRITICAL_STOCK_THRESHOLD = 2 // Days: red critical alert (<= 2 days)

    private val leadingFloatRegex = Regex("^\\s*[+-]?(?:\\d+\\.?\\d*|\\.\\d+)")
    private val hhmmRegex = Regex("^\\d{1,2}:\\d{2}$")

    private val isoUtcFormat: SimpleDateFormat
        get() = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

    fun nowIso(): String = isoUtcFormat.format(Date())

    fun formatIsoUtc(date: Date): String = isoUtcFormat.format(date)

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

    fun isSameLocalDay(a: Date, b: Date): Boolean {
        val ca = Calendar.getInstance().apply { time = a }
        val cb = Calendar.getInstance().apply { time = b }
        return ca.get(Calendar.ERA) == cb.get(Calendar.ERA) &&
            ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) &&
            ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
    }

    private fun startOfLocalDay(date: Date): Date {
        val cal = Calendar.getInstance().apply {
            time = date
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.time
    }

    private fun localDayAt(hhmm: String, dayOffset: Int, baseDate: Date): Date {
        val parts = hhmm.trim().split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val cal = Calendar.getInstance().apply {
            time = baseDate
            add(Calendar.DAY_OF_YEAR, dayOffset)
            set(Calendar.HOUR_OF_DAY, h)
            set(Calendar.MINUTE, m)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.time
    }

    private fun getLogMinutes(log: DoseLog): Int? {
        if (log.scheduledTime.isNotBlank()) {
            val trimmed = log.scheduledTime.trim()
            if (hhmmRegex.matches(trimmed)) {
                return timeStrToMinutes(trimmed)
            }
            val d = parseIsoToDate(trimmed)
            if (d != null) {
                val cal = Calendar.getInstance().apply { time = d }
                return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            }
        }
        if (log.actionTime.isNotBlank()) {
            val d = parseIsoToDate(log.actionTime)
            if (d != null) {
                val cal = Calendar.getInstance().apply { time = d }
                return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            }
        }
        return null
    }

    private fun getTodayTakenLog(reminderId: String, doseLogs: List<DoseLog>, now: Date): DoseLog? {
        return doseLogs
            .filter { l ->
                l.reminderId == reminderId &&
                    l.action == "taken" &&
                    parseIsoToDate(l.actionTime)?.let { isSameLocalDay(it, now) } == true
            }
            .maxByOrNull { parseIsoToDate(it.actionTime)?.time ?: 0L }
    }

    /**
     * Converts a "HH:mm" 24h string into total minutes from midnight (0..1439).
     * Mirrors `server/src/utils/dynamicSchedule.js#timeStrToMinutes`.
     */
    fun timeStrToMinutes(timeStr: String?): Int {
        val parts = (timeStr ?: "").trim().split(":")
        if (parts.size != 2) return 0
        val h = parts[0].toIntOrNull() ?: return 0
        val m = parts[1].toIntOrNull() ?: return 0
        return ((h * 60 + m) % 1440 + 1440) % 1440
    }

    /**
     * Converts total minutes from midnight into a normalized "HH:mm" string.
     * Mirrors `server/src/utils/dynamicSchedule.js#minutesToTimeStr`.
     */
    fun minutesToTimeStr(totalMinutes: Int): String {
        val normalized = ((totalMinutes % 1440) + 1440) % 1440
        val h = normalized / 60
        val m = normalized % 60
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    /**
     * Returns the shortest circular distance in minutes between two times of day.
     */
    fun getCircularDiffMinutes(m1: Int, m2: Int): Int {
        val diff = abs(m1 - m2)
        return if (diff > 12 * 60) 24 * 60 - diff else diff
    }

    /**
     * Computes the minute interval between two consecutive slots (with wrap-around).
     * Mirrors `server/src/utils/dynamicSchedule.js#getInterSlotInterval`.
     */
    fun getInterSlotInterval(times: List<String>, fromIdx: Int, toIdx: Int): Int {
        if (times.size <= 1) return 24 * 60
        val fromMins = timeStrToMinutes(times[fromIdx])
        val toMins = timeStrToMinutes(times[toIdx % times.size])
        var diff = toMins - fromMins
        if (diff <= 0) diff += 24 * 60
        return diff
    }

    /**
     * Parses and validates a comma-separated list of "HH:mm" time strings,
     * preserving original slot order (critical for midnight-crossing schedules like "08:00,16:00,00:00").
     * Mirrors `server/src/utils/dynamicSchedule.js#parseReminderTimes`.
     */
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

    fun hasOverlapConflict(
        proposedTimes: List<String>,
        reminderId: String?,
        patientId: String?,
        allReminders: List<Reminder>,
    ): Boolean {
        val proposedMins = proposedTimes.mapNotNull { part ->
            val pieces = part.trim().split(":")
            if (pieces.size != 2) null
            else {
                val h = pieces[0].toIntOrNull()
                val m = pieces[1].toIntOrNull()
                if (h != null && m != null) h * 60 + m else null
            }
        }
        val others = allReminders.filter {
            it.enabled && it.id != reminderId && (it.patientId ?: "") == (patientId ?: "")
        }

        for (other in others) {
            val otherMins = parseReminderTimes(other.time).map { timeStrToMinutes(it) }
            for (p in proposedMins) {
                for (o in otherMins) {
                    val diff = getCircularDiffMinutes(p, o)
                    if (diff < 10) return true
                }
            }
        }
        return false
    }

    /**
     * Checks whether shifting subsequent doses after taking slot [slotIndex] at [actualTakeTime]
     * would schedule any subsequent slot in the past (before [now]).
     * Mirrors `src/contexts/AppContext.tsx#isShiftIntoPast`.
     */
    fun isShiftIntoPast(
        reminder: Reminder,
        slotIndex: Int,
        actualTakeTime: Date,
        now: Date,
    ): Boolean {
        val times = parseReminderTimes(reminder.time)
        for (i in (slotIndex + 1) until times.size) {
            var cumulativeInterval = 0
            for (s in slotIndex until i) {
                cumulativeInterval += getInterSlotInterval(times, s, s + 1)
            }
            val candidateMs = actualTakeTime.time + cumulativeInterval * 60_000L
            if (candidateMs < now.time) {
                return true
            }
        }
        return false
    }

    /**
     * Finds the slot index matching the given scheduled datetime (exact HH:mm first, then circular closest).
     * Mirrors `server/src/utils/dynamicSchedule.js#findSlotIndexForTime`.
     */
    fun findSlotIndexForTime(times: List<String>, scheduledDate: Date): Int {
        if (times.isEmpty()) return -1
        val cal = Calendar.getInstance().apply { time = scheduledDate }
        val targetHHmm = String.format(
            Locale.US,
            "%02d:%02d",
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE),
        )
        val exactIdx = times.indexOf(targetHHmm)
        if (exactIdx != -1) return exactIdx

        val targetMins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        var bestIdx = 0
        var bestDiff = Int.MAX_VALUE
        times.forEachIndexed { idx, t ->
            val diff = getCircularDiffMinutes(timeStrToMinutes(t), targetMins)
            if (diff < bestDiff) {
                bestDiff = diff
                bestIdx = idx
            }
        }
        return bestIdx
    }

    /**
     * Calculates new reminder times when a dose is taken at [actualTakeTime] instead of slot [slotIndex].
     * Preserves equal spacing (`24h / N`) between all doses across the entire recurring daily schedule.
     * Mirrors `server/src/utils/dynamicSchedule.js#calculateDynamicSchedule`.
     */
    fun calculateDynamicSchedule(
        times: List<String>,
        slotIndex: Int,
        actualTakeTime: Date,
    ): DynamicScheduleResult {
        if (times.isEmpty() || slotIndex !in times.indices) {
            return DynamicScheduleResult(
                newTimes = times,
                newTimeStr = times.joinToString(","),
                hasChanges = false,
                adjustedSubsequentCount = 0,
            )
        }

        val actCal = Calendar.getInstance().apply { time = actualTakeTime }
        val actualMinutes = actCal.get(Calendar.HOUR_OF_DAY) * 60 + actCal.get(Calendar.MINUTE)
        val n = times.size
        val intervalMinutes = round((24.0 * 60.0) / n).toInt()

        val newTimes = times.indices.map { idx ->
            if (idx == slotIndex) {
                minutesToTimeStr(actualMinutes)
            } else {
                val slotMins = actualMinutes + (idx - slotIndex) * intervalMinutes
                minutesToTimeStr(slotMins)
            }
        }

        val newTimeStr = newTimes.joinToString(",")
        val hasChanges = newTimeStr != times.joinToString(",")

        return DynamicScheduleResult(
            newTimes = newTimes,
            newTimeStr = newTimeStr,
            hasChanges = hasChanges,
            adjustedSubsequentCount = (times.size - 1).coerceAtLeast(0),
        )
    }

    /**
     * Computes how many minutes off today's most recent taken dose was from its scheduled time.
     * Returns 0 if no taken log exists today or deviation > 1440 min (24-hour cap).
     * Mirrors `src/services/reminderService.ts#computeShiftOffset`.
     */
    fun computeShiftOffset(
        reminder: Reminder,
        doseLogs: List<DoseLog>,
        now: Date = Date(),
    ): Int {
        val todayTakenLog = getTodayTakenLog(reminder.id, doseLogs, now) ?: return 0
        val actionDate = parseIsoToDate(todayTakenLog.actionTime) ?: return 0
        val scheduledDate = parseIsoToDate(todayTakenLog.scheduledTime) ?: return 0

        val offsetMinutes = round((actionDate.time - scheduledDate.time) / 60_000.0).toInt()
        if (abs(offsetMinutes) > 1440) return 0
        return offsetMinutes
    }

    data class PrnStatus(
        val dosesTakenToday: Int,
        val maxDailyDoses: Int?,
        val nextAllowedAtMillis: Long?,
        val canTakeNow: Boolean,
    )

    fun evaluatePrnStatus(
        reminder: Reminder,
        doseLogs: List<DoseLog>,
        now: Date = Date(),
    ): PrnStatus {
        val todayLogs = doseLogs.filter { l ->
            l.reminderId == reminder.id &&
                l.action == "taken" &&
                (parseIsoToDate(l.actionTime.ifBlank { l.scheduledTime })?.let { isSameLocalDay(it, now) } == true)
        }
        val takenToday = todayLogs.size
        val maxDaily = reminder.prnMaxDailyDoses?.takeIf { it > 0 }
        val minIntervalHrs = reminder.prnMinIntervalHours?.takeIf { it > 0.0 }

        var nextAllowedMs: Long? = null
        if (minIntervalHrs != null) {
            val lastTakenMs = doseLogs
                .filter { it.reminderId == reminder.id && it.action == "taken" }
                .mapNotNull { parseIsoToDate(it.actionTime.ifBlank { it.scheduledTime })?.time }
                .maxOrNull()
            if (lastTakenMs != null) {
                val allowed = lastTakenMs + (minIntervalHrs * 3_600_000.0).toLong()
                if (allowed > now.time) nextAllowedMs = allowed
            }
        }
        val underCap = maxDaily == null || takenToday < maxDaily
        val pastCooldown = nextAllowedMs == null
        return PrnStatus(
            dosesTakenToday = takenToday,
            maxDailyDoses = maxDaily,
            nextAllowedAtMillis = nextAllowedMs,
            canTakeNow = underCap && pastCooldown,
        )
    }

    /**
     * Determines if a reminder is scheduled to occur on [targetDate].
     * Mirrors `src/services/reminderService.ts#isReminderScheduledOnDate`.
     */
    fun isReminderScheduledOnDate(
        reminder: Reminder,
        targetDate: Date,
        doseLogs: List<DoseLog> = emptyList(),
    ): Boolean {
        if (!reminder.enabled) return false

        val scheduleType = reminder.repeatSchedule.lowercase(Locale.ROOT).trim().ifEmpty { "daily" }
        if (scheduleType == "as_needed") return false

        val targetDayStart = startOfLocalDay(targetDate).time
        val startMs = com.dawainnovation.lens.adherence.NativeRecurrenceEngine.parseLocalDateMillis(reminder.startDate)
        val endMs = com.dawainnovation.lens.adherence.NativeRecurrenceEngine.parseLocalDateMillis(reminder.endDate)
        if (startMs != null && targetDayStart < startMs) return false
        if (endMs != null && targetDayStart > endMs) return false

        val reminderCreatedAt = parseIsoToDate(reminder.createdAt) ?: targetDate
        val targetCal = Calendar.getInstance().apply { time = targetDate }
        val targetDayNum = targetCal.get(Calendar.DAY_OF_WEEK) - 1 // 0=Sun..6=Sat

        if (scheduleType == "once") {
            if (!isSameLocalDay(targetDate, reminderCreatedAt)) {
                return false
            }
            val alreadyActioned = doseLogs.any { l ->
                l.reminderId == reminder.id && l.action in listOf("taken", "skipped", "missed")
            }
            return !alreadyActioned
        }

        if (scheduleType == "interval") {
            val interval = reminder.intervalDays?.takeIf { it >= 1 } ?: return false
            val anchorMs = startMs ?: startOfLocalDay(reminderCreatedAt).time
            val delta = com.dawainnovation.lens.adherence.NativeRecurrenceEngine.daysBetweenLocalDays(anchorMs, targetDayStart)
            return delta >= 0 && delta % interval == 0
        }

        if (scheduleType == "cyclic") {
            val onDays = reminder.cycleOnDays?.takeIf { it >= 1 } ?: return false
            val offDays = (reminder.cycleOffDays ?: 0).coerceAtLeast(0)
            val cycleLen = onDays + offDays
            if (cycleLen <= 0) return false
            val anchorMs = com.dawainnovation.lens.adherence.NativeRecurrenceEngine.parseLocalDateMillis(reminder.cycleStartDate)
                ?: startMs
                ?: startOfLocalDay(reminderCreatedAt).time
            val delta = com.dawainnovation.lens.adherence.NativeRecurrenceEngine.daysBetweenLocalDays(anchorMs, targetDayStart)
            return delta >= 0 && (delta % cycleLen) < onDays
        }

        if (scheduleType == "custom" && !reminder.repeatDays.isNullOrEmpty()) {
            return reminder.repeatDays.contains(targetDayNum)
        }

        if (scheduleType == "weekly") {
            if (!reminder.repeatDays.isNullOrEmpty()) {
                return reminder.repeatDays.contains(targetDayNum)
            }
            val createdCal = Calendar.getInstance().apply { time = reminderCreatedAt }
            return targetDayNum == (createdCal.get(Calendar.DAY_OF_WEEK) - 1)
        }

        return true
    }

    /**
     * Computes the next upcoming occurrence of a single [reminder] starting at [fromDate],
     * accounting for today's taken doses (interval-preservation shift), terminal logs, snoozes,
     * and repeat schedules.
     * Mirrors `src/services/reminderService.ts#getNextOccurrence`.
     */
    fun getNextOccurrence(
        reminder: Reminder,
        fromDate: Date,
        doseLogs: List<DoseLog>,
        now: Date = fromDate,
    ): Date? {
        if (reminder.repeatSchedule.equals("as_needed", ignoreCase = true)) return null
        val times = parseReminderTimes(reminder.time)
        if (times.isEmpty()) return null

        val occurrences = mutableListOf<Date>()
        val todayStart = startOfLocalDay(now)
        val takenLog = getTodayTakenLog(reminder.id, doseLogs, now)
        val offsetMinutes = computeShiftOffset(reminder, doseLogs, now)
        val horizonDays = maxOf(
            30,
            (reminder.intervalDays ?: 0) * 2 + 2,
            (reminder.cycleOnDays ?: 0) + (reminder.cycleOffDays ?: 0) + 7,
        )

        val takenSlotIndex = if (takenLog != null) {
            val refDate = parseIsoToDate(takenLog.scheduledTime.ifBlank { takenLog.actionTime })
            if (refDate != null) findSlotIndexForTime(times, refDate) else -1
        } else {
            -1
        }

        val sortedSnoozeLogs = doseLogs
            .filter { it.reminderId == reminder.id && it.action == "snoozed" }
            .sortedByDescending { parseIsoToDate(it.actionTime)?.time ?: 0L }

        times.forEachIndexed { index, timeStr ->
            val (hours, minutes) = timeStr.split(":").map { it.toInt() }
            val baseCheckCal = Calendar.getInstance().apply {
                time = fromDate
                set(Calendar.HOUR_OF_DAY, hours)
                set(Calendar.MINUTE, minutes)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            for (i in 0 until horizonDays) {
                val candCal = (baseCheckCal.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, i)
                }
                var candidate = candCal.time
                val isToday = startOfLocalDay(candidate).time == todayStart.time
                val candDayStart = startOfLocalDay(candidate).time
                val startMs = com.dawainnovation.lens.adherence.NativeRecurrenceEngine.parseLocalDateMillis(reminder.startDate)
                val endMs = com.dawainnovation.lens.adherence.NativeRecurrenceEngine.parseLocalDateMillis(reminder.endDate)
                if (startMs != null && candDayStart < startMs) continue
                if (endMs != null && candDayStart > endMs) break

                // Interval-preservation model for today
                if (isToday && takenLog != null && takenSlotIndex != -1) {
                    if (index <= takenSlotIndex) {
                        continue
                    }
                    val actualTakeTime = parseIsoToDate(takenLog.actionTime) ?: continue
                    var cumulativeInterval = 0
                    for (s in takenSlotIndex until index) {
                        cumulativeInterval += getInterSlotInterval(times, s, s + 1)
                    }
                    candidate = Date(actualTakeTime.time + cumulativeInterval * 60_000L)
                }

                // 1. 'once' schedule
                if (reminder.repeatSchedule == "once") {
                    val createdDate = parseIsoToDate(reminder.createdAt) ?: candidate
                    if (!isSameLocalDay(candidate, createdDate)) {
                        break
                    }
                    if (!candidate.before(fromDate)) {
                        occurrences.add(candidate)
                        break
                    }
                    continue
                }

                // 2. Skip past candidates
                if (candidate.before(fromDate)) continue

                // 3. Check if already handled (taken, skipped, or missed)
                val candIso = formatIsoUtc(candidate)
                val candCalNow = Calendar.getInstance().apply { time = candidate }
                val candMins = candCalNow.get(Calendar.HOUR_OF_DAY) * 60 + candCalNow.get(Calendar.MINUTE)

                val hasTerminalLog = doseLogs.any { log ->
                    if (log.reminderId != reminder.id) return@any false
                    if (log.action !in listOf("taken", "skipped", "missed")) return@any false
                    if (log.scheduledTime == candIso) return@any true

                    val actionD = parseIsoToDate(log.actionTime)
                    val schedD = if (log.scheduledTime.isNotBlank()) parseIsoToDate(log.scheduledTime) else actionD
                    if (schedD != null && isSameLocalDay(schedD, candidate)) {
                        val sCal = Calendar.getInstance().apply { time = schedD }
                        val logMins = sCal.get(Calendar.HOUR_OF_DAY) * 60 + sCal.get(Calendar.MINUTE)
                        val diff = getCircularDiffMinutes(logMins, candMins)
                        if (diff <= 30) return@any true
                    }
                    false
                }
                if (hasTerminalLog) continue

                // 3.5 Check if currently snoozed
                val snoozedLog = sortedSnoozeLogs.firstOrNull { it.scheduledTime == candIso }
                if (snoozedLog != null && !snoozedLog.snoozeUntil.isNullOrBlank()) {
                    val snoozeDate = parseIsoToDate(snoozedLog.snoozeUntil)
                    if (snoozeDate != null) {
                        candidate = snoozeDate
                        if (candidate.before(fromDate)) continue
                    }
                }

                // 4. Schedule-type filtering
                val refDate = if (isToday && offsetMinutes != 0) {
                    Date(candidate.time - offsetMinutes * 60_000L)
                } else {
                    candidate
                }
                val refDay = Calendar.getInstance().apply { time = refDate }.get(Calendar.DAY_OF_WEEK) - 1

                if (reminder.repeatSchedule == "interval" || reminder.repeatSchedule == "cyclic") {
                    if (isReminderScheduledOnDate(reminder, refDate, doseLogs)) {
                        occurrences.add(candidate)
                        break
                    }
                    continue
                }

                if (reminder.repeatSchedule == "daily" || reminder.repeatSchedule == "custom" || reminder.repeatSchedule.isBlank()) {
                    if (reminder.repeatSchedule == "custom" && !reminder.repeatDays.isNullOrEmpty()) {
                        if (reminder.repeatDays.contains(refDay)) {
                            occurrences.add(candidate)
                            break
                        }
                    } else {
                        occurrences.add(candidate)
                        break
                    }
                }

                if (reminder.repeatSchedule == "weekly") {
                    if (reminder.repeatDays.isNullOrEmpty()) {
                        val createdDate = parseIsoToDate(reminder.createdAt)
                        val createdDay = if (createdDate != null) {
                            Calendar.getInstance().apply { time = createdDate }.get(Calendar.DAY_OF_WEEK) - 1
                        } else {
                            refDay
                        }
                        if (refDay == createdDay) {
                            occurrences.add(candidate)
                            break
                        }
                    } else if (reminder.repeatDays.contains(refDay)) {
                        occurrences.add(candidate)
                        break
                    }
                }
            }
        }

        return occurrences.minByOrNull { it.time }
    }

    /**
     * Calculates the overall next upcoming dose across all active reminders.
     * Mirrors `src/services/reminderService.ts#calculateNextDose`.
     */
    fun calculateNextDose(
        reminders: List<Reminder>,
        doseLogs: List<DoseLog>,
        now: Date = Date(),
    ): NextDoseInfo? {
        val activeReminders = reminders.filter { it.enabled }
        if (activeReminders.isEmpty()) return null

        val nextPair = activeReminders
            .mapNotNull { r -> getNextOccurrence(r, now, doseLogs, now)?.let { r to it } }
            .minByOrNull { it.second.time }
            ?: return null

        val diffMins = floor((nextPair.second.time - now.time) / 60_000.0).toInt()
        val h = diffMins / 60
        val m = diffMins % 60
        val timeUntil = (if (h > 0) "${h}h " else "") + "${m}m"

        return NextDoseInfo(
            reminder = nextPair.first,
            timeUntil = timeUntil,
            scheduledAt = nextPair.second,
        )
    }

    /**
     * Computes chronological daily timeline slots, matching logs and dynamic schedule adjustments.
     * Mirrors `src/lib/timelineSchedule.ts#computeDailyTimelineSlots`.
     */
    fun computeDailyTimelineSlots(
        reminders: List<Reminder>,
        doseLogs: List<DoseLog>,
        now: Date = Date(),
    ): DailyTimelineResult {
        val slots = mutableListOf<TimelineSlotEntry>()
        val claimedLogIds = mutableSetOf<String>()

        val todayStart = startOfLocalDay(now)
        val todayNum = Calendar.getInstance().apply { time = now }.get(Calendar.DAY_OF_WEEK) - 1

        val activeReminders = reminders.filter { r ->
            if (!r.enabled) return@filter false
            if (r.repeatSchedule == "as_needed") return@filter false
            val startMs = com.dawainnovation.lens.adherence.NativeRecurrenceEngine.parseLocalDateMillis(r.startDate)
            val endMs = com.dawainnovation.lens.adherence.NativeRecurrenceEngine.parseLocalDateMillis(r.endDate)
            if (startMs != null && todayStart.time < startMs) return@filter false
            if (endMs != null && todayStart.time > endMs) return@filter false

            if (r.repeatSchedule == "interval" || r.repeatSchedule == "cyclic") {
                return@filter isReminderScheduledOnDate(r, now, doseLogs)
            }

            if (r.repeatSchedule == "once") {
                val createdDate = parseIsoToDate(r.createdAt) ?: now
                val isCreatedBeforeToday = createdDate.time < todayStart.time

                val previousDayLog = doseLogs.any { l ->
                    if (l.reminderId != r.id) return@any false
                    if (l.action !in listOf("taken", "skipped", "missed")) return@any false
                    val logDate = parseIsoToDate(l.actionTime.ifBlank { l.scheduledTime }) ?: return@any false
                    logDate.time < todayStart.time
                }

                if (previousDayLog) {
                    val hasTodayLog = doseLogs.any { l ->
                        if (l.reminderId != r.id) return@any false
                        val logDate = parseIsoToDate(l.actionTime.ifBlank { l.scheduledTime }) ?: return@any false
                        isSameLocalDay(logDate, now)
                    }
                    if (!hasTodayLog) return@filter false
                }

                if (isCreatedBeforeToday && previousDayLog) return@filter false
            }

            if (r.repeatSchedule == "custom" && !r.repeatDays.isNullOrEmpty()) {
                if (!r.repeatDays.contains(todayNum)) return@filter false
            }

            if (r.repeatSchedule == "weekly") {
                if (!r.repeatDays.isNullOrEmpty()) {
                    if (!r.repeatDays.contains(todayNum)) return@filter false
                } else {
                    val createdDate = parseIsoToDate(r.createdAt)
                    val createdDay = if (createdDate != null) {
                        Calendar.getInstance().apply { time = createdDate }.get(Calendar.DAY_OF_WEEK) - 1
                    } else {
                        todayNum
                    }
                    if (createdDay != todayNum) return@filter false
                }
            }

            true
        }

        activeReminders.forEach { r ->
            val times = parseReminderTimes(r.time)
            if (times.isEmpty()) return@forEach
            val offsetMinutes = computeShiftOffset(r, doseLogs, now)

            val todayTakenLog = getTodayTakenLog(r.id, doseLogs, now)
            val takenSlotIndex = if (todayTakenLog != null) {
                val refDate = parseIsoToDate(todayTakenLog.scheduledTime.ifBlank { todayTakenLog.actionTime })
                if (refDate != null) findSlotIndexForTime(times, refDate) else -1
            } else {
                -1
            }

            val baseDayOffsets = IntArray(times.size)
            for (i in 1 until times.size) {
                val prevMins = timeStrToMinutes(times[i - 1])
                val currMins = timeStrToMinutes(times[i])
                baseDayOffsets[i] = baseDayOffsets[i - 1] + (if (currMins <= prevMins) 1 else 0)
            }

            times.forEachIndexed { idx, baseTime ->
                var displayTime = baseTime
                var slotOffset = 0
                var dayOffset = baseDayOffsets[idx]

                if (todayTakenLog != null && takenSlotIndex != -1 && idx > takenSlotIndex) {
                    var cumulativeInterval = 0
                    for (s in takenSlotIndex until idx) {
                        cumulativeInterval += getInterSlotInterval(times, s, s + 1)
                    }
                    val actualTakeDate = parseIsoToDate(todayTakenLog.actionTime)
                    if (actualTakeDate != null) {
                        val actCal = Calendar.getInstance().apply { time = actualTakeDate }
                        val totalMins = actCal.get(Calendar.HOUR_OF_DAY) * 60 +
                            actCal.get(Calendar.MINUTE) +
                            cumulativeInterval
                        dayOffset = totalMins / 1440
                        displayTime = minutesToTimeStr(totalMins)

                        var diff = timeStrToMinutes(displayTime) - timeStrToMinutes(baseTime)
                        if (diff > 12 * 60) diff -= 24 * 60
                        if (diff < -12 * 60) diff += 24 * 60
                        slotOffset = diff
                    }
                } else if (todayTakenLog != null && idx == takenSlotIndex) {
                    slotOffset = offsetMinutes
                }

                val scheduledDate = localDayAt(displayTime, dayOffset, now)
                val scheduledISO = formatIsoUtc(scheduledDate)
                val slotISO = formatIsoUtc(localDayAt(baseTime, baseDayOffsets[idx], now))

                val candidateLogs = doseLogs
                    .filter { l ->
                        if (l.reminderId != r.id) return@filter false
                        if (claimedLogIds.contains(l.id)) return@filter false
                        val lDate = parseIsoToDate(l.scheduledTime.ifBlank { l.actionTime }) ?: return@filter false
                        isSameLocalDay(lDate, now) || isSameLocalDay(lDate, scheduledDate)
                    }
                    .sortedWith(
                        compareByDescending<DoseLog> { if (it.action in listOf("taken", "skipped", "missed")) 1 else 0 }
                            .thenByDescending { parseIsoToDate(it.actionTime)?.time ?: 0L }
                    )

                val matchedLog = candidateLogs.firstOrNull { l ->
                    if (l.scheduledTime == slotISO || l.scheduledTime == scheduledISO) return@firstOrNull true

                    val logMins = getLogMinutes(l) ?: return@firstOrNull false
                    if (times.size == 1) return@firstOrNull true

                    val thisSlotDiff = getCircularDiffMinutes(timeStrToMinutes(baseTime), logMins)
                    times.indices.all { otherIdx ->
                        if (otherIdx == idx) true
                        else thisSlotDiff <= getCircularDiffMinutes(timeStrToMinutes(times[otherIdx]), logMins)
                    }
                }

                if (matchedLog != null) {
                    claimedLogIds.add(matchedLog.id)
                }

                val isActioned = matchedLog?.action in listOf("taken", "skipped", "missed")

                slots.add(
                    TimelineSlotEntry(
                        reminder = r,
                        slotIndex = idx,
                        baseTime = baseTime,
                        displayTime = displayTime,
                        scheduledDate = scheduledDate,
                        scheduledISO = scheduledISO,
                        offsetMinutes = slotOffset,
                        log = matchedLog,
                        isActioned = isActioned,
                    )
                )
            }
        }

        slots.sortBy { it.scheduledDate.time }

        val activeSlotPerReminder = linkedMapOf<String, TimelineSlotEntry>()
        for (entry in slots) {
            if (entry.isActioned) continue
            if (!activeSlotPerReminder.containsKey(entry.reminder.id)) {
                activeSlotPerReminder[entry.reminder.id] = entry
            }
        }

        // Full date+time awareness: keep an untaken dose inside its 2-hour active due window
        // (e.g. 23:05 today for a 23:00 dose) instead of prematurely jumping to tomorrow's 07:00.
        val nowMs = now.time
        val dueGraceMs = 2L * 60L * 60L * 1000L
        val currentlyDue = slots.firstOrNull {
            !it.isActioned && it.scheduledDate.time <= nowMs && it.scheduledDate.time >= nowMs - dueGraceMs
        }
        val firstUpcoming = slots.firstOrNull { !it.isActioned && it.scheduledDate.time > nowMs }
        val earliestOverdue = slots.firstOrNull { !it.isActioned && it.scheduledDate.time <= nowMs }
        val overallNextSlot = currentlyDue ?: firstUpcoming ?: earliestOverdue

        return DailyTimelineResult(
            slots = slots,
            overallNextSlot = overallNextSlot,
            activeSlotPerReminder = activeSlotPerReminder,
        )
    }

    /**
     * Calculates total daily units consumed for a medicine based on dosage per dose,
     * daily frequency, and active scheduled reminders.
     * Mirrors `server/src/utils/aiDeterministicUtils.js#getDailyDoseRate`.
     */
    fun getDailyDoseRate(medicine: Medicine, reminders: List<Reminder> = emptyList()): Double {
        val doseVal = if (medicine.dosagePerDose != null && medicine.dosagePerDose > 0.0) medicine.dosagePerDose else 1.0
        val freqVal = if (medicine.frequencyPerDay != null && medicine.frequencyPerDay > 0.0) medicine.frequencyPerDay else 1.0
        val defaultDailyRate = doseVal * freqVal

        val medReminders = reminders.filter { r ->
            r.enabled && (
                r.medicineId == medicine.id ||
                    (r.medicineId.isNullOrBlank() && r.medicineName.trim().equals(medicine.name.trim(), ignoreCase = true))
                )
        }

        if (medReminders.isEmpty()) {
            return defaultDailyRate
        }

        var dailyDoseSum = 0.0
        for (rem in medReminders) {
            val parsedRemDose = leadingFloatRegex.find(rem.dose)?.value?.toDoubleOrNull()
            val slotDose = when {
                medicine.dosagePerDose != null && medicine.dosagePerDose > 0.0 -> medicine.dosagePerDose
                parsedRemDose != null && parsedRemDose > 0.0 -> parsedRemDose
                else -> 1.0
            }

            val timesCount = rem.time.split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .size
                .coerceAtLeast(1)

            dailyDoseSum += when (rem.repeatSchedule) {
                "as_needed" -> 0.0
                "daily" -> slotDose * timesCount
                "interval" -> {
                    val interval = (rem.intervalDays ?: 1).coerceAtLeast(1)
                    (slotDose * timesCount) / interval.toDouble()
                }
                "cyclic" -> {
                    val onDays = (rem.cycleOnDays ?: 0).coerceAtLeast(0)
                    val offDays = (rem.cycleOffDays ?: 0).coerceAtLeast(0)
                    val total = onDays + offDays
                    if (total > 0 && onDays > 0) (slotDose * timesCount * onDays) / total.toDouble()
                    else 0.0
                }
                "custom" -> {
                    val daysCount = if (!rem.repeatDays.isNullOrEmpty()) rem.repeatDays.size else 7
                    (slotDose * timesCount * daysCount) / 7.0
                }
                "weekly" -> {
                    val daysCount = if (!rem.repeatDays.isNullOrEmpty()) rem.repeatDays.size else 1
                    (slotDose * timesCount * daysCount) / 7.0
                }
                else -> slotDose * timesCount
            }
        }

        return if (dailyDoseSum > 0.0) dailyDoseSum else defaultDailyRate
    }

    /**
     * Calculates how many doses and days of medication remain based on current supply
     * and scheduled daily dosage / frequency.
     * Mirrors `src/services/refillService.ts#calculateRefillStatus`.
     */
    fun calculateRefillStatus(medicine: Medicine, reminders: List<Reminder> = emptyList()): RefillStatus? {
        val current = medicine.currentQuantity ?: return null
        val perDose = if (medicine.dosagePerDose != null && medicine.dosagePerDose > 0.0) medicine.dosagePerDose else 1.0
        val dosesRemaining = floor(current / perDose).toInt().coerceAtLeast(0)

        val dailyDoseTotal = getDailyDoseRate(medicine, reminders)
        val daysRemaining = if (dailyDoseTotal > 0.0) {
            floor(current / dailyDoseTotal).toInt().coerceAtLeast(0)
        } else {
            0
        }

        val isOutOfStock = current <= 0.0
        val isLow = isOutOfStock || daysRemaining <= CRITICAL_STOCK_THRESHOLD
        val isWarning = !isLow && daysRemaining <= LOW_STOCK_THRESHOLD

        val total = (medicine.totalQuantity ?: current).coerceAtLeast(1.0)
        val percentageLeft = ((current / total) * 100.0).roundToInt().coerceIn(0, 100)
        val freqPerDay = if (medicine.frequencyPerDay != null && medicine.frequencyPerDay > 0.0) medicine.frequencyPerDay else 1.0

        return RefillStatus(
            daysRemaining = daysRemaining,
            isLow = isLow,
            isWarning = isWarning,
            isOutOfStock = isOutOfStock,
            dosesRemaining = dosesRemaining,
            percentageLeft = percentageLeft,
            dailyDoseTotal = dailyDoseTotal,
            frequencyPerDay = freqPerDay,
            dosagePerDose = perDose,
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
                    if (!isSameLocalDay(logDate, createdDate)) invalid += log.id
                }
            }
        }
        return invalid
    }

    /**
     * Distributes `frequency` (1..6) daily doses evenly across 24 hours starting at `startTime`
     * ("HH:mm"). Index order is preserved so slot 0 always stays the starting time even across
     * midnight wrap-around (e.g., "22:00" at 2x -> ["22:00", "10:00"]).
     */
    fun distributeScheduleTimes(startTime: String, frequency: Int): List<String> {
        val parts = startTime.trim().split(":")
        val parsedH = parts.getOrNull(0)?.toIntOrNull()
        val parsedM = parts.getOrNull(1)?.toIntOrNull()
        val valid = parts.size == 2 &&
            parsedH != null && parsedM != null &&
            parsedH in 0..23 && parsedM in 0..59
        val h = if (valid) parsedH!! else 8
        val m = if (valid) parsedM!! else 0
        val count = frequency.coerceIn(1, 6)
        val intervalMinutes = (24.0 * 60.0) / count
        return (0 until count).map { i ->
            val totalMins = ((h * 60 + m + (i * intervalMinutes).roundToInt()) % 1440 + 1440) % 1440
            String.format(Locale.US, "%02d:%02d", totalMins / 60, totalMins % 60)
        }
    }

    /**
     * Formats a 24h "HH:mm" string into 12-hour display format (e.g., "08:00 AM", "04:30 PM"),
     * matching `src/components/ui/time-picker.tsx`. Falls back to "08:00 AM" if blank/invalid.
     */
    fun formatTime12Hour(hhMm: String): String {
        val parts = hhMm.trim().split(":")
        val parsedH = parts.getOrNull(0)?.toIntOrNull()
        val parsedM = parts.getOrNull(1)?.toIntOrNull()
        val valid = parts.size == 2 &&
            parsedH != null && parsedM != null &&
            parsedH in 0..23 && parsedM in 0..59
        val hours = if (valid) parsedH!! else 8
        val minutes = if (valid) parsedM!! else 0
        val period = if (hours >= 12) "PM" else "AM"
        val hours12 = (hours % 12).let { if (it == 0) 12 else it }
        return String.format(Locale.US, "%02d:%02d %s", hours12, minutes, period)
    }

    /**
     * Human-readable spacing between doses for a given daily frequency (e.g., 3 -> "8h", 5 -> "4h 48m").
     */
    fun formatIntervalSummary(frequency: Int): String {
        val count = frequency.coerceIn(1, 6)
        val totalMins = (1440.0 / count).roundToInt()
        val h = totalMins / 60
        val m = totalMins % 60
        return if (m == 0) "${h}h" else "${h}h ${m}m"
    }
}
