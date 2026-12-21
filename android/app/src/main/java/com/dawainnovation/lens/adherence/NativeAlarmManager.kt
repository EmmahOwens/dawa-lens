package com.dawainnovation.lens.adherence

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.dawainnovation.lens.MainActivity
import com.dawainnovation.lens.core.data.model.Reminder
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONObject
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
)

@Singleton
class NativeAlarmManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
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
        )
    }

    fun scheduleAllReminders(reminders: List<Reminder>) {
        val now = System.currentTimeMillis()
        val storedList = reminders.map { rem ->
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
            )
        }

        // Cancel alarms that were removed or disabled
        val previous = NativeRecurrenceStore.getReminders(context)
        val activeIds = storedList.filter { it.enabled }.map { it.id }.toSet()
        for (old in previous) {
            if (!activeIds.contains(old.id)) {
                cancelReminderAlarm(old.id)
            }
        }

        NativeRecurrenceStore.saveReminders(context, storedList)

        val am = alarmManager ?: return
        val canExact = canScheduleExactAlarms()

        var hasUpcomingActive = false
        for (rem in reminders) {
            if (!rem.enabled) continue
            val createdMs = ScheduleLogic.parseIsoToDate(rem.createdAt)?.time ?: now
            val nextTrigger = NativeRecurrenceEngine.computeNextOccurrence(
                NativeRecurrenceEngine.ReminderSchedule(
                    id = rem.id,
                    time = rem.time,
                    repeatSchedule = rem.repeatSchedule,
                    repeatDays = rem.repeatDays,
                    enabled = true,
                    createdAt = createdMs,
                ),
                now,
            ) ?: continue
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
            }.toString()

            scheduleAlarmInternal(am, numericId, nextTrigger, title, body, extra, canExact)
            NativeRecurrenceStore.updateReminderNextTrigger(context, rem.id, nextTrigger)
        }

        if (hasUpcomingActive) {
            if (!AdherenceGuardianService.isRunning) {
                startGuardianService()
            } else {
                runCatching {
                    val refresh = Intent(context, AdherenceGuardianService::class.java).apply {
                        action = AdherenceGuardianService.ACTION_REFRESH
                    }
                    context.startService(refresh)
                }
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

    private fun engagementPrefs() =
        (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            context.createDeviceProtectedStorageContext()
        } else {
            context
        }).getSharedPreferences("dawa_engagement_sched_prefs", Context.MODE_PRIVATE)

    fun scheduleEngagementNotificationsIfStale(
        hasActiveReminders: Boolean,
        minIntervalMs: Long = 12L * 3_600_000L,
    ) {
        val lastMs = engagementPrefs().getLong("last_scheduled_ms", 0L)
        if (System.currentTimeMillis() - lastMs >= minIntervalMs) {
            scheduleEngagementNotifications(hasActiveReminders)
        }
    }

    /**
     * Schedules the 7-day rolling window of evidence-informed engagement notifications matching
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
     * Uses `setExactAndAllowWhileIdle` (when permitted) for Doze-safe delivery without showing
     * the system alarm-clock status bar icon, falling back to `setAndAllowWhileIdle`.
     */
    fun scheduleEngagementNotifications(hasActiveReminders: Boolean) {
        val am = alarmManager ?: return
        AlarmReceiver.ensureChannels(context)
        val canExact = canScheduleExactAlarms()
        val now = System.currentTimeMillis()

        data class SlotSpec(
            val slotIdx: Int,
            val hour: Int,
            val minute: Int,
            val type: String,
            val title: String,
            val body: String,
        )

        for (dayOffset in 0..6) {
            val baseCal = java.util.Calendar.getInstance().apply {
                add(java.util.Calendar.DAY_OF_YEAR, dayOffset)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }
            val dayOfYear = baseCal.get(java.util.Calendar.DAY_OF_YEAR)
            val dayKey = baseCal.get(java.util.Calendar.YEAR) * 1000 + dayOfYear
            val evenDay = dayOfYear % 2 == 0

            val daySlots = mutableListOf(
                SlotSpec(0, 8, 0, "hydration", "💧 Morning Hydration", EngagementQuotesCatalog.getHydrationQuote(baseCal.timeInMillis, 0)),
                SlotSpec(1, 9, 0, "daily_quote", "🌟 Daily Health Quote", EngagementQuotesCatalog.getDailyQuote(baseCal.timeInMillis)),
                SlotSpec(
                    2,
                    10,
                    0,
                    if (evenDay) "movement" else "outdoor_reset",
                    if (evenDay) "🚶 Posture & Movement Break" else "☀️ Daylight & Fresh Air Pause",
                    if (evenDay) EngagementQuotesCatalog.getMovementQuote(baseCal.timeInMillis)
                    else EngagementQuotesCatalog.getOutdoorResetQuote(baseCal.timeInMillis),
                ),
                SlotSpec(3, 12, 0, "nutrition", "🥗 Balanced Fuel & Nutrition", EngagementQuotesCatalog.getNutritionQuote(baseCal.timeInMillis)),
                SlotSpec(4, 14, 0, "eye_rest", "👁️ 20-20-20 Eye Rest Break", EngagementQuotesCatalog.getEyeRestQuote(baseCal.timeInMillis)),
                SlotSpec(5, 16, 0, "mindfulness", "🧘 Mindful Breath & Stress Reset", EngagementQuotesCatalog.getMindfulnessQuote(baseCal.timeInMillis)),
                SlotSpec(
                    6,
                    18,
                    0,
                    if (evenDay) "hydration" else "movement",
                    if (evenDay) "💧 Evening Hydration" else "🚶 Movement & Posture Break",
                    if (evenDay) EngagementQuotesCatalog.getHydrationQuote(baseCal.timeInMillis, 5)
                    else EngagementQuotesCatalog.getMovementQuote(baseCal.timeInMillis),
                ),
                SlotSpec(8, 21, 30, "wind_down", "🌙 Wind-Down & Sleep Preparation", EngagementQuotesCatalog.getWindDownQuote(baseCal.timeInMillis)),
            )

            val eveningCheckinId = 910_000 + (dayOffset * 16) + 7
            if (hasActiveReminders) {
                daySlots += SlotSpec(7, 20, 0, "evening_checkin", "🌙 Evening Check-In", EngagementQuotesCatalog.getEveningCheckInQuote(baseCal.timeInMillis))
            } else {
                cancelBroadcastId(am, eveningCheckinId)
            }

            for (slot in daySlots) {
                val fireCal = (baseCal.clone() as java.util.Calendar).apply {
                    set(java.util.Calendar.HOUR_OF_DAY, slot.hour)
                    set(java.util.Calendar.MINUTE, slot.minute)
                }
                val triggerAt = fireCal.timeInMillis
                if (triggerAt <= now + 5_000L) continue

                val id = 910_000 + (dayOffset * 16) + slot.slotIdx
                val extra = JSONObject().apply {
                    put("type", slot.type)
                    put("dayKey", dayKey)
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
            val id = 915_000 + weekIdx
            val extra = JSONObject().apply {
                put("type", "weekly_summary")
                put("weekIdx", weekIdx)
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

        engagementPrefs().edit().putLong("last_scheduled_ms", now).apply()
    }

    fun firePostDoseEncouragement(medicineName: String) {
        val am = alarmManager ?: return
        val id = abs("enc_${medicineName}_${System.currentTimeMillis()}".hashCode())
        val extra = JSONObject().apply {
            put("type", "encouragement")
            put("medicineName", medicineName)
        }.toString()
        scheduleNonClockAlarm(
            am = am,
            id = id,
            triggerAtMillis = System.currentTimeMillis() + 800L,
            title = "💊 $medicineName — Logged!",
            body = EngagementQuotesCatalog.getEncouragementQuote(),
            extra = extra,
            canExact = canScheduleExactAlarms(),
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
        val am = alarmManager ?: return
        val id = 920_000 + streakDays
        val extra = JSONObject().apply {
            put("type", "streak")
            put("streak", streakDays)
        }.toString()
        scheduleAlarmInternal(
            am = am,
            id = id,
            triggerAtMillis = System.currentTimeMillis() + 800L,
            title = title,
            body = body,
            extra = extra,
            canExact = false,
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
        val am = alarmManager ?: return
        val id = abs("adj_${medicineName}_${System.currentTimeMillis()}".hashCode())
        val extra = JSONObject().apply {
            put("type", "schedule_adjusted")
            put("medicineName", medicineName)
        }.toString()
        val body = if (hasSubsequentSlots) {
            "Taken ${absDiffMinutes}m $direction. Next $medicineName dose shifted to $nextDoseTime."
        } else {
            "$medicineName schedule updated (${absDiffMinutes}m $direction)."
        }
        scheduleAlarmInternal(
            am = am,
            id = id,
            triggerAtMillis = System.currentTimeMillis() + 1500L,
            title = "Schedule Adjusted",
            body = body,
            extra = extra,
            canExact = canScheduleExactAlarms(),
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
        val intent = Intent(context, AdherenceGuardianService::class.java).apply {
            action = AdherenceGuardianService.ACTION_START
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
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
                "com.transsion.phonemaster" to "com.transsion.phonemaster.manage.AutoStartManageActivity",
                "com.transsion.phonemaster" to "com.cyin.himgr.autostart.AutoStartActivity",
                "com.transsion.powercenter" to "com.transsion.powercenter.PowerCenterActivity",
                "com.itel.autobootmanager" to "com.itel.autobootmanager.activity.AutoBootMgrActivity",
            ).forEach { (p, cls) -> candidates.add(Intent().apply { component = ComponentName(p, cls) }) }
            pm.getLaunchIntentForPackage("com.transsion.phonemaster")?.let { candidates.add(it) }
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
