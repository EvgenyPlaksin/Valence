package com.lnight.valence.core.data

import android.util.Log
import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.crypto.CryptoBytes
import com.lnight.valence.core.crypto.CryptoResult.Failure
import com.lnight.valence.core.crypto.CryptoResult.Success
import com.lnight.valence.core.crypto.DeliveryKeyGenerator
import com.lnight.valence.core.crypto.IdentitySigner
import com.lnight.valence.core.crypto.KeyStore
import com.lnight.valence.core.crypto.MailboxUuidMapper
import com.lnight.valence.core.crypto.PreKeyProvider
import com.lnight.valence.core.crypto.PublicPreKey
import com.lnight.valence.core.crypto.RegistrationKeyMaterial
import com.lnight.valence.core.crypto.SenderCertificateValidator
import com.lnight.valence.core.data.SignalStateOperationResult.Failed
import com.lnight.valence.core.data.SignalStateOperationResult.Opened
import com.lnight.valence.core.database.AccountStateStorage
import com.lnight.valence.core.database.ControlOutboxEnqueue
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.ImmutableBytes
import com.lnight.valence.core.database.KyberPreKeyRole
import com.lnight.valence.core.database.KyberPreKeyStorage
import com.lnight.valence.core.database.OneTimePreKeyStorage
import com.lnight.valence.core.database.PreKeyIdReservation
import com.lnight.valence.core.database.PreKeyNamespace
import com.lnight.valence.core.database.RegistrationState
import com.lnight.valence.core.database.SignedPreKeyStorage
import com.lnight.valence.core.database.ValenceDatabase
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.PlaintextCodec
import com.lnight.valence.core.model.PlaintextCodecResult
import com.lnight.valence.core.model.PlaintextControl
import com.lnight.valence.core.model.auth.AccountRegistrationState
import com.lnight.valence.core.model.auth.AuthAccountState
import com.lnight.valence.core.model.auth.AuthOperationResult
import com.lnight.valence.core.model.repository.AuthRepository
import com.lnight.valence.core.model.repository.OutboundWorkScheduler
import com.lnight.valence.core.network.http.AnonymousAuthApi
import com.lnight.valence.core.network.http.AuthenticatedTokenProvider
import com.lnight.valence.core.network.http.KeyManagementApi
import com.lnight.valence.core.network.http.LoginPayload
import com.lnight.valence.core.network.http.NetworkAccessToken
import com.lnight.valence.core.network.http.NetworkPreKey
import com.lnight.valence.core.network.http.NetworkResult
import com.lnight.valence.core.network.http.RegistrationPayload
import com.lnight.valence.core.network.http.SenderCertificateApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

