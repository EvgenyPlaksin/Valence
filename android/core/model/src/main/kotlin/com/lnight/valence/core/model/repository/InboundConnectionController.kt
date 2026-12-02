package com.lnight.valence.core.model.repository

import com.lnight.valence.core.model.ConnectionState
import kotlinx.coroutines.flow.StateFlow

interface InboundConnectionController {
    val state: StateFlow<ConnectionState>

    fun start()

    fun stop()
}
