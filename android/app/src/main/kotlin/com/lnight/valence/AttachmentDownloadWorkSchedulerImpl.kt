package com.lnight.valence

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.lnight.valence.core.model.repository.AttachmentDownloadWorkScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class AttachmentDownloadWorkSchedulerImpl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : AttachmentDownloadWorkScheduler {
        override fun scheduleNow() {
            val request =
                OneTimeWorkRequestBuilder<AttachmentDownloadWorker>()
                    .setConstraints(
                        Constraints
                            .Builder()
                            .setRequiredNetworkType(NetworkType.CONNECTED)
                            .build(),
                    ).build()
            WorkManager
                .getInstance(context)
                .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        private companion object {
            const val WORK_NAME = "valence-attachment-download"
        }
    }
