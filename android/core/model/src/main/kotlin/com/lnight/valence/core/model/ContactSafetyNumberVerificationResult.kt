package com.lnight.valence.core.model

sealed interface ContactSafetyNumberVerificationResult {
    data object Verified : ContactSafetyNumberVerificationResult

    data object UnknownContact : ContactSafetyNumberVerificationResult

    data object NotTofu : ContactSafetyNumberVerificationResult

    data object IdentityUnavailable : ContactSafetyNumberVerificationResult

    data object CryptographicFailure : ContactSafetyNumberVerificationResult

    data object PersistenceFailure : ContactSafetyNumberVerificationResult
}
