package com.dawainnovation.lens.core.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.util.Calendar

/**
 * Strictly on-device, read-only local calendar helper.
 * Requires opt-in `READ_CALENDAR` permission and only returns all-day events or events
 * belonging to Holiday / Birthday calendars so private meetings are never surfaced.
 */
object DeviceCalendarReader {

    fun hasCalendarPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR,
        ) == PackageManager.PERMISSION_GRANTED

    fun readUpcomingSpecialEvents(
        context: Context,
        daysAhead: Int = 6,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<DeviceCalendarEvent> {
        if (!hasCalendarPermission(context)) return emptyList()

        val startCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endMillis = startCal.timeInMillis + (daysAhead.toLong() * 86_400_000L)

        return runCatching {
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            android.content.ContentUris.appendId(builder, startCal.timeInMillis)
            android.content.ContentUris.appendId(builder, endMillis)

            val projection = arrayOf(
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
            )

            val results = mutableListOf<DeviceCalendarEvent>()
            val seen = mutableSetOf<String>()

            context.contentResolver.query(
                builder.build(),
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { cursor ->
                val titleIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
                val beginIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
                val allDayIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
                val calNameIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_DISPLAY_NAME)

                while (cursor.moveToNext()) {
                    val title = cursor.getString(titleIdx)?.trim().orEmpty()
                    if (title.isEmpty()) continue
                    val begin = cursor.getLong(beginIdx)
                    val isAllDay = cursor.getInt(allDayIdx) == 1
                    val calName = cursor.getString(calNameIdx).orEmpty()
                    val isHolidayOrBirthdayCal =
                        calName.contains("holiday", ignoreCase = true) ||
                            calName.contains("birthday", ignoreCase = true)

                    if (!isAllDay && !isHolidayOrBirthdayCal) continue

                    val key = "${title.lowercase()}_${begin / 86_400_000L}"
                    if (seen.add(key)) {
                        results += DeviceCalendarEvent(
                            title = title,
                            startMillis = begin,
                            isAllDay = isAllDay,
                        )
                    }
                }
            }
            results
        }.getOrDefault(emptyList())
    }
}
