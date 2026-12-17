package com.lnight.valence.core.model

data class Plaintext(
    val kind: MessageKind,
    val messageId: MessageId,
    val sentAt: Long,
    val conversationId: ConversationId,
    val body: String?,
    val replyToId: MessageId?,
    val senderProfile: SenderProfile? = null,
    val attachments: List<AttachmentReference> = emptyList(),
)

data class AttachmentReference(
    val blobId: String,
    val key: String,
    val contentType: String,
    val sizeBytes: Long,
    val fileName: String? = null,
    val digest: String? = null,
    val durationMs: Long? = null,
    val waveform: List<Int>? = null,
)
