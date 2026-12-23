package com.lnight.valence

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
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

        override suspend fun getForegroundInfo(): ForegroundInfo = backgroundSyncForegroundInfo(applicationContext)
    }

internal fun backgroundSyncForegroundInfo(context: Context): ForegroundInfo {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel =
            NotificationChannel(
                BACKGROUND_SYNC_CHANNEL_ID,
                context.getString(R.string.notification_background_sync_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.notification_background_sync_channel_description)
            }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
    val openApp =
        PendingIntent.getActivity(
            context,
            BACKGROUND_SYNC_NOTIFICATION_ID,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    val notification =
        NotificationCompat
            .Builder(context, BACKGROUND_SYNC_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(R.string.notification_background_sync_title))
            .setContentText(context.getString(R.string.notification_background_sync_content))
            .setContentIntent(openApp)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ForegroundInfo(
            BACKGROUND_SYNC_NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
    } else {
        ForegroundInfo(BACKGROUND_SYNC_NOTIFICATION_ID, notification)
    }
}

private const val BACKGROUND_SYNC_CHANNEL_ID = "background-sync"
private const val BACKGROUND_SYNC_NOTIFICATION_ID = 2402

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
