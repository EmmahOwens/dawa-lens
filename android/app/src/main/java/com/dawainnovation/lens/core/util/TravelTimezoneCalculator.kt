package com.dawainnovation.lens.core.util

import com.dawainnovation.lens.core.data.model.Reminder
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

data class TravelShiftItem(
    val reminderId: String,
    val medicineName: String,
    val dose: String,
    val originalTime: String,
    val shiftedTime: String,
)

data class TravelShiftPlan(
    val homeTimezone: String,
    val destinationTimezone: String,
    val deltaMinutes: Int,
    val deltaHours: Double,
    val requiresGradualShift: Boolean,
    val advisory: String,
    val items: List<TravelShiftItem>,
)

object TravelTimezoneCalculator {
    private val destinationIanaMap = mapOf(
        "uganda" to "Africa/Kampala",
        "kampala" to "Africa/Kampala",
        "entebbe" to "Africa/Kampala",
        "kenya" to "Africa/Nairobi",
        "nairobi" to "Africa/Nairobi",
        "tanzania" to "Africa/Dar_es_Salaam",
        "rwanda" to "Africa/Kigali",
        "burundi" to "Africa/Bujumbura",
        "ethiopia" to "Africa/Addis_Ababa",
        "southafrica" to "Africa/Johannesburg",
        "nigeria" to "Africa/Lagos",
        "lagos" to "Africa/Lagos",
        "ghana" to "Africa/Accra",
        "egypt" to "Africa/Cairo",
        "uae" to "Asia/Dubai",
        "dubai" to "Asia/Dubai",
        "qatar" to "Asia/Qatar",
        "doha" to "Asia/Qatar",
        "uk" to "Europe/London",
        "unitedkingdom" to "Europe/London",
        "london" to "Europe/London",
        "ireland" to "Europe/Dublin",
        "france" to "Europe/Paris",
        "paris" to "Europe/Paris",
        "germany" to "Europe/Berlin",
        "netherlands" to "Europe/Amsterdam",
        "belgium" to "Europe/Brussels",
        "italy" to "Europe/Rome",
        "spain" to "Europe/Madrid",
        "switzerland" to "Europe/Zurich",
        "turkey" to "Europe/Istanbul",
        "india" to "Asia/Kolkata",
        "china" to "Asia/Shanghai",
        "japan" to "Asia/Tokyo",
        "tokyo" to "Asia/Tokyo",
        "singapore" to "Asia/Singapore",
        "usa" to "America/New_York",
        "unitedstates" to "America/New_York",
        "newyork" to "America/New_York",
        "chicago" to "America/Chicago",
        "losangeles" to "America/Los_Angeles",
        "canada" to "America/Toronto",
        "australia" to "Australia/Sydney",
    )

    fun resolveIanaTimezone(destination: String, fallbackUtcHours: Double? = null): String {
        val key = destination.lowercase(Locale.US).replace(Regex("[^a-z]"), "")
        destinationIanaMap[key]?.let { return it }
        destinationIanaMap.entries.firstOrNull { (k, _) ->
            key.contains(k) || (key.length >= 4 && k.contains(key))
        }?.let { return it.value }

        if (fallbackUtcHours != null && fallbackUtcHours.isFinite()) {
            val rounded = fallbackUtcHours.roundToInt()
            val sign = if (rounded >= 0) "-" else "+"
            return "GMT${if (rounded >= 0) "+" else "-"}${abs(rounded)}"
                .takeIf { sign.isNotEmpty() } ?: "UTC"
        }
        return "UTC"
    }

    fun getDstAwareOffsetMinutes(ianaTimezone: String, atEpochMillis: Long): Int {
        val tz = TimeZone.getTimeZone(ianaTimezone)
        return tz.getOffset(atEpochMillis) / 60_000
    }

    fun shiftSlot(hhmm: String, deltaMinutes: Int): String {
        val parts = hhmm.trim().split(":")
        if (parts.size != 2) return hhmm.trim()
        val h = parts[0].toIntOrNull() ?: return hhmm.trim()
        val m = parts[1].toIntOrNull() ?: return hhmm.trim()
        if (h !in 0..23 || m !in 0..59) return hhmm.trim()
        val total = ((h * 60 + m + deltaMinutes) % 1440 + 1440) % 1440
        return String.format(Locale.US, "%02d:%02d", total / 60, total % 60)
    }

    fun shiftTimeCsv(timeCsv: String, deltaMinutes: Int): String =
        timeCsv.split(",")
            .map { shiftSlot(it, deltaMinutes) }
            .filter { it.isNotBlank() }
            .joinToString(", ")

    fun computePlan(
        reminders: List<Reminder>,
        homeTimezone: String,
        destinationTimezone: String,
        departureMillis: Long = System.currentTimeMillis(),
    ): TravelShiftPlan {
        val homeOffset = getDstAwareOffsetMinutes(homeTimezone, departureMillis)
        val destOffset = getDstAwareOffsetMinutes(destinationTimezone, departureMillis)
        val deltaMinutes = destOffset - homeOffset
        val deltaHours = ((deltaMinutes / 60.0) * 10.0).roundToInt() / 10.0
        val requiresGradual = abs(deltaHours) >= 4.0

        val advisory = when {
            deltaMinutes == 0 -> "No clock shift detected between home and destination on this date."
            requiresGradual -> "Large shift (${if (deltaHours > 0) "+" else ""}${deltaHours}h, DST-aware). For sensitive meds (insulin, ARVs, warfarin), shift gradually by 1–2h per day."
            else -> "Moderate shift (${if (deltaHours > 0) "+" else ""}${deltaHours}h, DST-aware). You can safely adjust upon arrival."
        }

        val items = reminders
            .filter { it.enabled && it.repeatSchedule != "as_needed" }
            .map { r ->
                TravelShiftItem(
                    reminderId = r.id,
                    medicineName = r.medicineName,
                    dose = r.dose,
                    originalTime = r.time,
                    shiftedTime = shiftTimeCsv(r.time, deltaMinutes),
                )
            }

        return TravelShiftPlan(
            homeTimezone = homeTimezone,
            destinationTimezone = destinationTimezone,
            deltaMinutes = deltaMinutes,
            deltaHours = deltaHours,
            requiresGradualShift = requiresGradual,
            advisory = advisory,
            items = items,
        )
    }
}
