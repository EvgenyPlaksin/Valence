package com.lnight.valence.core.database

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.MessageId

interface LocalOutboxStore {
    suspend fun dueItems(nowMillis: Long): List<StoredOutboxItem>

    suspend fun pauseForContact(contactId: ContactId): Int

    suspend fun resumeForContact(
        contactId: ContactId,
        nowMillis: Long,
    ): Int

    suspend fun scheduleRetry(
        messageId: MessageId,
        attemptCount: Int,
        nextAttemptAtMillis: Long,
        lastErrorCode: Int?,
    ): Boolean

    suspend fun failExpired(nowMillis: Long): Int
}
