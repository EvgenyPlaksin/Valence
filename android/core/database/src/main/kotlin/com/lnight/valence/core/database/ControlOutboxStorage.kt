package com.lnight.valence.core.database

import com.lnight.valence.core.model.ContactId

const val DELIVERY_RECEIPT_CONTROL_KIND = "delivery_receipt"
const val DELIVERY_RECEIPT_MAX_IDS = 100

enum class ControlOutboxState(
    val storageValue: Int,
) {
    READY(0),
    PAUSED_DELIVERY_KEY(1),
    PAUSED_IDENTITY_CHANGED(2),
}

data class ControlOutboxEnqueue(
    val controlId: String,
    val contactId: ContactId,
    val controlKind: String,
    val generation: Long,
    val payloadBlob: ImmutableBytes,
    val nextAttemptAtMillis: Long,
    val expiresAtMillis: Long,
)

data class DeliveryReceiptOutboxCandidate(
    val controlId: String,
    val payloadBlob: ImmutableBytes,
    val nextAttemptAtMillis: Long,
    val expiresAtMillis: Long,
)

data class ControlOutboxStorage(
    val controlId: String,
    val contactId: ContactId,
    val controlKind: String,
    val generation: Long,
    val payloadBlob: ImmutableBytes?,
    val envelopeBlob: ImmutableBytes?,
    val state: ControlOutboxState,
    val attemptCount: Int,
    val nextAttemptAtMillis: Long,
    val expiresAtMillis: Long,
    val lastErrorCode: Int?,
)

data class StoredControlOutboxItem(
    val control: ControlOutboxStorage,
)
