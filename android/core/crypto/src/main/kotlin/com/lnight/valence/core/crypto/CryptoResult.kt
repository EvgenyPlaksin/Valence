package com.lnight.valence.core.crypto

sealed interface CryptoResult<out T> {
    data class Success<T>(
        val value: T,
    ) : CryptoResult<T>

    data class Failure(
        val reason: CryptoFailure,
    ) : CryptoResult<Nothing>
}

enum class CryptoFailure {
    MissingState,
    MissingKeyAlias,
    InvalidInput,
    InvalidKey,
    InvalidCertificate,
    ExpiredCertificate,
    InvalidSignature,
    UntrustedIdentity,
    IdentityChanged,
    DuplicateMessage,
    CryptographicOperation,
    StorageFailure,
    IntegrityCheckFailed,
    PayloadTooLarge,
}
