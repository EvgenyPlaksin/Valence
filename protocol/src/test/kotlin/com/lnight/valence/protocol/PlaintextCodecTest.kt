package com.lnight.valence.protocol

import com.lnight.valence.protocol.plaintext.AttachmentRef
import com.lnight.valence.protocol.plaintext.DeliveryKeyRotationControl
import com.lnight.valence.protocol.plaintext.DeliveryReceiptControl
import com.lnight.valence.protocol.plaintext.PlaintextCodec
import com.lnight.valence.protocol.plaintext.PlaintextControl
import com.lnight.valence.protocol.plaintext.PlaintextPayload
import com.lnight.valence.protocol.plaintext.SenderProfile
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaintextCodecTest {
    @Test
    fun `encoded plaintext is always a multiple of 256 bytes`() {
        val payload =
            PlaintextPayload(
                kind = "text",
                messageId = "msg_01",
                sentAt = 1_760_000_000_000L,
                conversationId = "conv_01",
                body = "Hello",
            )
        val encoded = PlaintextCodec.encode(payload)
        assertEquals(0, encoded.size % 256)
        assertEquals(256, encoded.size)

        val decoded = PlaintextCodec.decode(encoded)
        assertEquals(payload.messageId, decoded.messageId)
        assertEquals(payload.body, decoded.body)
        assertNull(decoded.padding)
    }

    @Test
    fun `boundary test around 255, 256, 257 utf-8 bytes`() {
        for (len in 100..400) {
            val body = "a".repeat(len)
            val payload =
                PlaintextPayload(
                    kind = "text",
                    messageId = "msg_boundary_$len",
                    sentAt = 1_760_000_000_000L,
                    conversationId = "conv_01",
                    body = body,
                )
            val encoded = PlaintextCodec.encode(payload)
            assertEquals(0, encoded.size % 256, "Failed for length $len")
            val decoded = PlaintextCodec.decode(encoded)
            assertEquals(body, decoded.body)
        }
    }

    @Test
    fun `multi-byte utf-8 characters pad and decode accurately`() {
        val multiByteText = "Grüße! Привет 🚀 \uD83D\uDC4B \uD83C\uDF0D \uD83D\uDD12"
        val payload =
            PlaintextPayload(
                kind = "text",
                messageId = "msg_mb",
                sentAt = 1_760_000_000_000L,
                conversationId = "conv_01",
                body = multiByteText,
            )
        val encoded = PlaintextCodec.encode(payload)
        assertEquals(0, encoded.size % 256)
        val decoded = PlaintextCodec.decode(encoded)
        assertEquals(multiByteText, decoded.body)
    }

    @Test
    fun `sender profile encodes and decodes in a 256 byte bucket`() {
        val payload =
            textPayload().copy(
                senderProfile =
                    SenderProfile(
                        displayName = "Alice",
                        deliveryKey = VALID_DELIVERY_KEY,
                        deliveryKeyGeneration = 1,
                    ),
            )

        val encoded = PlaintextCodec.encode(payload)

        assertEquals(256, encoded.size)
        assertEquals(payload, PlaintextCodec.decode(encoded))
    }

    @Test
    fun `sender profile utf-8 content is included in bucket calculation`() {
        val payload =
            textPayload().copy(
                senderProfile = SenderProfile(displayName = "😀".repeat(64)),
            )

        val encoded = PlaintextCodec.encode(payload)

        assertEquals(512, encoded.size)
        assertEquals(payload, PlaintextCodec.decode(encoded))
    }

    @Test
    fun `payload with attachments encodes and decodes`() {
        val attachments =
            listOf(
                AttachmentRef(
                    blobId = "blob_1",
                    key = "key_1",
                    contentType = "image/png",
                    sizeBytes = 1024L,
                    fileName = "photo.png",
                ),
            )
        val payload =
            PlaintextPayload(
                kind = "attachment",
                messageId = "msg_att",
                sentAt = 1_760_000_000_000L,
                conversationId = "conv_01",
                attachments = attachments,
            )
        val encoded = PlaintextCodec.encode(payload)
        assertEquals(0, encoded.size % 256)
        val decoded = PlaintextCodec.decode(encoded)
        assertEquals(attachments, decoded.attachments)
    }

    @Test
    fun `decode tolerates non-256 byte padding leniently`() {
        val json =
            """
            {"v":2,"kind":"text","messageId":"m1","sentAt":100,"conversationId":"c1","body":"hi","padding":"123"}
            """.trimIndent()
        val bytes = json.encodeToByteArray()
        assertTrue(bytes.size % 256 != 0)
        val decoded = PlaintextCodec.decode(bytes)
        assertEquals("m1", decoded.messageId)
        assertEquals("hi", decoded.body)
        assertNull(decoded.padding)
    }

    @Test
    fun `decode rejects unsupported version`() {
        val json = """{"v":99,"kind":"text","messageId":"m1","sentAt":100,"conversationId":"c1"}"""
        assertFailsWith<SerializationException> {
            PlaintextCodec.decode(json.encodeToByteArray())
        }
    }

    @Test
    fun `decode rejects invalid kind`() {
        val json = """{"v":2,"kind":"unknown_kind","messageId":"m1","sentAt":100,"conversationId":"c1"}"""
        assertFailsWith<SerializationException> {
            PlaintextCodec.decode(json.encodeToByteArray())
        }
    }

    @Test
    fun `decode rejects blank messageId`() {
        val json = """{"v":2,"kind":"text","messageId":"   ","sentAt":100,"conversationId":"c1"}"""
        assertFailsWith<SerializationException> {
            PlaintextCodec.decode(json.encodeToByteArray())
        }
    }

    @Test
    fun `decode rejects blank conversationId`() {
        val json = """{"v":2,"kind":"text","messageId":"m1","sentAt":100,"conversationId":""}"""
        assertFailsWith<SerializationException> {
            PlaintextCodec.decode(json.encodeToByteArray())
        }
    }

    @Test
    fun `decode rejects invalid sentAt`() {
        val json = """{"v":2,"kind":"text","messageId":"m1","sentAt":0,"conversationId":"c1"}"""
        assertFailsWith<SerializationException> {
            PlaintextCodec.decode(json.encodeToByteArray())
        }
    }

    @Test
    fun `delivery key rotation control encodes and decodes in a 256 byte bucket`() {
        val payload = rotationPayload()

        val encoded = PlaintextCodec.encode(payload)

        assertEquals(256, encoded.size)
        assertEquals(payload, PlaintextCodec.decode(encoded))
    }

    @Test
    fun `delivery receipt control encodes and decodes in a 256 byte bucket`() {
        val payload =
            controlPayload(
                DeliveryReceiptControl(listOf("msg_receipt_01", "msg_receipt_02")),
            )

        val encoded = PlaintextCodec.encode(payload)

        assertEquals(256, encoded.size)
        assertEquals(payload, PlaintextCodec.decode(encoded))
    }

    @Test
    fun `control payloads require version two`() {
        val payload = rotationPayload(v = 1)

        assertEncodeAndDecodeReject(payload)
    }

    @Test
    fun `delivery key rotation rejects malformed noncanonical and padded keys`() {
        listOf(
            "AAAAAAAAAAAAAAAAAAAAA",
            "AAAAAAAAAAAAAAAAAAAAA=",
            "AAAAAAAAAAAAAAAAAAAAA!",
            "AAAAAAAAAAAAAAAAAAAAAB",
        ).forEach { deliveryKey ->
            assertEncodeAndDecodeReject(rotationPayload(deliveryKey = deliveryKey))
        }
    }

    @Test
    fun `delivery key rotation requires a positive generation`() {
        listOf(0L, -1L).forEach { generation ->
            assertEncodeAndDecodeReject(rotationPayload(generation = generation))
        }
    }

    @Test
    fun `delivery receipt requires one to one hundred distinct nonblank bounded ids`() {
        val invalidReceipts =
            listOf(
                emptyList(),
                List(101) { "msg_$it" },
                listOf("msg_1", "msg_1"),
                listOf(" "),
                listOf("m".repeat(129)),
            )

        invalidReceipts.forEach { messageIds ->
            assertEncodeAndDecodeReject(
                controlPayload(DeliveryReceiptControl(messageIds)),
            )
        }
    }

    @Test
    fun `control payload rejects message fields and non-control payload rejects control data`() {
        val receipt = controlPayload(DeliveryReceiptControl(listOf("msg_1")))
        val ordinary = textPayload()

        listOf(
            receipt.copy(conversationId = "conv_1"),
            receipt.copy(body = "visible"),
            receipt.copy(replyTo = "msg_reply"),
            receipt.copy(attachments = listOf(AttachmentRef("blob_1", "key_1", "image/png", 1))),
            receipt.copy(control = null),
            receipt.copy(senderProfile = SenderProfile(displayName = "Alice")),
            ordinary.copy(conversationId = null),
            ordinary.copy(control = DeliveryReceiptControl(listOf("msg_1"))),
        ).forEach(::assertEncodeAndDecodeReject)
    }

    @Test
    fun `sender profile requires a bounded display name without control characters`() {
        listOf(
            SenderProfile(displayName = "a".repeat(65)),
            SenderProfile(displayName = "😀".repeat(65)),
            SenderProfile(displayName = "Alice\u0000"),
            SenderProfile(displayName = "Alice\u0085"),
        ).forEach { profile ->
            assertEncodeAndDecodeReject(textPayload().copy(senderProfile = profile))
        }
    }

    @Test
    fun `sender profile requires a canonical delivery key and matching positive generation`() {
        listOf(
            SenderProfile(deliveryKey = "AAAAAAAAAAAAAAAAAAAAA=", deliveryKeyGeneration = 1),
            SenderProfile(deliveryKey = "AAAAAAAAAAAAAAAAAAAAA!", deliveryKeyGeneration = 1),
            SenderProfile(deliveryKey = "AAAAAAAAAAAAAAAAAAAAAA"),
            SenderProfile(deliveryKeyGeneration = 1),
            SenderProfile(deliveryKey = VALID_DELIVERY_KEY, deliveryKeyGeneration = 0),
            SenderProfile(deliveryKey = VALID_DELIVERY_KEY, deliveryKeyGeneration = -1),
        ).forEach { profile ->
            assertEncodeAndDecodeReject(textPayload().copy(senderProfile = profile))
        }
    }

    @Test
    fun `version one and version two text payloads remain supported`() {
        listOf(1, 2).forEach { version ->
            val payload = textPayload(v = version)
            val decoded = PlaintextCodec.decode(PlaintextCodec.encode(payload))
            assertEquals(payload, decoded)
            assertNull(decoded.senderProfile)
        }
    }

    private fun rotationPayload(
        deliveryKey: String = VALID_DELIVERY_KEY,
        generation: Long = 1,
        v: Int = 2,
    ): PlaintextPayload = controlPayload(DeliveryKeyRotationControl(deliveryKey, generation), v)

    private fun controlPayload(
        control: PlaintextControl,
        v: Int = 2,
    ): PlaintextPayload =
        PlaintextPayload(
            v = v,
            kind = "control",
            messageId = "control_01",
            sentAt = 1_760_000_000_000L,
            control = control,
        )

    private fun textPayload(v: Int = 2): PlaintextPayload =
        PlaintextPayload(
            v = v,
            kind = "text",
            messageId = "msg_01",
            sentAt = 1_760_000_000_000L,
            conversationId = "conv_01",
            body = "Hello",
        )

    private fun assertEncodeAndDecodeReject(payload: PlaintextPayload) {
        assertFailsWith<SerializationException> {
            PlaintextCodec.encode(payload)
        }
        val json = ProtocolJson.json.encodeToString(PlaintextPayload.serializer(), payload)
        assertFailsWith<SerializationException> {
            PlaintextCodec.decode(json.encodeToByteArray())
        }
    }

    private companion object {
        const val VALID_DELIVERY_KEY = "AAAAAAAAAAAAAAAAAAAAAA"
    }
}
