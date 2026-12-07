package com.lnight.valence.core.model

sealed interface ContactImportResult {
    data class Added(
        val contactId: ContactId,
    ) : ContactImportResult

    data class Updated(
        val contactId: ContactId,
        val resumedOutboxCount: Int,
    ) : ContactImportResult

    data object InvalidInvite : ContactImportResult

    data object SelfContact : ContactImportResult

    data object Duplicate : ContactImportResult

    data object AccountUnavailable : ContactImportResult

    data object PersistenceFailure : ContactImportResult
}

sealed interface SessionSetupResult {
    data object Established : SessionSetupResult

    data object AlreadyEstablished : SessionSetupResult

    data object IdentityChanged : SessionSetupResult

    data object Blocked : SessionSetupResult

    data object ContactBlocked : SessionSetupResult

    data object UnknownContact : SessionSetupResult

    data object AccountUnavailable : SessionSetupResult

    data object StaleDeliveryKey : SessionSetupResult

    data class RateLimited(
        val retryAfterSeconds: Long?,
    ) : SessionSetupResult

    data object InvalidBundle : SessionSetupResult

    data object CryptographicFailure : SessionSetupResult

    data object PersistenceFailure : SessionSetupResult

    data object NetworkFailure : SessionSetupResult
}

data class ContactSafetyNumber(
    val digits: String,
    val scannableFingerprintBytes: ByteArray,
)

sealed interface ContactSafetyNumberResult {
    data class Available(
        val value: ContactSafetyNumber,
    ) : ContactSafetyNumberResult

    data object UnknownContact : ContactSafetyNumberResult

    data object IdentityUnavailable : ContactSafetyNumberResult

    data object CryptographicFailure : ContactSafetyNumberResult
}

enum class IdentityChangeConfirmation {
    ACCEPT_UNVERIFIED,
    VERIFY_SAFETY_NUMBER,
}

sealed interface IdentityChangeConfirmationResult {
    data object Confirmed : IdentityChangeConfirmationResult

    data object NoPendingIdentity : IdentityChangeConfirmationResult

    data object UnknownContact : IdentityChangeConfirmationResult

    data object PersistenceFailure : IdentityChangeConfirmationResult
}

data class ContactIdentityChangedEvent(
    val contactId: ContactId,
    val mailboxId: MailboxId,
)
