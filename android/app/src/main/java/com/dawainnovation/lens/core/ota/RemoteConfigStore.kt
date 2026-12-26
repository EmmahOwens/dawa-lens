package com.dawainnovation.lens.core.ota

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first persisted store for server-driven app config, feature flags, and tunables.
 */
@Singleton
class RemoteConfigStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
) {
    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val _config = MutableStateFlow(loadPersistedConfig())
    val config: StateFlow<RemoteAppConfig> = _config.asStateFlow()

    val current: RemoteAppConfig
        get() = _config.value

    private fun loadPersistedConfig(): RemoteAppConfig {
        val raw = runCatching { prefs.getString(KEY_CONFIG_JSON, null) }.getOrNull()
        if (raw.isNullOrBlank()) return RemoteAppConfig()
        return runCatching { json.decodeFromString<RemoteAppConfig>(raw) }
            .getOrDefault(RemoteAppConfig())
    }

    fun update(newConfig: RemoteAppConfig): Boolean {
        val previous = _config.value
        runCatching {
            val encoded = json.encodeToString(newConfig)
            prefs.edit().putString(KEY_CONFIG_JSON, encoded).apply()
        }
        _config.value = newConfig
        return previous != newConfig
    }

    private companion object {
        const val PREFS_NAME = "dawa_remote_config_v1"
        const val KEY_CONFIG_JSON = "config_json"
    }
}
