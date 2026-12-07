package com.lnight.valence.core.model.repository

import kotlinx.coroutines.flow.Flow

interface UnknownSenderMessageRequestRepository {
    fun observeCount(): Flow<Int>
}
