package com.lnight.valence.features.auth.impl.domain

import com.lnight.valence.core.model.auth.AuthAccountState
import com.lnight.valence.core.model.auth.AuthOperationResult
import com.lnight.valence.core.model.repository.AuthRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class RegisterAccountUseCaseTest {
    @Test
    fun `register delegates once and returns repository result`() =
        runTest {
            val repository = FakeAuthRepository()
            val useCase = RegisterAccountUseCase(repository)

            val result = useCase()

            assertEquals(AuthOperationResult.Completed, result)
            assertEquals(1, repository.registerCalls)
        }

    private class FakeAuthRepository : AuthRepository {
        var registerCalls = 0

        override fun observeAccountState(): Flow<AuthAccountState> = emptyFlow()

        override suspend fun register(): AuthOperationResult {
            registerCalls += 1
            return AuthOperationResult.Completed
        }

        override suspend fun login(): AuthOperationResult = AuthOperationResult.Completed

        override suspend fun refreshSenderCertificate(): AuthOperationResult = AuthOperationResult.Completed

        override suspend fun maintainPreKeys(): AuthOperationResult = AuthOperationResult.Completed

        override suspend fun rotateDeliveryKey(): AuthOperationResult = AuthOperationResult.Completed
    }
}
