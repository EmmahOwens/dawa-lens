package com.dawainnovation.lens.adherence

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject

/**
 * Direct-Boot-safe Device-Protected recurrence store (opaque schedules without full PHI),
 * used when `LOCKED_BOOT_COMPLETED` fires prior to credential unlock.
 */
object NativeRecurrenceStore {

    private const val PREFS_NAME = "dawa_authoritative_recurrence"
    private const val KEY_SCHEMA_VERSION = "schema_version"
    private const val KEY_RECURRENCE_DATA = "recurrence_data"
    private const val CURRENT_VERSION = 1

    data class StoredReminder(
        val id: String,
        val time: String,
        val repeatSchedule: String,
        val repeatDays: List<Int>?,
        val enabled: Boolean,
        val createdAt: Long,
        val genericTitle: String = "Medication Reminder",
        val genericBody: String = "You have a scheduled medication dose to take.",
        val lastScheduledTrigger: Long = 0L,
        val patientId: String? = null,
        val patientName: String? = null,
        val medicineName: String = "",
        val dose: String = "",
        val startDate: String? = null,
        val endDate: String? = null,
        val intervalDays: Int? = null,
        val cycleOnDays: Int? = null,
        val cycleOffDays: Int? = null,
        val cycleStartDate: String? = null,
        val customChimeId: String? = null,
        val snoozeMinutes: Int? = null,
    ) {
        fun toEngineSchedule() = NativeRecurrenceEngine.ReminderSchedule(
            id = id,
            time = time,
            repeatSchedule = repeatSchedule,
            repeatDays = repeatDays,
            enabled = enabled,
            createdAt = createdAt,
            startDate = startDate,
            endDate = endDate,
            intervalDays = intervalDays,
            cycleOnDays = cycleOnDays,
            cycleOffDays = cycleOffDays,
            cycleStartDate = cycleStartDate,
        )
    }

    fun getDeviceProtectedPrefs(context: Context): SharedPreferences {
        val dpContext = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            context.createDeviceProtectedStorageContext()
        } else {
            context
        }
        return dpContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val lock = Any()

    fun saveReminders(context: Context, reminders: List<StoredReminder>) = synchronized(lock) {
        val prefs = getDeviceProtectedPrefs(context)
        val array = JSONArray()
        for (r in reminders) {
            val obj = JSONObject().apply {
                put("id", r.id)
                put("time", r.time)
                put("repeatSchedule", r.repeatSchedule)
                if (r.repeatDays != null) put("repeatDays", JSONArray(r.repeatDays))
                put("enabled", r.enabled)
                put("createdAt", r.createdAt)
                put("genericTitle", r.genericTitle)
                put("genericBody", r.genericBody)
                put("lastScheduledTrigger", r.lastScheduledTrigger)
                if (r.patientId != null) put("patientId", r.patientId)
                if (r.patientName != null) put("patientName", r.patientName)
                if (r.medicineName.isNotEmpty()) put("medicineName", r.medicineName)
                if (r.dose.isNotEmpty()) put("dose", r.dose)
                if (r.startDate != null) put("startDate", r.startDate)
                if (r.endDate != null) put("endDate", r.endDate)
                if (r.intervalDays != null) put("intervalDays", r.intervalDays)
                if (r.cycleOnDays != null) put("cycleOnDays", r.cycleOnDays)
                if (r.cycleOffDays != null) put("cycleOffDays", r.cycleOffDays)
                if (r.cycleStartDate != null) put("cycleStartDate", r.cycleStartDate)
                if (r.customChimeId != null) put("customChimeId", r.customChimeId)
                if (r.snoozeMinutes != null) put("snoozeMinutes", r.snoozeMinutes)
            }
            array.put(obj)
        }
        prefs.edit()
            .putInt(KEY_SCHEMA_VERSION, CURRENT_VERSION)
            .putString(KEY_RECURRENCE_DATA, array.toString())
            .apply()
    }

    fun getReminders(context: Context): List<StoredReminder> = synchronized(lock) {
        val prefs = getDeviceProtectedPrefs(context)
        val jsonStr = prefs.getString(KEY_RECURRENCE_DATA, null) ?: return emptyList()
        val list = mutableListOf<StoredReminder>()
        runCatching {
            val array = JSONArray(jsonStr)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = obj.optString("id", "")
                if (id.isEmpty()) continue
                val repeatDays = if (obj.has("repeatDays")) {
                    val arr = obj.getJSONArray("repeatDays")
                    (0 until arr.length()).map { arr.getInt(it) }
                } else null
                list.add(
                    StoredReminder(
                        id = id,
                        time = obj.optString("time", ""),
                        repeatSchedule = obj.optString("repeatSchedule", "daily"),
                        repeatDays = repeatDays,
                        enabled = obj.optBoolean("enabled", true),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        genericTitle = obj.optString("genericTitle", "Medication Reminder"),
                        genericBody = obj.optString("genericBody", "You have a scheduled medication dose to take."),
                        lastScheduledTrigger = obj.optLong("lastScheduledTrigger", 0L),
                        patientId = obj.optString("patientId").takeIf { it.isNotEmpty() && !obj.isNull("patientId") },
                        patientName = obj.optString("patientName").takeIf { it.isNotEmpty() && !obj.isNull("patientName") },
                        medicineName = obj.optString("medicineName", ""),
                        dose = obj.optString("dose", ""),
                        startDate = obj.optString("startDate").takeIf { it.isNotEmpty() && !obj.isNull("startDate") },
                        endDate = obj.optString("endDate").takeIf { it.isNotEmpty() && !obj.isNull("endDate") },
                        intervalDays = if (obj.has("intervalDays") && !obj.isNull("intervalDays")) obj.optInt("intervalDays") else null,
                        cycleOnDays = if (obj.has("cycleOnDays") && !obj.isNull("cycleOnDays")) obj.optInt("cycleOnDays") else null,
                        cycleOffDays = if (obj.has("cycleOffDays") && !obj.isNull("cycleOffDays")) obj.optInt("cycleOffDays") else null,
                        cycleStartDate = obj.optString("cycleStartDate").takeIf { it.isNotEmpty() && !obj.isNull("cycleStartDate") },
                        customChimeId = obj.optString("customChimeId").takeIf { it.isNotEmpty() && !obj.isNull("customChimeId") },
                        snoozeMinutes = if (obj.has("snoozeMinutes") && !obj.isNull("snoozeMinutes")) obj.optInt("snoozeMinutes") else null,
                    )
                )
            }
        }
        return list
    }

    fun updateReminderNextTrigger(context: Context, reminderId: String, nextTriggerAtMillis: Long) = synchronized(lock) {
        val updated = getReminders(context).map { r ->
            if (r.id == reminderId) r.copy(lastScheduledTrigger = nextTriggerAtMillis) else r
        }
        saveReminders(context, updated)
    }

    fun removeReminder(context: Context, reminderId: String) = synchronized(lock) {
        saveReminders(context, getReminders(context).filter { it.id != reminderId })
    }

    fun clearAll(context: Context) = synchronized(lock) {
        getDeviceProtectedPrefs(context).edit().clear().apply()
    }
}
