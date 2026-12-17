package com.lnight.valence.core.database

import androidx.room.Embedded
import androidx.room.Relation

internal data class MessageWithAttachments(
    @Embedded val message: MessageEntity,
    @Relation(parentColumn = "message_id", entityColumn = "message_id")
    val attachments: List<MessageAttachmentEntity>,
)
