package com.lnight.valence.core.model.auth

import com.lnight.valence.core.model.MailboxId

enum class AccountRegistrationState {
    Unregistered,
    Pending,
    Registered,
}

data class AuthAccountState(
    val mailboxId: MailboxId?,
    val registrationState: AccountRegistrationState,
)

sealed interface AuthOperationResult {
    data object Completed : AuthOperationResult

    data object AlreadyRegistered : AuthOperationResult

    data object NotRegistered : AuthOperationResult

    data object Unauthorized : AuthOperationResult

    data object NetworkFailure : AuthOperationResult

    data object InvalidServerResponse : AuthOperationResult

    data object LocalStateUnavailable : AuthOperationResult

    data object KeyMaterialFailure : AuthOperationResult

    data object PreKeyIdsExhausted : AuthOperationResult
}
