package com.lnight.valence.core.network.http

import com.lnight.valence.protocol.Base64Url
import com.lnight.valence.protocol.ProtocolHeaders
import com.lnight.valence.protocol.ProtocolRoutes
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_NO_CONTENT = 204

@Singleton
internal class AnonymousAuthApiImpl
    @Inject
    constructor(
        private val clients: ValenceHttpClients,
        private val executor: AnonymousRequestExecutor,
        private val mapper: ProtocolNetworkMapper,
    ) : AnonymousAuthApi {
        @Suppress("SwallowedException")
        override fun decodeChallengeBytes(challenge: String): ByteArray? =
            try {
                Base64Url.decode(challenge)
            } catch (failure: IllegalArgumentException) {
                null
            }

        override suspend fun challenge(): NetworkResult<NetworkChallenge> =
            execute(
                Request
                    .Builder()
                    .url(clients.url(ProtocolRoutes.AUTH_CHALLENGE))
                    .post(ByteArray(0).toRequestBody(null)),
            ) { mapper.decodeChallenge(it) }

        override suspend fun register(payload: RegistrationPayload): NetworkResult<NetworkAccessToken> =
            execute(
                Request
                    .Builder()
                    .url(clients.url(ProtocolRoutes.REGISTER))
                    .jsonBody(mapper.encodeRegistration(payload)),
            ) { mapper.decodeAccessToken(it) }

        override suspend fun login(payload: LoginPayload): NetworkResult<NetworkAccessToken> =
            execute(
                Request
                    .Builder()
                    .url(clients.url(ProtocolRoutes.AUTH_TOKEN))
                    .jsonBody(mapper.encodeLogin(payload)),
            ) { mapper.decodeAccessToken(it) }

        override suspend fun registrationProof(
            challenge: ByteArray,
            mailboxId: String,
            identityKey: ByteArray,
            deliveryKeyHash: ByteArray,
        ): ByteArray = mapper.registrationProof(challenge, mailboxId, identityKey, deliveryKeyHash)

        override suspend fun loginProof(
            challenge: ByteArray,
            mailboxId: String,
        ): ByteArray = mapper.loginProof(challenge, mailboxId)

        private suspend fun <T> execute(
            request: Request.Builder,
            decode: (String) -> T?,
        ): NetworkResult<T> =
            when (val result = executor.execute(request.build())) {
                RawHttpResult.RejectedAuthorization -> {
                    NetworkResult.InvalidResponse
                }

                RawHttpResult.Unauthorized -> {
                    NetworkResult.HttpFailure(HTTP_UNAUTHORIZED)
                }

                RawHttpResult.TransportFailure -> {
                    NetworkResult.TransportFailure
                }

                is RawHttpResult.Response -> {
                    result.response.use { response ->
                        response.body?.string()?.let(decode)?.let {
                            NetworkResult.Success(it, response.code)
                        } ?: if (response.isSuccessful) {
                            NetworkResult.InvalidResponse
                        } else {
                            NetworkResult.HttpFailure(response.code)
                        }
                    }
                }
            }
    }

@Singleton
internal class SenderCertificateApiImpl
    @Inject
    constructor(
        private val clients: ValenceHttpClients,
        private val executor: AuthenticatedRequestExecutor,
        private val mapper: ProtocolNetworkMapper,
    ) : SenderCertificateApi {
        override suspend fun fetch(): NetworkResult<NetworkSenderCertificate> =
            execute(
                { token ->
                    Request
                        .Builder()
                        .url(clients.url(ProtocolRoutes.SENDER_CERTIFICATE))
                        .header("Authorization", "Bearer $token")
                        .get()
                        .build()
                },
                mapper::decodeCertificate,
            )

        private suspend fun <T> execute(
            request: (String) -> Request,
            decode: (String) -> T?,
        ): NetworkResult<T> =
            when (val result = executor.execute(request)) {
                RawHttpResult.RejectedAuthorization -> {
                    NetworkResult.InvalidResponse
                }

                RawHttpResult.Unauthorized -> {
                    NetworkResult.HttpFailure(HTTP_UNAUTHORIZED)
                }

                RawHttpResult.TransportFailure -> {
                    NetworkResult.TransportFailure
                }

                is RawHttpResult.Response -> {
                    result.response.use { response ->
                        response.body?.string()?.let(decode)?.let {
                            NetworkResult.Success(it, response.code)
                        }
                            ?: if (response.isSuccessful) {
                                NetworkResult.InvalidResponse
                            } else {
                                NetworkResult.HttpFailure(
                                    response.code,
                                )
                            }
                    }
                }
            }
    }

