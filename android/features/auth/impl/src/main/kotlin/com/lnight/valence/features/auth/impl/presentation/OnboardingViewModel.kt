package com.lnight.valence.features.auth.impl.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnight.valence.core.model.PreferencesUpdateResult
import com.lnight.valence.core.model.auth.AuthOperationResult
import com.lnight.valence.features.auth.impl.domain.RegisterAccountUseCase
import com.lnight.valence.features.auth.impl.domain.SaveOnboardingNicknameUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel
    @Inject
    constructor(
        private val registerAccount: RegisterAccountUseCase,
        private val saveNickname: SaveOnboardingNicknameUseCase,
    ) : ViewModel() {
        private val mutableUiState = MutableStateFlow(OnboardingUiState())
        val uiState: StateFlow<OnboardingUiState> = mutableUiState.asStateFlow()

        private val eventChannel = Channel<OnboardingUiEvent>(Channel.BUFFERED)
        val events = eventChannel.receiveAsFlow()

        fun onAction(action: OnboardingUiAction) {
            when (action) {
                is OnboardingUiAction.UpdateNickname -> updateNickname(action.value)
                OnboardingUiAction.CreateMailboxClicked -> createMailbox()
                OnboardingUiAction.DismissError -> dismissError()
            }
        }

        private fun updateNickname(value: String) {
            if (mutableUiState.value.isRegistering) return
            mutableUiState.value = mutableUiState.value.withNickname(value)
        }

        private fun createMailbox() {
            val currentState = mutableUiState.value
            if (currentState.isRegistering || currentState.phase == OnboardingPhase.Success) return
            mutableUiState.value = currentState.forRegistration()
            viewModelScope.launch {
                val result = registerAccount()
                when (result) {
                    AuthOperationResult.Completed,
                    AuthOperationResult.AlreadyRegistered,
                    -> {
                        when (saveNickname(mutableUiState.value.normalizedNickname)) {
                            PreferencesUpdateResult.Saved -> {
                                mutableUiState.value = mutableUiState.value.copy(phase = OnboardingPhase.Success)
                                eventChannel.send(OnboardingUiEvent.NavigateToChatList)
                            }

                            PreferencesUpdateResult.PersistenceFailure -> {
                                mutableUiState.value =
                                    mutableUiState.value.copy(
                                        phase = OnboardingPhase.Error,
                                        failure = OnboardingFailure.PreferencesSaveFailed,
                                    )
                            }
                        }
                    }

                    else -> {
                        mutableUiState.value =
                            mutableUiState.value.copy(
                                phase = OnboardingPhase.Error,
                                failure = result.registrationFailure(),
                            )
                    }
                }
            }
        }

        private fun dismissError() {
            val currentState = mutableUiState.value
            if (currentState.phase != OnboardingPhase.Error) return
            mutableUiState.value =
                currentState.copy(
                    phase =
                        if (currentState.nickname.isBlank()) {
                            OnboardingPhase.Idle
                        } else {
                            OnboardingPhase.EditingNickname
                        },
                    failure = null,
                )
        }
    }

private fun AuthOperationResult.registrationFailure(): OnboardingFailure =
    when (this) {
        AuthOperationResult.Unauthorized -> OnboardingFailure.VerificationFailed

        AuthOperationResult.NetworkFailure -> OnboardingFailure.ConnectionFailed

        AuthOperationResult.InvalidServerResponse -> OnboardingFailure.RegistrationFailed

        AuthOperationResult.LocalStateUnavailable,
        AuthOperationResult.KeyMaterialFailure,
        AuthOperationResult.PreKeyIdsExhausted,
        AuthOperationResult.NotRegistered,
        AuthOperationResult.Completed,
        AuthOperationResult.AlreadyRegistered,
        -> OnboardingFailure.RegistrationFailed
    }
