package com.lnight.valence.core.network.plaintext

import com.lnight.valence.core.model.AttachmentReference
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.DecodedPlaintext
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.Plaintext
import com.lnight.valence.core.model.PlaintextControl
import com.lnight.valence.protocol.plaintext.PlaintextPayload
import javax.inject.Inject
import com.lnight.valence.protocol.plaintext.AttachmentRef as ProtocolAttachmentRef
import com.lnight.valence.protocol.plaintext.DeliveryKeyRotationControl as ProtocolDeliveryKeyRotation
import com.lnight.valence.protocol.plaintext.DeliveryReceiptControl as ProtocolDeliveryReceipt
import com.lnight.valence.protocol.plaintext.PlaintextControl as ProtocolPlaintextControl
import com.lnight.valence.protocol.plaintext.SenderProfile as ProtocolSenderProfile

class PlaintextPayloadMapper
    @Inject
    constructor() {
        fun toPayload(plaintext: Plaintext): PlaintextPayload =
            PlaintextPayload(
                kind = plaintext.kind.toWireValue(),
                messageId = plaintext.messageId.value,
                sentAt = plaintext.sentAt,
                conversationId = plaintext.conversationId.value,
                body = plaintext.body,
                replyTo = plaintext.replyToId?.value,
                attachments =
                    plaintext.attachments.map { attachment ->
                        ProtocolAttachmentRef(
                            blobId = attachment.blobId,
                            key = attachment.key,
                            contentType = attachment.contentType,
                            sizeBytes = attachment.sizeBytes,
                            fileName = attachment.fileName,
                            digest = attachment.digest,
                            durationMs = attachment.durationMs,
                            waveform = attachment.waveform,
                        )
                    },
                senderProfile =
                    plaintext.senderProfile?.let { profile ->
                        ProtocolSenderProfile(
                            displayName = profile.displayName,
                            deliveryKey = profile.deliveryKey,
                            deliveryKeyGeneration = profile.deliveryKeyGeneration,
                        )
                    },
            )

        fun toControlPayload(
            control: PlaintextControl,
            messageId: MessageId,
            sentAtMillis: Long,
        ): PlaintextPayload =
            PlaintextPayload(
                kind = "control",
                messageId = messageId.value,
                sentAt = sentAtMillis,
                control =
                    when (control) {
                        is PlaintextControl.DeliveryKeyRotation -> {
                            ProtocolDeliveryKeyRotation(control.deliveryKey, control.generation)
                        }

                        is PlaintextControl.DeliveryReceipt -> {
                            ProtocolDeliveryReceipt(control.targetMessageIds.map(MessageId::value))
                        }
                    },
            )

        fun toDecodedPlaintext(payload: PlaintextPayload): DecodedPlaintext? =
            when {
                payload.kind == "control" -> {
                    payload.control?.toDomainControl()?.let { control ->
                        DecodedPlaintext.Control(
                            messageId = MessageId(payload.messageId),
                            sentAtMillis = payload.sentAt,
                            value = control,
                        )
                    }
                }

                else -> {
                    payload.kind.toDomainValue()?.let { kind ->
                        payload.conversationId?.let { conversationId ->
                            DecodedPlaintext.Message(
                                Plaintext(
                                    kind = kind,
                                    messageId = MessageId(payload.messageId),
                                    sentAt = payload.sentAt,
                                    conversationId = ConversationId(conversationId),
                                    body = payload.body,
                                    replyToId = payload.replyTo?.let(::MessageId),
                                    senderProfile =
                                        payload.senderProfile?.let { profile ->
                                            com.lnight.valence.core.model.SenderProfile(
                                                displayName = profile.displayName,
                                                deliveryKey = profile.deliveryKey,
                                                deliveryKeyGeneration = profile.deliveryKeyGeneration,
                                            )
                                        },
                                    attachments =
                                        payload.attachments.map { attachment ->
                                            AttachmentReference(
                                                blobId = attachment.blobId,
                                                key = attachment.key,
                                                contentType = attachment.contentType,
                                                sizeBytes = attachment.sizeBytes,
                                                fileName = attachment.fileName,
                                                digest = attachment.digest,
                                                durationMs = attachment.durationMs,
                                                waveform = attachment.waveform,
                                            )
                                        },
                                ),
                            )
                        }
                    }
                }
            }

        private fun ProtocolPlaintextControl.toDomainControl(): PlaintextControl? =
            when (this) {
                is ProtocolDeliveryKeyRotation -> {
                    PlaintextControl.DeliveryKeyRotation(
                        deliveryKey = deliveryKey,
                        generation = generation,
                    )
                }

                is ProtocolDeliveryReceipt -> {
                    PlaintextControl.DeliveryReceipt(messageIds.map(::MessageId))
                }
            }

        private fun MessageKind.toWireValue(): String =
            when (this) {
                MessageKind.Text -> "text"
                MessageKind.Attachment -> "attachment"
                MessageKind.System -> "system"
            }

        private fun String.toDomainValue(): MessageKind? =
            when (this) {
                "text" -> MessageKind.Text
                "attachment" -> MessageKind.Attachment
                "system" -> MessageKind.System
                else -> null
            }
    }
