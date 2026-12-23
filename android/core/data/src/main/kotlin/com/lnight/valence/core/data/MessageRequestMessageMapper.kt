package com.lnight.valence.core.data

import com.lnight.valence.core.database.MessageRequestStorage
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.DecodedPlaintext
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageDirection
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.MessageStatus
import com.lnight.valence.core.model.Plaintext
import com.lnight.valence.core.model.PlaintextCodec
import com.lnight.valence.core.model.PlaintextCodecFailure
import com.lnight.valence.core.model.PlaintextCodecResult
import javax.inject.Inject

internal class MessageRequestMessageMapper
    @Inject
    constructor(
        private val plaintextCodec: PlaintextCodec,
    ) {
        fun toDomain(
            request: MessageRequestStorage,
            conversationId: ConversationId,
        ): PlaintextCodecResult<Message> {
            val payload = request.plaintextPayload.copyBytes()
            val decoded =
                try {
                    plaintextCodec.decode(payload)
                } finally {
                    payload.fill(0)
                }
            return when (decoded) {
                is PlaintextCodecResult.Failure -> {
                    decoded
                }

                is PlaintextCodecResult.Success -> {
                    (decoded.value as? DecodedPlaintext.Message)
                        ?.plaintext
                        ?.let { plaintext -> toAcceptedMessage(request, conversationId, plaintext) }
                        ?: PlaintextCodecResult.Failure(PlaintextCodecFailure.InvalidPayload)
                }
            }
        }

        private fun toAcceptedMessage(
            request: MessageRequestStorage,
            conversationId: ConversationId,
            plaintext: Plaintext,
        ): PlaintextCodecResult<Message> {
            val kind = MessageKind.entries.getOrNull(request.kind)
            return kind
                ?.takeIf { matchesStoredMessage(request, plaintext, it) }
                ?.let { acceptedKind ->
                    PlaintextCodecResult.Success(
                        Message(
                            id = MessageId(request.messageId),
                            conversationId = conversationId,
                            direction = MessageDirection.Inbound,
                            status = MessageStatus.Delivered,
                            kind = acceptedKind,
                            body = request.body,
                            replyToId = request.replyToId?.let(::MessageId),
                            sentAtMillis = request.sentAtMillis,
                            serverSeq = request.serverSeq,
                            serverTsMillis = request.serverTsMillis,
                            receivedAtMillis = request.receivedAtMillis,
                            createdAtMillis = request.receivedAtMillis,
                            attachments = plaintext.attachments,
                        ),
                    )
                } ?: PlaintextCodecResult.Failure(PlaintextCodecFailure.InvalidPayload)
        }

        private fun matchesStoredMessage(
            request: MessageRequestStorage,
            plaintext: Plaintext,
            kind: MessageKind,
        ): Boolean =
            listOf(
                plaintext.messageId.value == request.messageId,
                plaintext.kind == kind,
                plaintext.sentAt == request.sentAtMillis,
                plaintext.replyToId?.value == request.replyToId,
                plaintext.body == request.body,
            ).all { it }
    }
