package com.lnight.valence.protocol

import com.lnight.valence.protocol.plaintext.DeliveryKeyRotationControl
import com.lnight.valence.protocol.plaintext.DeliveryReceiptControl
import com.lnight.valence.protocol.plaintext.PlaintextCodec
import com.lnight.valence.protocol.plaintext.PlaintextPayload
import com.lnight.valence.protocol.plaintext.SenderProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaintextContractTest {
    @Test
    fun `plaintext text payload matches its fixture`() {
        val payload = ContractAssertions.roundTrip("plaintext-text", PlaintextPayload.serializer())
        assertEquals("text", payload.kind)
        assertEquals("msg_01jh8s92n4", payload.messageId)
        assertEquals("Hello, world!", payload.body)
    }

    @Test
    fun `plaintext no body matches its fixture`() {
        val payload = ContractAssertions.roundTrip("plaintext-no-body", PlaintextPayload.serializer())
        assertEquals("system", payload.kind)
        assertEquals("msg_01jh8s92sys", payload.messageId)
        assertNull(payload.body)
    }

    @Test
    fun `plaintext padded 256 matches its fixture and decodes cleanly`() {
        val text = GoldenFixtures.read("plaintext-padded-256")
        assertEquals(256, text.encodeToByteArray().size)

        val payload = ContractAssertions.roundTrip("plaintext-padded-256", PlaintextPayload.serializer())
        assertEquals("Hello, world!", payload.body)

        val decoded = PlaintextCodec.decode(text.encodeToByteArray())
        assertEquals("Hello, world!", decoded.body)
        assertNull(decoded.padding)
    }

    @Test
    fun `plaintext padded 512 matches its fixture and decodes cleanly`() {
        val text = GoldenFixtures.read("plaintext-padded-512")
        assertEquals(512, text.encodeToByteArray().size)

        val payload = ContractAssertions.roundTrip("plaintext-padded-512", PlaintextPayload.serializer())
        assertEquals(200, payload.body?.length)

        val decoded = PlaintextCodec.decode(text.encodeToByteArray())
        assertEquals(200, decoded.body?.length)
        assertNull(decoded.padding)
    }

    @Test
    fun `plaintext unknown field is ignored on decode`() {
        val text = GoldenFixtures.read("plaintext-unknown-field")
        val decoded = PlaintextCodec.decode(text.encodeToByteArray())
        assertEquals("msg_01jh8s92n4", decoded.messageId)
        assertEquals("Hello, world!", decoded.body)
    }

    @Test
    fun `v1 plaintext payload decodes successfully`() {
        val json = """{"v":1,"kind":"text","messageId":"m1","sentAt":100,"conversationId":"c1","body":"v1 message"}"""
        val decoded = PlaintextCodec.decode(json.encodeToByteArray())
        assertEquals(1, decoded.v)
        assertEquals("v1 message", decoded.body)
        assertNull(decoded.senderProfile)
    }

    @Test
    fun `plaintext sender profile matches its fixture`() {
        val payload = ContractAssertions.roundTrip("plaintext-profile", PlaintextPayload.serializer())

        assertEquals(
            SenderProfile("Alice", "AAAAAAAAAAAAAAAAAAAAAA", 1),
            payload.senderProfile,
        )
        assertEquals("m1", payload.messageId)
    }

    @Test
    fun `padded sender profile fixture decodes within the 256 byte bucket`() {
        val text = GoldenFixtures.read("plaintext-padded-profile-256")
        assertEquals(256, text.encodeToByteArray().size)

        val payload = ContractAssertions.roundTrip("plaintext-padded-profile-256", PlaintextPayload.serializer())
        assertEquals(SenderProfile("Alice", "AAAAAAAAAAAAAAAAAAAAAA", 1), payload.senderProfile)

        val decoded = PlaintextCodec.decode(text.encodeToByteArray())
        assertEquals(payload.senderProfile, decoded.senderProfile)
        assertNull(decoded.padding)
    }

    @Test
    fun `delivery key rotation control matches its fixture`() {
        val payload = ContractAssertions.roundTrip("plaintext-delivery-key-rotation", PlaintextPayload.serializer())
        assertEquals("control", payload.kind)
        assertEquals(
            DeliveryKeyRotationControl("AAAAAAAAAAAAAAAAAAAAAA", 1),
            payload.control,
        )
        assertNull(payload.conversationId)
    }

    @Test
    fun `delivery receipt control matches its fixture`() {
        val payload = ContractAssertions.roundTrip("plaintext-delivery-receipt", PlaintextPayload.serializer())
        assertEquals(
            DeliveryReceiptControl(listOf("msg_receipt_01", "msg_receipt_02")),
            payload.control,
        )
        assertNull(payload.conversationId)
    }

    @Test
    fun `padded control fixtures decode and preserve the 256 byte bucket`() {
        listOf(
            "plaintext-delivery-key-rotation-padded-256",
            "plaintext-delivery-receipt-padded-256",
        ).forEach { fixture ->
            val text = GoldenFixtures.read(fixture)
            assertEquals(256, text.encodeToByteArray().size)
            val decoded = PlaintextCodec.decode(text.encodeToByteArray())
            assertEquals("control", decoded.kind)
            assertNull(decoded.padding)
        }
    }

    @Test
    fun `unknown control fields are ignored`() {
        val json =
            """
            {"v":2,"kind":"control","messageId":"control_1","sentAt":100,"attachments":[],"control":{"type":"delivery_receipt","messageIds":["msg_1"],"futureField":true},"futureField":true}
            """.trimIndent()

        val decoded = PlaintextCodec.decode(json.encodeToByteArray())

        assertEquals(DeliveryReceiptControl(listOf("msg_1")), decoded.control)
    }
}
