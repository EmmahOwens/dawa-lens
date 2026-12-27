package com.dawainnovation.lens.core.di

import android.content.Context
import com.dawainnovation.lens.BuildConfig
import com.dawainnovation.lens.core.data.db.ChatMessageDao
import com.dawainnovation.lens.core.data.db.DawaDatabase
import com.dawainnovation.lens.core.data.db.DoseLogDao
import com.dawainnovation.lens.core.data.db.MedicineDao
import com.dawainnovation.lens.core.data.db.OfflineOpDao
import com.dawainnovation.lens.core.data.db.PatientDao
import com.dawainnovation.lens.core.data.db.ReminderDao
import com.dawainnovation.lens.core.data.db.ScheduleAuditLogDao
import com.dawainnovation.lens.core.data.db.UserProfileDao
import com.dawainnovation.lens.core.data.db.WellnessLogDao
import com.dawainnovation.lens.core.network.DawaApiService
import com.dawainnovation.lens.core.network.FirebaseAuthInterceptor
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.firestore
import com.google.firebase.firestore.firestoreSettings
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        explicitNulls = false
    }

    @Provides
    @Singleton
    fun provideFirebaseAuth(): FirebaseAuth = Firebase.auth

    @Provides
    @Singleton
    fun provideFirebaseFirestore(): FirebaseFirestore {
        return Firebase.firestore.apply {
            runCatching {
                firestoreSettings = firestoreSettings {
                    setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                }
            }
        }
    }

    @Provides
    @Singleton
    fun provideDawaDatabase(@ApplicationContext context: Context): DawaDatabase =
        DawaDatabase.getInstance(context)

    @Provides fun provideMedicineDao(db: DawaDatabase): MedicineDao = db.medicineDao()
    @Provides fun provideReminderDao(db: DawaDatabase): ReminderDao = db.reminderDao()
    @Provides fun provideDoseLogDao(db: DawaDatabase): DoseLogDao = db.doseLogDao()
    @Provides fun provideWellnessLogDao(db: DawaDatabase): WellnessLogDao = db.wellnessLogDao()
    @Provides fun providePatientDao(db: DawaDatabase): PatientDao = db.patientDao()
    @Provides fun provideScheduleAuditDao(db: DawaDatabase): ScheduleAuditLogDao = db.scheduleAuditLogDao()
    @Provides fun provideOfflineOpDao(db: DawaDatabase): OfflineOpDao = db.offlineOpDao()
    @Provides fun provideUserProfileDao(db: DawaDatabase): UserProfileDao = db.userProfileDao()
    @Provides fun provideChatMessageDao(db: DawaDatabase): ChatMessageDao = db.chatMessageDao()

    @Provides
    @Singleton
    fun provideOkHttpClient(authInterceptor: FirebaseAuthInterceptor): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)

        if (BuildConfig.DEBUG) {
            builder.addInterceptor(
                HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC }
            )
        }
        return builder.build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient, json: Json): Retrofit {
        val base = BuildConfig.API_BASE_URL.trimEnd('/') + "/"
        return Retrofit.Builder()
            .baseUrl(base)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
    }

    @Provides
    @Singleton
    fun provideDawaApiService(retrofit: Retrofit): DawaApiService =
        retrofit.create(DawaApiService::class.java)
}
