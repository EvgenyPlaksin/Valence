package com.lnight.valence.core.network.websocket

import kotlinx.coroutines.flow.Flow

interface AuthenticatedSocketApi {
    suspend fun connect(afterServerSeq: Long): SocketConnectResult
}

sealed interface SocketConnectResult {
    data class Connected(
        val socket: AuthenticatedSocket,
    ) : SocketConnectResult

    data object Unauthorized : SocketConnectResult

    data object Failed : SocketConnectResult
}

interface AuthenticatedSocket {
    val events: Flow<ServerSocketEvent>

    fun confirm(upToServerSeq: Long): Boolean

    fun close()
}

sealed interface ServerSocketEvent {
    data object SyncCaughtUp : ServerSocketEvent

    data class Delivery(
        val serverSeq: Long,
        val serverTsMillis: Long,
        val envelope: ByteArray,
    ) : ServerSocketEvent

    data class Error(
        val code: String,
        val retryAfterMillis: Long?,
    ) : ServerSocketEvent
}
