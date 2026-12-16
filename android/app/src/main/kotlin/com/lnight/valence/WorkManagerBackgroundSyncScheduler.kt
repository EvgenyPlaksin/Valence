package com.lnight.valence

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class WorkManagerBackgroundSyncScheduler
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        fun schedulePeriodic() {
            val request =
                PeriodicWorkRequestBuilder<BackgroundSyncWorker>(SYNC_INTERVAL_MINUTES, TimeUnit.MINUTES)
                    .setConstraints(networkConstraints())
                    .build()
            WorkManager
                .getInstance(context)
                .enqueueUniquePeriodicWork(PERIODIC_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun scheduleNetworkRecoveryPull() {
            val request =
                OneTimeWorkRequestBuilder<BackgroundSyncWorker>()
                    .setConstraints(networkConstraints())
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .build()
            WorkManager
                .getInstance(context)
                .enqueueUniqueWork(RECOVERY_WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }

        private fun networkConstraints() =
            Constraints
                .Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

        private companion object {
            const val SYNC_INTERVAL_MINUTES = 15L
            const val PERIODIC_WORK_NAME = "valence-background-sync-periodic"
            const val RECOVERY_WORK_NAME = "valence-background-sync-network-recovery"
        }
    }
