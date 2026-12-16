package com.lnight.valence

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.lnight.valence.core.model.repository.InboundConnectionController
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
internal class RemoteMessagingService : Service() {
    @Inject
    lateinit var inboundConnectionController: InboundConnectionController

    override fun onCreate() {
        super.onCreate()
        createStatusChannel()
        val notification = statusNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        inboundConnectionController.setPersistentLease(true)
        return START_STICKY
    }

    override fun onDestroy() {
        inboundConnectionController.setPersistentLease(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createStatusChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_remote_messaging_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_remote_messaging_channel_description)
            }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun statusNotification(): Notification {
        val openApp =
            PendingIntent.getActivity(
                this,
                OPEN_APP_REQUEST_CODE,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        return NotificationCompat
            .Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(getString(R.string.notification_remote_messaging_status_title))
            .setContentText(getString(R.string.notification_remote_messaging_status_content))
            .setContentIntent(openApp)
            .setTicker(getString(R.string.notification_remote_messaging_status_accessibility))
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
    }

    private companion object {
        const val CHANNEL_ID = "remote-messaging-status"
        const val NOTIFICATION_ID = 2401
        const val OPEN_APP_REQUEST_CODE = 2401
    }
}
