package com.lnight.valence.core.network.http

interface AnonymousAuthApi {
    fun decodeChallengeBytes(challenge: String): ByteArray?

    suspend fun challenge(): NetworkResult<NetworkChallenge>

    suspend fun register(payload: RegistrationPayload): NetworkResult<NetworkAccessToken>

    suspend fun login(payload: LoginPayload): NetworkResult<NetworkAccessToken>

    suspend fun registrationProof(
        challenge: ByteArray,
        mailboxId: String,
        identityKey: ByteArray,
        deliveryKeyHash: ByteArray,
    ): ByteArray

    suspend fun loginProof(
        challenge: ByteArray,
        mailboxId: String,
    ): ByteArray
}

interface AuthenticatedTokenProvider {
    suspend fun token(): String?

    suspend fun refreshAfterUnauthorized(rejectedToken: String): String?
}

interface SenderCertificateApi {
    suspend fun fetch(): NetworkResult<NetworkSenderCertificate>
}

interface KeyManagementApi {
    suspend fun status(): NetworkResult<NetworkKeyStatus>

    suspend fun replaceSignedPreKeys(
        signedPreKey: NetworkPreKey,
        kyberPreKey: NetworkPreKey,
    ): NetworkResult<Unit>

    suspend fun uploadOneTimePreKeys(preKeys: List<NetworkPreKey>): NetworkResult<NetworkKeyStatus>

    suspend fun uploadOneTimeKyberPreKeys(preKeys: List<NetworkPreKey>): NetworkResult<NetworkKeyStatus>

    suspend fun updateDeliveryKey(deliveryKeyHash: ByteArray): NetworkResult<Unit>
}

interface AnonymousDeliveryApi {
    suspend fun send(
        mailboxId: String,
        deliveryKey: ByteArray,
        envelope: ByteArray,
    ): AnonymousSendResult
}

sealed interface AnonymousSendResult {
    data class Accepted(
        val serverTsMillis: Long,
    ) : AnonymousSendResult

    data object Unauthorized : AnonymousSendResult

    data class RateLimited(
        val retryAfterSeconds: Long?,
    ) : AnonymousSendResult

    data class PermanentFailure(
        val statusCode: Int,
    ) : AnonymousSendResult

    data class TransientFailure(
        val statusCode: Int?,
    ) : AnonymousSendResult

    data object TransportFailure : AnonymousSendResult

    data object InvalidResponse : AnonymousSendResult
}

interface PreKeyApi {
    suspend fun fetchPreKeyBundle(
        mailboxId: String,
        deliveryKey: ByteArray,
    ): PreKeyApiResult
}

sealed interface PreKeyApiResult {
    data class Success(
        val bundle: NetworkPreKeyBundle,
    ) : PreKeyApiResult

    data object Unauthorized : PreKeyApiResult

    data class RateLimited(
        val retryAfterSeconds: Long?,
    ) : PreKeyApiResult

    data class HttpFailure(
        val statusCode: Int,
    ) : PreKeyApiResult

    data object InvalidResponse : PreKeyApiResult

    data object TransportFailure : PreKeyApiResult
}

data class NetworkPreKeyBundle(
    val identityKey: ByteArray,
    val signedPreKey: NetworkPreKey,
    val kyberPreKey: NetworkPreKey,
    val oneTimePreKey: NetworkPreKey?,
)
