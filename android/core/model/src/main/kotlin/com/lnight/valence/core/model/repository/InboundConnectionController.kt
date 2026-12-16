package com.lnight.valence.core.model.repository

import com.lnight.valence.core.model.ConnectionState
import kotlinx.coroutines.flow.StateFlow

interface InboundConnectionController {
    val state: StateFlow<ConnectionState>

    fun start()

    fun stop()

    fun setForegroundLease(active: Boolean)

    fun setPersistentLease(active: Boolean)

    fun setNetworkAvailable(available: Boolean)

    suspend fun runBackgroundSync(drainAfterCatchUp: suspend () -> Unit): BackgroundSyncResult
}

sealed interface BackgroundSyncResult {
    data object Completed : BackgroundSyncResult

    data object TimedOut : BackgroundSyncResult
}
