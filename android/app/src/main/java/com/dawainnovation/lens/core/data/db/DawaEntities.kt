package com.dawainnovation.lens.core.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.dawainnovation.lens.core.data.model.DoseLog
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.data.model.OfflineOp
import com.dawainnovation.lens.core.data.model.Patient
import com.dawainnovation.lens.core.data.model.Reminder
import com.dawainnovation.lens.core.data.model.ScheduleAuditLog
import com.dawainnovation.lens.core.data.model.UserProfile
import com.dawainnovation.lens.core.data.model.WellnessLog
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

@Entity(
    tableName = "medicines",
    indices = [Index("userId"), Index("patientId")],
)
data class MedicineEntity(
    @PrimaryKey val id: String,
    val name: String,
    val genericName: String? = null,
    val dosage: String = "",
    val form: String? = null,
    val totalQuantity: Double? = null,
    val currentQuantity: Double? = null,
    val dosagePerDose: Double? = 1.0,
    val frequencyPerDay: Double? = null,
    val unit: String? = "tablets",
    val imageUrl: String? = null,
    val notes: String? = null,
    val rxcui: String? = null,
    val expiryDate: String? = null,
    val batchNumber: String? = null,
    val addedAt: String = "",
    val updatedAt: String? = null,
    val isConflict: Boolean? = null,
    val color: String? = null,
    val icon: String? = null,
    val patientId: String? = null,
    val userId: String? = null,
) {
    fun toModel() = Medicine(
        id = id,
        name = name,
        genericName = genericName,
        dosage = dosage,
        form = form,
        totalQuantity = totalQuantity,
        currentQuantity = currentQuantity,
        dosagePerDose = dosagePerDose,
        frequencyPerDay = frequencyPerDay,
        unit = unit,
        imageUrl = imageUrl,
        notes = notes,
        rxcui = rxcui,
        expiryDate = expiryDate,
        batchNumber = batchNumber,
        addedAt = addedAt,
        updatedAt = updatedAt,
        isConflict = isConflict,
        color = color,
        icon = icon,
        patientId = patientId,
        userId = userId,
    )

    companion object {
        fun fromModel(m: Medicine) = MedicineEntity(
            id = m.id,
            name = m.name,
            genericName = m.genericName,
            dosage = m.dosage,
            form = m.form,
            totalQuantity = m.totalQuantity,
            currentQuantity = m.currentQuantity,
            dosagePerDose = m.dosagePerDose,
            frequencyPerDay = m.frequencyPerDay,
            unit = m.unit,
            imageUrl = m.imageUrl,
            notes = m.notes,
            rxcui = m.rxcui,
            expiryDate = m.expiryDate,
            batchNumber = m.batchNumber,
            addedAt = m.addedAt,
            updatedAt = m.updatedAt,
            isConflict = m.isConflict,
            color = m.color,
            icon = m.icon,
            patientId = m.patientId,
            userId = m.userId,
        )
    }
}

