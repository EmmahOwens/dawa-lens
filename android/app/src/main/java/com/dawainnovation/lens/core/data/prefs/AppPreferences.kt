package com.dawainnovation.lens.core.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dawainnovation.lens.ui.theme.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "dawa_prefs")

enum class StorageMode { LOCAL, CLOUD }

data class UserPrefsSnapshot(
    val storageMode: StorageMode = StorageMode.CLOUD,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val adaptiveMoodEnabled: Boolean = true,
    val activeMoodLevel: Int? = null,
    val hasSeenWelcome: Boolean = false,
    val selectedPatientId: String? = null,
    val isProfessionalMode: Boolean = false,
    val rememberMe: Boolean = true,
    val selectedSoundId: String = "mixkit_bell_notification_933",
    val guardianEnabled: Boolean = true,
    val lastSyncTimestamp: String? = null,
    val fcmToken: String? = null,
    val specialDayGreetingsEnabled: Boolean = true,
    val specialDayCalendarSyncEnabled: Boolean = false,
    val specialDayRegion: String = "AUTO",
    val defaultSnoozeMinutes: Int = 15,
    val quietHoursEnabled: Boolean = false,
    val quietHoursStart: String = "22:00",
    val quietHoursEnd: String = "07:00",
    val quietHoursAllowCriticalMeds: Boolean = true,
)

