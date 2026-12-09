package com.lnight.valence.features.auth.impl.presentation

import androidx.lifecycle.ViewModelStore
import com.lnight.valence.core.model.AppPreferences
import com.lnight.valence.core.model.PreferencesUpdateResult
import com.lnight.valence.core.model.auth.AuthAccountState
import com.lnight.valence.core.model.auth.AuthOperationResult
import com.lnight.valence.core.model.repository.AuthRepository
import com.lnight.valence.core.model.repository.PreferencesRepository
import com.lnight.valence.features.auth.impl.domain.RegisterAccountUseCase
import com.lnight.valence.features.auth.impl.domain.SaveOnboardingNicknameUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
            val preferencesRepository = FakePreferencesRepository()
            val viewModel = viewModel(repository, preferencesRepository)
            viewModelStore.put("onboarding", viewModel)
            val nickname = "M".repeat(40)
            viewModel.onAction(OnboardingUiAction.UpdateNickname(nickname))

            assertEquals("M".repeat(32), viewModel.uiState.value.nickname)

            viewModel.onAction(OnboardingUiAction.CreateMailboxClicked)
            advanceUntilIdle()

            assertEquals("M".repeat(32), preferencesRepository.preferences.value.nickname)
            assertEquals(OnboardingPhase.Success, viewModel.uiState.value.phase)
        }

    @Test
    fun `successful registration saves trimmed nickname to preferences`() =
        runTest(dispatcher) {
            val preferencesRepository = FakePreferencesRepository()
            val viewModel = viewModel(FakeAuthRepository(), preferencesRepository)
            viewModelStore.put("onboarding", viewModel)

            viewModel.onAction(OnboardingUiAction.UpdateNickname(" Maya "))
            viewModel.onAction(OnboardingUiAction.CreateMailboxClicked)
            advanceUntilIdle()

            assertEquals("Maya", preferencesRepository.preferences.value.nickname)
        }

    @Test
    fun `registration emits a single navigation event and ignores repeat clicks`() =
        runTest(dispatcher) {
            val completion = CompletableDeferred<AuthOperationResult>()
            val repository = FakeAuthRepository { completion.await() }
            val preferencesRepository = FakePreferencesRepository()
            val viewModel = viewModel(repository, preferencesRepository)
            viewModelStore.put("onboarding", viewModel)
            val event = async { viewModel.events.first() }

            viewModel.onAction(OnboardingUiAction.UpdateNickname("Alex"))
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
            assertEquals("Alex", preferencesRepository.preferences.value.nickname)
        }

    @Test
    fun `registration error is display safe and dismiss keeps nickname`() =
        runTest(dispatcher) {
            val completion = CompletableDeferred<AuthOperationResult>()
            val repository = FakeAuthRepository { completion.await() }
            val viewModel = viewModel(repository, FakePreferencesRepository())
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

    private fun viewModel(
        repository: FakeAuthRepository,
        preferencesRepository: FakePreferencesRepository,
    ) = OnboardingViewModel(
        RegisterAccountUseCase(repository),
        SaveOnboardingNicknameUseCase(preferencesRepository),
    )

    private class FakePreferencesRepository : PreferencesRepository {
        val preferences = MutableStateFlow(AppPreferences())

        override fun observe(): Flow<AppPreferences> = preferences

        override suspend fun update(transform: (AppPreferences) -> AppPreferences): PreferencesUpdateResult {
            preferences.value = transform(preferences.value)
            return PreferencesUpdateResult.Saved
        }
    }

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
