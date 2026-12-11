package com.lnight.valence.core.model

sealed interface ScannedSafetyNumberVerificationResult {
    data object Verified : ScannedSafetyNumberVerificationResult

    data object Mismatch : ScannedSafetyNumberVerificationResult

    data object InvalidFormat : ScannedSafetyNumberVerificationResult

    data object UnknownContact : ScannedSafetyNumberVerificationResult

    data object NotVerifiable : ScannedSafetyNumberVerificationResult

    data object IdentityUnavailable : ScannedSafetyNumberVerificationResult

    data object IdentityChanged : ScannedSafetyNumberVerificationResult

    data object CryptographicFailure : ScannedSafetyNumberVerificationResult

    data object PersistenceFailure : ScannedSafetyNumberVerificationResult
}
