package com.lnight.valence.core.model

sealed interface OwnInviteResult {
    data class Available(
        val invite: String,
    ) : OwnInviteResult

    data object AccountUnavailable : OwnInviteResult

    data object DeliveryKeyUnavailable : OwnInviteResult

    data object PersistenceFailure : OwnInviteResult
}
