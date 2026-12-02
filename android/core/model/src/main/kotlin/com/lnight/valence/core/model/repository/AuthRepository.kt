package com.lnight.valence.core.model.repository

import com.lnight.valence.core.model.auth.AuthAccountState
import com.lnight.valence.core.model.auth.AuthOperationResult
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    fun observeAccountState(): Flow<AuthAccountState>

    suspend fun register(): AuthOperationResult

    suspend fun login(): AuthOperationResult

    suspend fun refreshSenderCertificate(): AuthOperationResult

    suspend fun maintainPreKeys(): AuthOperationResult

    suspend fun rotateDeliveryKey(): AuthOperationResult
}
