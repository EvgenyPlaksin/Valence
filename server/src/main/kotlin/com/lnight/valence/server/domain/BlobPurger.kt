package com.lnight.valence.server.domain

import java.time.Clock

class BlobPurger(
    private val purgeExpired: suspend (Long) -> Int,
    private val clock: Clock,
) {
    suspend fun purge(): Int = purgeExpired(clock.millis())
}