@Singleton
internal class KeyManagementApiImpl
    @Inject
    constructor(
        private val clients: ValenceHttpClients,
        private val executor: AuthenticatedRequestExecutor,
        private val mapper: ProtocolNetworkMapper,
    ) : KeyManagementApi {
        override suspend fun status(): NetworkResult<NetworkKeyStatus> =
            execute(
                { token ->
                    Request
                        .Builder()
                        .url(clients.url(ProtocolRoutes.KEYS_STATUS))
                        .header("Authorization", "Bearer $token")
                        .get()
                        .build()
                },
                mapper::decodeStatus,
            )

        override suspend fun replaceSignedPreKeys(
            signedPreKey: NetworkPreKey,
            kyberPreKey: NetworkPreKey,
        ): NetworkResult<Unit> =
            executeEmpty { token ->
                Request
                    .Builder()
                    .url(clients.url(ProtocolRoutes.KEYS_SIGNED))
                    .header("Authorization", "Bearer $token")
                    .putJsonBody(mapper.encodeReplaceSigned(signedPreKey, kyberPreKey))
                    .build()
            }

        override suspend fun uploadOneTimePreKeys(preKeys: List<NetworkPreKey>): NetworkResult<NetworkKeyStatus> =
            execute(
                { token ->
                    Request
                        .Builder()
                        .url(clients.url(ProtocolRoutes.KEYS_ONE_TIME))
                        .header("Authorization", "Bearer $token")
                        .jsonBody(mapper.encodeOneTime(preKeys))
                        .build()
                },
                mapper::decodeStatus,
            )

        override suspend fun uploadOneTimeKyberPreKeys(preKeys: List<NetworkPreKey>): NetworkResult<NetworkKeyStatus> =
            execute(
                { token ->
                    Request
                        .Builder()
                        .url(clients.url(ProtocolRoutes.KEYS_KYBER_ONE_TIME))
                        .header("Authorization", "Bearer $token")
                        .jsonBody(mapper.encodeOneTimeKyber(preKeys))
                        .build()
                },
                mapper::decodeStatus,
            )

        override suspend fun updateDeliveryKey(deliveryKeyHash: ByteArray): NetworkResult<Unit> =
            executeEmpty { token ->
                Request
                    .Builder()
                    .url(clients.url(ProtocolRoutes.KEYS_DELIVERY))
                    .header("Authorization", "Bearer $token")
                    .putJsonBody(mapper.encodeDeliveryKey(deliveryKeyHash))
                    .build()
            }

        private suspend fun <T> execute(
            request: (String) -> Request,
            decode: (String) -> T?,
        ): NetworkResult<T> =
            when (val result = executor.execute(request)) {
                RawHttpResult.RejectedAuthorization -> {
                    NetworkResult.InvalidResponse
                }

                RawHttpResult.Unauthorized -> {
                    NetworkResult.HttpFailure(HTTP_UNAUTHORIZED)
                }

                RawHttpResult.TransportFailure -> {
                    NetworkResult.TransportFailure
                }

                is RawHttpResult.Response -> {
                    result.response.use { response ->
                        response.body?.string()?.let(decode)?.let {
                            NetworkResult.Success(it, response.code)
                        }
                            ?: if (response.isSuccessful) {
                                NetworkResult.InvalidResponse
                            } else {
                                NetworkResult.HttpFailure(
                                    response.code,
                                )
                            }
                    }
                }
            }

        private suspend fun executeEmpty(request: (String) -> Request): NetworkResult<Unit> =
            when (val result = executor.execute(request)) {
                RawHttpResult.RejectedAuthorization -> {
                    NetworkResult.InvalidResponse
                }

                RawHttpResult.Unauthorized -> {
                    NetworkResult.HttpFailure(HTTP_UNAUTHORIZED)
                }

                RawHttpResult.TransportFailure -> {
                    NetworkResult.TransportFailure
                }

                is RawHttpResult.Response -> {
                    result.response.use { response ->
                        if (response.code == HTTP_NO_CONTENT) {
                            NetworkResult.Success(Unit, response.code)
                        } else {
                            NetworkResult.HttpFailure(response.code)
                        }
                    }
                }
            }
    }

