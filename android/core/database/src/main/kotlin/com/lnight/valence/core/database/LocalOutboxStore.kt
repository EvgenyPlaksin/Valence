package com.lnight.valence.core.database

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.MessageId

@Suppress("TooManyFunctions")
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

    suspend fun dueControlItems(nowMillis: Long): List<StoredControlOutboxItem> = emptyList()

    suspend fun dueControlItem(
        controlId: String,
        nowMillis: Long,
    ): StoredControlOutboxItem? = dueControlItems(nowMillis).firstOrNull { it.control.controlId == controlId }

    suspend fun sealControlOutbound(
        controlId: String,
        session: SignalSessionStorage,
        envelope: ImmutableBytes,
    ): MessageMutationResult = MessageMutationResult.MissingOutbox

    suspend fun sealControlBatchOutbound(
        controlIds: List<String>,
        session: SignalSessionStorage,
        envelope: ImmutableBytes,
    ): MessageMutationResult =
        if (controlIds.size == 1) {
            sealControlOutbound(controlIds.single(), session, envelope)
        } else {
            MessageMutationResult.MissingOutbox
        }

    suspend fun completeControl(controlId: String): Boolean = false

    suspend fun pausedRotationControls(
        contactId: ContactId,
        nowMillis: Long,
    ): List<StoredControlOutboxItem> = emptyList()

    suspend fun nextControlAttemptAt(): Long? = null

    suspend fun scheduleControlRetry(
        controlId: String,
        attemptCount: Int,
        nextAttemptAtMillis: Long,
        lastErrorCode: Int?,
    ): Boolean = false

    suspend fun pauseControlForContactAtRevision(
        contactId: ContactId,
        deliveryKeyRevision: Long,
    ): DeliveryKeyPauseResult = DeliveryKeyPauseResult.RevisionChanged

    suspend fun pauseControlsForIdentityChange(contactId: ContactId): Int = 0

    suspend fun resumeControlDeliveryKeyPausedForContact(
        contactId: ContactId,
        nowMillis: Long,
    ): Int = 0

    suspend fun failExpiredControls(nowMillis: Long): Int = 0

    suspend fun deleteControlsForContact(contactId: ContactId): Int = 0
}

sealed interface DeliveryKeyPauseResult {
    data object Paused : DeliveryKeyPauseResult

    data object RevisionChanged : DeliveryKeyPauseResult
}
