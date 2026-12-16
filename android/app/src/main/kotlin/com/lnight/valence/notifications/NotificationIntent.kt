package com.lnight.valence.notifications

import android.content.Intent

internal fun consumeNotificationContactId(intent: Intent?): String? {
    if (intent?.action != AndroidLocalNotificationPoster.ACTION_OPEN_CONVERSATION) return null
    val contactId =
        intent
            .getStringExtra(AndroidLocalNotificationPoster.EXTRA_CONVERSATION_CONTACT_ID)
            ?.takeIf(String::isNotBlank)
    intent.removeExtra(AndroidLocalNotificationPoster.EXTRA_CONVERSATION_CONTACT_ID)
    return contactId
}