@Singleton
class AppPreferences @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val STORAGE_MODE = stringPreferencesKey("med_storage_mode")
        val THEME_MODE = stringPreferencesKey("med_theme_mode")
        val ADAPTIVE_MOOD = booleanPreferencesKey("med_adaptive_mood")
        val ACTIVE_MOOD_LEVEL = intPreferencesKey("med_active_mood_level")
        val HAS_SEEN_WELCOME = booleanPreferencesKey("med_seen_welcome")
        val SELECTED_PATIENT_ID = stringPreferencesKey("med_selected_patient_id")
        val IS_PROFESSIONAL = booleanPreferencesKey("med_professional_mode")
        val REMEMBER_ME = booleanPreferencesKey("med_remember_me")
        val SOUND_ID = stringPreferencesKey("med_notification_sound")
        val GUARDIAN_ENABLED = booleanPreferencesKey("med_guardian_enabled")
        val LAST_SYNC = stringPreferencesKey("med_last_sync")
        val FCM_TOKEN = stringPreferencesKey("med_fcm_token")
        val SPECIAL_DAY_GREETINGS = booleanPreferencesKey("med_special_day_greetings")
        val SPECIAL_DAY_CALENDAR_SYNC = booleanPreferencesKey("med_special_day_calendar_sync")
        val SPECIAL_DAY_REGION = stringPreferencesKey("med_special_day_region")
        val DEFAULT_SNOOZE_MINUTES = intPreferencesKey("med_default_snooze_minutes")
        val QUIET_HOURS_ENABLED = booleanPreferencesKey("med_quiet_hours_enabled")
        val QUIET_HOURS_START = stringPreferencesKey("med_quiet_hours_start")
        val QUIET_HOURS_END = stringPreferencesKey("med_quiet_hours_end")
        val QUIET_HOURS_ALLOW_CRITICAL = booleanPreferencesKey("med_quiet_hours_allow_critical")
    }

    val prefsFlow: Flow<UserPrefsSnapshot> = context.dataStore.data.map { p ->
        UserPrefsSnapshot(
            storageMode = if (p[Keys.STORAGE_MODE] == "local") StorageMode.LOCAL else StorageMode.CLOUD,
            themeMode = when (p[Keys.THEME_MODE]) {
                "light" -> ThemeMode.LIGHT
                "dark" -> ThemeMode.DARK
                else -> ThemeMode.SYSTEM
            },
            adaptiveMoodEnabled = p[Keys.ADAPTIVE_MOOD] ?: true,
            activeMoodLevel = p[Keys.ACTIVE_MOOD_LEVEL],
            hasSeenWelcome = p[Keys.HAS_SEEN_WELCOME] ?: false,
            selectedPatientId = p[Keys.SELECTED_PATIENT_ID],
            isProfessionalMode = p[Keys.IS_PROFESSIONAL] ?: false,
            rememberMe = p[Keys.REMEMBER_ME] ?: true,
            selectedSoundId = p[Keys.SOUND_ID] ?: "mixkit_bell_notification_933",
            guardianEnabled = p[Keys.GUARDIAN_ENABLED] ?: true,
            lastSyncTimestamp = p[Keys.LAST_SYNC],
            fcmToken = p[Keys.FCM_TOKEN],
            specialDayGreetingsEnabled = p[Keys.SPECIAL_DAY_GREETINGS] ?: true,
            specialDayCalendarSyncEnabled = p[Keys.SPECIAL_DAY_CALENDAR_SYNC] ?: false,
            specialDayRegion = p[Keys.SPECIAL_DAY_REGION] ?: "AUTO",
            defaultSnoozeMinutes = (p[Keys.DEFAULT_SNOOZE_MINUTES] ?: 15).coerceIn(1, 120),
            quietHoursEnabled = p[Keys.QUIET_HOURS_ENABLED] ?: false,
            quietHoursStart = p[Keys.QUIET_HOURS_START] ?: "22:00",
            quietHoursEnd = p[Keys.QUIET_HOURS_END] ?: "07:00",
            quietHoursAllowCriticalMeds = p[Keys.QUIET_HOURS_ALLOW_CRITICAL] ?: true,
        )
    }

    suspend fun setStorageMode(mode: StorageMode) {
        context.dataStore.edit { it[Keys.STORAGE_MODE] = if (mode == StorageMode.CLOUD) "cloud" else "local" }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        val v = when (mode) {
            ThemeMode.LIGHT -> "light"
            ThemeMode.DARK -> "dark"
            ThemeMode.SYSTEM -> "system"
        }
        context.dataStore.edit { it[Keys.THEME_MODE] = v }
    }

    suspend fun setAdaptiveMoodEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ADAPTIVE_MOOD] = enabled }
    }

    suspend fun setActiveMoodLevel(level: Int?) {
        context.dataStore.edit {
            if (level == null || level !in 1..5) it.remove(Keys.ACTIVE_MOOD_LEVEL)
            else it[Keys.ACTIVE_MOOD_LEVEL] = level
        }
    }

    suspend fun setHasSeenWelcome(seen: Boolean) {
        context.dataStore.edit { it[Keys.HAS_SEEN_WELCOME] = seen }
    }

    suspend fun setSelectedPatientId(id: String?) {
        context.dataStore.edit {
            if (id.isNullOrBlank()) it.remove(Keys.SELECTED_PATIENT_ID)
            else it[Keys.SELECTED_PATIENT_ID] = id
        }
    }

    suspend fun setIsProfessionalMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.IS_PROFESSIONAL] = enabled }
    }

    suspend fun setRememberMe(remember: Boolean) {
        context.dataStore.edit { it[Keys.REMEMBER_ME] = remember }
    }

    suspend fun setSelectedSoundId(soundId: String) {
        context.dataStore.edit { it[Keys.SOUND_ID] = soundId }
        // Mirror to BroadcastReceiver-friendly SharedPreferences (`SoundPrefsReader` compatible)
        context.getSharedPreferences("dawa_sound_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("sound_id", soundId)
            .apply()
    }

    suspend fun setGuardianEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.GUARDIAN_ENABLED] = enabled }
    }

    suspend fun setLastSyncTimestamp(ts: String) {
        context.dataStore.edit { it[Keys.LAST_SYNC] = ts }
    }

    suspend fun setFcmToken(token: String) {
        context.dataStore.edit { it[Keys.FCM_TOKEN] = token }
    }

    suspend fun setSpecialDayGreetingsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SPECIAL_DAY_GREETINGS] = enabled }
        SpecialDayPrefsMirror.saveSettings(context, greetingsEnabled = enabled)
    }

    suspend fun setSpecialDayCalendarSyncEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SPECIAL_DAY_CALENDAR_SYNC] = enabled }
        SpecialDayPrefsMirror.saveSettings(context, calendarSyncEnabled = enabled)
    }

    suspend fun setSpecialDayRegion(regionCode: String) {
        context.dataStore.edit { it[Keys.SPECIAL_DAY_REGION] = regionCode }
        SpecialDayPrefsMirror.saveSettings(context, regionCode = regionCode)
    }

    suspend fun setDefaultSnoozeMinutes(minutes: Int) {
        val safe = minutes.coerceIn(1, 120)
        context.dataStore.edit { it[Keys.DEFAULT_SNOOZE_MINUTES] = safe }
        AdherencePrefsMirror.save(context, defaultSnoozeMinutes = safe)
    }

    suspend fun setQuietHours(
        enabled: Boolean,
        start: String = "22:00",
        end: String = "07:00",
        allowCriticalMeds: Boolean = true,
    ) {
        context.dataStore.edit {
            it[Keys.QUIET_HOURS_ENABLED] = enabled
            it[Keys.QUIET_HOURS_START] = start
            it[Keys.QUIET_HOURS_END] = end
            it[Keys.QUIET_HOURS_ALLOW_CRITICAL] = allowCriticalMeds
        }
        AdherencePrefsMirror.save(
            context,
            quietHoursEnabled = enabled,
            quietHoursStart = start,
            quietHoursEnd = end,
            quietHoursAllowCriticalMeds = allowCriticalMeds,
        )
    }

    suspend fun clearAll() {
        context.dataStore.edit { it.clear() }
        SpecialDayPrefsMirror.clearProfile(context)
    }
}