@Entity(
    tableName = "reminders",
    indices = [Index("userId"), Index("patientId"), Index("enabled")],
)
data class ReminderEntity(
    @PrimaryKey val id: String,
    val medicineId: String? = null,
    val medicineName: String,
    val dose: String = "",
    val time: String,
    val repeatSchedule: String = "daily",
    val repeatDaysJson: String? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val intervalDays: Int? = null,
    val cycleOnDays: Int? = null,
    val cycleOffDays: Int? = null,
    val cycleStartDate: String? = null,
    val prnMaxDailyDoses: Int? = null,
    val prnMinIntervalHours: Double? = null,
    val mealTiming: String? = null,
    val customChimeId: String? = null,
    val snoozeMinutes: Int? = null,
    val notes: String? = null,
    val enabled: Boolean = true,
    val createdAt: String = "",
    val updatedAt: String? = null,
    val color: String? = null,
    val icon: String? = null,
    val patientId: String? = null,
    val patientName: String? = null,
    val userId: String? = null,
) {
    fun toModel(json: Json) = Reminder(
        id = id,
        medicineId = medicineId,
        medicineName = medicineName,
        dose = dose,
        time = time,
        repeatSchedule = repeatSchedule,
        repeatDays = repeatDaysJson?.let { runCatching { json.decodeFromString<List<Int>>(it) }.getOrNull() },
        startDate = startDate,
        endDate = endDate,
        intervalDays = intervalDays,
        cycleOnDays = cycleOnDays,
        cycleOffDays = cycleOffDays,
        cycleStartDate = cycleStartDate,
        prnMaxDailyDoses = prnMaxDailyDoses,
        prnMinIntervalHours = prnMinIntervalHours,
        mealTiming = mealTiming,
        customChimeId = customChimeId,
        snoozeMinutes = snoozeMinutes,
        notes = notes,
        enabled = enabled,
        createdAt = createdAt,
        updatedAt = updatedAt,
        color = color,
        icon = icon,
        patientId = patientId,
        patientName = patientName,
        userId = userId,
    )

    companion object {
        fun fromModel(r: Reminder, json: Json) = ReminderEntity(
            id = r.id,
            medicineId = r.medicineId,
            medicineName = r.medicineName,
            dose = r.dose,
            time = r.time,
            repeatSchedule = r.repeatSchedule,
            repeatDaysJson = r.repeatDays?.let { json.encodeToString(it) },
            startDate = r.startDate,
            endDate = r.endDate,
            intervalDays = r.intervalDays,
            cycleOnDays = r.cycleOnDays,
            cycleOffDays = r.cycleOffDays,
            cycleStartDate = r.cycleStartDate,
            prnMaxDailyDoses = r.prnMaxDailyDoses,
            prnMinIntervalHours = r.prnMinIntervalHours,
            mealTiming = r.mealTiming,
            customChimeId = r.customChimeId,
            snoozeMinutes = r.snoozeMinutes,
            notes = r.notes,
            enabled = r.enabled,
            createdAt = r.createdAt,
            updatedAt = r.updatedAt,
            color = r.color,
            icon = r.icon,
            patientId = r.patientId,
            patientName = r.patientName,
            userId = r.userId,
        )
    }
}

@Entity(
    tableName = "dose_logs",
    indices = [Index("userId"), Index("patientId"), Index("reminderId"), Index("actionTime")],
)
data class DoseLogEntity(
    @PrimaryKey val id: String,
    val reminderId: String,
    val medicineId: String? = null,
    val medicineName: String,
    val dose: String = "",
    val scheduledTime: String,
    val actionTime: String,
    val action: String,
    val isSnoozed: Boolean? = null,
    val snoozeUntil: String? = null,
    val patientId: String? = null,
    val userId: String? = null,
    val idempotencyKey: String? = null,
) {
    fun toModel() = DoseLog(
        id = id,
        reminderId = reminderId,
        medicineId = medicineId,
        medicineName = medicineName,
        dose = dose,
        scheduledTime = scheduledTime,
        actionTime = actionTime,
        action = action,
        isSnoozed = isSnoozed,
        snoozeUntil = snoozeUntil,
        patientId = patientId,
        userId = userId,
        idempotencyKey = idempotencyKey,
    )

    companion object {
        fun fromModel(d: DoseLog) = DoseLogEntity(
            id = d.id,
            reminderId = d.reminderId,
            medicineId = d.medicineId,
            medicineName = d.medicineName,
            dose = d.dose,
            scheduledTime = d.scheduledTime,
            actionTime = d.actionTime,
            action = d.action,
            isSnoozed = d.isSnoozed,
            snoozeUntil = d.snoozeUntil,
            patientId = d.patientId,
            userId = d.userId,
            idempotencyKey = d.idempotencyKey,
        )
    }
}

