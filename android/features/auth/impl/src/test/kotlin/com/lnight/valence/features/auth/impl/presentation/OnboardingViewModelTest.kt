package com.lnight.valence.features.auth.impl.presentation

import androidx.lifecycle.ViewModelStore
import com.lnight.valence.core.model.auth.AuthAccountState
import com.lnight.valence.core.model.auth.AuthOperationResult
import com.lnight.valence.core.model.repository.AuthRepository
import com.lnight.valence.features.auth.impl.domain.RegisterAccountUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {
    private val dispatcher: TestDispatcher = StandardTestDispatcher()
    private val viewModelStore = ViewModelStore()

    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun resetMainDispatcher() {
        viewModelStore.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun `nickname is capped in state and trimmed when registration begins`() =
        runTest(dispatcher) {
            val repository = FakeAuthRepository()
            val viewModel = viewModel(repository)
            viewModelStore.put("onboarding", viewModel)

            viewModel.onAction(OnboardingUiAction.UpdateNickname("  ${"a".repeat(40)}  "))

            assertEquals(32, viewModel.uiState.value.nickname.length)
            viewModel.onAction(OnboardingUiAction.CreateMailboxClicked)

            assertEquals("a".repeat(30), viewModel.uiState.value.nickname)
            assertTrue(viewModel.uiState.value.isRegistering)
        }

    @Test
    fun `registration emits a single navigation event and ignores repeat clicks`() =
        runTest(dispatcher) {
            val completion = CompletableDeferred<AuthOperationResult>()
            val repository = FakeAuthRepository { completion.await() }
            val viewModel = viewModel(repository)
            viewModelStore.put("onboarding", viewModel)
            val event = async { viewModel.events.first() }

            viewModel.onAction(OnboardingUiAction.CreateMailboxClicked)
            viewModel.onAction(OnboardingUiAction.CreateMailboxClicked)

            assertTrue(viewModel.uiState.value.isRegistering)
            runCurrent()
            assertEquals(1, repository.registerCalls)
            completion.complete(AuthOperationResult.AlreadyRegistered)
            advanceUntilIdle()

            assertEquals(OnboardingPhase.Success, viewModel.uiState.value.phase)
            assertEquals(OnboardingUiEvent.NavigateToChatList, event.await())
            assertEquals(1, repository.registerCalls)
        }

    @Test
    fun `registration error is display safe and dismiss keeps nickname`() =
        runTest(dispatcher) {
            val completion = CompletableDeferred<AuthOperationResult>()
            val repository = FakeAuthRepository { completion.await() }
            val viewModel = viewModel(repository)
            viewModelStore.put("onboarding", viewModel)
            viewModel.onAction(OnboardingUiAction.UpdateNickname("  Alex  "))
            viewModel.onAction(OnboardingUiAction.CreateMailboxClicked)
            runCurrent()

            completion.complete(AuthOperationResult.NetworkFailure)
            advanceUntilIdle()

            val errorState = viewModel.uiState.value
            assertEquals(OnboardingPhase.Error, errorState.phase)
            assertEquals("Alex", errorState.nickname)
            assertEquals(OnboardingFailure.ConnectionFailed, errorState.failure)

            viewModel.onAction(OnboardingUiAction.DismissError)

            assertEquals(OnboardingPhase.EditingNickname, viewModel.uiState.value.phase)
            assertEquals("Alex", viewModel.uiState.value.nickname)
            assertNull(viewModel.uiState.value.failure)
        }

    private fun viewModel(repository: FakeAuthRepository) = OnboardingViewModel(RegisterAccountUseCase(repository))

    private class FakeAuthRepository(
        private val registration: suspend () -> AuthOperationResult = { AuthOperationResult.Completed },
    ) : AuthRepository {
        var registerCalls = 0

        override fun observeAccountState(): Flow<AuthAccountState> = emptyFlow()

        override suspend fun register(): AuthOperationResult {
            registerCalls += 1
            return registration()
        }

        override suspend fun login(): AuthOperationResult = AuthOperationResult.Completed

        override suspend fun refreshSenderCertificate(): AuthOperationResult = AuthOperationResult.Completed

        override suspend fun maintainPreKeys(): AuthOperationResult = AuthOperationResult.Completed

        override suspend fun rotateDeliveryKey(): AuthOperationResult = AuthOperationResult.Completed
    }
}