/**
 * Direct-Boot-safe SharedPreferences mirror so `NativeAlarmManager` can resolve birthdays and
 * regional holiday greetings offline without unlocking Room or DataStore.
 */
object SpecialDayPrefsMirror {
    private const val PREFS_NAME = "dawa_special_day_prefs"

    private fun prefs(context: Context) =
        (if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            context.createDeviceProtectedStorageContext()
        } else {
            context
        }).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveSettings(
        context: Context,
        greetingsEnabled: Boolean? = null,
        calendarSyncEnabled: Boolean? = null,
        regionCode: String? = null,
    ) {
        val editor = prefs(context).edit()
        greetingsEnabled?.let { editor.putBoolean("greetings_enabled", it) }
        calendarSyncEnabled?.let { editor.putBoolean("calendar_sync_enabled", it) }
        regionCode?.let { editor.putString("region_code", it) }
        editor.apply()
    }

    fun isGreetingsEnabled(context: Context): Boolean =
        runCatching { prefs(context).getBoolean("greetings_enabled", true) }.getOrDefault(true)

    fun isCalendarSyncEnabled(context: Context): Boolean =
        runCatching { prefs(context).getBoolean("calendar_sync_enabled", false) }.getOrDefault(false)

    fun getRegionCode(context: Context): String =
        runCatching { prefs(context).getString("region_code", "AUTO") ?: "AUTO" }.getOrDefault("AUTO")

    fun saveUserProfile(context: Context, firstName: String?, dateOfBirth: String?) {
        runCatching {
            prefs(context).edit()
                .putString("user_first_name", firstName?.trim().orEmpty())
                .putString("user_dob", dateOfBirth?.trim().orEmpty())
                .apply()
        }
    }

    fun getUserFirstName(context: Context): String? =
        runCatching { prefs(context).getString("user_first_name", null)?.takeIf { it.isNotBlank() } }.getOrNull()

    fun getUserDob(context: Context): String? =
        runCatching { prefs(context).getString("user_dob", null)?.takeIf { it.isNotBlank() } }.getOrNull()

    fun saveFamilyDobs(context: Context, members: List<com.dawainnovation.lens.core.util.FamilyBirthdayInput>) {
        runCatching {
            val arr = org.json.JSONArray()
            members.forEach { m ->
                val dob = m.dateOfBirth?.trim()
                if (!dob.isNullOrEmpty()) {
                    arr.put(
                        org.json.JSONObject().apply {
                            put("id", m.id)
                            put("name", m.name)
                            put("dob", dob)
                        }
                    )
                }
            }
            prefs(context).edit().putString("family_dobs_json", arr.toString()).apply()
        }
    }

    fun getFamilyDobs(context: Context): List<com.dawainnovation.lens.core.util.FamilyBirthdayInput> =
        runCatching {
            val raw = prefs(context).getString("family_dobs_json", null) ?: return@runCatching emptyList()
            val arr = org.json.JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val name = obj.optString("name")
                    val dob = obj.optString("dob")
                    if (id.isNotBlank() && dob.isNotBlank()) {
                        add(com.dawainnovation.lens.core.util.FamilyBirthdayInput(id, name, dob))
                    }
                }
            }
        }.getOrDefault(emptyList())

    fun isDismissedForDay(context: Context, dayKey: String): Boolean =
        runCatching { prefs(context).getString("dismissed_day_key", null) == dayKey }.getOrDefault(false)

    fun markDismissedForDay(context: Context, dayKey: String) {
        runCatching { prefs(context).edit().putString("dismissed_day_key", dayKey).apply() }
    }

    fun hasShownBirthdayDialogForYear(context: Context, year: Int): Boolean =
        runCatching { prefs(context).getInt("birthday_dialog_year", -1) == year }.getOrDefault(false)

    fun markBirthdayDialogShownForYear(context: Context, year: Int) {
        runCatching { prefs(context).edit().putInt("birthday_dialog_year", year).apply() }
    }

    fun clearProfile(context: Context) {
        runCatching {
            prefs(context).edit()
                .remove("user_first_name")
                .remove("user_dob")
                .remove("family_dobs_json")
                .apply()
        }
    }
}

