package com.lnight.valence.core.database

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.MessageId

interface LocalOutboxStore {
    suspend fun dueItems(nowMillis: Long): List<StoredOutboxItem>

    suspend fun dueItem(
        messageId: MessageId,
        nowMillis: Long,
    ): StoredOutboxItem? = dueItems(nowMillis).firstOrNull { it.outbox.messageId == messageId }

    suspend fun nextAttemptAt(): Long? = null

    suspend fun pauseForContactAtRevision(
        contactId: ContactId,
        deliveryKeyRevision: Long,
    ): DeliveryKeyPauseResult = DeliveryKeyPauseResult.RevisionChanged

    suspend fun pauseForIdentityChange(contactId: ContactId): Int = 0

    suspend fun resumeAfterIdentityConfirmation(
        contactId: ContactId,
        nowMillis: Long,
    ): Int = 0

    suspend fun resumeDeliveryKeyPausedForContact(
        contactId: ContactId,
        nowMillis: Long,
    ): Int = 0

    suspend fun scheduleRetry(
        messageId: MessageId,
        attemptCount: Int,
        nextAttemptAtMillis: Long,
        lastErrorCode: Int?,
    ): Boolean

    suspend fun failExpired(nowMillis: Long): Int

    suspend fun failMessage(messageId: MessageId): Boolean = false
}

sealed interface DeliveryKeyPauseResult {
    data object Paused : DeliveryKeyPauseResult

    data object RevisionChanged : DeliveryKeyPauseResult
}
