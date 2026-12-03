package com.lnight.valence.features.settings.impl.domain

import com.lnight.valence.core.model.OwnInviteResult
import com.lnight.valence.core.model.repository.OwnInviteRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GetOwnInviteUseCaseTest {
    private val dispatcher = StandardTestDispatcher()

    @Test
    fun `requested nickname is passed to the own invite repository`() =
        runTest(dispatcher) {
            val repository = FakeOwnInviteRepository()
            val useCase = GetOwnInviteUseCase(repository)

            val result = useCase("Maya")

            assertEquals("Maya", repository.nickname)
            assertEquals(OwnInviteResult.Available("valence://invite/v1?n=Maya"), result)
        }

    private class FakeOwnInviteRepository : OwnInviteRepository {
        var nickname: String? = null

        override suspend fun getOwnInvite(nickname: String?): OwnInviteResult {
            this.nickname = nickname
            return OwnInviteResult.Available("valence://invite/v1?n=${nickname.orEmpty()}")
        }
    }
}
