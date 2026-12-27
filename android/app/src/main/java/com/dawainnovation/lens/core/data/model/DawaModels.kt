package com.dawainnovation.lens.core.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class Medicine(
    val id: String,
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
)

@Serializable
data class Reminder(
    val id: String,
    val medicineId: String? = null,
    val medicineName: String,
    val dose: String = "",
    val time: String, // Comma-separated HH:mm slots e.g. "08:00, 20:00"
    val repeatSchedule: String = "daily", // "daily" | "weekly" | "custom" | "once" | "interval" | "cyclic" | "as_needed"
    val repeatDays: List<Int>? = null, // 0=Sun..6=Sat
    val startDate: String? = null, // YYYY-MM-DD
    val endDate: String? = null, // YYYY-MM-DD
    val intervalDays: Int? = null,
    val cycleOnDays: Int? = null,
    val cycleOffDays: Int? = null,
    val cycleStartDate: String? = null, // YYYY-MM-DD
    val prnMaxDailyDoses: Int? = null,
    val prnMinIntervalHours: Double? = null,
    val mealTiming: String? = null, // "before_meal" | "with_meal" | "after_meal" | "empty_stomach"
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
)

@Serializable
data class DoseLog(
    val id: String,
    val reminderId: String,
    val medicineId: String? = null,
    val medicineName: String,
    val dose: String = "",
    val scheduledTime: String,
    val actionTime: String,
    val action: String, // "taken" | "skipped" | "snoozed" | "missed"
    val isSnoozed: Boolean? = null,
    val snoozeUntil: String? = null,
    val patientId: String? = null,
    val userId: String? = null,
    val idempotencyKey: String? = null,
)

@Serializable
data class WellnessLog(
    val id: String,
    val type: String, // "food" | "symptom" | "mood"
    val timestamp: String,
    val date: String? = null,
    val mood: Int? = null,
    val energy: Int? = null,
    val symptoms: List<String>? = null,
    val notes: String? = null,
    val data: JsonObject? = null,
    val userId: String = "local",
    val patientId: String? = null,
    val createdAt: String? = null,
)

@Serializable
data class ScheduleAuditLog(
    val id: String,
    val reminderId: String,
    val medicineName: String,
    val originalTime: String,
    val adjustedTime: String,
    val actionTime: String,
    val triggerEvent: String, // "early-dose" | "late-dose"
    val timeOffsetMinutes: Int,
    val userId: String = "local",
    val patientId: String? = null,
)

@Serializable
data class UserProfile(
    val id: String,
    val name: String = "",
    val email: String? = null,
    val dateOfBirth: String? = null,
    val gender: String? = null, // "male" | "female"
    val isProfessional: Boolean = false,
    val language: String = "en",
    val photoURL: String? = null,
    val allergies: List<String> = emptyList(),
    val conditions: List<String> = emptyList(),
)

@Serializable
data class Patient(
    val id: String,
    val name: String,
    val age: Int? = null,
    val dateOfBirth: String? = null,
    val gender: String? = null,
    val weight: Double? = null,
    val relation: String? = null,
    val type: String? = "family", // "family" | "client"
    val conditions: List<String>? = null,
    val allergies: List<String>? = null,
    val bloodType: String? = null,
    val color: String? = "blue",
    val notes: String? = null,
    val managedBy: String = "local",
    val createdAt: String = "",
    val updatedAt: String? = null,
)

@Serializable
data class NdaPharmacy(
    val id: String = "",
    val name: String = "",
    val premiseNo: String = "",
    val premiseType: String = "",
    val outletType: String = "pharmacy",
    val isRetail: Boolean = true,
    val isWholesale: Boolean = false,
    val expiryDate: String = "",
    val address: String = "",
    val street: String = "",
    val pharmacist: String = "",
    val psuNo: String = "",
    val category: String = "",
    val district: String = "",
    val region: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val phone: String? = null,
    val verified: Boolean = true,
    val distanceKm: Double? = null,
    val durationMinutes: Int? = null,
    val confidenceScore: Double? = null,
    val dataSource: String? = null,
    val openingHours: String? = null,
    val verifiedByNda: Boolean? = null,
)

/** Matches Rust `search::DrugEntry` (`name`, `score`, `rxcui`) 1:1. */
@Serializable
data class FuzzySearchHit(
    val name: String,
    val score: Double,
    val rxcui: String? = null,
)

/** Matches Rust `interaction::ClinicalDetails` (`camelCase`) 1:1. */
@Serializable
data class ClinicalDetails(
    val title: String = "",
    val mechanism: String = "",
    val actionAdvice: String = "",
    val spacingHours: Int? = null,
    val organRisk: String = "",
)

/** Matches Rust `interaction::ParsedInteraction` (`drug1`, `drug2`, `severity`, `description`, `clinicalDetails`) 1:1. */
@Serializable
data class ParsedInteraction(
    val drug1: String = "",
    val drug2: String = "",
    val severity: String = "moderate", // "high" | "warning" | "moderate" | "minor"
    val description: String = "",
    val clinicalDetails: ClinicalDetails = ClinicalDetails(),
)

/** Matches Rust `pharmacy::OutletInput` 1:1. */
@Serializable
data class OutletCompactInput(
    val i: Int,
    val la: Double,
    val lo: Double,
    val r: Boolean,
    val d: String,
    val s: String,
)

/** Matches Rust `pharmacy::OutletHit` 1:1. */
@Serializable
data class OutletQueryHit(
    val i: Int,
    val d: Double,
)

/** Matches Rust `scheduler::VitalityDoseEntry` (`camelCase`) 1:1. */
@Serializable
data class VitalityDoseEntry(
    val dayKey: Int,
    val taken: Boolean,
)

/** Matches Rust `scheduler::VitalityWellnessEntry` (`camelCase`) 1:1. */
@Serializable
data class VitalityWellnessEntry(
    val dayKey: Int,
    val ts: Double,
    val mood: Double? = null,
    val energy: Double? = null,
)

/** Matches Rust `scheduler::VitalityRequest` (`camelCase`) 1:1. */
@Serializable
data class VitalityRequest(
    val dayKeys: List<Int>,
    val dayNames: List<String>,
    val doseLogs: List<VitalityDoseEntry>,
    val wellnessLogs: List<VitalityWellnessEntry>,
)

/** Matches Rust `scheduler::VitalityDataPoint` 1:1 (`energy` and `mood` are 20..100). */
@Serializable
data class VitalityDataPoint(
    val name: String,
    val adherence: Double = 100.0,
    val energy: Int? = null,
    val mood: Int? = null,
)

data class SmartScheduleSuggestion(
    val reminderId: String,
    val medicineName: String,
    val patientName: String?,
    val avgOffsetMinutes: Int,
    val suggestedTimeStr: String,
)

data class StreakCelebration(
    val title: String,
    val subtitle: String,
    val emoji: String = "🏆",
    val streakDays: Int = 0,
)

@Serializable
data class AIAction(
    val type: String,
    val payload: JsonObject? = null,
    val confirmMessage: String? = null,
    val requiresConfirmation: Boolean = false,
)

@Serializable
data class ChatMessage(
    val id: String,
    val role: String, // "user" | "assistant"
    val text: String,
    val source: String? = null,
    val suggestions: List<String> = emptyList(),
    val action: AIAction? = null,
    val isStreaming: Boolean = false,
)

@Serializable
data class OfflineOp(
    val id: String,
    val type: String,
    val collection: String,
    val docId: String,
    val dataJson: String? = null,
    val userId: String,
    val createdAt: Long = System.currentTimeMillis(),
)