/**
 * Direct-Boot-safe mirror for snooze duration and quiet hours so `AlarmReceiver` and
 * `NativeActionReceiver` can enforce user preferences without unlocking DataStore.
 */
object AdherencePrefsMirror {
    private const val PREFS_NAME = "dawa_adherence_prefs"

    private fun prefs(context: Context) =
        (if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            context.createDeviceProtectedStorageContext()
        } else {
            context
        }).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun save(
        context: Context,
        defaultSnoozeMinutes: Int? = null,
        quietHoursEnabled: Boolean? = null,
        quietHoursStart: String? = null,
        quietHoursEnd: String? = null,
        quietHoursAllowCriticalMeds: Boolean? = null,
    ) {
        val editor = prefs(context).edit()
        defaultSnoozeMinutes?.let { editor.putInt("default_snooze_minutes", it.coerceIn(1, 120)) }
        quietHoursEnabled?.let { editor.putBoolean("quiet_hours_enabled", it) }
        quietHoursStart?.let { editor.putString("quiet_hours_start", it) }
        quietHoursEnd?.let { editor.putString("quiet_hours_end", it) }
        quietHoursAllowCriticalMeds?.let { editor.putBoolean("quiet_hours_allow_critical", it) }
        editor.apply()
    }

    fun getDefaultSnoozeMinutes(context: Context): Int =
        runCatching { prefs(context).getInt("default_snooze_minutes", 15).coerceIn(1, 120) }.getOrDefault(15)

    fun isQuietHoursEnabled(context: Context): Boolean =
        runCatching { prefs(context).getBoolean("quiet_hours_enabled", false) }.getOrDefault(false)

    fun getQuietHoursStart(context: Context): String =
        runCatching { prefs(context).getString("quiet_hours_start", "22:00") ?: "22:00" }.getOrDefault("22:00")

    fun getQuietHoursEnd(context: Context): String =
        runCatching { prefs(context).getString("quiet_hours_end", "07:00") ?: "07:00" }.getOrDefault("07:00")

    fun allowCriticalMedsInQuietHours(context: Context): Boolean =
        runCatching { prefs(context).getBoolean("quiet_hours_allow_critical", true) }.getOrDefault(true)

    fun isTimeInQuietWindow(currentMinutes: Int, startHhMm: String, endHhMm: String): Boolean {
        fun parse(s: String): Int? {
            val parts = s.trim().split(":")
            if (parts.size != 2) return null
            val h = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            return if (h in 0..23 && m in 0..59) h * 60 + m else null
        }
        val start = parse(startHhMm) ?: return false
        val end = parse(endHhMm) ?: return false
        if (start == end) return false
        return if (start < end) {
            currentMinutes in start until end
        } else {
            currentMinutes >= start || currentMinutes < end
        }
    }

    fun isWithinQuietHours(context: Context, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (!isQuietHoursEnabled(context)) return false
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = nowMillis }
        val mins = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
        return isTimeInQuietWindow(mins, getQuietHoursStart(context), getQuietHoursEnd(context))
    }
}
