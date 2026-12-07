package com.lnight.valence.features.settings.impl.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnight.valence.core.model.AccentKey
import com.lnight.valence.core.model.AppPreferences
import com.lnight.valence.core.model.OwnInviteResult
import com.lnight.valence.core.model.PreferencesUpdateResult
import com.lnight.valence.core.model.ThemeMode
import com.lnight.valence.core.model.auth.AuthOperationResult
import com.lnight.valence.features.settings.impl.domain.CanEnableAppLockUseCase
import com.lnight.valence.features.settings.impl.domain.GetOwnInviteUseCase
import com.lnight.valence.features.settings.impl.domain.ObserveBlockedContactsUseCase
import com.lnight.valence.features.settings.impl.domain.ObservePreferencesUseCase
import com.lnight.valence.features.settings.impl.domain.RotateDeliveryKeyUseCase
import com.lnight.valence.features.settings.impl.domain.UnblockContactUseCase
import com.lnight.valence.features.settings.impl.domain.UpdatePreferencesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val observePreferences: ObservePreferencesUseCase,
        private val updatePreferences: UpdatePreferencesUseCase,
        private val getOwnInvite: GetOwnInviteUseCase,
        private val rotateDeliveryKey: RotateDeliveryKeyUseCase,
        private val canEnableAppLock: CanEnableAppLockUseCase,
        private val observeBlockedContacts: ObserveBlockedContactsUseCase,
        private val unblockContact: UnblockContactUseCase,
    ) : ViewModel() {
        private val mutableUiState = MutableStateFlow(SettingsUiState())
        val uiState = mutableUiState.asStateFlow()

        private val eventChannel = Channel<SettingsUiEvent>(Channel.BUFFERED)
        val events = eventChannel.receiveAsFlow()
        private var nicknameJob: Job? = null

        init {
            viewModelScope.launch {
                observePreferences()
                    .catch {
                        mutableUiState.value =
                            mutableUiState.value.copy(
                                isLoading = false,
                                error = SettingsError.LoadFailed,
                            )
                    }.collect { preferences ->
                        mutableUiState.value =
                            mutableUiState.value.copy(
                                preferences = preferences,
                                isLoading = false,
                            )
                        loadInvite(preferences.nickname)
                    }
                viewModelScope.launch {
                    observeBlockedContacts()
                        .catch {
                            mutableUiState.value =
                                mutableUiState.value.copy(error = SettingsError.LoadFailed)
                        }.collect { contacts ->
                            mutableUiState.value = mutableUiState.value.copy(blockedContacts = contacts)
                        }
                }
            }
        }

        fun onAction(action: SettingsUiAction) {
            when (action) {
                is SettingsUiAction.Load -> {
                    mutableUiState.value = mutableUiState.value.copy(mailboxId = action.mailboxId)
                }

                is SettingsUiAction.UpdateNickname -> {
                    updateNickname(action.value)
                }

                else -> {
                    handleSettingsAction(action)
                }
            }
        }

        private fun handleSettingsAction(action: SettingsUiAction) {
            when (action) {
                is SettingsUiAction.SetDynamicColor,
                is SettingsUiAction.SelectAccent,
                is SettingsUiAction.SelectTheme,
                -> handleAppearanceAction(action)

                is SettingsUiAction.SetAppLock,
                is SettingsUiAction.SetAppLockTimeout,
                -> handleAppLockAction(action)

                else -> handleSecondarySettingsAction(action)
            }
        }

        private fun handleAppearanceAction(action: SettingsUiAction) {
            when (action) {
                is SettingsUiAction.SetDynamicColor -> {
                    persistPreferences { it.copy(dynamicColor = action.enabled) }
                }

                is SettingsUiAction.SelectAccent -> {
                    persistPreferences { it.copy(dynamicColor = false, accentKey = action.accent) }
                }

                is SettingsUiAction.SelectTheme -> {
                    persistPreferences { it.copy(themeMode = action.theme) }
                }

                else -> {}
            }
        }

        private fun handleAppLockAction(action: SettingsUiAction) {
            when (action) {
                is SettingsUiAction.SetAppLock -> {
                    setAppLock(action.enabled)
                }

                is SettingsUiAction.SetAppLockTimeout -> {
                    if (action.timeoutMinutes in APP_LOCK_TIMEOUTS) {
                        persistPreferences { it.copy(appLockTimeoutMinutes = action.timeoutMinutes) }
                    }
                }

                else -> {}
            }
        }

        private fun handleSecondarySettingsAction(action: SettingsUiAction) {
            when (action) {
                SettingsUiAction.ShowRotateConfirmation -> {
                    updateUiState { it.copy(isRotateConfirmationVisible = true) }
                }

                SettingsUiAction.DismissRotateConfirmation -> {
                    updateUiState { it.copy(isRotateConfirmationVisible = false) }
                }

                SettingsUiAction.ConfirmRotateDeliveryKey -> {
                    rotateKey()
                }

                SettingsUiAction.ShowAbout -> {
                    updateUiState { it.copy(isAboutVisible = true) }
                }

                SettingsUiAction.DismissAbout -> {
                    updateUiState { it.copy(isAboutVisible = false) }
                }

                SettingsUiAction.ShowBlockedContacts -> {
                    updateUiState { it.copy(isBlockedContactsVisible = true) }
                }

                SettingsUiAction.DismissBlockedContacts -> {
                    updateUiState { it.copy(isBlockedContactsVisible = false) }
                }

                is SettingsUiAction.UnblockContact -> {
                    viewModelScope.launch {
                        if (!unblockContact(action.contactId)) {
                            updateUiState { it.copy(error = SettingsError.LoadFailed) }
                        }
                    }
                }

                SettingsUiAction.DismissError -> {
                    updateUiState { it.copy(error = null) }
                }

                is SettingsUiAction.Load,
                is SettingsUiAction.UpdateNickname,
                is SettingsUiAction.SetDynamicColor,
                is SettingsUiAction.SelectAccent,
                is SettingsUiAction.SelectTheme,
                is SettingsUiAction.SetAppLock,
                is SettingsUiAction.SetAppLockTimeout,
                -> {}
            }
        }

        private fun setAppLock(enabled: Boolean) {
            if (!enabled || canEnableAppLock()) {
                persistPreferences { it.copy(appLockEnabled = enabled) }
            } else {
                eventChannel.trySend(SettingsUiEvent.AppLockRequiresDeviceLock)
            }
        }

        private fun updateNickname(value: String) {
            val nickname = value.take(MAX_NICKNAME_LENGTH)
            mutableUiState.value =
                mutableUiState.value.copy(
                    preferences = mutableUiState.value.preferences.copy(nickname = nickname.ifBlank { null }),
                    error = null,
                )
            nicknameJob?.cancel()
            nicknameJob =
                viewModelScope.launch {
                    delay(NICKNAME_SAVE_DELAY_MILLIS)
                    persistPreferences { it.copy(nickname = nickname.ifBlank { null }) }
                    loadInvite(nickname.ifBlank { null })
                }
        }

        private fun persistPreferences(transform: (AppPreferences) -> AppPreferences) {
            viewModelScope.launch {
                when (updatePreferences(transform)) {
                    PreferencesUpdateResult.Saved -> {
                    }

                    PreferencesUpdateResult.PersistenceFailure -> {
                        updateUiState { it.copy(error = SettingsError.LoadFailed) }
                    }
                }
            }
        }

        private fun updateUiState(transform: (SettingsUiState) -> SettingsUiState) {
            mutableUiState.value = transform(mutableUiState.value)
        }

        private fun rotateKey() {
            if (mutableUiState.value.isRotating) return
            mutableUiState.value =
                mutableUiState.value.copy(
                    isRotating = true,
                    isRotateConfirmationVisible = false,
                    error = null,
                )
            viewModelScope.launch {
                when (rotateDeliveryKey()) {
                    AuthOperationResult.Completed -> {
                        loadInvite(mutableUiState.value.preferences.nickname)
                        mutableUiState.value = mutableUiState.value.copy(isRotating = false)
                        eventChannel.send(SettingsUiEvent.DeliveryKeyRotated)
                    }

                    AuthOperationResult.AlreadyRegistered,
                    AuthOperationResult.NotRegistered,
                    AuthOperationResult.Unauthorized,
                    AuthOperationResult.NetworkFailure,
                    AuthOperationResult.InvalidServerResponse,
                    AuthOperationResult.LocalStateUnavailable,
                    AuthOperationResult.KeyMaterialFailure,
                    AuthOperationResult.PreKeyIdsExhausted,
                    -> {
                        mutableUiState.value =
                            mutableUiState.value.copy(
                                isRotating = false,
                                error = SettingsError.RotationFailed,
                            )
                    }
                }
            }
        }

        private suspend fun loadInvite(nickname: String?) {
            when (val result = getOwnInvite(nickname)) {
                is OwnInviteResult.Available -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            inviteLink = result.invite,
                            error = null,
                        )
                }

                OwnInviteResult.AccountUnavailable,
                OwnInviteResult.DeliveryKeyUnavailable,
                OwnInviteResult.PersistenceFailure,
                -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            inviteLink = null,
                            error = SettingsError.InviteUnavailable,
                        )
                }
            }
        }

        private companion object {
            const val MAX_NICKNAME_LENGTH = 32
            const val NICKNAME_SAVE_DELAY_MILLIS = 180L
            val APP_LOCK_TIMEOUTS = setOf(0, 1, 5)
        }
    }
