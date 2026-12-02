package com.lnight.valence.core.data

import kotlin.random.Random

internal class OutboundRetryPolicy(
    private val random: Random,
) {
    fun delayMillis(
        attemptCount: Int,
        retryAfterSeconds: Long?,
    ): Long {
        val exponent = (attemptCount - 1).coerceIn(0, MAX_RETRY_EXPONENT)
        val ceiling = minOf(RETRY_CAP_MILLIS, RETRY_BASE_MILLIS shl exponent)
        val jitter = random.nextLong(ceiling + 1)
        val serverDelay =
            retryAfterSeconds
                ?.coerceAtMost(Long.MAX_VALUE / 1_000)
                ?.times(1_000)
                ?: 0L
        return maxOf(MIN_RETRY_MILLIS, jitter, serverDelay)
    }

    private companion object {
        const val RETRY_BASE_MILLIS = 1_000L
        const val RETRY_CAP_MILLIS = 15 * 60 * 1_000L
        const val MIN_RETRY_MILLIS = 1_000L
        const val MAX_RETRY_EXPONENT = 20
    }
}
