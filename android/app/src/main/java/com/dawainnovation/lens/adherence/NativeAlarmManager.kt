package com.dawainnovation.lens.adherence

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.dawainnovation.lens.MainActivity
import com.dawainnovation.lens.core.data.model.DoseLog
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.data.model.Reminder
import com.dawainnovation.lens.core.data.prefs.SpecialDayPrefsMirror
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.dawainnovation.lens.core.util.DeviceCalendarReader
import com.dawainnovation.lens.core.util.SpecialDayEvent
import com.dawainnovation.lens.core.util.SpecialDayRegion
import com.dawainnovation.lens.core.util.SpecialDayResolver
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class OemReliabilityInfo(
    val brand: String,
    val manufacturer: String,
    val isAggressiveOem: Boolean,
    val batteryOptimizationExempt: Boolean,
    val canExactAlarms: Boolean,
    val notificationsEnabled: Boolean,
    val guidanceText: String,
    val isBackgroundDataRestricted: Boolean = false,
    val isPowerSaveModeActive: Boolean = false,
)

@Singleton
class NativeAlarmManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    data class EngagementSlot(
        val slotIdx: Int,
        val hour: Int,
        val minute: Int,
        val type: String,
        val title: String,
        val body: String,
    )

    companion object {
        private const val ENGAGEMENT_PREFS = "dawa_engagement_sched_prefs"
        private const val OEM_SETUP_PREFS = "dawa_oem_setup_prefs"
        private const val KEY_OEM_SETUP_COMPLETED_VERSION = "completed_version"
        private const val KEY_OEM_SETUP_LAST_DISMISSED_MS = "last_dismissed_ms"
        private const val WEEKLY_SUMMARY_SLOT_IDX = 15
        const val CURRENT_OEM_SETUP_VERSION = 1
        const val OEM_SETUP_SNOOZE_MS = 7L * 24L * 3_600_000L
        private const val CORE_PERMISSION_REMIND_MS = 24L * 3_600_000L

        /**
         * Determines whether the proactive 6-step background notification setup modal should
         * be presented. Re-prompts daily when core permissions are off, and otherwise honors
         * completion or a 7-day snooze on aggressive OEMs / restricted battery or data states.
         */
        fun shouldPromptBackgroundSetup(
            info: OemReliabilityInfo,
            completedVersion: Int,
            lastDismissedMs: Long,
            nowMs: Long = System.currentTimeMillis(),
        ): Boolean {
            if (!info.notificationsEnabled || !info.canExactAlarms) {
                return lastDismissedMs <= 0L || nowMs - lastDismissedMs >= CORE_PERMISSION_REMIND_MS
            }
            if (completedVersion >= CURRENT_OEM_SETUP_VERSION) return false
            if (lastDismissedMs > 0L && nowMs - lastDismissedMs < OEM_SETUP_SNOOZE_MS) return false
            return info.isAggressiveOem ||
                !info.batteryOptimizationExempt ||
                info.isBackgroundDataRestricted ||
                info.isPowerSaveModeActive
        }

        fun engagementNotificationId(dayOfYear: Int, slotIdx: Int): Int =
            910_000 + ((dayOfYear % 7) * 16) + slotIdx

        fun buildEngagementSlotsForDay(
            dayOfYear: Int,
            dayTimeMillis: Long,
            hasActiveReminders: Boolean,
            specialDay: SpecialDayEvent? = null,
        ): List<EngagementSlot> {
            val evenDay = dayOfYear % 2 == 0
            val slot1Title = specialDay?.let { "${it.emoji} ${it.shortGreeting}" } ?: "🌟 Daily Health Quote"
            val slot1Body = specialDay?.notificationBody ?: EngagementQuotesCatalog.getDailyQuote(dayTimeMillis)
            val slots = mutableListOf(
                EngagementSlot(0, 8, 0, "hydration", "💧 Morning Hydration", EngagementQuotesCatalog.getHydrationQuote(dayTimeMillis, 0)),
                EngagementSlot(1, 9, 0, "daily_quote", slot1Title, slot1Body),
                EngagementSlot(
                    2,
                    10,
                    0,
                    if (evenDay) "movement" else "outdoor_reset",
                    if (evenDay) "🚶 Posture & Movement Break" else "☀️ Daylight & Fresh Air Pause",
                    if (evenDay) EngagementQuotesCatalog.getMovementQuote(dayTimeMillis)
                    else EngagementQuotesCatalog.getOutdoorResetQuote(dayTimeMillis),
                ),
                EngagementSlot(3, 12, 0, "nutrition", "🥗 Balanced Fuel & Nutrition", EngagementQuotesCatalog.getNutritionQuote(dayTimeMillis)),
                EngagementSlot(4, 14, 0, "eye_rest", "👁️ 20-20-20 Eye Rest Break", EngagementQuotesCatalog.getEyeRestQuote(dayTimeMillis)),
                EngagementSlot(5, 16, 0, "mindfulness", "🧘 Mindful Breath & Stress Reset", EngagementQuotesCatalog.getMindfulnessQuote(dayTimeMillis)),
                EngagementSlot(
                    6,
                    18,
                    0,
                    if (evenDay) "hydration" else "movement",
                    if (evenDay) "💧 Evening Hydration" else "🚶 Movement & Posture Break",
                    if (evenDay) EngagementQuotesCatalog.getHydrationQuote(dayTimeMillis, 5)
                    else EngagementQuotesCatalog.getMovementQuote(dayTimeMillis),
                ),
                EngagementSlot(8, 21, 30, "wind_down", "🌙 Wind-Down & Sleep Preparation", EngagementQuotesCatalog.getWindDownQuote(dayTimeMillis)),
            )
            if (hasActiveReminders) {
                slots += EngagementSlot(7, 20, 0, "evening_checkin", "🌙 Evening Check-In", EngagementQuotesCatalog.getEveningCheckInQuote(dayTimeMillis))
            }
            return slots
        }

        private fun engagementPrefs(context: Context) =
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                context.createDeviceProtectedStorageContext()
            } else {
                context
            }).getSharedPreferences(ENGAGEMENT_PREFS, Context.MODE_PRIVATE)

        fun isEngagementSlotFired(context: Context, dayKey: Int, slotIdx: Int): Boolean =
            engagementPrefs(context).getBoolean("fired_${dayKey}_$slotIdx", false)

        fun markEngagementSlotFired(context: Context, dayKey: Int, slotIdx: Int) {
            val prefs = engagementPrefs(context)
            val editor = prefs.edit()
            val prefix = "fired_"
            val currentDayPrefix = "fired_${dayKey}_"
            prefs.all.keys
                .filter { it.startsWith(prefix) && !it.startsWith(currentDayPrefix) }
                .forEach { editor.remove(it) }
            editor.putBoolean("fired_${dayKey}_$slotIdx", true).apply()
        }

        private fun safeNotificationId(seed: String, fallback: Int = 1): Int =
            (seed.hashCode() and 0x7FFFFFFF).let { if (it == 0) fallback else it }
    }

    private val alarmManager: AlarmManager?
        get() = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    fun canScheduleExactAlarms(): Boolean {
        val am = alarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) am.canScheduleExactAlarms() else true
    }

    fun isBatteryOptimizationExempt(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun isBackgroundDataRestricted(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching false
            cm.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
        }.getOrDefault(false)
    }

    fun isPowerSaveModeActive(): Boolean {
        return runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                ?: return@runCatching false
            pm.isPowerSaveMode
        }.getOrDefault(false)
    }

    private fun oemSetupPrefs() =
        context.getSharedPreferences(OEM_SETUP_PREFS, Context.MODE_PRIVATE)

    fun shouldShowGuidedSetupPrompt(): Boolean {
        val prefs = oemSetupPrefs()
        return shouldPromptBackgroundSetup(
            info = getReliabilityInfo(),
            completedVersion = prefs.getInt(KEY_OEM_SETUP_COMPLETED_VERSION, 0),
            lastDismissedMs = prefs.getLong(KEY_OEM_SETUP_LAST_DISMISSED_MS, 0L),
        )
    }

    fun markGuidedSetupCompleted() {
        oemSetupPrefs().edit()
            .putInt(KEY_OEM_SETUP_COMPLETED_VERSION, CURRENT_OEM_SETUP_VERSION)
            .apply()
    }

    fun snoozeGuidedSetupPrompt() {
        oemSetupPrefs().edit()
            .putLong(KEY_OEM_SETUP_LAST_DISMISSED_MS, System.currentTimeMillis())
            .apply()
    }

    fun getManualStepChecked(stepKey: String): Boolean =
        oemSetupPrefs().getBoolean("step_$stepKey", false)

    fun setManualStepChecked(stepKey: String, checked: Boolean) {
        oemSetupPrefs().edit().putBoolean("step_$stepKey", checked).apply()
    }

    fun areNotificationsEnabled(): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) nm.areNotificationsEnabled() else true
    }

    fun canUseFullScreenIntent(): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            nm.canUseFullScreenIntent()
        } else {
            true
        }
    }

    fun openFullScreenIntentSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
            data = Uri.parse("package:${context.packageName}")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(intent) }
    }

    fun openNotificationSettings() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        }.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(intent) }
    }

    fun getReliabilityInfo(): OemReliabilityInfo {
        val brand = Build.BRAND.orEmpty()
        val mfg = Build.MANUFACTURER.orEmpty()
        val lower = "$brand $mfg".lowercase()
        val isAggressive = listOf(
            "tecno", "infinix", "itel", "transsion", "xiaomi", "redmi", "poco",
            "huawei", "honor", "oppo", "realme", "oneplus", "vivo", "iqoo", "samsung"
        ).any { lower.contains(it) }

        val guidance = when {
            lower.contains("tecno") || lower.contains("infinix") || lower.contains("itel") || lower.contains("transsion") ->
                "Open Phone Master / Battery Lab -> Auto-start & allow Dawa Lens in background."
            lower.contains("xiaomi") || lower.contains("redmi") || lower.contains("poco") ->
                "Enable Autostart in MIUI Security and set Battery Saver to 'No restrictions'."
            lower.contains("samsung") ->
                "Remove Dawa Lens from Sleeping / Deep Sleeping apps in Device Care."
            lower.contains("oppo") || lower.contains("realme") || lower.contains("oneplus") ->
                "Enable Allow Background Activity & Auto-launch in Battery settings."
            lower.contains("huawei") || lower.contains("honor") ->
                "Set App Launch to Manual with Auto-launch & Run in background enabled."
            else -> "Allow Unrestricted battery usage so alarms fire reliably while sleeping."
        }

        return OemReliabilityInfo(
            brand = brand.replaceFirstChar { it.uppercase() },
            manufacturer = mfg.replaceFirstChar { it.uppercase() },
            isAggressiveOem = isAggressive,
            batteryOptimizationExempt = isBatteryOptimizationExempt(),
            canExactAlarms = canScheduleExactAlarms(),
            notificationsEnabled = areNotificationsEnabled(),
            guidanceText = guidance,
            isBackgroundDataRestricted = isBackgroundDataRestricted(),
            isPowerSaveModeActive = isPowerSaveModeActive(),
        )
    }

    private fun isOutOfStockForReminder(rem: Reminder, medicines: List<Medicine>): Boolean {
        if (medicines.isEmpty()) return false
        val med = rem.medicineId?.takeIf { it.isNotBlank() }?.let { id ->
            medicines.find { it.id == id }
        } ?: medicines.find {
            it.name.trim().equals(rem.medicineName.trim(), ignoreCase = true) &&
                it.patientId == rem.patientId
        }
        return med?.currentQuantity != null && med.currentQuantity <= 0.0
    }

    /**
     * Schedules one-time daily refill alert notifications for medicines that are out of stock,
     * critically low (<= 2 days), or warning low (3 days).
     * Mirrors `src/services/reminderService.ts#scheduleRefillNotifications`.
     */
    fun scheduleRefillNotifications(medicines: List<Medicine>, reminders: List<Reminder>) {
        if (medicines.isEmpty()) return
        if (!areNotificationsEnabled()) return
        val am = alarmManager ?: return
        AlarmReceiver.ensureChannels(context)

        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val dedupePrefs = context.getSharedPreferences("dawa_refill_notif_dedupe", Context.MODE_PRIVATE)
        val editor = dedupePrefs.edit()
        // Prune dedupe entries from prior calendar days
        dedupePrefs.all.keys
            .filter { it.startsWith("medvault_refill_notif_") && !it.endsWith("_$todayKey") }
            .forEach { editor.remove(it) }

        val canExact = canScheduleExactAlarms()
        val now = System.currentTimeMillis()
        var index = 0

        for (med in medicines) {
            val status = ScheduleLogic.calculateRefillStatus(med, reminders) ?: continue
            if (!status.isLow && !status.isWarning) continue

            val sentKey = "medvault_refill_notif_${med.id}_$todayKey"
            if (dedupePrefs.getBoolean(sentKey, false)) continue

            val unitLabel = med.unit?.takeIf { it.isNotBlank() } ?: "units"
            val qtyStr = med.currentQuantity?.let { q ->
                if (q % 1.0 == 0.0) q.toInt().toString() else q.toString()
            } ?: "0"

            val title = when {
                status.isOutOfStock -> "⛔ Out of Stock: ${med.name}"
                status.isLow -> "🚨 Critical Refill Alert: ${med.name}"
                else -> "⚠️ Refill Soon: ${med.name}"
            }
            val body = if (status.isOutOfStock) {
                "You have 0 $unitLabel of ${med.name} remaining. Open Med Vault to refill now."
            } else {
                "Only ~${status.daysRemaining} day${if (status.daysRemaining != 1) "s" else ""} of ${med.name} left ($qtyStr $unitLabel). Open Med Vault to refill."
            }

            val notifId = abs("${med.id}_low_stock_$todayKey".hashCode() % Int.MAX_VALUE).let { if (it == 0) 2 else it }
            val extra = JSONObject().apply {
                put("type", "low_stock")
                put("medicineId", med.id)
                if (med.patientId != null) put("patientId", med.patientId)
                put("route", "/medvault")
            }.toString()

            scheduleNonClockAlarm(
                am = am,
                id = notifId,
                triggerAtMillis = now + 3_000L + (index * 250L),
                title = title,
                body = body,
                extra = extra,
                canExact = canExact,
            )
            editor.putBoolean(sentKey, true)
            index++
        }
        editor.apply()
    }

    fun scheduleAllReminders(
        reminders: List<Reminder>,
        medicines: List<Medicine> = emptyList(),
        doseLogs: List<DoseLog> = emptyList(),
    ) {
        if (medicines.isNotEmpty()) {
            scheduleRefillNotifications(medicines, reminders)
        }

        val now = System.currentTimeMillis()
        val nowDate = Date(now)

        // Exclude disabled reminders and reminders whose linked medicine is completely out of stock
        val eligibleReminders = reminders.filter { rem ->
            rem.enabled &&
                !rem.repeatSchedule.equals("as_needed", ignoreCase = true) &&
                !isOutOfStockForReminder(rem, medicines)
        }

        val storedList = eligibleReminders.map { rem ->
            val createdMs = ScheduleLogic.parseIsoToDate(rem.createdAt)?.time ?: now
            val genericTitle = when {
                !rem.patientName.isNullOrBlank() -> "Time for ${rem.patientName}'s ${rem.medicineName}"
                rem.patientId == null -> "Time for your ${rem.medicineName}"
                else -> "Time for ${rem.medicineName}"
            }
            val genericBody = when {
                !rem.patientName.isNullOrBlank() && rem.dose.isNotBlank() -> "${rem.patientName}'s dose: ${rem.dose}."
                rem.dose.isNotBlank() -> "Your dose: ${rem.dose}. Remember to take your medicine!"
                else -> "You have a scheduled medication dose to take."
            }
            NativeRecurrenceStore.StoredReminder(
                id = rem.id,
                time = rem.time,
                repeatSchedule = rem.repeatSchedule,
                repeatDays = rem.repeatDays,
                enabled = rem.enabled,
                createdAt = createdMs,
                genericTitle = genericTitle,
                genericBody = genericBody,
                patientId = rem.patientId,
                patientName = rem.patientName,
                medicineName = rem.medicineName,
                dose = rem.dose,
                startDate = rem.startDate,
                endDate = rem.endDate,
                intervalDays = rem.intervalDays,
                cycleOnDays = rem.cycleOnDays,
                cycleOffDays = rem.cycleOffDays,
                cycleStartDate = rem.cycleStartDate,
                customChimeId = rem.customChimeId,
                snoozeMinutes = rem.snoozeMinutes,
            )
        }

        // Cancel alarms that were removed, disabled, or became out of stock
        val previous = NativeRecurrenceStore.getReminders(context)
        val activeIds = storedList.map { it.id }.toSet()
        for (old in previous) {
            if (!activeIds.contains(old.id)) {
                cancelReminderAlarm(old.id)
            }
        }

        NativeRecurrenceStore.saveReminders(context, storedList)

        val am = alarmManager ?: return
        val canExact = canScheduleExactAlarms()

        var hasUpcomingActive = false
        for (rem in eligibleReminders) {
            val createdMs = ScheduleLogic.parseIsoToDate(rem.createdAt)?.time ?: now
            val nextTrigger = if (doseLogs.isNotEmpty()) {
                ScheduleLogic.getNextOccurrence(rem, nowDate, doseLogs, nowDate)?.time
            } else {
                NativeRecurrenceEngine.computeNextOccurrence(
                    NativeRecurrenceEngine.ReminderSchedule(
                        id = rem.id,
                        time = rem.time,
                        repeatSchedule = rem.repeatSchedule,
                        repeatDays = rem.repeatDays,
                        enabled = true,
                        createdAt = createdMs,
                        startDate = rem.startDate,
                        endDate = rem.endDate,
                        intervalDays = rem.intervalDays,
                        cycleOnDays = rem.cycleOnDays,
                        cycleOffDays = rem.cycleOffDays,
                        cycleStartDate = rem.cycleStartDate,
                    ),
                    now,
                )
            } ?: continue
            hasUpcomingActive = true

            val numericId = deterministicId(rem.id)
            val title = if (!rem.patientName.isNullOrBlank()) {
                "Time for ${rem.patientName}'s ${rem.medicineName}"
            } else {
                "Time for your ${rem.medicineName}"
            }
            val body = if (rem.dose.isNotBlank()) {
                "Dose: ${rem.dose}. Tap Mark as Taken when complete."
            } else {
                "You have a scheduled medication dose."
            }
            val extra = JSONObject().apply {
                put("type", "reminder")
                put("reminderId", rem.id)
                put("medicineName", rem.medicineName)
                put("dose", rem.dose)
                put("scheduledTime", nextTrigger.toString())
                if (rem.patientId != null) put("patientId", rem.patientId)
                if (rem.patientName != null) put("patientName", rem.patientName)
                if (!rem.customChimeId.isNullOrBlank()) put("customChimeId", rem.customChimeId)
                if (rem.snoozeMinutes != null) put("snoozeMinutes", rem.snoozeMinutes)
            }.toString()

            scheduleAlarmInternal(am, numericId, nextTrigger, title, body, extra, canExact)
            NativeRecurrenceStore.updateReminderNextTrigger(context, rem.id, nextTrigger)
        }

        if (hasUpcomingActive) {
            if (!AdherenceGuardianService.isRunning) {
                startGuardianService()
            } else {
                AdherenceGuardianService.postCountdownNotificationFallback(context)
            }
        } else {
            stopGuardianService()
        }

        // Always schedule daily engagement notifications (hydration, quotes, wellness, weekly summary)
        // regardless of whether medication reminders exist, matching quotesService.ts parity.
        scheduleEngagementNotifications(hasActiveReminders = hasUpcomingActive)
    }

    /**
     * Compatibility delegate for older callers.
     */
    fun scheduleDailyWellnessTouchpoints() = scheduleEngagementNotifications(hasActiveReminders = true)

    private fun postImmediateEventNotification(
        id: Int,
        type: String,
        title: String,
        body: String,
        extra: String,
        highPriority: Boolean = true,
    ) {
        if (!areNotificationsEnabled()) return
        AlarmReceiver.ensureChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channelId = SoundPrefsReader.getChannelIdForNotificationType(context, type)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("notification_extra", extra)
            putExtra("notification_id", id)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            id,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (highPriority) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(id, notif) }
    }

    fun scheduleEngagementNotificationsIfStale(
        hasActiveReminders: Boolean,
        minIntervalMs: Long = 12L * 3_600_000L,
    ) {
        val lastMs = engagementPrefs(context).getLong("last_scheduled_ms", 0L)
        if (System.currentTimeMillis() - lastMs >= minIntervalMs) {
            scheduleEngagementNotifications(hasActiveReminders)
        }
    }

    /**
     * Schedules a 3-day rolling window of evidence-informed engagement notifications matching
     * `src/services/quotesService.ts`:
     * - 08:00 Morning Hydration
     * - 09:00 Daily Health Quote
     * - 10:00 Alternating Posture/Movement or Daylight Reset
     * - 12:00 Balanced Fuel & Nutrition
     * - 14:00 20-20-20 Eye Rest Break
     * - 16:00 Mindful Breath & Stress Reset
     * - 18:00 Alternating Evening Hydration or Movement Break
     * - 20:00 Evening Check-In (only when active reminders exist)
     * - 21:30 Wind-Down & Sleep Preparation
     * - Sunday 20:00 Weekly Health Summary (next 2 Sundays)
     *
     * Uses date-deterministic notification IDs so rescheduling never cancels an earlier slot,
     * paired with `deliverMissedEngagementNotifications` catch-up via `MissedDoseWorker`.
     */
    fun scheduleEngagementNotifications(hasActiveReminders: Boolean) {
        val am = alarmManager ?: return
        AlarmReceiver.ensureChannels(context)
        val canExact = canScheduleExactAlarms()
        val now = System.currentTimeMillis()

        val greetingsEnabled = SpecialDayPrefsMirror.isGreetingsEnabled(context)
        val region = SpecialDayRegion.fromCode(SpecialDayPrefsMirror.getRegionCode(context))
        val userFirstName = SpecialDayPrefsMirror.getUserFirstName(context)
        val userDob = SpecialDayPrefsMirror.getUserDob(context)
        val familyDobs = SpecialDayPrefsMirror.getFamilyDobs(context)
        val calendarEvents = if (greetingsEnabled && SpecialDayPrefsMirror.isCalendarSyncEnabled(context)) {
            DeviceCalendarReader.readUpcomingSpecialEvents(context, daysAhead = 4, nowMillis = now)
        } else {
            emptyList()
        }

        for (dayOffset in 0..2) {
            val baseCal = java.util.Calendar.getInstance().apply {
                add(java.util.Calendar.DAY_OF_YEAR, dayOffset)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }
            val dayOfYear = baseCal.get(java.util.Calendar.DAY_OF_YEAR)
            val dayKey = baseCal.get(java.util.Calendar.YEAR) * 1000 + dayOfYear
            val specialDay = if (greetingsEnabled) {
                runCatching {
                    SpecialDayResolver.resolveForDate(
                        dateMillis = baseCal.timeInMillis,
                        userFirstName = userFirstName,
                        userDateOfBirth = userDob,
                        familyMembers = familyDobs,
                        region = region,
                        calendarEvents = calendarEvents,
                    )
                }.getOrNull()
            } else {
                null
            }
            val daySlots = buildEngagementSlotsForDay(dayOfYear, baseCal.timeInMillis, hasActiveReminders, specialDay)

            val eveningCheckinId = engagementNotificationId(dayOfYear, 7)
            if (!hasActiveReminders) {
                cancelBroadcastId(am, eveningCheckinId)
            }

            for (slot in daySlots) {
                val fireCal = (baseCal.clone() as java.util.Calendar).apply {
                    set(java.util.Calendar.HOUR_OF_DAY, slot.hour)
                    set(java.util.Calendar.MINUTE, slot.minute)
                }
                val triggerAt = fireCal.timeInMillis
                if (triggerAt <= now + 5_000L) continue

                val id = engagementNotificationId(dayOfYear, slot.slotIdx)
                val extra = JSONObject().apply {
                    put("type", slot.type)
                    put("dayKey", dayKey)
                    put("slotIdx", slot.slotIdx)
                }.toString()
                scheduleNonClockAlarm(am, id, triggerAt, slot.title, slot.body, extra, canExact)
            }
        }

        // Next 2 Sundays at 20:00 — Weekly Health Summary
        val sunBase = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 20)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val currentDow = sunBase.get(java.util.Calendar.DAY_OF_WEEK) // Sunday = 1
        var daysUntilSunday = (java.util.Calendar.SUNDAY - currentDow + 7) % 7
        if (daysUntilSunday == 0 && sunBase.timeInMillis <= now + 5_000L) {
            daysUntilSunday = 7
        }
        for (weekIdx in 0..1) {
            val fireCal = (sunBase.clone() as java.util.Calendar).apply {
                add(java.util.Calendar.DAY_OF_YEAR, daysUntilSunday + weekIdx * 7)
            }
            val triggerAt = fireCal.timeInMillis
            if (triggerAt <= now + 5_000L) continue
            val dayKey = fireCal.get(java.util.Calendar.YEAR) * 1000 + fireCal.get(java.util.Calendar.DAY_OF_YEAR)
            val id = 915_000 + weekIdx
            val extra = JSONObject().apply {
                put("type", "weekly_summary")
                put("weekIdx", weekIdx)
                put("dayKey", dayKey)
                put("slotIdx", WEEKLY_SUMMARY_SLOT_IDX)
            }.toString()
            scheduleNonClockAlarm(
                am = am,
                id = id,
                triggerAtMillis = triggerAt,
                title = "📊 Your Weekly Health Summary",
                body = EngagementQuotesCatalog.getWeeklySummaryQuote(triggerAt),
                extra = extra,
                canExact = canExact,
            )
        }

        if (areNotificationsEnabled()) {
            engagementPrefs(context).edit().putLong("last_scheduled_ms", now).apply()
        }
    }

    /**
     * WorkManager catch-up safety net: delivers any today's engagement notification whose
     * scheduled time passed 5–45 minutes ago without firing (e.g. deferred by Doze/OEM killer).
     */
    fun deliverMissedEngagementNotifications(
        hasActiveReminders: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        if (!areNotificationsEnabled()) return
        val baseCal = java.util.Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val dayOfYear = baseCal.get(java.util.Calendar.DAY_OF_YEAR)
        val dayKey = baseCal.get(java.util.Calendar.YEAR) * 1000 + dayOfYear
        val catchupMinMs = 5L * 60_000L
        val catchupMaxMs = 45L * 60_000L

        val specialDayToday = if (SpecialDayPrefsMirror.isGreetingsEnabled(context)) {
            runCatching {
                val calEvents = if (SpecialDayPrefsMirror.isCalendarSyncEnabled(context)) {
                    DeviceCalendarReader.readUpcomingSpecialEvents(context, daysAhead = 1, nowMillis = nowMillis)
                } else {
                    emptyList()
                }
                SpecialDayResolver.resolveForDate(
                    dateMillis = baseCal.timeInMillis,
                    userFirstName = SpecialDayPrefsMirror.getUserFirstName(context),
                    userDateOfBirth = SpecialDayPrefsMirror.getUserDob(context),
                    familyMembers = SpecialDayPrefsMirror.getFamilyDobs(context),
                    region = SpecialDayRegion.fromCode(SpecialDayPrefsMirror.getRegionCode(context)),
                    calendarEvents = calEvents,
                )
            }.getOrNull()
        } else {
            null
        }
        val todaySlots = buildEngagementSlotsForDay(dayOfYear, baseCal.timeInMillis, hasActiveReminders, specialDayToday)
        for (slot in todaySlots) {
            val fireCal = (baseCal.clone() as java.util.Calendar).apply {
                set(java.util.Calendar.HOUR_OF_DAY, slot.hour)
                set(java.util.Calendar.MINUTE, slot.minute)
            }
            val elapsed = nowMillis - fireCal.timeInMillis
            if (elapsed !in catchupMinMs..catchupMaxMs) continue
            if (isEngagementSlotFired(context, dayKey, slot.slotIdx)) continue

            val id = engagementNotificationId(dayOfYear, slot.slotIdx)
            val extra = JSONObject().apply {
                put("type", slot.type)
                put("dayKey", dayKey)
                put("slotIdx", slot.slotIdx)
            }.toString()
            postImmediateEventNotification(
                id = id,
                type = slot.type,
                title = slot.title,
                body = slot.body,
                extra = extra,
                highPriority = false,
            )
            markEngagementSlotFired(context, dayKey, slot.slotIdx)
        }

        // Catch-up for Sunday 20:00 Weekly Health Summary
        if (baseCal.get(java.util.Calendar.DAY_OF_WEEK) == java.util.Calendar.SUNDAY) {
            val sunCal = (baseCal.clone() as java.util.Calendar).apply {
                set(java.util.Calendar.HOUR_OF_DAY, 20)
                set(java.util.Calendar.MINUTE, 0)
            }
            val elapsed = nowMillis - sunCal.timeInMillis
            if (elapsed in catchupMinMs..catchupMaxMs && !isEngagementSlotFired(context, dayKey, WEEKLY_SUMMARY_SLOT_IDX)) {
                val extra = JSONObject().apply {
                    put("type", "weekly_summary")
                    put("dayKey", dayKey)
                    put("slotIdx", WEEKLY_SUMMARY_SLOT_IDX)
                }.toString()
                postImmediateEventNotification(
                    id = 915_000,
                    type = "weekly_summary",
                    title = "📊 Your Weekly Health Summary",
                    body = EngagementQuotesCatalog.getWeeklySummaryQuote(sunCal.timeInMillis),
                    extra = extra,
                    highPriority = false,
                )
                markEngagementSlotFired(context, dayKey, WEEKLY_SUMMARY_SLOT_IDX)
            }
        }
    }

    fun firePostDoseEncouragement(medicineName: String) {
        val id = safeNotificationId("enc_${medicineName}_${System.currentTimeMillis()}", fallback = 930_001)
        val extra = JSONObject().apply {
            put("type", "encouragement")
            put("medicineName", medicineName)
        }.toString()
        postImmediateEventNotification(
            id = id,
            type = "encouragement",
            title = "💊 $medicineName — Logged!",
            body = EngagementQuotesCatalog.getEncouragementQuote(),
            extra = extra,
            highPriority = true,
        )
    }

    fun fireSkipDoseMotivation(medicineName: String) {
        val id = safeNotificationId("skip_${medicineName}_${System.currentTimeMillis()}", fallback = 930_002)
        val extra = JSONObject().apply {
            put("type", "skip_encouragement")
            put("medicineName", medicineName)
        }.toString()
        postImmediateEventNotification(
            id = id,
            type = "skip_encouragement",
            title = "⏭️ $medicineName — Dose Skipped",
            body = EngagementQuotesCatalog.getSkipEncouragementQuote(),
            extra = extra,
            highPriority = false,
        )
    }

    private fun scheduleNonClockAlarm(
        am: AlarmManager,
        id: Int,
        triggerAtMillis: Long,
        title: String,
        body: String,
        extra: String,
        canExact: Boolean,
    ) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("notificationId", id)
            putExtra("title", title)
            putExtra("body", body)
            putExtra("extra", extra)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val scheduledExact = if (canExact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                true
            }.getOrDefault(false)
        } else false

        if (!scheduledExact) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                }
            }
        }
    }

    private fun cancelBroadcastId(am: AlarmManager, id: Int) {
        val pi = PendingIntent.getBroadcast(
            context,
            id,
            Intent(context, AlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        runCatching {
            am.cancel(pi)
            pi.cancel()
        }
    }

    fun fireStreakNotification(streakDays: Int, title: String, body: String) {
        val id = 920_000 + streakDays
        val extra = JSONObject().apply {
            put("type", "streak")
            put("streak", streakDays)
        }.toString()
        postImmediateEventNotification(
            id = id,
            type = "streak",
            title = title,
            body = body,
            extra = extra,
            highPriority = true,
        )
    }

    fun scheduleSnoozeReminder(rem: Reminder, minutes: Int = 15) {
        val am = alarmManager ?: return
        val safeMins = minutes.coerceIn(1, 240)
        val triggerAt = System.currentTimeMillis() + safeMins * 60_000L
        val id = safeNotificationId("snooze_${rem.id}", fallback = 880_456)
        val extra = JSONObject().apply {
            put("type", "reminder")
            put("reminderId", rem.id)
            put("medicineName", rem.medicineName)
            put("dose", rem.dose)
            put("scheduledTime", triggerAt.toString())
            if (rem.patientId != null) put("patientId", rem.patientId)
            if (!rem.patientName.isNullOrBlank()) put("patientName", rem.patientName)
            if (!rem.customChimeId.isNullOrBlank()) put("customChimeId", rem.customChimeId)
            put("snoozeMinutes", safeMins)
        }.toString()
        scheduleAlarmInternal(
            am = am,
            id = id,
            triggerAtMillis = triggerAt,
            title = "Snoozed Reminder: ${rem.medicineName}",
            body = if (rem.dose.isNotBlank()) "Dose: ${rem.dose} (snoozed ${safeMins}m)" else "Time for your snoozed dose.",
            extra = extra,
            canExact = canScheduleExactAlarms(),
        )
    }

    fun scheduleTestAlarm(delaySeconds: Int = 10) {
        val am = alarmManager ?: return
        val triggerAt = System.currentTimeMillis() + delaySeconds * 1000L
        val id = 880_123
        val extra = JSONObject().apply {
            put("type", "test_alarm")
            put("medicineName", "Test Medication Alarm")
            put("dose", "1 tablet")
        }.toString()
        scheduleAlarmInternal(
            am = am,
            id = id,
            triggerAtMillis = triggerAt,
            title = "Dawa Lens Test Alarm",
            body = "Exact alarm reliability verified cleanly in the background.",
            extra = extra,
            canExact = canScheduleExactAlarms(),
        )
    }

    fun scheduleAdjustmentNotification(
        medicineName: String,
        nextDoseTime: String,
        absDiffMinutes: Int,
        direction: String,
        hasSubsequentSlots: Boolean,
    ) {
        val id = safeNotificationId("adj_${medicineName}_${System.currentTimeMillis()}", fallback = 930_003)
        val extra = JSONObject().apply {
            put("type", "schedule_adjusted")
            put("medicineName", medicineName)
        }.toString()
        val body = if (hasSubsequentSlots) {
            "Taken ${absDiffMinutes}m $direction. Next $medicineName dose shifted to $nextDoseTime."
        } else {
            "$medicineName schedule updated (${absDiffMinutes}m $direction)."
        }
        postImmediateEventNotification(
            id = id,
            type = "schedule_adjusted",
            title = "Schedule Adjusted",
            body = body,
            extra = extra,
            highPriority = false,
        )
    }

    fun cancelReminderAlarm(reminderId: String) {
        val am = alarmManager ?: return
        val numericId = deterministicId(reminderId)
        val pi = PendingIntent.getBroadcast(
            context,
            numericId,
            Intent(context, AlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        runCatching {
            am.cancel(pi)
            pi.cancel()
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(numericId)
    }

    private fun deterministicId(reminderId: String): Int =
        abs(reminderId.hashCode() % Int.MAX_VALUE).let { if (it == 0) 1 else it }

    private fun scheduleAlarmInternal(
        am: AlarmManager,
        id: Int,
        triggerAtMillis: Long,
        title: String,
        body: String,
        extra: String,
        canExact: Boolean,
    ) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("notificationId", id)
            putExtra("title", title)
            putExtra("body", body)
            putExtra("extra", extra)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val showIntent = PendingIntent.getActivity(
            context,
            id,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("notification_id", id)
                putExtra("notification_extra", extra)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        var scheduled = false
        if (canExact) {
            runCatching {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent), pi)
                scheduled = true
            }
        }
        if (!scheduled) {
            runCatching {
                if (canExact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                }
            }
        }
    }

    fun startGuardianService() {
        if (!areNotificationsEnabled()) return
        val intent = Intent(context, AdherenceGuardianService::class.java).apply {
            action = AdherenceGuardianService.ACTION_START
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
        }.onFailure {
            AdherenceGuardianService.postCountdownNotificationFallback(context)
        }
    }

    fun stopGuardianService() {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(AdherenceGuardianService.NOTIFICATION_ID)
            context.stopService(Intent(context, AdherenceGuardianService::class.java))
        }
    }

    fun requestBatteryOptimizationExemption() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(intent) }
            .onFailure {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
    }

    fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.parse("package:${context.packageName}")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(intent) }
    }

    fun openAutostartSettings(): Boolean {
        val pm = context.packageManager
        val pkg = context.packageName
        val mfg = Build.MANUFACTURER.lowercase()
        val brand = Build.BRAND.lowercase()
        val candidates = mutableListOf<Intent>()

        if (mfg.contains("transsion") || mfg.contains("tecno") || mfg.contains("infinix") ||
            mfg.contains("itel") || brand.contains("infinix") || brand.contains("tecno")
        ) {
            listOf(
                "com.transsion.phonemaster" to "com.transsion.phonemaster.autostart.AutoStartActivity",
                "com.transsion.phonemaster" to "com.transsion.phonemaster.autostart.AutoStartManagementActivity",
                "com.transsion.phonemaster" to "com.transsion.phonemaster.manage.AutoStartManageActivity",
                "com.transsion.phonemaster" to "com.transsion.phonemaster.main.MainActivity",
                "com.transsion.phonemaster" to "com.cyin.himgr.autostart.AutoStartActivity",
                "com.cyin.himgr" to "com.cyin.himgr.widget.activity.MainActivity",
                "com.transsion.powercenter" to "com.transsion.powercenter.PowerCenterActivity",
                "com.transsion.batterylab" to "com.transsion.batterylab.BatteryLabActivity",
                "com.itel.autobootmanager" to "com.itel.autobootmanager.activity.AutoBootMgrActivity",
            ).forEach { (p, cls) -> candidates.add(Intent().apply { component = ComponentName(p, cls) }) }
            pm.getLaunchIntentForPackage("com.transsion.phonemaster")?.let { candidates.add(it) }
            pm.getLaunchIntentForPackage("com.cyin.himgr")?.let { candidates.add(it) }
        }
        if (mfg.contains("xiaomi") || mfg.contains("redmi") || mfg.contains("poco") || brand.contains("xiaomi") || brand.contains("redmi")) {
            candidates.add(Intent().apply { component = ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity") })
            candidates.add(Intent("miui.intent.action.OP_AUTO_START").apply { addCategory(Intent.CATEGORY_DEFAULT) })
            candidates.add(Intent().apply {
                component = ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")
                putExtra("package_name", pkg)
                putExtra("package_label", "Dawa Lens")
            })
        }
        if (mfg.contains("samsung")) {
            candidates.add(Intent().apply { component = ComponentName("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity") })
            candidates.add(Intent().apply { component = ComponentName("com.samsung.android.sm", "com.samsung.android.sm.ui.battery.BatteryActivity") })
        }
        if (mfg.contains("huawei") || mfg.contains("honor") || brand.contains("huawei") || brand.contains("honor")) {
            candidates.add(Intent().apply { component = ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity") })
            candidates.add(Intent().apply { component = ComponentName("com.hihonor.systemmanager", "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity") })
        }
        if (mfg.contains("oppo") || mfg.contains("realme") || brand.contains("realme")) {
            candidates.add(Intent().apply { component = ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity") })
            candidates.add(Intent().apply { component = ComponentName("com.oplus.battery", "com.oplus.battery.BatteryMainActivity") })
        }
        if (mfg.contains("oneplus") || brand.contains("oneplus")) {
            candidates.add(Intent().apply { component = ComponentName("com.oneplus.security", "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity") })
        }
        if (mfg.contains("vivo") || mfg.contains("iqoo")) {
            candidates.add(Intent().apply { component = ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity") })
        }

        candidates.add(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        candidates.add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply { data = Uri.parse("package:$pkg") })
        candidates.add(Intent(Settings.ACTION_SETTINGS))

        return launchFirstResolvedIntent(candidates)
    }

    fun openPowerSavingSettings(): Boolean {
        val pm = context.packageManager
        val candidates = mutableListOf<Intent>()
        val mfg = Build.MANUFACTURER.lowercase()
        val brand = Build.BRAND.lowercase()
        if (mfg.contains("transsion") || mfg.contains("tecno") || mfg.contains("infinix") ||
            mfg.contains("itel") || brand.contains("infinix") || brand.contains("tecno")
        ) {
            listOf(
                "com.transsion.powercenter" to "com.transsion.powercenter.PowerCenterActivity",
                "com.transsion.batterylab" to "com.transsion.batterylab.BatteryLabActivity",
            ).forEach { (p, cls) -> candidates.add(Intent().apply { component = ComponentName(p, cls) }) }
            pm.getLaunchIntentForPackage("com.transsion.powercenter")?.let { candidates.add(it) }
            pm.getLaunchIntentForPackage("com.transsion.batterylab")?.let { candidates.add(it) }
        }
        candidates.add(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
        candidates.add(Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
        candidates.add(Intent(Settings.ACTION_SETTINGS))
        return launchFirstResolvedIntent(candidates)
    }

    fun openBackgroundDataSettings(): Boolean {
        val pkg = context.packageName
        val candidates = mutableListOf<Intent>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            candidates.add(
                Intent(Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS)
                    .apply { data = Uri.parse("package:$pkg") }
            )
        }
        candidates.add(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .apply { data = Uri.parse("package:$pkg") }
        )
        candidates.add(Intent(Settings.ACTION_SETTINGS))
        return launchFirstResolvedIntent(candidates)
    }

    private fun launchFirstResolvedIntent(candidates: List<Intent>): Boolean {
        val pm = context.packageManager
        for (intent in candidates) {
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())).isNotEmpty()
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY).isNotEmpty()
            }
            if (resolved) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val ok = runCatching { context.startActivity(intent); true }.getOrDefault(false)
                if (ok) return true
            }
        }
        return false
    }
}
