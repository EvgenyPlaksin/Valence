package com.lnight.valence.core.network.http

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ProtocolNetworkMapperTest {
    private val mapper = ProtocolNetworkMapper()

    @Test
    fun `maps challenge golden fixture`() {
        assertNotNull(mapper.decodeChallenge(fixture("auth-challenge-response.json")))
    }

    @Test
    fun `maps access token golden fixture`() {
        assertNotNull(mapper.decodeAccessToken(fixture("access-token-response.json")))
    }

    @Test
    fun `maps certificate and key status golden fixtures`() {
        assertNotNull(mapper.decodeCertificate(fixture("sender-certificate.json")))
        assertNotNull(mapper.decodeStatus(fixture("key-status-response.json")))
        assertNotNull(mapper.decodeStatus(fixture("key-status-response-zero.json")))
    }

    @Test
    fun `maps prekey bundle fixtures with optional one time ec key`() {
        assertNotNull(mapper.decodeBundle(fixture("prekey-bundle.json"))?.oneTimePreKey)
        assertNull(mapper.decodeBundle(fixture("prekey-bundle-exhausted.json"))?.oneTimePreKey)
    }

    @Test
    fun `accepts current and previous wire versions`() {
        assertNotNull(mapper.decodeChallenge("""{"v":1,"challenge":"x","expiresAt":100}"""))
        assertNotNull(mapper.decodeChallenge("""{"v":2,"challenge":"x","expiresAt":100}"""))
        assertNotNull(mapper.decodeSend("""{"v":1,"serverTs":100}"""))
        assertNotNull(mapper.decodeSend("""{"v":2,"serverTs":100}"""))
    }

    @Test
    fun `rejects invalid raw wire versions before coercing dto`() {
        listOf(
            """{"challenge":"x","expiresAt":100}""",
            """{"v":null,"challenge":"x","expiresAt":100}""",
            """{"v":0,"challenge":"x","expiresAt":100}""",
            """{"v":3,"challenge":"x","expiresAt":100}""",
            """{"v":"2","challenge":"x","expiresAt":100}""",
        ).forEach { assertNull(mapper.decodeChallenge(it)) }
        listOf(
            """{"serverTs":100}""",
            """{"v":null,"serverTs":100}""",
            """{"v":0,"serverTs":100}""",
            """{"v":3,"serverTs":100}""",
            """{"v":"2","serverTs":100}""",
        ).forEach { assertNull(mapper.decodeSend(it)) }
        assertNull(mapper.decodeBundle("""{"v":3}"""))
    }

    @Test
    fun `maps send response golden fixture`() {
        assertNotNull(mapper.decodeSend(fixture("send-message-response.json")))
    }

    private fun fixture(name: String): String =
        requireNotNull(javaClass.getResourceAsStream("/fixtures/$name"))
            .bufferedReader()
            .use { it.readText() }
}
