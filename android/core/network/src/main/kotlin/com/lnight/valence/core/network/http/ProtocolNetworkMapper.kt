package com.lnight.valence.core.network.http

import com.lnight.valence.protocol.Base64Url
import com.lnight.valence.protocol.ProtocolJson
import com.lnight.valence.protocol.SignedMessages
import com.lnight.valence.protocol.http.AccessTokenResponse
import com.lnight.valence.protocol.http.AuthChallengeResponse
import com.lnight.valence.protocol.http.AuthTokenRequest
import com.lnight.valence.protocol.http.KeyStatusResponse
import com.lnight.valence.protocol.http.KyberPreKeyDto
import com.lnight.valence.protocol.http.OneTimePreKeyDto
import com.lnight.valence.protocol.http.PreKeyBundleResponse
import com.lnight.valence.protocol.http.RegisterRequest
import com.lnight.valence.protocol.http.ReplaceSignedPreKeysRequest
import com.lnight.valence.protocol.http.SendMessageRequest
import com.lnight.valence.protocol.http.SendMessageResponse
import com.lnight.valence.protocol.http.SenderCertificateResponse
import com.lnight.valence.protocol.http.SignedPreKeyDto
import com.lnight.valence.protocol.http.UpdateDeliveryKeyRequest
import com.lnight.valence.protocol.http.UploadOneTimeKyberPreKeysRequest
import com.lnight.valence.protocol.http.UploadOneTimePreKeysRequest
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import javax.inject.Inject

