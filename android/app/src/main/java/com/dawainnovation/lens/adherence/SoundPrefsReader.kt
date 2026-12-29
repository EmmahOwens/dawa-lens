package com.dawainnovation.lens.adherence

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import org.json.JSONObject

object SoundPrefsReader {

    private const val PREFS_NAME = "dawa_sound_prefs"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_CATEGORIES = "categories"

    val AVAILABLE_SOUNDS = listOf(
        "mixkit_software_interface_start_2574" to "Editorial Chime",
        "mixkit_bell_notification_933" to "Soft Bell",
        "mixkit_positive_notification_951" to "Positive Pulse",
        "mixkit_happy_bells_notification_937" to "Happy Bells",
        "mixkit_guitar_notification_alert_2320" to "Guitar Alert",
        "mixkit_uplifting_flute_notification_2317" to "Uplifting Flute",
        "mixkit_long_pop_2358" to "Water Pop",
        "mixkit_sci_fi_click_900" to "Crisp Click",
        "mixkit_software_interface_back_2575" to "Muted Back",
        "mixkit_urgent_simple_tone_loop_2976" to "Urgent Loop",
        "default" to "System Default",
        "silent" to "Silent",
    )

    val DEFAULTS = mapOf(
        "medication" to "mixkit_software_interface_start_2574",
        "hydration" to "mixkit_long_pop_2358",
        "quotes" to "mixkit_uplifting_flute_notification_2317",
        "taken" to "mixkit_positive_notification_951",
        "skipped" to "mixkit_software_interface_back_2575",
        "missed" to "mixkit_urgent_simple_tone_loop_2976",
        "refill" to "mixkit_guitar_notification_alert_2320",
    )

    val TYPE_TO_CATEGORY = mapOf(
        "reminder" to "medication",
        "missed_alert" to "missed",
        "hydration" to "hydration",
        "daily_quote" to "quotes",
        "wellness_nudge" to "quotes",
        "movement" to "quotes",
        "outdoor_reset" to "quotes",
        "nutrition" to "quotes",
        "eye_rest" to "quotes",
        "mindfulness" to "quotes",
        "wind_down" to "quotes",
        "evening_checkin" to "quotes",
        "schedule_adjusted" to "quotes",
        "streak" to "taken",
        "encouragement" to "taken",
        "skipped" to "skipped",
        "skip_encouragement" to "skipped",
        "weekly_summary" to "quotes",
        "refill" to "refill",
        "low_stock" to "refill",
        "test_alarm" to "medication",
    )

    private fun getPrefs(context: Context): SharedPreferences {
        val ctx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            context.createDeviceProtectedStorageContext()
        } else {
            context
        }
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun isSoundEnabled(context: Context): Boolean = getPrefs(context).getBoolean(KEY_ENABLED, true)

    fun isSilent(context: Context, category: String): Boolean {
        if (!isSoundEnabled(context)) return true
        val res = getResourceNameForCategory(context, category)
        return res.isEmpty() || res == "silent"
    }

    fun getResourceNameForCategory(context: Context, category: String): String {
        if (!isSoundEnabled(context)) return ""
        val prefs = getPrefs(context)
        val categoriesJson = prefs.getString(KEY_CATEGORIES, null)
        if (!categoriesJson.isNullOrEmpty()) {
            runCatching {
                val obj = JSONObject(categoriesJson)
                if (obj.has(category)) {
                    val v = obj.optString(category, "")
                    if (v == "silent") return ""
                    if (v.isNotEmpty()) return v
                }
            }
        }
        return DEFAULTS[category] ?: "default"
    }

    fun getChannelIdForCategory(context: Context, category: String): String {
        val res = getResourceNameForCategory(context, category)
        val versionSuffix = if (category == "quotes" || category == "hydration") "v2" else "v1"
        return when {
            res.isEmpty() || res == "silent" -> "dawa_${category}_silent_$versionSuffix"
            res == "default" -> "dawa_${category}_default_$versionSuffix"
            else -> "dawa_${category}_${res}_$versionSuffix"
        }
    }

    fun getChannelIdForCustomChime(customChimeId: String): String {
        val clean = customChimeId.trim()
        return when {
            clean.isEmpty() || clean == "silent" -> "dawa_medication_silent_v1"
            clean == "default" -> "dawa_medication_default_v1"
            else -> "dawa_medication_${clean}_v1"
        }
    }

    fun getChannelIdForNotificationType(context: Context, notifType: String): String {
        val category = TYPE_TO_CATEGORY[notifType] ?: "medication"
        return getChannelIdForCategory(context, category)
    }

    fun buildSoundUri(context: Context, resourceName: String): Uri? {
        if (resourceName.isEmpty() || resourceName == "silent" || resourceName == "default") return null
        return Uri.parse("android.resource://${context.packageName}/raw/$resourceName")
    }

    fun save(context: Context, enabled: Boolean, categoriesJson: String) {
        getPrefs(context).edit()
            .putBoolean(KEY_ENABLED, enabled)
            .putString(KEY_CATEGORIES, categoriesJson)
            .apply()
    }
}
