package com.dawainnovation.lens.core.ota

import android.content.Context
import android.os.Build
import android.os.UserManager
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

@HiltWorker
class OtaSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val otaSyncManager: OtaSyncManager,
) : CoroutineWorker(appContext, params) {

    companion object {
        private const val WORK_NAME_PERIODIC = "dawa_ota_sync_periodic"
        private const val WORK_NAME_NOW = "dawa_ota_sync_now"
        private const val KEY_FORCE = "force"
        private const val KEY_ALLOW_METERED_MODELS = "allow_metered_models"

        fun enqueuePeriodic(context: Context) {
            runCatching {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val request = PeriodicWorkRequestBuilder<OtaSyncWorker>(12, TimeUnit.HOURS)
                    .setConstraints(constraints)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                    .build()
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    WORK_NAME_PERIODIC,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request,
                )
            }
        }

        fun enqueueImmediate(
            context: Context,
            force: Boolean = false,
            allowMeteredForModels: Boolean = false,
        ) {
            runCatching {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val input = Data.Builder()
                    .putBoolean(KEY_FORCE, force)
                    .putBoolean(KEY_ALLOW_METERED_MODELS, allowMeteredForModels)
                    .build()
                val request = OneTimeWorkRequestBuilder<OtaSyncWorker>()
                    .setConstraints(constraints)
                    .setInputData(input)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                    .build()
                WorkManager.getInstance(context).enqueueUniqueWork(
                    WORK_NAME_NOW,
                    ExistingWorkPolicy.KEEP,
                    request,
                )
            }
        }
    }

    override suspend fun doWork(): Result {
        val um = applicationContext.getSystemService(Context.USER_SERVICE) as? UserManager
        val unlocked = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) um?.isUserUnlocked ?: true else true
        if (!unlocked) return Result.retry()

        val force = inputData.getBoolean(KEY_FORCE, false)
        val allowMetered = inputData.getBoolean(KEY_ALLOW_METERED_MODELS, false)

        return when (otaSyncManager.syncNow(force = force, allowMeteredForModels = allowMetered)) {
            is OtaSyncResult.Error -> if (runAttemptCount < 2) Result.retry() else Result.success()
            else -> Result.success()
        }
    }
}
