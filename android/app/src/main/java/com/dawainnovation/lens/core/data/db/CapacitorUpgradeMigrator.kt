package com.dawainnovation.lens.core.data.db

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.dawainnovation.lens.adherence.NativeAlarmManager
import com.dawainnovation.lens.core.data.model.DoseLog
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.data.model.Patient
import com.dawainnovation.lens.core.data.model.Reminder
import com.dawainnovation.lens.core.data.model.WellnessLog
import com.dawainnovation.lens.core.data.prefs.AppPreferences
import com.dawainnovation.lens.core.data.prefs.StorageMode
import com.dawainnovation.lens.core.telemetry.DawaTelemetry
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One-time seamless upgrade migrator for users updating in-place from the legacy Capacitor APK
 * (`com.dawainnovation.lens` <= 1.9.0) to the pure Kotlin + Jetpack Compose APK (>= 2.0.0) via
 * GitHub Releases (`AppUpdater`).
 *
 * Imports legacy `CapacitorStorage` SharedPreferences and unencrypted `dawa_lens.db` rows into
 * the AES-256 SQLCipher Room database, reschedules native alarms, and securely deletes the
 * legacy unencrypted SQLite files afterward.
 */
@Singleton
class CapacitorUpgradeMigrator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: AppPreferences,
    private val alarmManager: NativeAlarmManager,
    private val medicineDao: MedicineDao,
    private val reminderDao: ReminderDao,
    private val doseLogDao: DoseLogDao,
    private val patientDao: PatientDao,
    private val wellnessLogDao: WellnessLogDao,
    private val json: Json,
) {
    private companion object {
        const val MIGRATION_PREFS = "dawa_native_migration"
        const val KEY_CAPACITOR_MIGRATED = "capacitor_v1_migrated"
        const val LEGACY_DB_NAME = "dawa_lens.db"
        const val CAPACITOR_PREFS_NAME = "CapacitorStorage"
    }

    suspend fun migrateIfNeeded() = withContext(Dispatchers.IO) {
        val migPrefs = context.getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
        if (migPrefs.getBoolean(KEY_CAPACITOR_MIGRATED, false)) return@withContext

        var migratedItems = 0

        // 1. Migrate `@capacitor/preferences` (`CapacitorStorage.xml`) if present
        runCatching {
            val capPrefsFile = File(context.applicationInfo.dataDir, "shared_prefs/$CAPACITOR_PREFS_NAME.xml")
            if (capPrefsFile.exists()) {
                val capPrefs = context.getSharedPreferences(CAPACITOR_PREFS_NAME, Context.MODE_PRIVATE)
                val all = capPrefs.all
                if (all.isNotEmpty()) {
                    val seenWelcome = (all["hasSeenWelcome"] as? String)?.trim('"')
                    if (seenWelcome == "true") {
                        prefs.setHasSeenWelcome(true)
                    }
                    val mode = (all["med_storage_mode"] as? String)?.trim('"')
                    if (mode == "cloud") {
                        prefs.setStorageMode(StorageMode.CLOUD)
                    } else if (mode == "local") {
                        prefs.setStorageMode(StorageMode.LOCAL)
                    }
                    val moodEnabled = (all["dawa_mood_theme_enabled"] as? String)?.trim('"')
                    if (moodEnabled == "false") {
                        prefs.setAdaptiveMoodEnabled(false)
                    }
                    val selectedPatient = (all["dawa_selected_patient_id"] as? String)?.trim('"')
                    if (!selectedPatient.isNullOrBlank() && selectedPatient != "null") {
                        prefs.setSelectedPatientId(selectedPatient)
                    }
                }
            }
        }.onFailure { DawaTelemetry.recordNonFatal("capacitor_prefs_migration", it) }

        // 2. Migrate legacy `NativeSqlitePlugin` database (`dawa_lens.db`) into encrypted SQLCipher
        val legacyDbFile = context.getDatabasePath(LEGACY_DB_NAME)
        var sqliteMigrationSucceeded = !legacyDbFile.exists()
        if (legacyDbFile.exists()) {
            runCatching {
                SQLiteDatabase.openDatabase(
                    legacyDbFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY,
                ).use { db ->
                    val meds = readLegacyMedicines(db)
                    if (meds.isNotEmpty()) {
                        medicineDao.upsertAll(meds.map { MedicineEntity.fromModel(it) })
                        migratedItems += meds.size
                    }

                    val rems = readLegacyReminders(db)
                    if (rems.isNotEmpty()) {
                        reminderDao.upsertAll(rems.map { ReminderEntity.fromModel(it, json) })
                        alarmManager.scheduleAllReminders(rems)
                        migratedItems += rems.size
                    }

                    val logs = readLegacyDoseLogs(db)
                    if (logs.isNotEmpty()) {
                        doseLogDao.upsertAll(logs.map { DoseLogEntity.fromModel(it) })
                        migratedItems += logs.size
                    }

                    val pats = readLegacyPatients(db)
                    if (pats.isNotEmpty()) {
                        patientDao.upsertAll(pats.map { PatientEntity.fromModel(it, json) })
                        migratedItems += pats.size
                    }

                    val wells = readLegacyWellness(db)
                    if (wells.isNotEmpty()) {
                        wellnessLogDao.upsertAll(wells.map { WellnessLogEntity.fromModel(it, json) })
                        migratedItems += wells.size
                    }

                    if (migratedItems > 0) {
                        prefs.setHasSeenWelcome(true)
                    }
                }

                // Securely remove unencrypted legacy SQLite files now that data lives in SQLCipher
                SQLiteDatabase.deleteDatabase(legacyDbFile)
                sqliteMigrationSucceeded = true
            }.onFailure { DawaTelemetry.recordNonFatal("capacitor_sqlite_migration", it) }
        }

        if (sqliteMigrationSucceeded) {
            migPrefs.edit().putBoolean(KEY_CAPACITOR_MIGRATED, true).apply()
        }
        if (migratedItems > 0) {
            DawaTelemetry.logBreadcrumb("Migrated $migratedItems Capacitor records to SQLCipher")
        }
    }

    private fun readLegacyMedicines(db: SQLiteDatabase): List<Medicine> = runCatching {
        val out = mutableListOf<Medicine>()
        db.rawQuery("SELECT * FROM medicines", null).use { c ->
            while (c.moveToNext()) {
                val qty = c.optDouble("current_quantity")
                out += Medicine(
                    id = c.optString("id") ?: continue,
                    name = c.optString("name") ?: continue,
                    genericName = c.optString("generic_name"),
                    dosage = c.optString("dosage").orEmpty(),
                    form = c.optString("form"),
                    totalQuantity = qty,
                    currentQuantity = qty,
                    dosagePerDose = c.optDouble("dosage_per_dose") ?: 1.0,
                    frequencyPerDay = c.optDouble("frequency_per_day"),
                    color = c.optString("color"),
                    icon = c.optString("icon"),
                    patientId = c.optString("patient_id"),
                    userId = c.optString("user_id") ?: "local",
                    addedAt = c.optString("added_at").orEmpty(),
                    updatedAt = c.optString("updated_at"),
                    isConflict = (c.optInt("is_conflict") ?: 0) != 0,
                    imageUrl = c.optString("image_url"),
                    notes = c.optString("notes"),
                )
            }
        }
        out
    }.getOrDefault(emptyList())

    private fun readLegacyReminders(db: SQLiteDatabase): List<Reminder> = runCatching {
        val out = mutableListOf<Reminder>()
        db.rawQuery("SELECT * FROM reminders", null).use { c ->
            while (c.moveToNext()) {
                val daysRaw = c.optString("repeat_days")
                val repeatDays = daysRaw?.let { raw ->
                    runCatching {
                        (json.parseToJsonElement(raw) as? JsonArray)
                            ?.mapNotNull { it.jsonPrimitive.intOrNull }
                    }.getOrNull()
                }
                out += Reminder(
                    id = c.optString("id") ?: continue,
                    medicineId = c.optString("medicine_id"),
                    medicineName = c.optString("medicine_name") ?: continue,
                    dose = c.optString("dose").orEmpty(),
                    time = c.optString("time") ?: "08:00",
                    repeatSchedule = c.optString("repeat_schedule") ?: "daily",
                    repeatDays = repeatDays,
                    notes = c.optString("notes"),
                    enabled = (c.optInt("enabled") ?: 1) != 0,
                    createdAt = c.optString("created_at").orEmpty(),
                    patientId = c.optString("patient_id"),
                    patientName = c.optString("patient_name"),
                    userId = "local",
                )
            }
        }
        out
    }.getOrDefault(emptyList())

    private fun readLegacyDoseLogs(db: SQLiteDatabase): List<DoseLog> = runCatching {
        val out = mutableListOf<DoseLog>()
        db.rawQuery("SELECT * FROM dose_logs", null).use { c ->
            while (c.moveToNext()) {
                out += DoseLog(
                    id = c.optString("id") ?: continue,
                    reminderId = c.optString("reminder_id").orEmpty(),
                    medicineName = c.optString("medicine_name") ?: continue,
                    dose = c.optString("dose").orEmpty(),
                    scheduledTime = c.optString("scheduled_time").orEmpty(),
                    actionTime = c.optString("action_time").orEmpty(),
                    action = c.optString("action") ?: "taken",
                    isSnoozed = (c.optInt("is_snoozed") ?: 0) != 0,
                    snoozeUntil = c.optString("snooze_until"),
                    patientId = c.optString("patient_id"),
                    userId = "local",
                )
            }
        }
        out
    }.getOrDefault(emptyList())

    private fun readLegacyPatients(db: SQLiteDatabase): List<Patient> = runCatching {
        val out = mutableListOf<Patient>()
        db.rawQuery("SELECT * FROM patients", null).use { c ->
            while (c.moveToNext()) {
                val condsRaw = c.optString("conditions")
                val conds = condsRaw?.let { raw ->
                    runCatching {
                        (json.parseToJsonElement(raw) as? JsonArray)
                            ?.mapNotNull { it.jsonPrimitive.content }
                    }.getOrNull()
                }
                out += Patient(
                    id = c.optString("id") ?: continue,
                    name = c.optString("name") ?: continue,
                    age = c.optInt("age"),
                    gender = c.optString("gender"),
                    weight = c.optDouble("weight"),
                    conditions = conds,
                    managedBy = c.optString("managed_by") ?: "local",
                    createdAt = c.optString("created_at").orEmpty(),
                )
            }
        }
        out
    }.getOrDefault(emptyList())

    private fun readLegacyWellness(db: SQLiteDatabase): List<WellnessLog> = runCatching {
        val out = mutableListOf<WellnessLog>()
        db.rawQuery("SELECT * FROM wellness_logs", null).use { c ->
            while (c.moveToNext()) {
                val rawData = c.optString("data")
                val dataObj = rawData?.let { runCatching { json.parseToJsonElement(it) as? JsonObject }.getOrNull() }
                val mood = (dataObj?.get("mood") as? kotlinx.serialization.json.JsonPrimitive)?.intOrNull
                val energy = (dataObj?.get("energy") as? kotlinx.serialization.json.JsonPrimitive)?.intOrNull
                val notes = (dataObj?.get("notes") as? kotlinx.serialization.json.JsonPrimitive)?.content
                out += WellnessLog(
                    id = c.optString("id") ?: continue,
                    type = c.optString("type") ?: "mood",
                    timestamp = c.optString("timestamp").orEmpty(),
                    mood = mood,
                    energy = energy,
                    notes = notes,
                    data = dataObj,
                    userId = c.optString("user_id") ?: "local",
                    patientId = c.optString("patient_id"),
                )
            }
        }
        out
    }.getOrDefault(emptyList())

    private fun Cursor.optString(col: String): String? {
        val idx = getColumnIndex(col)
        return if (idx >= 0 && !isNull(idx)) getString(idx) else null
    }

    private fun Cursor.optInt(col: String): Int? {
        val idx = getColumnIndex(col)
        return if (idx >= 0 && !isNull(idx)) getInt(idx) else null
    }

    private fun Cursor.optDouble(col: String): Double? {
        val idx = getColumnIndex(col)
        return if (idx >= 0 && !isNull(idx)) getDouble(idx) else null
    }
}
