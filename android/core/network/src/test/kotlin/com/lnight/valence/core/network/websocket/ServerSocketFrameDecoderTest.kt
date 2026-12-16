package com.lnight.valence.core.network.websocket

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerSocketFrameDecoderTest {
    private val decoder = ServerSocketFrameDecoder()

    @Test
    fun `known delivery and error frames require supported raw versions`() {
        assertTrue(
            decoder.decode(
                """{"type":"message.deliver","v":2,"serverSeq":9,"serverTs":42,"envelope":"AQ"}""",
            ) is FrameDecodeResult.Decoded,
        )
        assertEquals(
            FrameDecodeResult.Invalid,
            decoder.decode("""{"type":"message.deliver","v":"2","serverSeq":9,"serverTs":42,"envelope":"AQ"}"""),
        )
        assertEquals(
            FrameDecodeResult.Invalid,
            decoder.decode("""{"type":"error","v":3,"code":"RATE_LIMITED","retryAfterMs":100}"""),
        )
    }

    @Test
    fun `unknown frames are ignored and invalid envelope sizes are rejected`() {
        assertEquals(
            FrameDecodeResult.Decoded(null),
            decoder.decode("""{"type":"future.frame","v":7,"payload":"ignored"}"""),
        )
        assertEquals(
            FrameDecodeResult.Invalid,
            decoder.decode(
                """{"type":"message.deliver","v":2,"serverSeq":9,"serverTs":42,"envelope":"${"AQ".repeat(50_000)}"}""",
            ),
        )
    }

    @Test
    fun `sync caught up frames are ignored for supported versions`() {
        listOf(1, 2).forEach { version ->
            assertEquals(
                FrameDecodeResult.Decoded(ServerSocketEvent.SyncCaughtUp),
                decoder.decode("""{"type":"sync.caught_up","v":$version}"""),
            )
        }
        assertEquals(
            FrameDecodeResult.Invalid,
            decoder.decode("""{"type":"sync.caught_up","v":3}"""),
        )
    }
}
