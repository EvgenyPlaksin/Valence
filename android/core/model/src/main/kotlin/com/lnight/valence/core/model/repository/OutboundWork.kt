package com.lnight.valence.core.model.repository

interface OutboundWorkScheduler {
    fun scheduleNow()

    fun scheduleAt(epochMillis: Long)
}

interface OutboundDrainCoordinator {
    suspend fun drainDue(): Long?
}
