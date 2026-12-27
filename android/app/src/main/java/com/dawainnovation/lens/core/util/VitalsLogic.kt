package com.dawainnovation.lens.core.util

import com.dawainnovation.lens.core.data.model.WellnessLog
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.roundToInt

enum class VitalTone { SUCCESS, WARNING, DANGER, NEUTRAL }

data class VitalClassification(val label: String, val tone: VitalTone)

data class VitalsReading(
    val id: String,
    val timestamp: String,
    val systolic: Int? = null,
    val diastolic: Int? = null,
    val glucose: Double? = null,
    val glucoseUnit: String = "mmol/L",
    val heartRate: Int? = null,
    val temperatureC: Double? = null,
    val weightKg: Double? = null,
    val heightCm: Double? = null,
    val bmi: Double? = null,
    val notes: String? = null,
)

data class VitalsWindowSummary(
    val count: Int,
    val avgSystolic: Int?,
    val avgDiastolic: Int?,
    val avgGlucoseMmol: Double?,
    val avgHeartRate: Int?,
    val latestWeightKg: Double?,
    val latestBmi: Double?,
)

object VitalsLogic {
    fun mmolToMgDl(mmol: Double): Int = (mmol * 18.0182).roundToInt()

    fun mgDlToMmol(mgDl: Double): Double = ((mgDl / 18.0182) * 10.0).roundToInt() / 10.0

    fun calculateBmi(weightKg: Double?, heightCm: Double?): Double? {
        if (weightKg == null || heightCm == null || weightKg <= 0.0 || heightCm <= 0.0) return null
        val hM = heightCm / 100.0
        val bmi = weightKg / (hM * hM)
        if (!bmi.isFinite() || bmi <= 0.0) return null
        return (bmi * 10.0).roundToInt() / 10.0
    }

    fun classifyBloodPressure(systolic: Int?, diastolic: Int?): VitalClassification {
        if (systolic == null || diastolic == null) return VitalClassification("Not Recorded", VitalTone.NEUTRAL)
        return when {
            systolic >= 180 || diastolic >= 120 -> VitalClassification("Crisis", VitalTone.DANGER)
            systolic >= 140 || diastolic >= 90 -> VitalClassification("Stage 2 High", VitalTone.DANGER)
            systolic >= 130 || diastolic >= 80 -> VitalClassification("Stage 1 High", VitalTone.WARNING)
            systolic >= 120 && diastolic < 80 -> VitalClassification("Elevated", VitalTone.WARNING)
            systolic < 90 || diastolic < 60 -> VitalClassification("Low", VitalTone.WARNING)
            else -> VitalClassification("Normal", VitalTone.SUCCESS)
        }
    }

    fun classifyGlucose(value: Double?, unit: String = "mmol/L"): VitalClassification {
        if (value == null) return VitalClassification("Not Recorded", VitalTone.NEUTRAL)
        val mmol = if (unit == "mg/dL") mgDlToMmol(value) else value
        return when {
            mmol < 3.9 -> VitalClassification("Low", VitalTone.DANGER)
            mmol <= 5.5 -> VitalClassification("Normal", VitalTone.SUCCESS)
            mmol <= 6.9 -> VitalClassification("Elevated", VitalTone.WARNING)
            mmol <= 11.0 -> VitalClassification("High", VitalTone.WARNING)
            else -> VitalClassification("Very High", VitalTone.DANGER)
        }
    }

    fun classifyBmi(bmi: Double?): VitalClassification {
        if (bmi == null) return VitalClassification("Not Recorded", VitalTone.NEUTRAL)
        return when {
            bmi < 18.5 -> VitalClassification("Underweight", VitalTone.WARNING)
            bmi < 25.0 -> VitalClassification("Healthy", VitalTone.SUCCESS)
            bmi < 30.0 -> VitalClassification("Overweight", VitalTone.WARNING)
            else -> VitalClassification("Obese", VitalTone.DANGER)
        }
    }

    fun classifyTemperature(tempC: Double?): VitalClassification {
        if (tempC == null) return VitalClassification("Not Recorded", VitalTone.NEUTRAL)
        return when {
            tempC < 35.5 -> VitalClassification("Low", VitalTone.WARNING)
            tempC <= 37.4 -> VitalClassification("Normal", VitalTone.SUCCESS)
            tempC < 38.0 -> VitalClassification("Low-Grade", VitalTone.WARNING)
            else -> VitalClassification("Fever", VitalTone.DANGER)
        }
    }

    fun extractReadings(logs: List<WellnessLog>): List<VitalsReading> {
        return logs
            .filter { it.type == "vitals" }
            .map { log ->
                val d = log.data
                val sys = d?.get("systolic")?.jsonPrimitive?.doubleOrNull?.roundToInt()
                val dia = d?.get("diastolic")?.jsonPrimitive?.doubleOrNull?.roundToInt()
                val gluc = d?.get("glucose")?.jsonPrimitive?.doubleOrNull
                val unit = d?.get("glucoseUnit")?.jsonPrimitive?.content?.takeIf { it == "mg/dL" } ?: "mmol/L"
                val hr = d?.get("heartRate")?.jsonPrimitive?.doubleOrNull?.roundToInt()
                val temp = d?.get("temperatureC")?.jsonPrimitive?.doubleOrNull
                val wt = d?.get("weightKg")?.jsonPrimitive?.doubleOrNull
                val ht = d?.get("heightCm")?.jsonPrimitive?.doubleOrNull
                val bmi = d?.get("bmi")?.jsonPrimitive?.doubleOrNull ?: calculateBmi(wt, ht)
                val note = log.notes ?: d?.get("notes")?.jsonPrimitive?.content
                VitalsReading(
                    id = log.id,
                    timestamp = log.timestamp,
                    systolic = sys,
                    diastolic = dia,
                    glucose = gluc,
                    glucoseUnit = unit,
                    heartRate = hr,
                    temperatureC = temp,
                    weightKg = wt,
                    heightCm = ht,
                    bmi = bmi,
                    notes = note?.takeIf { it.isNotBlank() },
                )
            }
            .sortedByDescending { it.timestamp }
    }

    fun summarizeWindow(logs: List<WellnessLog>, cutoffMillis: Long, parseTs: (String) -> Long): VitalsWindowSummary {
        val readings = extractReadings(logs).filter { parseTs(it.timestamp) >= cutoffMillis }
        val sys = readings.mapNotNull { it.systolic }
        val dia = readings.mapNotNull { it.diastolic }
        val gluc = readings.mapNotNull { r ->
            r.glucose?.let { if (r.glucoseUnit == "mg/dL") mgDlToMmol(it) else it }
        }
        val hr = readings.mapNotNull { it.heartRate }
        return VitalsWindowSummary(
            count = readings.size,
            avgSystolic = if (sys.isNotEmpty()) sys.average().roundToInt() else null,
            avgDiastolic = if (dia.isNotEmpty()) dia.average().roundToInt() else null,
            avgGlucoseMmol = if (gluc.isNotEmpty()) (gluc.average() * 10.0).roundToInt() / 10.0 else null,
            avgHeartRate = if (hr.isNotEmpty()) hr.average().roundToInt() else null,
            latestWeightKg = readings.firstOrNull { it.weightKg != null }?.weightKg,
            latestBmi = readings.firstOrNull { it.bmi != null }?.bmi,
        )
    }
}
