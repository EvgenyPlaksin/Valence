package com.lnight.valence.core.data

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class OutboundRetryPolicyTest {
    @Test
    fun `uses full jitter within exponential bounds and caps at fifteen minutes`() {
        val policy = OutboundRetryPolicy(Random(7))

        assertTrue(policy.delayMillis(1, null) in 1_000L..1_000L)
        assertTrue(policy.delayMillis(2, null) in 1_000L..2_000L)
        assertTrue(policy.delayMillis(100, null) in 1_000L..900_000L)
    }

    @Test
    fun `honors retry after beyond backoff while preserving minimum floor`() {
        val policy = OutboundRetryPolicy(Random(12))

        assertTrue(policy.delayMillis(1, 9) >= 9_000L)
        assertTrue(policy.delayMillis(1, 0) >= 1_000L)
    }
}