@Entity(
    tableName = "wellness_logs",
    indices = [Index("userId"), Index("patientId"), Index("timestamp")],
)
data class WellnessLogEntity(
    @PrimaryKey val id: String,
    val type: String,
    val timestamp: String,
    val date: String? = null,
    val mood: Int? = null,
    val energy: Int? = null,
    val symptomsJson: String? = null,
    val notes: String? = null,
    val dataJson: String? = null,
    val userId: String = "local",
    val patientId: String? = null,
    val createdAt: String? = null,
) {
    fun toModel(json: Json) = WellnessLog(
        id = id,
        type = type,
        timestamp = timestamp,
        date = date,
        mood = mood,
        energy = energy,
        symptoms = symptomsJson?.let { runCatching { json.decodeFromString<List<String>>(it) }.getOrNull() },
        notes = notes,
        data = dataJson?.let { runCatching { json.decodeFromString<JsonObject>(it) }.getOrNull() },
        userId = userId,
        patientId = patientId,
        createdAt = createdAt,
    )

    companion object {
        fun fromModel(w: WellnessLog, json: Json) = WellnessLogEntity(
            id = w.id,
            type = w.type,
            timestamp = w.timestamp,
            date = w.date,
            mood = w.mood,
            energy = w.energy,
            symptomsJson = w.symptoms?.let { json.encodeToString(it) },
            notes = w.notes,
            dataJson = w.data?.let { json.encodeToString(it) },
            userId = w.userId,
            patientId = w.patientId,
            createdAt = w.createdAt,
        )
    }
}

