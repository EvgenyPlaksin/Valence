package com.lnight.valence.features.auth.impl

import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.model.auth.AccountRegistrationState
import com.lnight.valence.core.model.repository.AuthRepository
import com.lnight.valence.features.auth.api.AuthSessionObserver
import com.lnight.valence.features.auth.api.AuthState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class AuthSessionObserverImpl
    @Inject
    constructor(
        repository: AuthRepository,
        dispatchers: DispatcherProvider,
    ) : AuthSessionObserver {
        private val mutableState = MutableStateFlow<AuthState>(AuthState.Loading)
        override val state: StateFlow<AuthState> = mutableState.asStateFlow()

        init {
            CoroutineScope(SupervisorJob() + dispatchers.default).launch {
                repository.observeAccountState().collect { account ->
                    mutableState.value =
                        when (account.registrationState) {
                            AccountRegistrationState.Unregistered -> {
                                AuthState.SignedOut
                            }

                            AccountRegistrationState.Pending -> {
                                AuthState.RegistrationPending
                            }

                            AccountRegistrationState.Registered -> {
                                account.mailboxId?.let(AuthState::SignedIn) ?: AuthState.SignedOut
                            }
                        }
                }
            }
        }
    }
