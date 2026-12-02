package com.lnight.valence.core.network.http

data class NetworkPreKey(
    val id: Int,
    val publicKey: ByteArray,
    val signature: ByteArray? = null,
)

data class RegistrationPayload(
    val challenge: String,
    val mailboxId: String,
    val identityKey: ByteArray,
    val signedPreKey: NetworkPreKey,
    val kyberPreKey: NetworkPreKey,
    val oneTimePreKeys: List<NetworkPreKey>,
    val oneTimeKyberPreKeys: List<NetworkPreKey>,
    val deliveryKeyHash: ByteArray,
    val proof: ByteArray,
)

data class LoginPayload(
    val mailboxId: String,
    val challenge: String,
    val signature: ByteArray,
)

data class NetworkChallenge(
    val challenge: String,
    val expiresAtMillis: Long,
)

data class NetworkAccessToken(
    val value: String,
    val expiresAtMillis: Long,
)

data class NetworkKeyStatus(
    val oneTimeRemaining: Int,
    val oneTimeKyberRemaining: Int,
)

data class NetworkSenderCertificate(
    val certificate: ByteArray,
    val expiresAtMillis: Long,
)

internal const val MAX_ENVELOPE_BYTES = 65_536

sealed interface NetworkResult<out T> {
    data class Success<T>(
        val value: T,
        val statusCode: Int,
    ) : NetworkResult<T>

    data class HttpFailure(
        val statusCode: Int,
    ) : NetworkResult<Nothing>

    data object InvalidResponse : NetworkResult<Nothing>

    data object TransportFailure : NetworkResult<Nothing>
}
