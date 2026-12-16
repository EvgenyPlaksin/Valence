package com.lnight.valence.notifications

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import com.lnight.valence.R
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.NotificationCandidate
import com.lnight.valence.core.model.NotificationContentMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class AndroidLocalNotificationPosterTest {
    @Test
    fun fullContentNotificationUsesSenderAndMessageButPublicVersionIsGeneric() {
        val context = RuntimeEnvironment.getApplication()
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancelAll()
        val poster = AndroidLocalNotificationPoster(context)
        poster.createChannel()
        poster.post(listOf(candidate()), NotificationContentMode.FULL_CONTENT)

        val notification = shadowOf(manager).allNotifications.single()

        assertEquals("Maya", notification.extras.getCharSequence(Notification.EXTRA_TITLE))
        assertEquals("Private text", notification.extras.getCharSequence(Notification.EXTRA_TEXT))
        assertEquals(
            context.getString(R.string.notification_generic_title),
            notification.publicVersion.extras.getCharSequence(Notification.EXTRA_TITLE),
        )
        assertEquals(
            context.getString(R.string.notification_generic_title),
            notification.publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT),
        )
    }

    @Test
    fun hiddenNotificationContainsNoSenderOrMessage() {
        val context = RuntimeEnvironment.getApplication()
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancelAll()
        val poster = AndroidLocalNotificationPoster(context)
        poster.createChannel()
        poster.post(listOf(candidate()), NotificationContentMode.HIDDEN_CONTENT)

        val notification = shadowOf(manager).allNotifications.single()

        assertEquals(
            context.getString(R.string.notification_generic_title),
            notification.extras.getCharSequence(Notification.EXTRA_TITLE),
        )
        assertNull(notification.extras.getCharSequence(Notification.EXTRA_TEXT))
        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
    }

    private fun candidate() =
        NotificationCandidate(
            messageId = MessageId("message-1"),
            conversationId = ConversationId("conversation-1"),
            contactId = ContactId("contact-1"),
            senderName = "Maya",
            senderMailboxId = "mbx_maya",
            kind = MessageKind.Text,
            body = "Private text",
            sentAtMillis = 100L,
            unreadCount = 1,
            mutedUntilMillis = null,
        )
}
