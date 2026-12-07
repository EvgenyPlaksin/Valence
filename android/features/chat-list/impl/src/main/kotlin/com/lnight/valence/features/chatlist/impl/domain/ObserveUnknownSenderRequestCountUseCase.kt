package com.lnight.valence.features.chatlist.impl.domain

import com.lnight.valence.core.model.repository.UnknownSenderMessageRequestRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveUnknownSenderRequestCountUseCase
    @Inject
    constructor(
        private val repository: UnknownSenderMessageRequestRepository,
    ) {
        operator fun invoke(): Flow<Int> = repository.observeCount()
    }
