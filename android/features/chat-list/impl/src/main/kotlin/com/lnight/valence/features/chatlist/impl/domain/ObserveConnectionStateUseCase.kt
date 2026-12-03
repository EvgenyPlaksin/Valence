package com.lnight.valence.features.chatlist.impl.domain

import com.lnight.valence.core.model.ConnectionState
import com.lnight.valence.core.model.repository.InboundConnectionController
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

class ObserveConnectionStateUseCase
    @Inject
    constructor(
        private val connectionController: InboundConnectionController,
    ) {
        operator fun invoke(): StateFlow<ConnectionState> = connectionController.state
    }
