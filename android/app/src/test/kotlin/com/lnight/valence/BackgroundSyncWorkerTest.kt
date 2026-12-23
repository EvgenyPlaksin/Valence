package com.lnight.valence

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class BackgroundSyncWorkerTest {
    @Test
    fun expeditedWorkerProvidesPrivateForegroundNotification() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val foregroundInfo = backgroundSyncForegroundInfo(context)

        assertTrue(foregroundInfo.notificationId > 0)
        assertEquals(
            context.getString(R.string.notification_background_sync_title),
            foregroundInfo.notification.extras.getCharSequence(Notification.EXTRA_TITLE),
        )
        assertEquals(Notification.VISIBILITY_PRIVATE, foregroundInfo.notification.visibility)
        assertTrue(foregroundInfo.notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertNotNull(notificationManager.getNotificationChannel("background-sync"))
    }
}
