package com.lnight.valence.core.data

import com.lnight.valence.core.database.ImmutableBytes
import com.lnight.valence.core.database.MessageRequestStorage
import com.lnight.valence.core.model.AttachmentReference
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
import com.lnight.valence.core.model.PlaintextControl
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class MessageRequestMessageMapperTest {
    @Test
    fun mapsStoredAttachmentReferencesIntoAcceptedMessageAndClearsPayloadCopy() {
        val attachment =
            AttachmentReference(
                blobId = "blob-1",
                key = "test-key",
                contentType = "application/pdf",
                sizeBytes = 123,
                fileName = "document.pdf",
            )
        val plaintext = plaintext(attachments = listOf(attachment))
        val codec = FixedPlaintextCodec(PlaintextCodecResult.Success(DecodedPlaintext.Message(plaintext)))
        val payload = byteArrayOf(1, 2, 3)

        val result =
            MessageRequestMessageMapper(codec)
                .toDomain(request(plaintext, payload), ConversationId("accepted-conversation"))

        assertEquals(
            PlaintextCodecResult.Success(
                Message(
                    id = MessageId(MESSAGE_ID),
                    conversationId = ConversationId("accepted-conversation"),
                    direction = MessageDirection.Inbound,
                    status = MessageStatus.Delivered,
                    kind = MessageKind.Attachment,
                    body = "caption",
                    replyToId = null,
                    sentAtMillis = SENT_AT_MILLIS,
                    serverSeq = SERVER_SEQ,
                    serverTsMillis = SERVER_TS_MILLIS,
                    receivedAtMillis = RECEIVED_AT_MILLIS,
                    createdAtMillis = RECEIVED_AT_MILLIS,
                    attachments = listOf(attachment),
                ),
            ),
            result,
        )
        assertArrayEquals(byteArrayOf(0, 0, 0), requireNotNull(codec.decodedPayload))
    }

    @Test
    fun rejectsStoredRequestWhenDecodedMessageMetadataConflicts() {
        val plaintext = plaintext().copy(body = "different caption")
        val codec = FixedPlaintextCodec(PlaintextCodecResult.Success(DecodedPlaintext.Message(plaintext)))

        val result =
            MessageRequestMessageMapper(codec)
                .toDomain(request(plaintext(body = "caption")), ConversationId("accepted-conversation"))

        assertEquals(
            PlaintextCodecResult.Failure(PlaintextCodecFailure.InvalidPayload),
            result,
        )
    }

    private fun plaintext(
        body: String? = "caption",
        attachments: List<AttachmentReference> = emptyList(),
    ) = Plaintext(
        kind = MessageKind.Attachment,
        messageId = MessageId(MESSAGE_ID),
        sentAt = SENT_AT_MILLIS,
        conversationId = ConversationId("sender-conversation"),
        body = body,
        replyToId = null,
        attachments = attachments,
    )

    private fun request(
        plaintext: Plaintext,
        payload: ByteArray = byteArrayOf(1),
    ) = MessageRequestStorage(
        requestId = "request-1",
        senderMailboxId = "mailbox-1",
        serverSeq = SERVER_SEQ,
        serverTsMillis = SERVER_TS_MILLIS,
        envelope = ImmutableBytes(byteArrayOf(4)),
        plaintextPayload = ImmutableBytes(payload),
        messageId = MESSAGE_ID,
        kind = plaintext.kind.ordinal,
        sentAtMillis = SENT_AT_MILLIS,
        replyToId = plaintext.replyToId?.value,
        body = plaintext.body,
        displayName = "Riley",
        deliveryKey = null,
        deliveryKeyGeneration = null,
        receivedAtMillis = RECEIVED_AT_MILLIS,
        expiresAtMillis = RECEIVED_AT_MILLIS + 30_000,
    )

    private class FixedPlaintextCodec(
        private val result: PlaintextCodecResult<DecodedPlaintext>,
    ) : PlaintextCodec {
        var decodedPayload: ByteArray? = null
            private set

        override fun encode(plaintext: Plaintext): PlaintextCodecResult<ByteArray> =
            PlaintextCodecResult.Failure(PlaintextCodecFailure.InvalidPayload)

        override fun encodeControl(
            control: PlaintextControl,
            messageId: MessageId,
            sentAtMillis: Long,
        ): PlaintextCodecResult<ByteArray> = PlaintextCodecResult.Failure(PlaintextCodecFailure.InvalidPayload)

        override fun decode(bytes: ByteArray): PlaintextCodecResult<DecodedPlaintext> {
            decodedPayload = bytes
            return result
        }
    }

    private companion object {
        const val MESSAGE_ID = "message-1"
        const val SERVER_SEQ = 10L
        const val SERVER_TS_MILLIS = 2_500L
        const val SENT_AT_MILLIS = 2_000L
        const val RECEIVED_AT_MILLIS = 2_100L
    }
}
