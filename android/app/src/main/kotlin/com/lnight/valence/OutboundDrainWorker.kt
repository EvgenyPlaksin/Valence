package com.lnight.valence

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.lnight.valence.core.model.repository.OutboundDrainCoordinator
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
internal class OutboundDrainWorker
    @AssistedInject
    constructor(
        @Assisted appContext: Context,
        @Assisted workerParameters: WorkerParameters,
        private val coordinator: OutboundDrainCoordinator,
    ) : CoroutineWorker(appContext, workerParameters) {
        override suspend fun doWork(): Result {
            coordinator.drainDue()
            return Result.success()
        }
    }
