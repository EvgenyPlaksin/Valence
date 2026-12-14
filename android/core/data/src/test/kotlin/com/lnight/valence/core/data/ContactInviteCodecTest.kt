package com.lnight.valence.core.data

import com.lnight.valence.core.crypto.MailboxUuidMapper
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Base64

class ContactInviteCodecTest {
    private val codec = ContactInviteCodec(MailboxUuidMapper())
    private val mailboxId = "mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa"
    private val deliveryKey = ByteArray(16) { it.toByte() }
    private val encodedDeliveryKey =
        Base64.getUrlEncoder().withoutPadding().encodeToString(deliveryKey)

    @Test
    fun `parses canonical invite and sanitizes display name`() {
        val invite =
            "valence://invite/v1?m=$mailboxId&d=$encodedDeliveryKey&n=Alice%0A%F0%9F%91%8B"

        val parsed = codec.parse(invite)

        assertEquals(mailboxId, parsed?.mailboxId?.value)
        assertArrayEquals(deliveryKey, parsed?.deliveryKey)
        assertEquals("Alice👋", parsed?.displayName)
        assertNull(parsed?.generation)
    }

    @Test
    fun `parses positive canonical delivery key generations`() {
        assertEquals(
            7L,
            codec.parse("valence://invite/v1?m=$mailboxId&d=$encodedDeliveryKey&g=7")?.generation,
        )
    }

    @Test
    fun `uses short mailbox label when display name is absent or blank`() {
        assertEquals(
            mailboxId.takeLast(6),
            codec.parse("valence://invite/v1?m=$mailboxId&d=$encodedDeliveryKey")?.displayName,
        )
        assertEquals(
            mailboxId.takeLast(6),
            codec.parse("valence://invite/v1?m=$mailboxId&d=$encodedDeliveryKey&n=%0A")?.displayName,
        )
    }

    @Test
    fun `rejects malformed or noncanonical invites`() {
        listOf(
            "not a uri",
            "valence://invite/v2?m=$mailboxId&d=$encodedDeliveryKey",
            "valence://invite/v1?m=$mailboxId&d=$encodedDeliveryKey=",
            "valence://invite/v1?m=$mailboxId&d=AA",
            "valence://invite/v1?m=$mailboxId&m=$mailboxId&d=$encodedDeliveryKey",
            "valence://invite/v1?m=$mailboxId&d=$encodedDeliveryKey&x=1",
            "valence://invite/v1?m=$mailboxId&d=$encodedDeliveryKey&g=0",
            "valence://invite/v1?m=$mailboxId&d=$encodedDeliveryKey&g=01",
            "valence://invite/v1?m=$mailboxId&d=$encodedDeliveryKey&g=-1",
            "valence://invite/v1?m=$mailboxId&d=$encodedDeliveryKey&g=1.5",
            "valence://invite/v1?m=$mailboxId&d=$encodedDeliveryKey&g=9223372036854775808",
            "valence://invite/v1?m=$mailboxId&d=$encodedDeliveryKey&g=1&g=2",
            "valence://invite/v1?m=mbx_aaaaaaaaaaaaaaaaaaaaaaaaab&d=$encodedDeliveryKey",
            "https://invite/v1?m=$mailboxId&d=$encodedDeliveryKey",
        ).forEach { assertNull(codec.parse(it)) }
    }

    @Test
    fun `caps display name by code point count`() {
        val parsed =
            codec.parse(
                "valence://invite/v1?m=$mailboxId&d=$encodedDeliveryKey&n=${"A".repeat(80)}",
            )

        assertEquals(64, parsed?.displayName?.length)
    }
}
