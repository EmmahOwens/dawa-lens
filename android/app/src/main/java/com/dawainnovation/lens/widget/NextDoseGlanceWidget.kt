package com.dawainnovation.lens.widget

import android.content.Context
import android.os.Build
import android.os.UserManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.dawainnovation.lens.MainActivity
import com.dawainnovation.lens.adherence.CloudSyncWorker
import com.dawainnovation.lens.adherence.NativeAlarmManager
import com.dawainnovation.lens.adherence.NativeRecurrenceEngine
import com.dawainnovation.lens.adherence.NativeRecurrenceStore
import com.dawainnovation.lens.core.data.db.DawaDatabase
import com.dawainnovation.lens.core.data.db.DoseLogEntity
import com.dawainnovation.lens.core.data.db.OfflineOpEntity
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class NextDoseWidgetState(
    val hasDose: Boolean = false,
    val reminderId: String = "",
    val medicineName: String = "",
    val dose: String = "",
    val scheduledIso: String = "",
    val scheduledTimeLabel: String = "",
    val timeUntilLabel: String = "",
    val patientId: String = "",
    val takenToday: Int = 0,
    val totalToday: Int = 0,
    val isLocked: Boolean = false,
)

class NextDoseGlanceWidget : GlanceAppWidget() {

    companion object {
        val PARAM_REMINDER_ID = ActionParameters.Key<String>("reminderId")
        val PARAM_MEDICINE_NAME = ActionParameters.Key<String>("medicineName")
        val PARAM_DOSE = ActionParameters.Key<String>("dose")
        val PARAM_SCHEDULED_ISO = ActionParameters.Key<String>("scheduledIso")
        val PARAM_PATIENT_ID = ActionParameters.Key<String>("patientId")

        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        fun requestRefresh(context: Context) {
            val appCtx = context.applicationContext
            CoroutineScope(Dispatchers.IO).launch {
                runCatching { NextDoseGlanceWidget().updateAll(appCtx) }
            }
        }

        private suspend fun loadState(context: Context): NextDoseWidgetState {
            val um = context.getSystemService(Context.USER_SERVICE) as? UserManager
            val unlocked = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) um?.isUserUnlocked ?: true else true
            val now = Date()
            val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())

            if (!unlocked) {
                val stored = NativeRecurrenceStore.getReminders(context).filter { it.enabled }
                val next = stored.mapNotNull { sr ->
                    NativeRecurrenceEngine.computeNextOccurrence(sr.toEngineSchedule(), now.time)?.let { sr to it }
                }.minByOrNull { it.second }
                return if (next != null) {
                    val diffMins = ((next.second - now.time) / 60_000L).coerceAtLeast(0L)
                    val until = if (diffMins >= 60) "${diffMins / 60}h ${diffMins % 60}m" else "${diffMins}m"
                    val tmr = java.util.Calendar.getInstance().apply {
                        time = now
                        add(java.util.Calendar.DAY_OF_YEAR, 1)
                    }.time
                    val nextDayPrefix = when {
                        ScheduleLogic.isSameLocalDay(Date(next.second), now) -> "Today "
                        ScheduleLogic.isSameLocalDay(Date(next.second), tmr) -> "Tomorrow "
                        else -> ""
                    }
                    NextDoseWidgetState(
                        hasDose = true,
                        reminderId = next.first.id,
                        medicineName = next.first.medicineName.ifBlank { "Medication Dose" },
                        dose = next.first.dose,
                        scheduledIso = ScheduleLogic.formatIsoUtc(Date(next.second)),
                        scheduledTimeLabel = "$nextDayPrefix${timeFmt.format(Date(next.second))}",
                        timeUntilLabel = "in $until",
                        isLocked = true,
                    )
                } else {
                    NextDoseWidgetState(isLocked = true)
                }
            }

