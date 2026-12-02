package com.lnight.valence.core.model

sealed interface ConnectionState {
    data object Disconnected : ConnectionState

    data class Connecting(
        val attempt: Int,
    ) : ConnectionState

    data object Connected : ConnectionState

    data class Backoff(
        val retryAtMillis: Long,
    ) : ConnectionState
}