@Singleton
@Suppress("LargeClass", "MagicNumber")
internal class AuthRepositoryImpl
    @Inject
    constructor(
        private val databaseProvider: ValenceDatabaseProvider,
        private val operationFactory: SignalStateOperationFactory,
        private val keyStore: KeyStore,
        private val signer: IdentitySigner,
        private val preKeyProvider: PreKeyProvider,
        private val deliveryKeyGenerator: DeliveryKeyGenerator,
        private val certificateValidator: SenderCertificateValidator,
        private val mailboxUuidMapper: MailboxUuidMapper,
        private val recordMapper: CryptoRecordStorageMapper,
        private val anonymousAuthApi: AnonymousAuthApi,
        private val senderCertificateApi: Provider<SenderCertificateApi>,
        private val keyManagementApi: Provider<KeyManagementApi>,
        private val plaintextCodec: PlaintextCodec,
        private val outboundWorkScheduler: OutboundWorkScheduler,
        private val dispatchers: DispatcherProvider,
        private val clock: Clock,
    ) : AuthRepository,
        AuthenticatedTokenProvider {
        private val tokenMutex = Mutex()
        private val registrationMutex = Mutex()
        private val maintenanceMutex = Mutex()
        private val currentToken = MutableStateFlow<NetworkAccessToken?>(null)
        private val accountState = MutableStateFlow(AuthAccountState(null, AccountRegistrationState.Unregistered))
        private val scope = CoroutineScope(SupervisorJob() + dispatchers.default)

        init {
            scope.launch { openDatabase()?.let { refreshPublishedAccountState(it) } }
        }

        override fun observeAccountState(): Flow<AuthAccountState> = accountState.asStateFlow()

        override suspend fun register(): AuthOperationResult =
            withContext(dispatchers.default) {
                registrationMutex.withLock {
                    val database = openDatabase() ?: return@withLock AuthOperationResult.LocalStateUnavailable
                    val storedAccount = database.keyStore.getAccountState()
                    if (storedAccount?.registrationState == RegistrationState.Registered) {
                        return@withLock AuthOperationResult.AlreadyRegistered
                    }
                    if (storedAccount?.registrationState == RegistrationState.Pending) {
                        when (val recovered = loginWithoutLock()) {
                            is TokenResult.Success -> {
                                database.keyStore.updateRegistrationState(RegistrationState.Registered)
                                publishAccountState(database)
                                return@withLock AuthOperationResult.Completed
                            }

                            TokenResult.Unauthorized -> {}

                            is TokenResult.Failed -> {
                                return@withLock recovered.result
                            }
                        }
                        val material =
                            loadRegistrationMaterial(database)
                                ?: return@withLock AuthOperationResult.KeyMaterialFailure
                        val deliveryKey =
                            database.keyStore
                                .getDeliveryKey()
                                ?.keyBytes
                                ?.let { CryptoBytes(it.copyBytes()) }
                                ?: return@withLock AuthOperationResult.KeyMaterialFailure
                        return@withLock registerExistingMaterial(material, deliveryKey, database)
                    }
                    createAndRegister(database)
                }
            }

        override suspend fun login(): AuthOperationResult =
            withContext(dispatchers.default) {
                tokenMutex.withLock {
                    when (val result = loginWithoutLock()) {
                        is TokenResult.Success -> AuthOperationResult.Completed
                        TokenResult.Unauthorized -> AuthOperationResult.Unauthorized
                        is TokenResult.Failed -> result.result
                    }
                }
            }

        override suspend fun token(): String? =
            withContext(dispatchers.default) {
                tokenMutex.withLock {
                    currentToken.value
                        ?.takeIf { it.expiresAtMillis > clock.nowMillis() }
                        ?.let { return@withLock it.value }
                    when (val result = loginWithoutLock()) {
                        is TokenResult.Success -> result.token.value
                        else -> null
                    }
                }
            }

        override suspend fun refreshAfterUnauthorized(rejectedToken: String): String? =
            withContext(dispatchers.default) {
                tokenMutex.withLock {
                    currentToken.value
                        ?.takeIf { it.value != rejectedToken && it.expiresAtMillis > clock.nowMillis() }
                        ?.let { return@withLock it.value }
                    currentToken.value = null
                    when (val result = loginWithoutLock()) {
                        is TokenResult.Success -> result.token.value
                        else -> null
                    }
                }
            }

        override suspend fun refreshSenderCertificate(): AuthOperationResult =
            withContext(dispatchers.default) {
                val database =
                    openDatabase() ?: run {
                        Log.e(CERTIFICATE_LOG_TAG, "Certificate refresh failed (local database unavailable)")
                        return@withContext AuthOperationResult.LocalStateUnavailable
                    }
                val existing = database.keyStore.getSenderCertificate()
                if (
                    existing != null &&
                    existing.expiresAtMillis - clock.nowMillis() >= CERTIFICATE_REFRESH_WINDOW_MS
                ) {
                    Log.d(CERTIFICATE_LOG_TAG, "Certificate refresh skipped (cached certificate remains valid)")
                    return@withContext AuthOperationResult.Completed
                }
                fetchAndPersistSenderCertificate(database)
            }

        private suspend fun fetchAndPersistSenderCertificate(database: ValenceDatabase): AuthOperationResult =
            when (val result = senderCertificateApi.get().fetch()) {
                is NetworkResult.Success -> {
                    validateAndPersistSenderCertificate(
                        database,
                        result.value.certificate,
                        result.value.expiresAtMillis,
                    )
                }

                is NetworkResult.HttpFailure -> {
                    Log.w(CERTIFICATE_LOG_TAG, "Certificate endpoint returned HTTP ${result.statusCode}")
                    result.asAuthFailure()
                }

                NetworkResult.InvalidResponse -> {
                    Log.e(CERTIFICATE_LOG_TAG, "Certificate endpoint returned an invalid response")
                    AuthOperationResult.InvalidServerResponse
                }

                NetworkResult.TransportFailure -> {
                    Log.w(CERTIFICATE_LOG_TAG, "Certificate request failed (transport)")
                    AuthOperationResult.NetworkFailure
                }
            }

        private suspend fun validateAndPersistSenderCertificate(
            database: ValenceDatabase,
            certificate: ByteArray,
            expiresAtMillis: Long,
        ): AuthOperationResult {
            val account = database.keyStore.getAccountState()
            val identity = database.keyStore.getIdentityKey()
            if (account?.mailboxId == null || identity == null) {
                Log.e(CERTIFICATE_LOG_TAG, "Certificate refresh failed (local account material unavailable)")
                return AuthOperationResult.LocalStateUnavailable
            }
            return when (val validation = certificateValidator.validate(certificate, clock.nowMillis())) {
                is Failure -> {
                    Log.e(
                        CERTIFICATE_LOG_TAG,
                        "Certificate rejected by pinned-root validation (${validation.reason})",
                    )
                    AuthOperationResult.InvalidServerResponse
                }

                is Success -> {
                    val matchesAccount =
                        validation.value.mailboxId.value == account.mailboxId &&
                            validation.value.identityKey == CryptoBytes(identity.publicKey.copyBytes()) &&
                            validation.value.expiresAtMillis == expiresAtMillis
                    if (!matchesAccount) {
                        Log.e(CERTIFICATE_LOG_TAG, "Certificate rejected (account binding mismatch)")
                        AuthOperationResult.InvalidServerResponse
                    } else {
                        database.keyStore.putSenderCertificate(
                            com.lnight.valence.core.database.SenderCertificateStorage(
                                ImmutableBytes(certificate),
                                expiresAtMillis,
                            ),
                        )
                        Log.i(CERTIFICATE_LOG_TAG, "Validated sender certificate persisted")
                        AuthOperationResult.Completed
                    }
                }
            }
        }

        override suspend fun maintainPreKeys(): AuthOperationResult =
            withContext(dispatchers.default) {
                maintenanceMutex.withLock {
                    val database = openDatabase() ?: return@withLock AuthOperationResult.LocalStateUnavailable
                    val account = database.keyStore.getAccountState()
                    if (account?.registrationState != RegistrationState.Registered) {
                        return@withLock AuthOperationResult.NotRegistered
                    }
                    database.keyStore.purgeRetiredSignedPreKeys(clock.nowMillis() - RETIRED_KEY_RETENTION_MS)
                    database.keyStore.purgeRetiredKyberPreKeys(clock.nowMillis() - RETIRED_KEY_RETENTION_MS)
                    val status =
                        when (val result = keyManagementApi.get().status()) {
                            is NetworkResult.Success -> result.value
                            is NetworkResult.HttpFailure -> return@withLock result.asAuthFailure()
                            NetworkResult.InvalidResponse -> return@withLock AuthOperationResult.InvalidServerResponse
                            NetworkResult.TransportFailure -> return@withLock AuthOperationResult.NetworkFailure
                        }
                    val signedResult = maintainSignedPreKeys(database)
                    if (signedResult != AuthOperationResult.Completed) return@withLock signedResult
                    val ecResult = maintainOneTimePreKeys(database, status.oneTimeRemaining, false)
                    if (ecResult != AuthOperationResult.Completed) return@withLock ecResult
                    maintainOneTimePreKeys(database, status.oneTimeKyberRemaining, true)
                }
            }

        override suspend fun rotateDeliveryKey(): AuthOperationResult =
            withContext(dispatchers.default) {
                val database = openDatabase() ?: return@withContext AuthOperationResult.LocalStateUnavailable
                val account =
                    database.keyStore.getAccountState()
                        ?: return@withContext AuthOperationResult.LocalStateUnavailable
                if (account.registrationState != RegistrationState.Registered) {
                    return@withContext AuthOperationResult.NotRegistered
                }
                ensurePendingDeliveryKey(database, account)?.let { return@withContext it }
                val pending =
                    database.keyStore.getAccountState()
                        ?: return@withContext AuthOperationResult.LocalStateUnavailable
                submitDeliveryKeyRotation(database, pending)
            }

        @Suppress("ReturnCount")
        private suspend fun ensurePendingDeliveryKey(
            database: ValenceDatabase,
            account: AccountStateStorage,
        ): AuthOperationResult? {
            if (account.pendingDeliveryKey != null && account.pendingDeliveryKeyHash != null) return null
            val generated =
                when (val result = deliveryKeyGenerator.generate()) {
                    is Failure -> return AuthOperationResult.KeyMaterialFailure
                    is Success -> result.value
                }
            return if (
                database.keyStore.setPendingDeliveryKey(
                    generated.key.toImmutable(),
                    generated.sha256.toImmutable(),
                    clock.nowMillis(),
                    account.nextDeliveryKeyGeneration,
                )
            ) {
                null
            } else {
                AuthOperationResult.LocalStateUnavailable
            }
        }

        @Suppress("ReturnCount")
        private suspend fun submitDeliveryKeyRotation(
            database: ValenceDatabase,
            account: AccountStateStorage,
        ): AuthOperationResult {
            val hash = account.pendingDeliveryKeyHash?.copyBytes() ?: return AuthOperationResult.LocalStateUnavailable
            return try {
                val generation =
                    account.pendingDeliveryKeyGeneration ?: return AuthOperationResult.LocalStateUnavailable
                val candidate =
                    account.pendingDeliveryKey?.copyBytes() ?: return AuthOperationResult.LocalStateUnavailable
                val notices =
                    try {
                        buildRotationNotices(database, candidate, generation)
                            ?: return AuthOperationResult.KeyMaterialFailure
                    } finally {
                        candidate.fill(0)
                    }
                when (val result = keyManagementApi.get().updateDeliveryKey(hash)) {
                    is NetworkResult.Success -> {
                        if (result.statusCode != 204) return AuthOperationResult.InvalidServerResponse
                        if (!database.keyStore.promotePendingDeliveryKeyAndEnqueueNotices(generation, notices)) {
                            return AuthOperationResult.LocalStateUnavailable
                        }
                        outboundWorkScheduler.scheduleNow()
                        AuthOperationResult.Completed
                    }

                    is NetworkResult.HttpFailure -> {
                        result.asAuthFailure()
                    }

                    NetworkResult.InvalidResponse -> {
                        AuthOperationResult.InvalidServerResponse
                    }

                    NetworkResult.TransportFailure -> {
                        AuthOperationResult.NetworkFailure
                    }
                }
            } finally {
                hash.fill(0)
            }
        }

        private suspend fun buildRotationNotices(
            database: ValenceDatabase,
            deliveryKey: ByteArray,
            generation: Long,
        ): List<ControlOutboxEnqueue>? {
            val encodedKey = Base64.getUrlEncoder().withoutPadding().encodeToString(deliveryKey)
            val now = clock.nowMillis()
            val expiresAt = now + TimeUnit.DAYS.toMillis(30)
            val notices = mutableListOf<ControlOutboxEnqueue>()
            for (contact in database.contactStore.getAllSecurity().filterNot { it.blocked }) {
                val controlId = UUID.randomUUID().toString()
                val payload =
                    when (
                        val result =
                            plaintextCodec.encodeControl(
                                PlaintextControl.DeliveryKeyRotation(encodedKey, generation),
                                MessageId(controlId),
                                now,
                            )
                    ) {
                        is PlaintextCodecResult.Success -> result.value
                        is PlaintextCodecResult.Failure -> return null
                    }
                try {
                    notices +=
                        ControlOutboxEnqueue(
                            controlId = controlId,
                            contactId = contact.contactId,
                            controlKind = "delivery_key_rotation",
                            generation = generation,
                            payloadBlob = ImmutableBytes(payload),
                            nextAttemptAtMillis = now,
                            expiresAtMillis = expiresAt,
                        )
                } finally {
                    payload.fill(0)
                }
            }
            return notices
        }

        @Suppress("ReturnCount")
        private suspend fun createAndRegister(database: ValenceDatabase): AuthOperationResult {
            val opened =
                when (val result = operationFactory.openLocal()) {
                    is Opened -> result.operation
                    is Failed -> return AuthOperationResult.LocalStateUnavailable
                }
            opened.use {
                val state = it.stateStore
                when (keyStore.createIdentityKeyPair(state)) {
                    is Failure -> return AuthOperationResult.KeyMaterialFailure
                    is Success -> Unit
                }
                val signedId = reserve(it, PreKeyNamespace.Signed, 1) ?: return AuthOperationResult.PreKeyIdsExhausted
                val ecIds =
                    reserve(it, PreKeyNamespace.OneTime, INITIAL_PREKEY_COUNT)
                        ?: return AuthOperationResult.PreKeyIdsExhausted
                val kyberIds =
                    reserve(it, PreKeyNamespace.Kyber, INITIAL_PREKEY_COUNT + 1)
                        ?: return AuthOperationResult.PreKeyIdsExhausted
                val material =
                    when (
                        val result =
                            preKeyProvider.createRegistrationMaterial(
                                state,
                                signedId.single(),
                                kyberIds.first(),
                                ecIds,
                                kyberIds.drop(1),
                                clock.nowMillis(),
                            )
                    ) {
                        is Failure -> return AuthOperationResult.KeyMaterialFailure
                        is Success -> result.value
                    }
                val generatedDeliveryKey =
                    when (val result = deliveryKeyGenerator.generate()) {
                        is Failure -> return AuthOperationResult.KeyMaterialFailure
                        is Success -> result.value
                    }
                return registerWithFreshMailbox(
                    it,
                    material,
                    generatedDeliveryKey.key,
                    generatedDeliveryKey.sha256,
                    database,
                )
            }
        }

        @Suppress("ReturnCount")
        private suspend fun registerExistingMaterial(
            material: RegistrationKeyMaterial,
            deliveryKey: CryptoBytes,
            database: ValenceDatabase,
        ): AuthOperationResult {
            val opened =
                when (val result = operationFactory.openLocal()) {
                    is Opened -> result.operation
                    is Failed -> return AuthOperationResult.LocalStateUnavailable
                }
            opened.use {
                val hash = hashDeliveryKey(deliveryKey) ?: return AuthOperationResult.KeyMaterialFailure
                return registerWithFreshMailbox(it, material, deliveryKey, hash, database)
            }
        }

        @Suppress("CyclomaticComplexMethod", "LongMethod", "ReturnCount")
        private suspend fun registerWithFreshMailbox(
            operation: SignalStateOperation,
            material: RegistrationKeyMaterial,
            deliveryKey: CryptoBytes,
            deliveryKeyHash: CryptoBytes,
            database: ValenceDatabase,
            retryConflictWithFreshMailbox: Boolean = true,
        ): AuthOperationResult {
            val challenge =
                when (val result = anonymousAuthApi.challenge()) {
                    is NetworkResult.Success -> result.value
                    is NetworkResult.HttpFailure -> return result.asAuthFailure()
                    NetworkResult.InvalidResponse -> return AuthOperationResult.InvalidServerResponse
                    NetworkResult.TransportFailure -> return AuthOperationResult.NetworkFailure
                }
            val challengeBytes =
                anonymousAuthApi.decodeChallengeBytes(challenge.challenge)
                    ?: return AuthOperationResult.InvalidServerResponse
            val mailboxId = newMailboxId() ?: return AuthOperationResult.KeyMaterialFailure
            val signedPayload =
                anonymousAuthApi.registrationProof(
                    challengeBytes,
                    mailboxId.value,
                    material.identityKey.copyBytes(),
                    deliveryKeyHash.copyBytes(),
                )
            challengeBytes.fill(0)
            val signature =
                when (val result = signer.sign(signedPayload, operation.stateStore)) {
                    is Failure -> {
                        signedPayload.fill(0)
                        return AuthOperationResult.KeyMaterialFailure
                    }

                    is Success -> {
                        result.value
                    }
                }
            signedPayload.fill(0)
            val payload =
                RegistrationPayload(
                    challenge = challenge.challenge,
                    mailboxId = mailboxId.value,
                    identityKey = material.identityKey.copyBytes(),
                    signedPreKey = material.signedPreKey.toNetwork(),
                    kyberPreKey = material.lastResortKyberPreKey.toNetwork(),
                    oneTimePreKeys = material.oneTimePreKeys.map { it.toNetwork() },
                    oneTimeKyberPreKeys = material.oneTimeKyberPreKeys.map { it.toNetwork() },
                    deliveryKeyHash = deliveryKeyHash.copyBytes(),
                    proof = signature,
                )
            val committed = operation.persistRegistrationMaterial(material, mailboxId.value, deliveryKey)
            if (committed != SignalStateCommitResult.Committed) return AuthOperationResult.KeyMaterialFailure
            return when (val result = anonymousAuthApi.register(payload)) {
                is NetworkResult.Success -> {
                    if (result.statusCode != 201) return AuthOperationResult.InvalidServerResponse
                    val state = database.keyStore.getAccountState()
                    if (state?.mailboxId != mailboxId.value) return AuthOperationResult.LocalStateUnavailable
                    database.keyStore.updateRegistrationState(RegistrationState.Registered)
                    database.keyStore.markOneTimePreKeysUploaded(material.oneTimePreKeys.map { it.id })
                    database.keyStore.markOneTimeKyberPreKeysUploaded(material.oneTimeKyberPreKeys.map { it.id })
                    currentToken.value = result.value
                    publishAccountState(database)
                    AuthOperationResult.Completed
                }

                is NetworkResult.HttpFailure -> {
                    if (result.statusCode == 409) {
                        when (val login = loginWithoutLock()) {
                            is TokenResult.Success -> {
                                database.keyStore.updateRegistrationState(RegistrationState.Registered)
                                publishAccountState(database)
                                AuthOperationResult.Completed
                            }

                            TokenResult.Unauthorized -> {
                                if (retryConflictWithFreshMailbox) {
                                    registerWithFreshMailbox(
                                        operation,
                                        material,
                                        deliveryKey,
                                        deliveryKeyHash,
                                        database,
                                        retryConflictWithFreshMailbox = false,
                                    )
                                } else {
                                    AuthOperationResult.Unauthorized
                                }
                            }

                            is TokenResult.Failed -> {
                                login.result
                            }
                        }
                    } else {
                        result.asAuthFailure()
                    }
                }

                NetworkResult.InvalidResponse -> {
                    AuthOperationResult.InvalidServerResponse
                }

                NetworkResult.TransportFailure -> {
                    AuthOperationResult.NetworkFailure
                }
            }
        }

        @Suppress("CyclomaticComplexMethod", "LongMethod", "ReturnCount")
        private suspend fun loginWithoutLock(): TokenResult {
            val database = openDatabase() ?: return TokenResult.Failed(AuthOperationResult.LocalStateUnavailable)
            val account =
                database.keyStore.getAccountState()
                    ?: return TokenResult.Failed(AuthOperationResult.LocalStateUnavailable)
            val mailboxId = account.mailboxId ?: return TokenResult.Unauthorized
            val challenge =
                when (val result = anonymousAuthApi.challenge()) {
                    is NetworkResult.Success -> {
                        result.value
                    }

                    is NetworkResult.HttpFailure -> {
                        return TokenResult.Failed(result.asAuthFailure())
                    }

                    NetworkResult.InvalidResponse -> {
                        return TokenResult.Failed(AuthOperationResult.InvalidServerResponse)
                    }

                    NetworkResult.TransportFailure -> {
                        return TokenResult.Failed(AuthOperationResult.NetworkFailure)
                    }
                }
            val challengeBytes =
                anonymousAuthApi.decodeChallengeBytes(challenge.challenge)
                    ?: return TokenResult.Failed(AuthOperationResult.InvalidServerResponse)
            val opened =
                when (val result = operationFactory.openLocal()) {
                    is Opened -> {
                        result.operation
                    }

                    is Failed -> {
                        challengeBytes.fill(0)
                        return TokenResult.Failed(AuthOperationResult.LocalStateUnavailable)
                    }
                }
            val signature =
                opened.use {
                    val payload = anonymousAuthApi.loginProof(challengeBytes, mailboxId)
                    challengeBytes.fill(0)
                    when (val signed = signer.sign(payload, it.stateStore)) {
                        is Failure -> {
                            payload.fill(0)
                            return TokenResult.Failed(AuthOperationResult.KeyMaterialFailure)
                        }

                        is Success -> {
                            signed.value.also { payload.fill(0) }
                        }
                    }
                }
            return when (
                val result =
                    anonymousAuthApi.login(LoginPayload(mailboxId, challenge.challenge, signature))
            ) {
                is NetworkResult.Success -> {
                    if (result.statusCode != 200 && result.statusCode != 201) {
                        return TokenResult.Failed(AuthOperationResult.InvalidServerResponse)
                    }
                    currentToken.value = result.value
                    database.keyStore.updateRegistrationState(RegistrationState.Registered)
                    publishAccountState(database)
                    TokenResult.Success(result.value)
                }

                is NetworkResult.HttpFailure -> {
                    if (result.statusCode == 401) {
                        TokenResult.Unauthorized
                    } else {
                        TokenResult.Failed(result.asAuthFailure())
                    }
                }

                NetworkResult.InvalidResponse -> {
                    TokenResult.Failed(AuthOperationResult.InvalidServerResponse)
                }

                NetworkResult.TransportFailure -> {
                    TokenResult.Failed(AuthOperationResult.NetworkFailure)
                }
            }
        }

        @Suppress("CyclomaticComplexMethod", "LongMethod", "ReturnCount")
        private suspend fun maintainSignedPreKeys(database: ValenceDatabase): AuthOperationResult {
            val records = database.keyStore.getSignedPreKeys()
            val kyber = database.keyStore.getKyberPreKeys()
            val pendingSigned = records.firstOrNull { it.retiredAtMillis == PENDING_KEY_TIMESTAMP }
            val pendingKyber =
                kyber.firstOrNull {
                    it.role == KyberPreKeyRole.LastResort && it.retiredAtMillis == PENDING_KEY_TIMESTAMP
                }
            val active = records.firstOrNull { it.retiredAtMillis == null }
            val due = active == null || clock.nowMillis() - active.createdAtMillis >= KEY_ROTATION_INTERVAL_MS
            if (pendingSigned == null && pendingKyber == null && !due) return AuthOperationResult.Completed
            if ((pendingSigned == null) != (pendingKyber == null)) return AuthOperationResult.KeyMaterialFailure
            val pair =
                if (pendingSigned != null && pendingKyber != null) {
                    pendingSigned.toNetwork() to pendingKyber.toNetwork()
                } else {
                    val opened =
                        when (val result = operationFactory.openLocal()) {
                            is Opened -> result.operation
                            is Failed -> return AuthOperationResult.LocalStateUnavailable
                        }
                    opened.use { operation ->
                        val signedId =
                            reserve(operation, PreKeyNamespace.Signed, 1)
                                ?: return AuthOperationResult.PreKeyIdsExhausted
                        val kyberId =
                            reserve(operation, PreKeyNamespace.Kyber, 1)
                                ?: return AuthOperationResult.PreKeyIdsExhausted
                        val material =
                            when (
                                val result =
                                    preKeyProvider.createSignedKeyPair(
                                        operation.stateStore,
                                        signedId.single(),
                                        kyberId.single(),
                                        clock.nowMillis(),
                                    )
                            ) {
                                is Failure -> return AuthOperationResult.KeyMaterialFailure
                                is Success -> result.value
                            }
                        val signedRecord =
                            recordMapper
                                .toSignedPreKeyStorage(
                                    material.signedPreKey.id,
                                    material.signedPreKey.publicKey,
                                    material.signedPreKey.signature,
                                    operation.stateStore.getSignedPreKey(material.signedPreKey.id),
                                    material.createdAtMillis,
                                )?.copy(retiredAtMillis = PENDING_KEY_TIMESTAMP)
                                ?: return AuthOperationResult.KeyMaterialFailure
                        val kyberRecord =
                            recordMapper
                                .toKyberPreKeyStorage(
                                    material.lastResortKyberPreKey,
                                    KyberPreKeyRole.LastResort,
                                    operation.stateStore.getKyberPreKey(material.lastResortKyberPreKey.id),
                                    material.createdAtMillis,
                                )?.copy(retiredAtMillis = PENDING_KEY_TIMESTAMP)
                                ?: return AuthOperationResult.KeyMaterialFailure
                        database.keyStore.putPendingSignedKeyPair(signedRecord, kyberRecord)
                        signedRecord.toNetwork() to kyberRecord.toNetwork()
                    }
                }
            val response = keyManagementApi.get().replaceSignedPreKeys(pair.first, pair.second)
            return when (response) {
                is NetworkResult.Success -> {
                    database.keyStore.activateSignedKeyPair(pair.first.id, pair.second.id, clock.nowMillis())
                    AuthOperationResult.Completed
                }

                is NetworkResult.HttpFailure -> {
                    if (response.statusCode == 409 && pendingSigned != null) {
                        database.keyStore.activateSignedKeyPair(pair.first.id, pair.second.id, clock.nowMillis())
                        AuthOperationResult.Completed
                    } else {
                        response.asAuthFailure()
                    }
                }

                NetworkResult.InvalidResponse -> {
                    AuthOperationResult.InvalidServerResponse
                }

                NetworkResult.TransportFailure -> {
                    AuthOperationResult.NetworkFailure
                }
            }
        }

        @Suppress("CyclomaticComplexMethod", "LongMethod", "LoopWithTooManyJumpStatements", "ReturnCount")
        private suspend fun maintainOneTimePreKeys(
            database: ValenceDatabase,
            remaining: Int,
            kyber: Boolean,
        ): AuthOperationResult {
            var localConflict = false
            while (true) {
                val localPending =
                    if (kyber) {
                        database.keyStore
                            .getKyberPreKeys()
                            .filter {
                                it.role == KyberPreKeyRole.OneTime &&
                                    !it.uploaded &&
                                    it.retiredAtMillis == null
                            }.map { it.toNetwork() }
                    } else {
                        database.keyStore
                            .getOneTimePreKeys()
                            .filterNot { it.uploaded }
                            .map { it.toNetwork() }
                    }
                if (localPending.isEmpty()) break
                val batch = localPending.take(MAX_PREKEY_BATCH)
                when (
                    val upload =
                        if (kyber) {
                            keyManagementApi.get().uploadOneTimeKyberPreKeys(batch)
                        } else {
                            keyManagementApi.get().uploadOneTimePreKeys(batch)
                        }
                ) {
                    is NetworkResult.Success -> {
                        if (kyber) {
                            database.keyStore.markOneTimeKyberPreKeysUploaded(batch.map { it.id })
                        } else {
                            database.keyStore.markOneTimePreKeysUploaded(batch.map { it.id })
                        }
                    }

                    is NetworkResult.HttpFailure -> {
                        if (upload.statusCode != 409) return upload.asAuthFailure()
                        if (kyber) {
                            database.keyStore.markOneTimeKyberPreKeysUploaded(localPending.map { it.id })
                        } else {
                            database.keyStore.markOneTimePreKeysUploaded(localPending.map { it.id })
                        }
                        localConflict = true
                        break
                    }

                    NetworkResult.InvalidResponse -> {
                        return AuthOperationResult.InvalidServerResponse
                    }

                    NetworkResult.TransportFailure -> {
                        return AuthOperationResult.NetworkFailure
                    }
                }
            }
            var currentRemaining =
                if (localConflict || remaining < PREKEY_REPLENISH_THRESHOLD) {
                    when (val status = keyManagementApi.get().status()) {
                        is NetworkResult.Success -> {
                            if (kyber) status.value.oneTimeKyberRemaining else status.value.oneTimeRemaining
                        }

                        is NetworkResult.HttpFailure -> {
                            return status.asAuthFailure()
                        }

                        NetworkResult.InvalidResponse -> {
                            return AuthOperationResult.InvalidServerResponse
                        }

                        NetworkResult.TransportFailure -> {
                            return AuthOperationResult.NetworkFailure
                        }
                    }
                } else {
                    remaining
                }
            var attempts = 0
            while (currentRemaining < PREKEY_REPLENISH_THRESHOLD && attempts < MAX_PREKEY_UPLOAD_ATTEMPTS) {
                val count = minOf(MAX_PREKEY_BATCH, MAX_REMOTE_PREKEYS - currentRemaining)
                if (count <= 0) return AuthOperationResult.Completed
                val generated =
                    generateOneTimeKeys(database, count, kyber)
                        ?: return AuthOperationResult.KeyMaterialFailure
                when (
                    val upload =
                        if (kyber) {
                            keyManagementApi.get().uploadOneTimeKyberPreKeys(generated)
                        } else {
                            keyManagementApi.get().uploadOneTimePreKeys(generated)
                        }
                ) {
                    is NetworkResult.Success -> {
                        if (kyber) {
                            database.keyStore.markOneTimeKyberPreKeysUploaded(generated.map { it.id })
                        } else {
                            database.keyStore.markOneTimePreKeysUploaded(generated.map { it.id })
                        }
                    }

                    is NetworkResult.HttpFailure -> {
                        if (upload.statusCode != 409) return upload.asAuthFailure()
                        if (kyber) {
                            database.keyStore.markOneTimeKyberPreKeysUploaded(generated.map { it.id })
                        } else {
                            database.keyStore.markOneTimePreKeysUploaded(generated.map { it.id })
                        }
                    }

                    NetworkResult.InvalidResponse -> {
                        return AuthOperationResult.InvalidServerResponse
                    }

                    NetworkResult.TransportFailure -> {
                        return AuthOperationResult.NetworkFailure
                    }
                }
                attempts++
                currentRemaining =
                    when (val status = keyManagementApi.get().status()) {
                        is NetworkResult.Success -> {
                            if (kyber) status.value.oneTimeKyberRemaining else status.value.oneTimeRemaining
                        }

                        is NetworkResult.HttpFailure -> {
                            return status.asAuthFailure()
                        }

                        NetworkResult.InvalidResponse -> {
                            return AuthOperationResult.InvalidServerResponse
                        }

                        NetworkResult.TransportFailure -> {
                            return AuthOperationResult.NetworkFailure
                        }
                    }
            }
            return if (currentRemaining >= PREKEY_REPLENISH_THRESHOLD) {
                AuthOperationResult.Completed
            } else {
                AuthOperationResult.NetworkFailure
            }
        }

        @Suppress("ReturnCount")
        private suspend fun generateOneTimeKeys(
            database: ValenceDatabase,
            count: Int,
            kyber: Boolean,
        ): List<NetworkPreKey>? {
            val operation =
                when (val result = operationFactory.openLocal()) {
                    is Opened -> result.operation
                    is Failed -> return null
                }
            operation.use {
                val namespace = if (kyber) PreKeyNamespace.Kyber else PreKeyNamespace.OneTime
                val ids = reserve(operation, namespace, count) ?: return null
                val generated =
                    when (
                        val result =
                            if (kyber) {
                                preKeyProvider.createOneTimeKyberPreKeys(operation.stateStore, ids, clock.nowMillis())
                            } else {
                                preKeyProvider.createOneTimePreKeys(operation.stateStore, ids)
                            }
                    ) {
                        is Failure -> return null
                        is Success -> result.value
                    }
                if (kyber) {
                    val storage =
                        generated.map { key ->
                            recordMapper.toKyberPreKeyStorage(
                                key,
                                KyberPreKeyRole.OneTime,
                                operation.stateStore.getKyberPreKey(key.id),
                                clock.nowMillis(),
                            ) ?: return null
                        }
                    database.keyStore.putOneTimeKyberPreKeys(storage)
                } else {
                    val storage =
                        generated.map { key ->
                            recordMapper.toOneTimePreKeyStorage(
                                key,
                                operation.stateStore.getPreKey(key.id),
                            ) ?: return null
                        }
                    database.keyStore.putOneTimePreKeys(storage)
                }
                return generated.map { it.toNetwork() }
            }
        }

        private suspend fun reserve(
            operation: SignalStateOperation,
            namespace: PreKeyNamespace,
            count: Int,
        ): List<Int>? =
            when (val result = operation.reservePreKeyIds(namespace, count)) {
                is PreKeyIdReservation.Reserved -> result.ids
                PreKeyIdReservation.Exhausted -> null
            }

        @Suppress("ReturnCount")
        private suspend fun loadRegistrationMaterial(database: ValenceDatabase): RegistrationKeyMaterial? {
            val identity = database.keyStore.getIdentityKey() ?: return null
            val registrationId = database.keyStore.getRegistrationId() ?: return null
            val signed =
                database.keyStore.getSignedPreKeys().firstOrNull { it.retiredAtMillis == null } ?: return null
            val kyberRecords = database.keyStore.getKyberPreKeys()
            val lastResort =
                kyberRecords.firstOrNull {
                    it.role == KyberPreKeyRole.LastResort && it.retiredAtMillis == null
                } ?: return null
            return RegistrationKeyMaterial(
                identityKey = CryptoBytes(identity.publicKey.copyBytes()),
                registrationId = registrationId,
                createdAtMillis = signed.createdAtMillis,
                signedPreKey = signed.toPublic(),
                lastResortKyberPreKey = lastResort.toPublic(),
                oneTimePreKeys = database.keyStore.getOneTimePreKeys().map { it.toPublic() },
                oneTimeKyberPreKeys =
                    kyberRecords
                        .filter {
                            it.role == KyberPreKeyRole.OneTime &&
                                it.retiredAtMillis == null
                        }.map { it.toPublic() },
            )
        }

        private suspend fun newMailboxId(): MailboxId? {
            val bytes = ByteArray(16).also(SecureRandom()::nextBytes)
            val buffer = ByteBuffer.wrap(bytes)
            val uuid = UUID(buffer.long, buffer.long)
            bytes.fill(0)
            return mailboxUuidMapper.fromUuid(uuid.toString())
        }

        private suspend fun refreshPublishedAccountState(database: ValenceDatabase) {
            val stored = database.keyStore.getAccountState()
            accountState.value =
                AuthAccountState(
                    mailboxId = stored?.mailboxId?.let(::MailboxId),
                    registrationState = stored?.registrationState.toDomainState(),
                )
        }

        private suspend fun publishAccountState(database: ValenceDatabase) {
            refreshPublishedAccountState(database)
        }

        private suspend fun openDatabase(): ValenceDatabase? =
            when (val result = databaseProvider.open()) {
                is DatabaseOpenResult.Opened -> result.database

                is DatabaseOpenResult.OpenFailed,
                DatabaseOpenResult.PassphraseUnavailable,
                -> null
            }

        private suspend fun SignedPreKeyStorage.toNetwork(): NetworkPreKey =
            NetworkPreKey(preKeyId, publicKey.copyBytes(), signature.copyBytes())

        private suspend fun KyberPreKeyStorage.toNetwork(): NetworkPreKey =
            NetworkPreKey(preKeyId, publicKey.copyBytes(), signature.copyBytes())

        private fun OneTimePreKeyStorage.toNetwork(): NetworkPreKey = NetworkPreKey(preKeyId, publicKey.copyBytes())

        private fun PublicPreKey.toNetwork(): NetworkPreKey =
            NetworkPreKey(
                id,
                publicKey.copyBytes(),
                signature?.copyBytes(),
            )

        private fun SignedPreKeyStorage.toPublic() =
            PublicPreKey(
                preKeyId,
                CryptoBytes(publicKey.copyBytes()),
                CryptoBytes(signature.copyBytes()),
            )

        private fun KyberPreKeyStorage.toPublic() =
            PublicPreKey(
                preKeyId,
                CryptoBytes(publicKey.copyBytes()),
                CryptoBytes(signature.copyBytes()),
            )

        private fun OneTimePreKeyStorage.toPublic() = PublicPreKey(preKeyId, CryptoBytes(publicKey.copyBytes()), null)

        private fun CryptoBytes.toImmutable(): ImmutableBytes = ImmutableBytes(copyBytes())

        private fun RegistrationState?.toDomainState(): AccountRegistrationState =
            when (this) {
                RegistrationState.Pending -> AccountRegistrationState.Pending

                RegistrationState.Registered -> AccountRegistrationState.Registered

                RegistrationState.Unregistered,
                null,
                -> AccountRegistrationState.Unregistered
            }

        private fun NetworkResult.HttpFailure.asAuthFailure(): AuthOperationResult =
            when (statusCode) {
                401 -> AuthOperationResult.Unauthorized
                else -> AuthOperationResult.NetworkFailure
            }

        private fun hashDeliveryKey(key: CryptoBytes): CryptoBytes? =
            when (val result = deliveryKeyGenerator.hash(key.copyBytes())) {
                is Failure -> null
                is Success -> result.value
            }

        private sealed interface TokenResult {
            data class Success(
                val token: NetworkAccessToken,
            ) : TokenResult

            data object Unauthorized : TokenResult

            data class Failed(
                val result: AuthOperationResult,
            ) : TokenResult
        }

        private companion object {
            const val CERTIFICATE_LOG_TAG = "AuthCertificate"
            const val INITIAL_PREKEY_COUNT = 100
            const val MAX_PREKEY_BATCH = 100
            const val MAX_PREKEY_UPLOAD_ATTEMPTS = 3
            const val MAX_REMOTE_PREKEYS = 200
            const val PREKEY_REPLENISH_THRESHOLD = 25
            const val KEY_ROTATION_INTERVAL_MS = 7L * 24 * 60 * 60 * 1000
            const val RETIRED_KEY_RETENTION_MS = 30L * 24 * 60 * 60 * 1000
            const val CERTIFICATE_REFRESH_WINDOW_MS = 6L * 60 * 60 * 1000
            const val PENDING_KEY_TIMESTAMP = Long.MIN_VALUE
        }
    }
