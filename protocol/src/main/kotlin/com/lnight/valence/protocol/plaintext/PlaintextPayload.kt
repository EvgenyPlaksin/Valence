package com.lnight.valence.protocol.plaintext

import com.lnight.valence.protocol.ProtocolVersion
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PlaintextPayload(
    val v: Int = ProtocolVersion.CURRENT,
    val kind: String,
    val messageId: String,
    val sentAt: Long,
    val conversationId: String? = null,
    val body: String? = null,
    val replyTo: String? = null,
    val attachments: List<AttachmentRef> = emptyList(),
    val control: PlaintextControl? = null,
    val senderProfile: SenderProfile? = null,
    val padding: String? = null,
)

@Serializable
data class SenderProfile(
    val displayName: String? = null,
    val deliveryKey: String? = null,
    val deliveryKeyGeneration: Long? = null,
)

@Serializable
sealed interface PlaintextControl

@Serializable
@SerialName("delivery_key_rotation")
data class DeliveryKeyRotationControl(
    val deliveryKey: String,
    val generation: Long,
) : PlaintextControl

@Serializable
@SerialName("delivery_receipt")
data class DeliveryReceiptControl(
    val messageIds: List<String>,
) : PlaintextControl

@Serializable
data class AttachmentRef(
    val blobId: String,
    val key: String,
    val contentType: String,
    val sizeBytes: Long,
    val fileName: String? = null,
    val digest: String? = null,
    val durationMs: Long? = null,
    val waveform: List<Int>? = null,
)
