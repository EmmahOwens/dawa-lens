package com.dawainnovation.lens.core.data.db

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Database(
    entities = [
        MedicineEntity::class,
        ReminderEntity::class,
        DoseLogEntity::class,
        WellnessLogEntity::class,
        PatientEntity::class,
        ScheduleAuditLogEntity::class,
        OfflineOpEntity::class,
        UserProfileEntity::class,
        ChatMessageEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
abstract class DawaDatabase : RoomDatabase() {
    abstract fun medicineDao(): MedicineDao
    abstract fun reminderDao(): ReminderDao
    abstract fun doseLogDao(): DoseLogDao
    abstract fun wellnessLogDao(): WellnessLogDao
    abstract fun patientDao(): PatientDao
    abstract fun scheduleAuditLogDao(): ScheduleAuditLogDao
    abstract fun offlineOpDao(): OfflineOpDao
    abstract fun userProfileDao(): UserProfileDao
    abstract fun chatMessageDao(): ChatMessageDao

    companion object {
        const val DB_NAME = "dawa_lens_encrypted.db"
        private const val KEY_PREFS = "dawa_cipher_vault_v2"
        private const val KEY_ALIAS = "DawaLensSqlCipherWrapKey"
        private const val PREF_CIPHERTEXT = "wrapped_passphrase"
        private const val PREF_IV = "wrapped_iv"

        @Volatile
        private var INSTANCE: DawaDatabase? = null

        fun getInstance(context: Context): DawaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildEncryptedDatabase(context.applicationContext).also {
                    INSTANCE = it
                }
            }
        }

        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE medicines ADD COLUMN expiryDate TEXT")
                db.execSQL("ALTER TABLE medicines ADD COLUMN batchNumber TEXT")
            }
        }

        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE reminders ADD COLUMN startDate TEXT")
                db.execSQL("ALTER TABLE reminders ADD COLUMN endDate TEXT")
                db.execSQL("ALTER TABLE reminders ADD COLUMN intervalDays INTEGER")
                db.execSQL("ALTER TABLE reminders ADD COLUMN cycleOnDays INTEGER")
                db.execSQL("ALTER TABLE reminders ADD COLUMN cycleOffDays INTEGER")
                db.execSQL("ALTER TABLE reminders ADD COLUMN cycleStartDate TEXT")
                db.execSQL("ALTER TABLE reminders ADD COLUMN prnMaxDailyDoses INTEGER")
                db.execSQL("ALTER TABLE reminders ADD COLUMN prnMinIntervalHours REAL")
                db.execSQL("ALTER TABLE reminders ADD COLUMN mealTiming TEXT")
                db.execSQL("ALTER TABLE reminders ADD COLUMN customChimeId TEXT")
                db.execSQL("ALTER TABLE reminders ADD COLUMN snoozeMinutes INTEGER")
            }
        }

        val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `chat_messages` (
                        `id` TEXT NOT NULL,
                        `scopeKey` TEXT NOT NULL,
                        `role` TEXT NOT NULL,
                        `text` TEXT NOT NULL,
                        `source` TEXT,
                        `suggestionsJson` TEXT NOT NULL,
                        `actionJson` TEXT,
                        `timestampMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_chat_messages_scopeKey_timestampMs` ON `chat_messages` (`scopeKey`, `timestampMs`)"
                )
            }
        }

        private fun buildEncryptedDatabase(context: Context): DawaDatabase {
            System.loadLibrary("sqlcipher")
            val passphrase = getOrCreatePassphrase(context)
            // `clearPassphrase = true` zeroes raw key bytes in JVM heap immediately after open
            val factory = SupportOpenHelperFactory(passphrase, null, true)
            return Room.databaseBuilder(context, DawaDatabase::class.java, DB_NAME)
                .openHelperFactory(factory)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
        }

        private fun getOrCreateWrapKey(): SecretKey {
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return existing

            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGen.init(spec)
            return keyGen.generateKey()
        }

        class KeystoreDecryptionException(message: String, cause: Throwable? = null) :
            RuntimeException(message, cause)

        private fun getOrCreatePassphrase(context: Context): ByteArray {
            val prefs = context.getSharedPreferences(KEY_PREFS, Context.MODE_PRIVATE)
            val wrappedB64 = prefs.getString(PREF_CIPHERTEXT, null)
            val ivB64 = prefs.getString(PREF_IV, null)
            val key = getOrCreateWrapKey()

            if (wrappedB64 != null && ivB64 != null) {
                var lastError: Throwable? = null
                // Retry once on transient AndroidKeyStore daemon hiccups; NEVER overwrite an existing
                // wrapped passphrase, or the encrypted SQLCipher database becomes permanently unreadable.
                repeat(2) { attempt ->
                    val decoded = runCatching {
                        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                        cipher.init(
                            Cipher.DECRYPT_MODE,
                            key,
                            GCMParameterSpec(128, Base64.decode(ivB64, Base64.NO_WRAP)),
                        )
                        cipher.doFinal(Base64.decode(wrappedB64, Base64.NO_WRAP))
                    }
                    if (decoded.isSuccess) return decoded.getOrThrow()
                    lastError = decoded.exceptionOrNull()
                    if (attempt == 0) Thread.sleep(120L)
                }
                throw KeystoreDecryptionException(
                    "Unable to unwrap SQLCipher passphrase from AndroidKeyStore without risking data loss.",
                    lastError,
                )
            }

            val rawPassphrase = ByteArray(32).also { SecureRandom().nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val ciphertext = cipher.doFinal(rawPassphrase)
            prefs.edit()
                .putString(PREF_CIPHERTEXT, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
                .putString(PREF_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
                .commit()
            return rawPassphrase
        }
    }
}