            return runCatching {
                val db = DawaDatabase.getInstance(context)
                val rems = db.reminderDao().getAll().map { it.toModel(json) }
                val logs = db.doseLogDao().getAll().map { it.toModel() }
                val timeline = ScheduleLogic.computeDailyTimelineSlots(rems, logs, now)
                val takenCount = timeline.slots.count { it.log?.action == "taken" }
                val totalCount = timeline.slots.size
                val nextSlot = timeline.overallNextSlot
                if (nextSlot != null) {
                    val diffMins = ((nextSlot.scheduledDate.time - now.time) / 60_000L)
                    val untilLabel = when {
                        diffMins <= 0L -> "Due now"
                        diffMins >= 60L -> "in ${diffMins / 60L}h ${diffMins % 60L}m"
                        else -> "in ${diffMins}m"
                    }
                    val tmr = java.util.Calendar.getInstance().apply {
                        time = now
                        add(java.util.Calendar.DAY_OF_YEAR, 1)
                    }.time
                    val slotDayPrefix = when {
                        ScheduleLogic.isSameLocalDay(nextSlot.scheduledDate, now) -> "Today "
                        ScheduleLogic.isSameLocalDay(nextSlot.scheduledDate, tmr) -> "Tomorrow "
                        else -> ""
                    }
                    NextDoseWidgetState(
                        hasDose = true,
                        reminderId = nextSlot.reminder.id,
                        medicineName = nextSlot.reminder.medicineName,
                        dose = nextSlot.reminder.dose,
                        scheduledIso = nextSlot.scheduledISO,
                        scheduledTimeLabel = "$slotDayPrefix${ScheduleLogic.formatTime12Hour(nextSlot.displayTime)}",
                        timeUntilLabel = untilLabel,
                        patientId = nextSlot.reminder.patientId.orEmpty(),
                        takenToday = takenCount,
                        totalToday = totalCount,
                    )
                } else {
                    val nextDose = ScheduleLogic.calculateNextDose(rems, logs, now)
                    if (nextDose != null) {
                        val tmr = java.util.Calendar.getInstance().apply {
                            time = now
                            add(java.util.Calendar.DAY_OF_YEAR, 1)
                        }.time
                        val doseDayPrefix = when {
                            ScheduleLogic.isSameLocalDay(nextDose.scheduledAt, now) -> "Today "
                            ScheduleLogic.isSameLocalDay(nextDose.scheduledAt, tmr) -> "Tomorrow "
                            else -> ""
                        }
                        NextDoseWidgetState(
                            hasDose = true,
                            reminderId = nextDose.reminder.id,
                            medicineName = nextDose.reminder.medicineName,
                            dose = nextDose.reminder.dose,
                            scheduledIso = ScheduleLogic.formatIsoUtc(nextDose.scheduledAt),
                            scheduledTimeLabel = "$doseDayPrefix${timeFmt.format(nextDose.scheduledAt)}",
                            timeUntilLabel = "in ${nextDose.timeUntil}",
                            patientId = nextDose.reminder.patientId.orEmpty(),
                            takenToday = takenCount,
                            totalToday = totalCount,
                        )
                    } else {
                        NextDoseWidgetState(takenToday = takenCount, totalToday = totalCount)
                    }
                }
            }.getOrDefault(NextDoseWidgetState())
        }
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = loadState(context)
        provideContent {
            GlanceTheme {
                WidgetContent(state)
            }
        }
    }

    @Composable
    private fun WidgetContent(state: NextDoseWidgetState) {
        val bgColor = ColorProvider(day = Color(0xFF0F294A), night = Color(0xFF0B192E))
        val pillBg = ColorProvider(day = Color(0xFF1B3F6E), night = Color(0xFF172D4F))
        val textPrimary = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFFF8FAFC))
        val textSecondary = ColorProvider(day = Color(0xFFBFD7F5), night = Color(0xFF94B4DB))
        val accentText = ColorProvider(day = Color(0xFF7DD3FC), night = Color(0xFF7DD3FC))

        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(bgColor)
                .cornerRadius(22.dp)
                .clickable(actionStartActivity<MainActivity>())
                .padding(16.dp),
        ) {
            Column(modifier = GlanceModifier.fillMaxSize()) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "DAWA LENS · NEXT DOSE",
                        style = TextStyle(color = accentText, fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1,
                    )
                    Spacer(modifier = GlanceModifier.defaultWeight())
                    if (state.totalToday > 0) {
                        Box(
                            modifier = GlanceModifier
                                .background(pillBg)
                                .cornerRadius(12.dp)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = "${state.takenToday}/${state.totalToday} today",
                                style = TextStyle(color = textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Medium),
                                maxLines = 1,
                            )
                        }
                    }
                }

                Spacer(modifier = GlanceModifier.height(10.dp))

                if (state.hasDose) {
                    Text(
                        text = state.medicineName,
                        style = TextStyle(color = textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1,
                    )
                    Spacer(modifier = GlanceModifier.height(2.dp))
                    Text(
                        text = listOfNotNull(
                            state.dose.takeIf { it.isNotBlank() },
                            state.scheduledTimeLabel.takeIf { it.isNotBlank() },
                            state.timeUntilLabel.takeIf { it.isNotBlank() },
                        ).joinToString(" · "),
                        style = TextStyle(color = textSecondary, fontSize = 12.sp),
                        maxLines = 1,
                    )
                    Spacer(modifier = GlanceModifier.defaultWeight())
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!state.isLocked) {
                            Button(
                                text = "Take Dose",
                                onClick = actionRunCallback<TakeNextDoseActionCallback>(
                                    actionParametersOf(
                                        PARAM_REMINDER_ID to state.reminderId,
                                        PARAM_MEDICINE_NAME to state.medicineName,
                                        PARAM_DOSE to state.dose,
                                        PARAM_SCHEDULED_ISO to state.scheduledIso,
                                        PARAM_PATIENT_ID to state.patientId,
                                    )
                                ),
                            )
                        } else {
                            Text(
                                text = "Unlock phone to log dose",
                                style = TextStyle(color = textSecondary, fontSize = 11.sp),
                            )
                        }
                        Spacer(modifier = GlanceModifier.width(8.dp))
                    }
                } else {
                    Text(
                        text = "All caught up",
                        style = TextStyle(color = textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1,
                    )
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Text(
                        text = if (state.totalToday > 0) "All ${state.totalToday} doses completed today." else "No scheduled doses remaining.",
                        style = TextStyle(color = textSecondary, fontSize = 12.sp),
                        maxLines = 2,
                    )
                }
            }
        }
    }
}

class TakeNextDoseActionCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val reminderId = parameters[NextDoseGlanceWidget.PARAM_REMINDER_ID].orEmpty()
        if (reminderId.isBlank()) return
        val medicineName = parameters[NextDoseGlanceWidget.PARAM_MEDICINE_NAME] ?: "Medication"
        val dose = parameters[NextDoseGlanceWidget.PARAM_DOSE].orEmpty()
        val scheduledIso = parameters[NextDoseGlanceWidget.PARAM_SCHEDULED_ISO].orEmpty().ifBlank { ScheduleLogic.nowIso() }
        val patientId = parameters[NextDoseGlanceWidget.PARAM_PATIENT_ID]?.takeIf { it.isNotBlank() }

        runCatching {
            val json = Json { ignoreUnknownKeys = true; isLenient = true }
            val db = DawaDatabase.getInstance(context)
            val nowIso = ScheduleLogic.nowIso()
            val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull() ?: "local"
            val rem = db.reminderDao().getById(reminderId)?.toModel(json)
            val logId = "wlog-${reminderId.hashCode()}-${System.currentTimeMillis()}"

            db.doseLogDao().upsert(
                DoseLogEntity(
                    id = logId,
                    reminderId = reminderId,
                    medicineId = rem?.medicineId,
                    medicineName = medicineName,
                    dose = dose,
                    scheduledTime = scheduledIso,
                    actionTime = nowIso,
                    action = "taken",
                    patientId = patientId,
                    userId = uid,
                    idempotencyKey = logId,
                )
            )

            // Deduct cabinet stock on linked medicine
            val med = rem?.medicineId?.takeIf { it.isNotBlank() }?.let { db.medicineDao().getById(it) }
                ?: db.medicineDao().getAll().find {
                    it.patientId == patientId && it.name.equals(medicineName, ignoreCase = true)
                }
            if (med?.currentQuantity != null && med.currentQuantity > 0.0) {
                val perDose = (med.dosagePerDose ?: 1.0).coerceAtLeast(0.0)
                val updatedQty = (med.currentQuantity - perDose).coerceAtLeast(0.0)
                db.medicineDao().upsert(med.copy(currentQuantity = updatedQty, updatedAt = nowIso))
            }

            if (uid != "local") {
                val payload = buildJsonObject {
                    put("id", logId)
                    put("reminderId", reminderId)
                    put("medicineName", medicineName)
                    put("dose", dose)
                    put("scheduledTime", scheduledIso)
                    put("actionTime", nowIso)
                    put("action", "taken")
                    put("userId", uid)
                    put("idempotencyKey", logId)
                    if (patientId != null) put("patientId", patientId)
                }.toString()
                db.offlineOpDao().upsert(
                    OfflineOpEntity(
                        id = "op-$logId",
                        type = "add-dose-log",
                        collection = "doseLogs",
                        docId = logId,
                        dataJson = payload,
                        userId = uid,
                    )
                )
                CloudSyncWorker.enqueueOnReconnect(context)
            }

            val allRems = db.reminderDao().getAll().map { it.toModel(json) }
            val allMeds = db.medicineDao().getAll().map { it.toModel() }
            val allLogs = db.doseLogDao().getAll().map { it.toModel() }
            NativeAlarmManager(context).scheduleAllReminders(allRems, allMeds, allLogs)
        }

        NextDoseGlanceWidget().updateAll(context)
    }
}

class NextDoseWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextDoseGlanceWidget()
}
