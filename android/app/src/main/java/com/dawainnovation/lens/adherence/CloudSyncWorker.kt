package com.dawainnovation.lens.adherence

import android.content.Context
import android.os.Build
import android.os.UserManager
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dawainnovation.lens.core.data.repository.DawaRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

@HiltWorker
class CloudSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val repository: DawaRepository,
) : CoroutineWorker(appContext, params) {

    companion object {
        private const val WORK_NAME_NOW = "dawa_cloud_sync_now"
        private const val WORK_NAME_PERIODIC = "dawa_cloud_sync_periodic"

        fun enqueueOnReconnect(context: Context) {
            runCatching {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val request = OneTimeWorkRequestBuilder<CloudSyncWorker>()
                    .setConstraints(constraints)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                    .build()
                WorkManager.getInstance(context).enqueueUniqueWork(
                    WORK_NAME_NOW,
                    ExistingWorkPolicy.REPLACE,
                    request,
                )
            }
        }

        fun enqueuePeriodic(context: Context) {
            runCatching {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val request = PeriodicWorkRequestBuilder<CloudSyncWorker>(30, TimeUnit.MINUTES)
                    .setConstraints(constraints)
                    .build()
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    WORK_NAME_PERIODIC,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request,
                )
            }
        }
    }

    override suspend fun doWork(): Result {
        val um = applicationContext.getSystemService(Context.USER_SERVICE) as? UserManager
        val unlocked = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) um?.isUserUnlocked ?: true else true
        if (!unlocked) return Result.retry()

        if (repository.activeCloudUid() == null) return Result.success()

        repository.syncLocalToCloud()
        repository.flushOfflineQueue()
        repository.pullFreshCloudSnapshot()

        return if (repository.hasPendingOfflineOps()) Result.retry() else Result.success()
    }
}