@Entity(
    tableName = "patients",
    indices = [Index("managedBy")],
)
data class PatientEntity(
    @PrimaryKey val id: String,
    val name: String,
    val age: Int? = null,
    val dateOfBirth: String? = null,
    val gender: String? = null,
    val weight: Double? = null,
    val relation: String? = null,
    val type: String? = "family",
    val conditionsJson: String? = null,
    val allergiesJson: String? = null,
    val bloodType: String? = null,
    val color: String? = "blue",
    val notes: String? = null,
    val managedBy: String = "local",
    val createdAt: String = "",
    val updatedAt: String? = null,
) {
    fun toModel(json: Json) = Patient(
        id = id,
        name = name,
        age = age,
        dateOfBirth = dateOfBirth,
        gender = gender,
        weight = weight,
        relation = relation,
        type = type,
        conditions = conditionsJson?.let { runCatching { json.decodeFromString<List<String>>(it) }.getOrNull() },
        allergies = allergiesJson?.let { runCatching { json.decodeFromString<List<String>>(it) }.getOrNull() },
        bloodType = bloodType,
        color = color,
        notes = notes,
        managedBy = managedBy,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    companion object {
        fun fromModel(p: Patient, json: Json) = PatientEntity(
            id = p.id,
            name = p.name,
            age = p.age,
            dateOfBirth = p.dateOfBirth,
            gender = p.gender,
            weight = p.weight,
            relation = p.relation,
            type = p.type,
            conditionsJson = p.conditions?.let { json.encodeToString(it) },
            allergiesJson = p.allergies?.let { json.encodeToString(it) },
            bloodType = p.bloodType,
            color = p.color,
            notes = p.notes,
            managedBy = p.managedBy,
            createdAt = p.createdAt,
            updatedAt = p.updatedAt,
        )
    }
}

@Entity(
    tableName = "schedule_audit_logs",
    indices = [Index("userId"), Index("reminderId")],
)
data class ScheduleAuditLogEntity(
    @PrimaryKey val id: String,
    val reminderId: String,
    val medicineName: String,
    val originalTime: String,
    val adjustedTime: String,
    val actionTime: String,
    val triggerEvent: String,
    val timeOffsetMinutes: Int,
    val userId: String = "local",
    val patientId: String? = null,
) {
    fun toModel() = ScheduleAuditLog(
        id = id,
        reminderId = reminderId,
        medicineName = medicineName,
        originalTime = originalTime,
        adjustedTime = adjustedTime,
        actionTime = actionTime,
        triggerEvent = triggerEvent,
        timeOffsetMinutes = timeOffsetMinutes,
        userId = userId,
        patientId = patientId,
    )

    companion object {
        fun fromModel(s: ScheduleAuditLog) = ScheduleAuditLogEntity(
            id = s.id,
            reminderId = s.reminderId,
            medicineName = s.medicineName,
            originalTime = s.originalTime,
            adjustedTime = s.adjustedTime,
            actionTime = s.actionTime,
            triggerEvent = s.triggerEvent,
            timeOffsetMinutes = s.timeOffsetMinutes,
            userId = s.userId,
            patientId = s.patientId,
        )
    }
}

@Entity(tableName = "offline_ops")
data class OfflineOpEntity(
    @PrimaryKey val id: String,
    val type: String,
    val collection: String,
    val docId: String,
    val dataJson: String? = null,
    val userId: String,
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun toModel() = OfflineOp(id, type, collection, docId, dataJson, userId, createdAt)

    companion object {
        fun fromModel(op: OfflineOp) = OfflineOpEntity(
            op.id, op.type, op.collection, op.docId, op.dataJson, op.userId, op.createdAt
        )
    }
}

@Entity(tableName = "user_profile_cache")
data class UserProfileEntity(
    @PrimaryKey val id: String,
    val name: String = "",
    val email: String? = null,
    val dateOfBirth: String? = null,
    val gender: String? = null,
    val isProfessional: Boolean = false,
    val language: String = "en",
    val photoURL: String? = null,
    val allergiesJson: String = "[]",
    val conditionsJson: String = "[]",
) {
    fun toModel(json: Json) = UserProfile(
        id = id,
        name = name,
        email = email,
        dateOfBirth = dateOfBirth,
        gender = gender,
        isProfessional = isProfessional,
        language = language,
        photoURL = photoURL,
        allergies = runCatching { json.decodeFromString<List<String>>(allergiesJson) }.getOrDefault(emptyList()),
        conditions = runCatching { json.decodeFromString<List<String>>(conditionsJson) }.getOrDefault(emptyList()),
    )

    companion object {
        fun fromModel(u: UserProfile, json: Json) = UserProfileEntity(
            id = u.id,
            name = u.name,
            email = u.email,
            dateOfBirth = u.dateOfBirth,
            gender = u.gender,
            isProfessional = u.isProfessional,
            language = u.language,
            photoURL = u.photoURL,
            allergiesJson = json.encodeToString(u.allergies),
            conditionsJson = json.encodeToString(u.conditions),
        )
    }
}

@Entity(
    tableName = "chat_messages",
    indices = [Index("scopeKey", "timestampMs")],
)
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val scopeKey: String,
    val role: String,
    val text: String,
    val source: String? = null,
    val suggestionsJson: String = "[]",
    val actionJson: String? = null,
    val timestampMs: Long = System.currentTimeMillis(),
) {
    fun toModel(json: Json) = com.dawainnovation.lens.core.data.model.ChatMessage(
        id = id,
        role = role,
        text = text,
        source = source,
        suggestions = runCatching { json.decodeFromString<List<String>>(suggestionsJson) }.getOrDefault(emptyList()),
        action = actionJson?.let {
            runCatching { json.decodeFromString<com.dawainnovation.lens.core.data.model.AIAction>(it) }.getOrNull()
        },
        isStreaming = false,
    )

    companion object {
        fun fromModel(
            msg: com.dawainnovation.lens.core.data.model.ChatMessage,
            scopeKey: String,
            json: Json,
            timestampMs: Long = System.currentTimeMillis(),
        ) = ChatMessageEntity(
            id = msg.id,
            scopeKey = scopeKey,
            role = msg.role,
            text = msg.text,
            source = msg.source,
            suggestionsJson = json.encodeToString(msg.suggestions),
            actionJson = msg.action?.let { json.encodeToString(it) },
            timestampMs = timestampMs,
        )
    }
}
