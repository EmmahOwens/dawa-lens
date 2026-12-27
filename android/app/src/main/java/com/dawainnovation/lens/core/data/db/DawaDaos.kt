package com.dawainnovation.lens.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MedicineDao {
    @Query("SELECT * FROM medicines ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<MedicineEntity>>

    @Query("SELECT * FROM medicines")
    suspend fun getAll(): List<MedicineEntity>

    @Query("SELECT * FROM medicines WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MedicineEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MedicineEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<MedicineEntity>)

    @Query("DELETE FROM medicines WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM medicines WHERE userId = :userId")
    suspend fun deleteByUserId(userId: String)

    @Query("DELETE FROM medicines")
    suspend fun deleteAll()
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders")
    suspend fun getAll(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ReminderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ReminderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ReminderEntity>)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM reminders WHERE userId = :userId")
    suspend fun deleteByUserId(userId: String)

    @Query("DELETE FROM reminders")
    suspend fun deleteAll()
}

@Dao
interface DoseLogDao {
    @Query("SELECT * FROM dose_logs ORDER BY actionTime DESC")
    fun observeAll(): Flow<List<DoseLogEntity>>

    @Query("SELECT * FROM dose_logs ORDER BY actionTime DESC")
    suspend fun getAll(): List<DoseLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DoseLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<DoseLogEntity>)

    @Query("DELETE FROM dose_logs WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM dose_logs WHERE userId = :userId")
    suspend fun deleteByUserId(userId: String)

    @Query("DELETE FROM dose_logs")
    suspend fun deleteAll()
}

@Dao
interface WellnessLogDao {
    @Query("SELECT * FROM wellness_logs ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<WellnessLogEntity>>

    @Query("SELECT * FROM wellness_logs ORDER BY timestamp DESC")
    suspend fun getAll(): List<WellnessLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WellnessLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<WellnessLogEntity>)

    @Query("DELETE FROM wellness_logs WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM wellness_logs WHERE patientId = :patientId")
    suspend fun deleteByPatientId(patientId: String)

    @Query("DELETE FROM wellness_logs WHERE userId = :userId")
    suspend fun deleteByUserId(userId: String)

    @Query("DELETE FROM wellness_logs")
    suspend fun deleteAll()
}

@Dao
interface PatientDao {
    @Query("SELECT * FROM patients ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<PatientEntity>>

    @Query("SELECT * FROM patients ORDER BY createdAt ASC")
    suspend fun getAll(): List<PatientEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PatientEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<PatientEntity>)

    @Query("DELETE FROM patients WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM patients WHERE managedBy = :managedBy")
    suspend fun deleteByManagedBy(managedBy: String)

    @Query("DELETE FROM patients")
    suspend fun deleteAll()
}

@Dao
interface ScheduleAuditLogDao {
    @Query("SELECT * FROM schedule_audit_logs ORDER BY actionTime DESC")
    fun observeAll(): Flow<List<ScheduleAuditLogEntity>>

    @Query("SELECT * FROM schedule_audit_logs ORDER BY actionTime DESC")
    suspend fun getAll(): List<ScheduleAuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ScheduleAuditLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ScheduleAuditLogEntity>)

    @Query("DELETE FROM schedule_audit_logs WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM schedule_audit_logs WHERE userId = :userId")
    suspend fun deleteByUserId(userId: String)

    @Query("DELETE FROM schedule_audit_logs")
    suspend fun deleteAll()
}

@Dao
interface OfflineOpDao {
    @Query("SELECT * FROM offline_ops ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<OfflineOpEntity>>

    @Query("SELECT * FROM offline_ops ORDER BY createdAt ASC")
    suspend fun getAll(): List<OfflineOpEntity>

    @Query("SELECT * FROM offline_ops WHERE collection = :collection AND docId = :docId ORDER BY createdAt ASC")
    suspend fun getByCollectionAndDocId(collection: String, docId: String): List<OfflineOpEntity>

    @Query("DELETE FROM offline_ops WHERE collection = :collection AND docId = :docId")
    suspend fun deleteByCollectionAndDocId(collection: String, docId: String)

    @Query("SELECT COUNT(*) FROM offline_ops")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: OfflineOpEntity)

    @Query("DELETE FROM offline_ops WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM offline_ops")
    suspend fun deleteAll()
}

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profile_cache WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile_cache WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: UserProfileEntity)

    @Query("DELETE FROM user_profile_cache")
    suspend fun deleteAll()
}

@Dao
interface ChatMessageDao {
    @Query("SELECT * FROM chat_messages WHERE scopeKey = :scopeKey ORDER BY timestampMs ASC")
    suspend fun getByScope(scopeKey: String): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ChatMessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ChatMessageEntity>)

    @Query("DELETE FROM chat_messages WHERE scopeKey = :scopeKey")
    suspend fun deleteByScope(scopeKey: String)

    @Query("DELETE FROM chat_messages")
    suspend fun deleteAll()
}
