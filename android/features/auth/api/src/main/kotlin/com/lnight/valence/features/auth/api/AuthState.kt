package com.lnight.valence.features.auth.api

import com.lnight.valence.core.model.MailboxId

sealed interface AuthState {
    data object Loading : AuthState

    data object SignedOut : AuthState

    data class SignedIn(
        val mailboxId: MailboxId,
    ) : AuthState

    data object RegistrationPending : AuthState
}