@Suppress("TooManyFunctions")
internal class ProtocolNetworkMapper
    @Inject
    constructor() {
        fun registrationProof(
            challenge: ByteArray,
            mailboxId: String,
            identityKey: ByteArray,
            deliveryKeyHash: ByteArray,
        ): ByteArray = SignedMessages.register(challenge, mailboxId, identityKey, deliveryKeyHash)

        fun loginProof(
            challenge: ByteArray,
            mailboxId: String,
        ): ByteArray = SignedMessages.login(challenge, mailboxId)

        fun encodeRegistration(payload: RegistrationPayload): String =
            ProtocolJson.json.encodeToString(
                RegisterRequest.serializer(),
                RegisterRequest(
                    challenge = payload.challenge,
                    mailboxId = payload.mailboxId,
                    identityKey = Base64Url.encode(payload.identityKey),
                    signedPreKey = payload.signedPreKey.toSignedDto(),
                    kyberPreKey = payload.kyberPreKey.toKyberDto(),
                    oneTimePreKeys =
                        payload.oneTimePreKeys.map {
                            OneTimePreKeyDto(
                                it.id,
                                Base64Url.encode(it.publicKey),
                            )
                        },
                    oneTimeKyberPreKeys = payload.oneTimeKyberPreKeys.map { it.toKyberDto() },
                    deliveryKeyHash = Base64Url.encode(payload.deliveryKeyHash),
                    proof = Base64Url.encode(payload.proof),
                ),
            )

        fun encodeLogin(payload: LoginPayload): String =
            ProtocolJson.json.encodeToString(
                AuthTokenRequest.serializer(),
                AuthTokenRequest(
                    mailboxId = payload.mailboxId,
                    challenge = payload.challenge,
                    signature = Base64Url.encode(payload.signature),
                ),
            )

        fun encodeReplaceSigned(
            signedPreKey: NetworkPreKey,
            kyberPreKey: NetworkPreKey,
        ): String =
            ProtocolJson.json.encodeToString(
                ReplaceSignedPreKeysRequest.serializer(),
                ReplaceSignedPreKeysRequest(
                    signedPreKey = signedPreKey.toSignedDto(),
                    kyberPreKey = kyberPreKey.toKyberDto(),
                ),
            )

        fun encodeOneTime(preKeys: List<NetworkPreKey>): String =
            ProtocolJson.json.encodeToString(
                UploadOneTimePreKeysRequest.serializer(),
                UploadOneTimePreKeysRequest(
                    oneTimePreKeys = preKeys.map { OneTimePreKeyDto(it.id, Base64Url.encode(it.publicKey)) },
                ),
            )

        fun encodeOneTimeKyber(preKeys: List<NetworkPreKey>): String =
            ProtocolJson.json.encodeToString(
                UploadOneTimeKyberPreKeysRequest.serializer(),
                UploadOneTimeKyberPreKeysRequest(oneTimeKyberPreKeys = preKeys.map { it.toKyberDto() }),
            )

        fun encodeDeliveryKey(hash: ByteArray): String =
            ProtocolJson.json.encodeToString(
                UpdateDeliveryKeyRequest.serializer(),
                UpdateDeliveryKeyRequest(deliveryKeyHash = Base64Url.encode(hash)),
            )

        fun encodeSend(
            envelope: ByteArray,
            ttlSeconds: Long,
        ): String =
            ProtocolJson.json.encodeToString(
                SendMessageRequest.serializer(),
                SendMessageRequest(envelope = Base64Url.encode(envelope), ttlSeconds = ttlSeconds),
            )

        fun decodeChallenge(body: String): NetworkChallenge? =
            decodeVersioned(body, AuthChallengeResponse.serializer())?.let {
                NetworkChallenge(it.challenge, it.expiresAt)
            }

        fun decodeAccessToken(body: String): NetworkAccessToken? =
            decodeVersioned(body, AccessTokenResponse.serializer())?.let {
                NetworkAccessToken(it.accessToken, it.expiresAt)
            }

        fun decodeStatus(body: String): NetworkKeyStatus? =
            decodeVersioned(body, KeyStatusResponse.serializer())?.let {
                NetworkKeyStatus(it.oneTimeRemaining, it.oneTimeKyberRemaining)
            }

        fun decodeCertificate(body: String): NetworkSenderCertificate? =
            decodeVersioned(body, SenderCertificateResponse.serializer())?.let {
                decode(it.certificate)?.let { certificate -> NetworkSenderCertificate(certificate, it.expiresAt) }
            }

        fun decodeSend(body: String): Long? = decodeVersioned(body, SendMessageResponse.serializer())?.serverTs

        fun decodeBundle(body: String): NetworkPreKeyBundle? =
            decodeVersioned(body, PreKeyBundleResponse.serializer())?.let { dto ->
                val identityKey = decode(dto.identityKey) ?: return@let null
                val signedKey = dto.signedPreKey.toNetworkPreKey() ?: return@let null
                val kyberKey = dto.kyberPreKey.toNetworkPreKey() ?: return@let null
                val oneTimeKey = dto.oneTimePreKey?.toNetworkOneTimePreKey()
                NetworkPreKeyBundle(identityKey, signedKey, kyberKey, oneTimeKey)
            }

        private fun NetworkPreKey.toSignedDto(): SignedPreKeyDto =
            SignedPreKeyDto(id, Base64Url.encode(publicKey), signature?.let(Base64Url::encode).orEmpty())

        private fun NetworkPreKey.toKyberDto(): KyberPreKeyDto =
            KyberPreKeyDto(id, Base64Url.encode(publicKey), signature?.let(Base64Url::encode).orEmpty())

        private fun SignedPreKeyDto.toNetworkPreKey(): NetworkPreKey? =
            decode(pub)?.let { publicKey ->
                decode(sig)?.let { signature -> NetworkPreKey(id, publicKey, signature) }
            }

        private fun KyberPreKeyDto.toNetworkPreKey(): NetworkPreKey? =
            decode(pub)?.let { publicKey ->
                decode(sig)?.let { signature -> NetworkPreKey(id, publicKey, signature) }
            }

        private fun OneTimePreKeyDto.toNetworkOneTimePreKey(): NetworkPreKey? =
            decode(pub)?.let { NetworkPreKey(id, it) }

        @Suppress("SwallowedException")
        private fun decode(value: String): ByteArray? =
            try {
                Base64Url.decode(value)
            } catch (failure: IllegalArgumentException) {
                null
            }

        @Suppress("ReturnCount", "SwallowedException")
        private inline fun <reified T> decodeVersioned(
            body: String,
            serializer: kotlinx.serialization.KSerializer<T>,
        ): T? {
            val version =
                try {
                    val root = ProtocolJson.json.parseToJsonElement(body).jsonObject
                    (root["v"] as? JsonPrimitive)
                        ?.takeUnless { it.isString }
                        ?.intOrNull
                } catch (failure: SerializationException) {
                    null
                } catch (failure: IllegalArgumentException) {
                    null
                }
            if (version !in 1..2) return null
            return try {
                ProtocolJson.json.decodeFromString(serializer, body).also { value ->
                    val decodedVersion =
                        (ProtocolJson.json.encodeToJsonElement(serializer, value) as? JsonObject)
                            ?.get("v")
                            ?.jsonPrimitive
                            ?.intOrNull
                    if (decodedVersion != version) return null
                }
            } catch (failure: SerializationException) {
                null
            } catch (failure: IllegalArgumentException) {
                null
            }
        }
    }
