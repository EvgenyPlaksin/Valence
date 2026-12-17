package com.lnight.valence.core.network.plaintext

import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.DecodedPlaintext
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.Plaintext
import com.lnight.valence.core.model.PlaintextCodecFailure
import com.lnight.valence.core.model.PlaintextCodecResult
import com.lnight.valence.core.model.PlaintextControl
import com.lnight.valence.protocol.ProtocolJson
import com.lnight.valence.protocol.plaintext.AttachmentRef
import com.lnight.valence.protocol.plaintext.PlaintextPayload
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaintextCodecImplTest {
    private val codec = PlaintextCodecImpl(PlaintextPayloadMapper())

    @Test
    fun `encodes and decodes a plaintext payload`() {
        val plaintext = plaintext()

        val encoded = assertSuccess(codec.encode(plaintext))
        assertEquals(plaintext, assertMessage(codec.decode(encoded)))
    }

    @Test
    fun `encoded plaintext is padded to a 256 byte boundary`() {
        val encoded = assertSuccess(codec.encode(plaintext(body = "a".repeat(220))))

        assertEquals(0, encoded.size % 256)
    }

    @Test
    fun `round trips multi byte utf8 text`() {
        val plaintext = plaintext(body = "Grüße! Привет 🚀")

        assertEquals(plaintext, assertMessage(codec.decode(assertSuccess(codec.encode(plaintext)))))
    }

    @Test
    fun `encodes and decodes delivery key rotation controls`() {
        val control = PlaintextControl.DeliveryKeyRotation("AAAAAAAAAAAAAAAAAAAAAA", 2)

        val encoded = assertSuccess(codec.encodeControl(control, MessageId("control-1"), 100L))
        val decoded = assertSuccess(codec.decode(encoded))

        assertEquals(0, encoded.size % 256)
        assertEquals(
            DecodedPlaintext.Control(MessageId("control-1"), 100L, control),
            decoded,
        )
    }

    @Test
    fun `settles delivery receipt controls as typed plaintext`() {
        val control = PlaintextControl.DeliveryReceipt(listOf(MessageId("message-1")))
        val encoded = assertSuccess(codec.encodeControl(control, MessageId("control-2"), 100L))

        assertEquals(
            DecodedPlaintext.Control(MessageId("control-2"), 100L, control),
            assertSuccess(codec.decode(encoded)),
        )
    }

    @Test
    fun `rejects malformed utf8 bytes`() {
        assertFailure(
            PlaintextCodecFailure.MalformedUtf8,
            codec.decode(byteArrayOf(0xC3.toByte(), 0x28)),
        )
    }

    @Test
    fun `rejects malformed json`() {
        assertFailure(PlaintextCodecFailure.InvalidPayload, codec.decode("{".encodeToByteArray()))
    }

    @Test
    fun `rejects unsupported protocol version`() {
        assertFailure(
            PlaintextCodecFailure.InvalidPayload,
            decode("""{"v":99,"kind":"text","messageId":"m1","sentAt":100,"conversationId":"c1"}"""),
        )
    }

    @Test
    fun `rejects unknown message kind`() {
        assertFailure(
            PlaintextCodecFailure.InvalidPayload,
            decode("""{"v":2,"kind":"unknown","messageId":"m1","sentAt":100,"conversationId":"c1"}"""),
        )
    }

    @Test
    fun `rejects blank message id`() {
        assertFailure(
            PlaintextCodecFailure.InvalidPayload,
            decode("""{"v":2,"kind":"text","messageId":" ","sentAt":100,"conversationId":"c1"}"""),
        )
    }

    @Test
    fun `rejects blank conversation id`() {
        assertFailure(
            PlaintextCodecFailure.InvalidPayload,
            decode("""{"v":2,"kind":"text","messageId":"m1","sentAt":100,"conversationId":""}"""),
        )
    }

    @Test
    fun `rejects non positive sent at`() {
        assertFailure(
            PlaintextCodecFailure.InvalidPayload,
            decode("""{"v":2,"kind":"text","messageId":"m1","sentAt":0,"conversationId":"c1"}"""),
        )
    }

    @Test
    fun `encodes and decodes extended attachment references`() {
        val payload =
            PlaintextPayload(
                kind = "attachment",
                messageId = "m1",
                sentAt = 100,
                conversationId = "c1",
                attachments =
                    listOf(
                        AttachmentRef(
                            blobId = "blob",
                            key = "key",
                            contentType = "audio/ogg",
                            sizeBytes = 1_024,
                            fileName = "memo.ogg",
                            digest = "A".repeat(43),
                            durationMs = 10_000,
                            waveform = listOf(0, 50, 100),
                        ),
                    ),
            )
        val bytes = ProtocolJson.json.encodeToString(PlaintextPayload.serializer(), payload).encodeToByteArray()

        val decoded = assertMessage(codec.decode(bytes))
        assertEquals(payload.attachments.map { it.blobId }, decoded.attachments.map { it.blobId })
        assertEquals(payload.attachments.single().digest, decoded.attachments.single().digest)
        assertEquals(payload.attachments.single().durationMs, decoded.attachments.single().durationMs)
        assertEquals(payload.attachments.single().waveform, decoded.attachments.single().waveform)
    }

    @Test
    fun `rejects invalid domain plaintext on encode`() {
        assertFailure(
            PlaintextCodecFailure.InvalidPayload,
            codec.encode(plaintext(messageId = " ")),
        )
    }

    private fun plaintext(
        kind: MessageKind = MessageKind.Text,
        messageId: String = "message-1",
        sentAt: Long = 1_760_000_000_000L,
        conversationId: String = "conversation-1",
        body: String? = "hello",
        replyToId: String? = null,
    ) = Plaintext(
        kind = kind,
        messageId = MessageId(messageId),
        sentAt = sentAt,
        conversationId = ConversationId(conversationId),
        body = body,
        replyToId = replyToId?.let(::MessageId),
    )

    private fun decode(json: String) = codec.decode(json.encodeToByteArray())

    private fun <T> assertSuccess(result: PlaintextCodecResult<T>): T =
        when (result) {
            is PlaintextCodecResult.Success -> result.value
            is PlaintextCodecResult.Failure -> throw AssertionError("Expected success but got $result")
        }

    private fun assertMessage(result: PlaintextCodecResult<DecodedPlaintext>): Plaintext =
        when (val decoded = assertSuccess(result)) {
            is DecodedPlaintext.Message -> decoded.plaintext
            is DecodedPlaintext.Control -> throw AssertionError("Expected visible message but got control")
        }

    private fun assertFailure(
        failure: PlaintextCodecFailure,
        result: PlaintextCodecResult<*>,
    ) {
        assertEquals(PlaintextCodecResult.Failure(failure), result)
    }
}
