package com.lnight.valence.notifications

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotificationIntentTest {
    @Test
    fun notificationDestinationConsumesOnlyContactIdExtra() {
        val intent =
            Intent(AndroidLocalNotificationPoster.ACTION_OPEN_CONVERSATION)
                .putExtra(AndroidLocalNotificationPoster.EXTRA_CONVERSATION_CONTACT_ID, "contact-1")

        assertEquals("contact-1", consumeNotificationContactId(intent))
        assertNull(intent.getStringExtra(AndroidLocalNotificationPoster.EXTRA_CONVERSATION_CONTACT_ID))
    }

    @Test
    fun unrelatedIntentDoesNotNavigate() {
        val intent =
            Intent("unrelated")
                .putExtra(AndroidLocalNotificationPoster.EXTRA_CONVERSATION_CONTACT_ID, "contact-1")

        assertNull(consumeNotificationContactId(intent))
        assertEquals("contact-1", intent.getStringExtra(AndroidLocalNotificationPoster.EXTRA_CONVERSATION_CONTACT_ID))
    }
}
