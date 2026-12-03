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
    val storageMode: StorageMode = StorageMode.LOCAL,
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
    }

    val prefsFlow: Flow<UserPrefsSnapshot> = context.dataStore.data.map { p ->
        UserPrefsSnapshot(
            storageMode = if (p[Keys.STORAGE_MODE] == "cloud") StorageMode.CLOUD else StorageMode.LOCAL,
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

    suspend fun clearAll() {
        context.dataStore.edit { it.clear() }
    }
}