@Singleton
internal class AnonymousDeliveryApiImpl
    @Inject
    constructor(
        private val clients: ValenceHttpClients,
        private val executor: AnonymousRequestExecutor,
        private val mapper: ProtocolNetworkMapper,
    ) : AnonymousDeliveryApi {
        override suspend fun send(
            mailboxId: String,
            deliveryKey: ByteArray,
            envelope: ByteArray,
        ): NetworkResult<Long> =
            execute(
                Request
                    .Builder()
                    .url(clients.url("v1/messages/${mailboxId.encodeURLSegment()}"))
                    .header("X-Delivery-Key", Base64Url.encode(deliveryKey))
                    .jsonBody(mapper.encodeSend(envelope)),
            ) { mapper.decodeSend(it) }

        private suspend fun <T> execute(
            request: Request.Builder,
            decode: (String) -> T?,
        ): NetworkResult<T> =
            when (val result = executor.execute(request.build())) {
                RawHttpResult.RejectedAuthorization -> {
                    NetworkResult.InvalidResponse
                }

                RawHttpResult.Unauthorized -> {
                    NetworkResult.HttpFailure(HTTP_UNAUTHORIZED)
                }

                RawHttpResult.TransportFailure -> {
                    NetworkResult.TransportFailure
                }

                is RawHttpResult.Response -> {
                    result.response.use { response ->
                        response.body?.string()?.let(decode)?.let {
                            NetworkResult.Success(it, response.code)
                        }
                            ?: if (response.isSuccessful) {
                                NetworkResult.InvalidResponse
                            } else {
                                NetworkResult.HttpFailure(response.code)
                            }
                    }
                }
            }
    }

@Singleton
internal class PreKeyApiImpl
    @Inject
    constructor(
        private val clients: ValenceHttpClients,
        private val executor: AnonymousRequestExecutor,
        private val mapper: ProtocolNetworkMapper,
    ) : PreKeyApi {
        override suspend fun fetchPreKeyBundle(
            mailboxId: String,
            deliveryKey: ByteArray,
        ): PreKeyApiResult =
            when (
                val result =
                    executor.execute(
                        Request
                            .Builder()
                            .url(
                                clients.url(
                                    ProtocolRoutes.PRE_KEYS.replace(
                                        "{mailboxId}",
                                        mailboxId.encodeURLSegment(),
                                    ),
                                ),
                            ).header("X-Delivery-Key", Base64Url.encode(deliveryKey))
                            .get()
                            .build(),
                    )
            ) {
                RawHttpResult.RejectedAuthorization -> {
                    PreKeyApiResult.InvalidResponse
                }

                RawHttpResult.Unauthorized -> {
                    PreKeyApiResult.Unauthorized
                }

                RawHttpResult.TransportFailure -> {
                    PreKeyApiResult.TransportFailure
                }

                is RawHttpResult.Response -> {
                    result.response.use { response ->
                        when {
                            response.code == HTTP_UNAUTHORIZED -> {
                                PreKeyApiResult.Unauthorized
                            }

                            response.code == HTTP_TOO_MANY_REQUESTS -> {
                                PreKeyApiResult.RateLimited(
                                    response
                                        .header(ProtocolHeaders.RETRY_AFTER)
                                        ?.toLongOrNull()
                                        ?.takeIf { it >= 0 },
                                )
                            }

                            !response.isSuccessful -> {
                                PreKeyApiResult.HttpFailure(response.code)
                            }

                            else -> {
                                val bundle = response.body?.string()?.let(mapper::decodeBundle)
                                if (bundle == null) PreKeyApiResult.InvalidResponse else PreKeyApiResult.Success(bundle)
                            }
                        }
                    }
                }
            }
    }

@Suppress("MagicNumber")
private fun String.encodeURLSegment(): String =
    encodeToByteArray().joinToString("") { byte ->
        val value = byte.toInt() and 0xff
        if (value.isUnreservedUrlByte()) {
            value.toChar().toString()
        } else {
            "%%%02X".format(value)
        }
    }

@Suppress("MagicNumber")
private fun Int.isUnreservedUrlByte(): Boolean =
    this in 'a'.code..'z'.code ||
        this in 'A'.code..'Z'.code ||
        this in '0'.code..'9'.code ||
        this == '_'.code ||
        this == '-'.code

private const val HTTP_TOO_MANY_REQUESTS = 429

private fun ByteArray.toRequestBody(mediaType: okhttp3.MediaType?): okhttp3.RequestBody =
    okhttp3.RequestBody.create(mediaType, this)
