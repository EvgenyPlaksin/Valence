package com.lnight.valence

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.lnight.valence.core.model.AttachmentTransferRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
internal class AttachmentDownloadWorker
    @AssistedInject
    constructor(
        @Assisted appContext: Context,
        @Assisted workerParameters: WorkerParameters,
        private val attachmentTransferRepository: AttachmentTransferRepository,
    ) : CoroutineWorker(appContext, workerParameters) {
        override suspend fun doWork(): Result =
            attachmentTransferRepository.downloadPending().fold(
                onSuccess = { Result.success() },
                onFailure = { Result.retry() },
            )
    }
