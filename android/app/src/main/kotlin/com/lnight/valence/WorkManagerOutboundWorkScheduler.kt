package com.lnight.valence

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.model.repository.OutboundWorkScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class WorkManagerOutboundWorkScheduler
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val clock: Clock,
    ) : OutboundWorkScheduler {
        override fun scheduleNow() {
            enqueue(0, IMMEDIATE_WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE)
        }

        override fun scheduleAt(epochMillis: Long) {
            val delayMillis = (epochMillis - clock.nowMillis()).coerceAtLeast(0)
            if (delayMillis == 0L) {
                scheduleNow()
            } else {
                enqueue(delayMillis, SCHEDULED_WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE)
            }
        }

        private fun enqueue(
            delayMillis: Long,
            workName: String,
            policy: ExistingWorkPolicy,
        ) {
            val request =
                OneTimeWorkRequestBuilder<OutboundDrainWorker>()
                    .setConstraints(
                        Constraints
                            .Builder()
                            .setRequiredNetworkType(NetworkType.CONNECTED)
                            .build(),
                    ).setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                    .build()
            WorkManager
                .getInstance(context)
                .enqueueUniqueWork(workName, policy, request)
        }

        private companion object {
            const val IMMEDIATE_WORK_NAME = "valence-outbound-drain-now"
            const val SCHEDULED_WORK_NAME = "valence-outbound-drain-scheduled"
        }
    }
