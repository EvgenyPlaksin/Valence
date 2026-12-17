package com.lnight.valence.core.network.plaintext

import com.lnight.valence.core.model.AttachmentReference
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.DecodedPlaintext
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.Plaintext
import com.lnight.valence.core.model.PlaintextControl
import com.lnight.valence.core.model.SenderProfile
import com.lnight.valence.protocol.plaintext.AttachmentRef
import com.lnight.valence.protocol.plaintext.DeliveryReceiptControl
import com.lnight.valence.protocol.plaintext.PlaintextPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaintextPayloadMapperTest {
    private val mapper = PlaintextPayloadMapper()

    @Test
    fun `maps domain fields to protocol payload`() {
        val plaintext =
            Plaintext(
                kind = MessageKind.Text,
                messageId = MessageId("message-1"),
                sentAt = 1_760_000_000_000L,
                conversationId = ConversationId("conversation-1"),
                body = "hello",
                replyToId = MessageId("message-0"),
            )

        assertEquals(
            PlaintextPayload(
                kind = "text",
                messageId = "message-1",
                sentAt = 1_760_000_000_000L,
                conversationId = "conversation-1",
                body = "hello",
                replyTo = "message-0",
            ),
            mapper.toPayload(plaintext),
        )
    }

    @Test
    fun `maps sender profile into and out of message payloads`() {
        val profile =
            SenderProfile(
                displayName = "Riley",
                deliveryKey = "AAAAAAAAAAAAAAAAAAAAAA",
                deliveryKeyGeneration = 3,
            )
        val plaintext =
            Plaintext(
                kind = MessageKind.Text,
                messageId = MessageId("message-profile"),
                sentAt = 1_760_000_000_000L,
                conversationId = ConversationId("conversation-profile"),
                body = "hello",
                replyToId = null,
                senderProfile = profile,
            )

        assertEquals(
            profile,
            mapper.toDecodedPlaintext(mapper.toPayload(plaintext))?.let {
                (it as DecodedPlaintext.Message).plaintext.senderProfile
            },
        )
    }

    @Test
    fun `maps all attachment metadata fields into and out of message payloads`() {
        val attachment =
            AttachmentReference(
                blobId = "A".repeat(43),
                key = "encrypted-key-material",
                contentType = "audio/ogg",
                sizeBytes = 1_024,
                fileName = "memo.ogg",
                digest = "A".repeat(43),
                durationMs = 12_500,
                waveform = listOf(0, 40, 100, 25),
            )
        val plaintext =
            Plaintext(
                kind = MessageKind.Attachment,
                messageId = MessageId("message-attachment"),
                sentAt = 1_760_000_000_000L,
                conversationId = ConversationId("conversation-attachment"),
                body = null,
                replyToId = null,
                attachments = listOf(attachment),
            )

        assertEquals(
            AttachmentRef(
                blobId = attachment.blobId,
                key = attachment.key,
                contentType = attachment.contentType,
                sizeBytes = attachment.sizeBytes,
                fileName = attachment.fileName,
                digest = attachment.digest,
                durationMs = attachment.durationMs,
                waveform = attachment.waveform,
            ),
            mapper.toPayload(plaintext).attachments.single(),
        )
        assertEquals(
            attachment,
            (mapper.toDecodedPlaintext(mapper.toPayload(plaintext)) as DecodedPlaintext.Message)
                .plaintext.attachments
                .single(),
        )
    }

    @Test
    fun `maps protocol payload to domain fields`() {
        val payload =
            PlaintextPayload(
                v = 1,
                kind = "system",
                messageId = "message-1",
                sentAt = 1_760_000_000_000L,
                conversationId = "conversation-1",
                body = null,
                replyTo = "message-0",
            )

        assertEquals(
            DecodedPlaintext.Message(
                Plaintext(
                    kind = MessageKind.System,
                    messageId = MessageId("message-1"),
                    sentAt = 1_760_000_000_000L,
                    conversationId = ConversationId("conversation-1"),
                    body = null,
                    replyToId = MessageId("message-0"),
                ),
            ),
            mapper.toDecodedPlaintext(payload),
        )
    }

    @Test
    fun `maps delivery receipt controls without a conversation`() {
        val payload =
            PlaintextPayload(
                kind = "control",
                messageId = "control-1",
                sentAt = 1_760_000_000_000L,
                control = DeliveryReceiptControl(listOf("message-1")),
            )

        assertEquals(
            DecodedPlaintext.Control(
                messageId = MessageId("control-1"),
                sentAtMillis = 1_760_000_000_000L,
                value = PlaintextControl.DeliveryReceipt(listOf(MessageId("message-1"))),
            ),
            mapper.toDecodedPlaintext(payload),
        )
        assertNull(mapper.toDecodedPlaintext(payload.copy(control = null)))
    }

    @Test
    fun `maps delivery key rotation controls without exposing protocol types`() {
        val control = PlaintextControl.DeliveryKeyRotation("AAAAAAAAAAAAAAAAAAAAAA", 2)

        assertEquals(
            DecodedPlaintext.Control(
                messageId = MessageId("control-2"),
                sentAtMillis = 1_760_000_000_000L,
                value = control,
            ),
            mapper.toDecodedPlaintext(
                mapper.toControlPayload(control, MessageId("control-2"), 1_760_000_000_000L),
            ),
        )
    }
}
