package com.lnight.valence

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import com.lnight.valence.core.model.repository.BackgroundSyncResult
import com.lnight.valence.core.model.repository.InboundConnectionController
import com.lnight.valence.core.model.repository.OutboundDrainCoordinator
import com.lnight.valence.features.auth.api.AuthSessionObserver
import com.lnight.valence.features.auth.api.AuthState
import com.lnight.valence.notifications.LocalNotificationCoordinator
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import javax.inject.Inject

@HiltWorker
internal class BackgroundSyncWorker
    @AssistedInject
    constructor(
        @Assisted appContext: Context,
        @Assisted workerParameters: WorkerParameters,
        private val execution: BackgroundSyncExecution,
    ) : CoroutineWorker(appContext, workerParameters) {
        override suspend fun doWork(): Result = execution.run()
    }

internal class BackgroundSyncExecution
    @Inject
    constructor(
        private val authSessionObserver: AuthSessionObserver,
        private val inboundConnectionController: InboundConnectionController,
        private val outboundDrainCoordinator: OutboundDrainCoordinator,
        private val localNotificationCoordinator: LocalNotificationCoordinator,
    ) {
        suspend fun run(): ListenableWorker.Result =
            when (authSessionObserver.state.value) {
                AuthState.Loading -> ListenableWorker.Result.retry()

                AuthState.SignedOut,
                AuthState.RegistrationPending,
                -> ListenableWorker.Result.success()

                is AuthState.SignedIn -> runAuthenticatedSync()
            }

        private suspend fun runAuthenticatedSync(): ListenableWorker.Result =
            when (
                inboundConnectionController.runBackgroundSync {
                    outboundDrainCoordinator.drainDue()
                    localNotificationCoordinator.drainNow()
                }
            ) {
                BackgroundSyncResult.Completed -> ListenableWorker.Result.success()
                BackgroundSyncResult.TimedOut -> ListenableWorker.Result.retry()
            }
    }
