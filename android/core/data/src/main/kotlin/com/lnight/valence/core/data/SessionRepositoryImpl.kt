package com.lnight.valence.core.data

import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.crypto.CryptoBytes
import com.lnight.valence.core.crypto.CryptoFailure
import com.lnight.valence.core.crypto.CryptoResult
import com.lnight.valence.core.crypto.KeyStore
import com.lnight.valence.core.crypto.MailboxUuidMapper
import com.lnight.valence.core.crypto.PreKeyBundleValidator
import com.lnight.valence.core.crypto.RemotePreKeyBundle
import com.lnight.valence.core.crypto.SafetyNumberFingerprintHasher
import com.lnight.valence.core.crypto.SafetyNumberGenerator
import com.lnight.valence.core.crypto.ScannedSafetyNumberMatch
import com.lnight.valence.core.crypto.SessionCipher
import com.lnight.valence.core.database.ContactIdentityConfirmationStoreResult
import com.lnight.valence.core.database.ContactIdentityUpdateResult
import com.lnight.valence.core.database.ContactSafetyNumberVerificationStoreResult
import com.lnight.valence.core.database.ContactSecurityStorage
import com.lnight.valence.core.database.ContactSessionCommitResult
import com.lnight.valence.core.database.ControlOutboxEnqueue
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.ImmutableBytes
import com.lnight.valence.core.database.RegistrationState
import com.lnight.valence.core.database.ValenceDatabase
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactIdentityChangedEvent
import com.lnight.valence.core.model.ContactSafetyNumber
import com.lnight.valence.core.model.ContactSafetyNumberResult
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.IdentityChangeConfirmation
import com.lnight.valence.core.model.IdentityChangeConfirmationResult
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.PlaintextCodec
import com.lnight.valence.core.model.PlaintextCodecResult
import com.lnight.valence.core.model.PlaintextControl
import com.lnight.valence.core.model.ScannedSafetyNumberVerificationResult
import com.lnight.valence.core.model.SessionSetupResult
import com.lnight.valence.core.model.repository.IdentityChangeObserver
import com.lnight.valence.core.model.repository.OutboundWorkScheduler
import com.lnight.valence.core.model.repository.SessionRepository
import com.lnight.valence.core.network.http.PreKeyApi
import com.lnight.valence.core.network.http.PreKeyApiResult
import kotlinx.coroutines.withContext
import java.util.Base64
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private const val MINIMUM_DELIVERY_KEY_GENERATION = 1L
private const val ROTATION_CONTROL_TTL_DAYS = 30L

@Singleton
@Suppress("LargeClass")
internal class SessionRepositoryImpl
    @Inject
    constructor(
        private val databaseProvider: ValenceDatabaseProvider,
        private val preKeyApi: PreKeyApi,
        private val bundleMapper: PreKeyBundleMapper,
        private val bundleValidator: PreKeyBundleValidator,
        private val sessionCipher: SessionCipher,
        private val operationFactory: SignalStateOperationFactory,
        private val keyStore: KeyStore,
        private val safetyNumberGenerator: SafetyNumberGenerator,
        private val fingerprintHasher: SafetyNumberFingerprintHasher,
        private val mailboxUuidMapper: MailboxUuidMapper,
        private val identifierGenerator: ContactIdentifierGenerator,
        private val clock: Clock,
        private val dispatchers: DispatcherProvider,
        private val contactOperations: ContactOperationCoordinator,
        private val outboundWorkScheduler: OutboundWorkScheduler,
        private val identityChangeObserver: IdentityChangeObserver,
        private val quarantineReplayer: InboundQuarantineReplayer,
        private val plaintextCodec: PlaintextCodec,
    ) : SessionRepository,
        IdentityChangeObserver {
        override val identityChanges
            get() = identityChangeObserver.identityChanges

        override suspend fun notifyIdentityChanged(event: ContactIdentityChangedEvent) {
            identityChangeObserver.notifyIdentityChanged(event)
        }

        override suspend fun ensureSession(contactId: ContactId): SessionSetupResult =
            contactOperations.withContactLock(contactId) {
                ensureSessionLocked(contactId, createConversation = true)
            }

        override suspend fun ensureControlSession(contactId: ContactId): SessionSetupResult =
            contactOperations.withContactLock(contactId) {
                ensureSessionLocked(contactId, createConversation = false)
            }

        private suspend fun ensureSessionLocked(
            contactId: ContactId,
            createConversation: Boolean,
        ): SessionSetupResult =
            when (val preflight = loadPreflight(contactId)) {
                is PreflightResult.Failed -> {
                    preflight.failure
                }

                is PreflightResult.Ready -> {
                    when (val bundle = fetchAndValidateBundle(preflight.contact)) {
                        is BundleResult.Failed -> bundle.failure
                        is BundleResult.Ready -> establishSession(preflight, bundle.bundle, createConversation)
                    }
                }
            }

        private suspend fun fetchAndValidateBundle(contact: ContactSecurityStorage): BundleResult {
            val deliveryKey =
                contact.deliveryKey?.copyBytes()
                    ?: return BundleResult.Failed(SessionSetupResult.StaleDeliveryKey)
            val fetched =
                try {
                    preKeyApi.fetchPreKeyBundle(contact.mailboxId, deliveryKey)
                } finally {
                    deliveryKey.fill(0)
                }
            return when (fetched) {
                is PreKeyApiResult.Success -> {
                    val bundle = bundleMapper.toCrypto(fetched.bundle)
                    when (withContext(dispatchers.default) { bundleValidator.validate(bundle) }) {
                        is CryptoResult.Success -> BundleResult.Ready(bundle)
                        is CryptoResult.Failure -> BundleResult.Failed(SessionSetupResult.InvalidBundle)
                    }
                }

                PreKeyApiResult.Unauthorized -> {
                    BundleResult.Failed(SessionSetupResult.StaleDeliveryKey)
                }

                is PreKeyApiResult.RateLimited -> {
                    BundleResult.Failed(SessionSetupResult.RateLimited(fetched.retryAfterSeconds))
                }

                is PreKeyApiResult.HttpFailure,
                PreKeyApiResult.InvalidResponse,
                PreKeyApiResult.TransportFailure,
                -> {
                    BundleResult.Failed(SessionSetupResult.NetworkFailure)
                }
            }
        }

        private suspend fun establishSession(
            preflight: PreflightResult.Ready,
            remoteBundle: RemotePreKeyBundle,
            createConversation: Boolean,
        ): SessionSetupResult =
            if (identityDiffers(preflight.contact.identityKey, remoteBundle.identityKey)) {
                recordChangedIdentity(preflight.contact, remoteBundle.identityKey)
            } else {
                establishSessionForPinnedIdentity(preflight, remoteBundle, createConversation)
            }

        private fun identityDiffers(
            pinnedIdentity: ImmutableBytes?,
            remoteIdentity: CryptoBytes,
        ): Boolean = pinnedIdentity != null && !pinnedIdentity.copyBytes().contentEquals(remoteIdentity.copyBytes())

        private suspend fun establishSessionForPinnedIdentity(
            preflight: PreflightResult.Ready,
            remoteBundle: RemotePreKeyBundle,
            createConversation: Boolean,
        ): SessionSetupResult {
            val remoteMailboxId = MailboxId(preflight.contact.mailboxId)
            return mailboxUuidMapper.toUuid(remoteMailboxId)?.toString()?.let { remoteUuid ->
                when (val result = operationFactory.openForContact(remoteMailboxId)) {
                    is SignalStateOperationResult.Opened -> {
                        val operation = result.operation
                        try {
                            runSessionOperation(
                                preflight,
                                remoteBundle,
                                remoteMailboxId,
                                remoteUuid,
                                operation,
                                createConversation,
                            )
                        } finally {
                            operation.close()
                        }
                    }

                    is SignalStateOperationResult.Failed -> {
                        mapOperationFailure(result.reason)
                    }
                }
            } ?: SessionSetupResult.InvalidBundle
        }

        private suspend fun runSessionOperation(
            preflight: PreflightResult.Ready,
            remoteBundle: RemotePreKeyBundle,
            remoteMailboxId: MailboxId,
            remoteUuid: String,
            operation: SignalStateOperation,
            createConversation: Boolean,
        ): SessionSetupResult =
            if (operation.stateStore.getSession(remoteUuid) != null) {
                SessionSetupResult.AlreadyEstablished
            } else {
                operation.localMailboxId
                    ?.takeIf { it == preflight.localMailboxId }
                    ?.let { localMailboxId ->
                        processAndCommit(
                            preflight,
                            remoteBundle,
                            remoteMailboxId,
                            localMailboxId,
                            operation,
                            createConversation,
                        )
                    }
                    ?: SessionSetupResult.AccountUnavailable
            }

        private suspend fun processAndCommit(
            preflight: PreflightResult.Ready,
            remoteBundle: RemotePreKeyBundle,
            remoteMailboxId: MailboxId,
            localMailboxId: MailboxId,
            operation: SignalStateOperation,
            createConversation: Boolean,
        ): SessionSetupResult =
            when (
                val processed =
                    withContext(dispatchers.default) {
                        sessionCipher.processPreKeyBundle(
                            operation.stateStore,
                            localMailboxId,
                            remoteMailboxId,
                            remoteBundle,
                            clock.nowMillis(),
                        )
                    }
            ) {
                is CryptoResult.Failure -> {
                    if (processed.reason == CryptoFailure.IdentityChanged) {
                        recordChangedIdentity(operation, preflight.contact, remoteBundle.identityKey)
                    } else {
                        SessionSetupResult.CryptographicFailure
                    }
                }

                is CryptoResult.Success -> {
                    commitSessionSetup(
                        operation,
                        preflight.contact,
                        remoteBundle.identityKey,
                        createConversation,
                    )
                }
            }

        private suspend fun commitSessionSetup(
            operation: SignalStateOperation,
            contact: ContactSecurityStorage,
            identityKey: CryptoBytes,
            createConversation: Boolean,
        ): SessionSetupResult =
            when (
                if (createConversation) {
                    operation.commitSessionSetup(
                        identityKey = identityKey,
                        conversationId = identifierGenerator.newConversationId(),
                        nowMillis = clock.nowMillis(),
                    )
                } else {
                    operation.commitControlSessionSetup(identityKey, clock.nowMillis())
                }
            ) {
                ContactSessionCommitResult.Committed -> {
                    SessionSetupResult.Established
                }

                ContactSessionCommitResult.AlreadyEstablished -> {
                    SessionSetupResult.AlreadyEstablished
                }

                ContactSessionCommitResult.IdentityChanged -> {
                    recordChangedIdentity(operation, contact, identityKey)
                }

                ContactSessionCommitResult.Blocked -> {
                    SessionSetupResult.Blocked
                }

                ContactSessionCommitResult.UnknownContact -> {
                    SessionSetupResult.UnknownContact
                }

                ContactSessionCommitResult.PersistenceFailure -> {
                    SessionSetupResult.PersistenceFailure
                }
            }

        private fun mapOperationFailure(reason: SignalStateOperationFailure): SessionSetupResult =
            when (reason) {
                SignalStateOperationFailure.UnknownContact -> SessionSetupResult.UnknownContact
                SignalStateOperationFailure.IdentityChanged -> SessionSetupResult.Blocked
                SignalStateOperationFailure.DatabaseUnavailable -> SessionSetupResult.PersistenceFailure
                SignalStateOperationFailure.InvalidContact -> SessionSetupResult.InvalidBundle
                SignalStateOperationFailure.KeyMaterialUnavailable -> SessionSetupResult.CryptographicFailure
            }

        private suspend fun loadPreflight(contactId: ContactId): PreflightResult =
            withContext(dispatchers.io) {
                when (val opened = databaseProvider.open()) {
                    is DatabaseOpenResult.OpenFailed,
                    DatabaseOpenResult.PassphraseUnavailable,
                    -> {
                        PreflightResult.Failed(SessionSetupResult.PersistenceFailure)
                    }

                    is DatabaseOpenResult.Opened -> {
                        val database = opened.database
                        val account = database.keyStore.getAccountState()
                        val accountMailboxId = account?.mailboxId
                        if (
                            account?.registrationState != RegistrationState.Registered ||
                            accountMailboxId == null
                        ) {
                            return@withContext PreflightResult.Failed(SessionSetupResult.AccountUnavailable)
                        }
                        val localMailboxId = MailboxId(accountMailboxId)
                        if (mailboxUuidMapper.toUuid(localMailboxId) == null) {
                            return@withContext PreflightResult.Failed(SessionSetupResult.AccountUnavailable)
                        }
                        val contact =
                            database.contactStore.getSecurityByContactId(contactId)
                                ?: return@withContext PreflightResult.Failed(SessionSetupResult.UnknownContact)
                        if (contact.blocked) {
                            return@withContext PreflightResult.Failed(SessionSetupResult.ContactBlocked)
                        }
                        if (contact.trustState == ContactTrustState.CHANGED) {
                            return@withContext PreflightResult.Failed(SessionSetupResult.Blocked)
                        }
                        if (database.sessionStore.getSession(contactId) != null) {
                            return@withContext PreflightResult.Failed(SessionSetupResult.AlreadyEstablished)
                        }
                        if (mailboxUuidMapper.toUuid(MailboxId(contact.mailboxId)) == null) {
                            return@withContext PreflightResult.Failed(SessionSetupResult.InvalidBundle)
                        }
                        PreflightResult.Ready(contact, localMailboxId)
                    }
                }
            }

        private suspend fun recordChangedIdentity(
            contact: ContactSecurityStorage,
            identityKey: CryptoBytes,
        ): SessionSetupResult {
            val operation =
                when (val result = operationFactory.openForContact(MailboxId(contact.mailboxId))) {
                    is SignalStateOperationResult.Opened -> {
                        result.operation
                    }

                    is SignalStateOperationResult.Failed -> {
                        return if (result.reason == SignalStateOperationFailure.IdentityChanged) {
                            SessionSetupResult.Blocked
                        } else {
                            SessionSetupResult.PersistenceFailure
                        }
                    }
                }
            return try {
                recordChangedIdentity(operation, contact, identityKey)
            } finally {
                operation.close()
            }
        }

        private suspend fun recordChangedIdentity(
            operation: SignalStateOperation,
            contact: ContactSecurityStorage,
            identityKey: CryptoBytes,
        ): SessionSetupResult =
            when (operation.recordPendingIdentity(contact.contactId, identityKey)) {
                ContactIdentityUpdateResult.Recorded -> {
                    identityChangeObserver.notifyIdentityChanged(
                        ContactIdentityChangedEvent(
                            contactId = contact.contactId,
                            mailboxId = MailboxId(contact.mailboxId),
                        ),
                    )
                    SessionSetupResult.IdentityChanged
                }

                ContactIdentityUpdateResult.AlreadyChanged -> {
                    SessionSetupResult.Blocked
                }

                ContactIdentityUpdateResult.UnknownContact -> {
                    SessionSetupResult.UnknownContact
                }

                ContactIdentityUpdateResult.IdentityUnchanged -> {
                    SessionSetupResult.IdentityChanged
                }

                ContactIdentityUpdateResult.IdentityNotPinned -> {
                    SessionSetupResult.PersistenceFailure
                }
            }

        override suspend fun safetyNumber(contactId: ContactId): ContactSafetyNumberResult {
            val contact = loadContact(contactId) ?: return ContactSafetyNumberResult.UnknownContact
            return safetyNumberForContact(contact)
        }

        override suspend fun verifyScannedSafetyNumber(
            contactId: ContactId,
            scannedPayload: String,
        ): ScannedSafetyNumberVerificationResult =
            contactOperations.withContactLock(contactId) {
                when (val opened = databaseProvider.open()) {
                    is DatabaseOpenResult.Opened -> {
                        verifyScannedSafetyNumberLocked(opened.database, contactId, scannedPayload)
                    }

                    is DatabaseOpenResult.OpenFailed,
                    DatabaseOpenResult.PassphraseUnavailable,
                    -> {
                        ScannedSafetyNumberVerificationResult.PersistenceFailure
                    }
                }
            }

        @Suppress("CyclomaticComplexMethod", "ReturnCount", "LongMethod")
        private suspend fun verifyScannedSafetyNumberLocked(
            database: ValenceDatabase,
            contactId: ContactId,
            scannedPayload: String,
        ): ScannedSafetyNumberVerificationResult {
            val contact =
                withContext(dispatchers.io) {
                    database.contactStore.getSecurityByContactId(contactId)
                } ?: return ScannedSafetyNumberVerificationResult.UnknownContact
            val remoteIdentity =
                when (contact.trustState) {
                    ContactTrustState.CHANGED -> contact.pendingIdentityKey

                    ContactTrustState.TOFU,
                    ContactTrustState.VERIFIED,
                    -> contact.identityKey

                    ContactTrustState.PENDING_TOFU -> null
                }
            if (remoteIdentity == null) {
                return if (contact.trustState == ContactTrustState.PENDING_TOFU) {
                    ScannedSafetyNumberVerificationResult.NotVerifiable
                } else {
                    ScannedSafetyNumberVerificationResult.IdentityUnavailable
                }
            }
            val match =
                when (val result = computeScannedMatch(contact, remoteIdentity, scannedPayload)) {
                    null -> {
                        return ScannedSafetyNumberVerificationResult.IdentityUnavailable
                    }

                    is CryptoResult.Failure -> {
                        return ScannedSafetyNumberVerificationResult.CryptographicFailure
                    }

                    is CryptoResult.Success -> {
                        result.value
                    }
                }
            return when (match) {
                ScannedSafetyNumberMatch.Mismatch -> {
                    ScannedSafetyNumberVerificationResult.Mismatch
                }

                ScannedSafetyNumberMatch.InvalidFormat -> {
                    ScannedSafetyNumberVerificationResult.InvalidFormat
                }

                is ScannedSafetyNumberMatch.Match -> {
                    val fingerprintBytes = match.scannableFingerprintBytes.copyBytes()
                    try {
                        val hash =
                            when (
                                val result =
                                    withContext(dispatchers.default) {
                                        fingerprintHasher.sha256(fingerprintBytes)
                                    }
                            ) {
                                is CryptoResult.Failure -> {
                                    return ScannedSafetyNumberVerificationResult.CryptographicFailure
                                }

                                is CryptoResult.Success -> {
                                    result.value
                                }
                            }
                        commitScannedMatch(database, contact, remoteIdentity, hash.copyBytes())
                    } finally {
                        fingerprintBytes.fill(0)
                    }
                }
            }
        }

        private suspend fun computeScannedMatch(
            contact: ContactSecurityStorage,
            remoteIdentity: ImmutableBytes,
            scannedPayload: String,
        ): CryptoResult<ScannedSafetyNumberMatch>? =
            when (val result = operationFactory.openLocal()) {
                is SignalStateOperationResult.Failed -> {
                    null
                }

                is SignalStateOperationResult.Opened -> {
                    val operation = result.operation
                    try {
                        when (val identity = keyStore.identityPublicKey(operation.stateStore)) {
                            is CryptoResult.Failure -> {
                                identity
                            }

                            is CryptoResult.Success -> {
                                operation.localMailboxId?.let { localMailboxId ->
                                    withContext(dispatchers.default) {
                                        safetyNumberGenerator.verifyScanned(
                                            localStableId = localMailboxId.value.encodeToByteArray(),
                                            localIdentityKey = identity.value.copyBytes(),
                                            remoteStableId = contact.mailboxId.encodeToByteArray(),
                                            remoteIdentityKey = remoteIdentity.copyBytes(),
                                            scannedPayload = scannedPayload,
                                        )
                                    }
                                } ?: CryptoResult.Failure(CryptoFailure.MissingState)
                            }
                        }
                    } finally {
                        operation.close()
                    }
                }
            }

        private suspend fun commitScannedMatch(
            database: ValenceDatabase,
            contact: ContactSecurityStorage,
            remoteIdentity: ImmutableBytes,
            safetyNumberHash: ByteArray,
        ): ScannedSafetyNumberVerificationResult =
            try {
                val hash = ImmutableBytes(safetyNumberHash)
                if (contact.trustState == ContactTrustState.CHANGED) {
                    when (
                        val result =
                            withContext(dispatchers.io) {
                                database.contactStore.confirmPendingIdentityWithRotationControl(
                                    contactId = contact.contactId,
                                    expectedIdentityKey = remoteIdentity,
                                    trustState = ContactTrustState.VERIFIED,
                                    safetyNumberHash = hash,
                                    nowMillis = clock.nowMillis(),
                                    replacementControl = replacementRotationControl(database, contact.contactId),
                                )
                            }
                    ) {
                        ContactIdentityConfirmationStoreResult.Confirmed -> {
                            outboundWorkScheduler.scheduleNow()
                            quarantineReplayer.replayForMailbox(contact.mailboxId)
                            ScannedSafetyNumberVerificationResult.Verified
                        }

                        ContactIdentityConfirmationStoreResult.NoPendingIdentity -> {
                            ScannedSafetyNumberVerificationResult.IdentityChanged
                        }

                        ContactIdentityConfirmationStoreResult.UnknownContact -> {
                            ScannedSafetyNumberVerificationResult.UnknownContact
                        }

                        ContactIdentityConfirmationStoreResult.PersistenceFailure -> {
                            ScannedSafetyNumberVerificationResult.PersistenceFailure
                        }
                    }
                } else {
                    when (
                        val result =
                            withContext(dispatchers.io) {
                                database.contactStore.verifySafetyNumber(
                                    contactId = contact.contactId,
                                    expectedIdentityKey = remoteIdentity,
                                    safetyNumberHash = hash,
                                )
                            }
                    ) {
                        ContactSafetyNumberVerificationStoreResult.Verified -> {
                            ScannedSafetyNumberVerificationResult.Verified
                        }

                        ContactSafetyNumberVerificationStoreResult.NotTofu -> {
                            ScannedSafetyNumberVerificationResult.NotVerifiable
                        }

                        ContactSafetyNumberVerificationStoreResult.UnknownContact -> {
                            ScannedSafetyNumberVerificationResult.UnknownContact
                        }

                        ContactSafetyNumberVerificationStoreResult.IdentityChanged -> {
                            ScannedSafetyNumberVerificationResult.IdentityChanged
                        }
                    }
                }
            } finally {
                safetyNumberHash.fill(0)
            }

        private suspend fun loadContact(contactId: ContactId): ContactSecurityStorage? =
            withContext(dispatchers.io) {
                when (val opened = databaseProvider.open()) {
                    is DatabaseOpenResult.Opened -> opened.database.contactStore.getSecurityByContactId(contactId)

                    is DatabaseOpenResult.OpenFailed,
                    DatabaseOpenResult.PassphraseUnavailable,
                    -> null
                }
            }

        private suspend fun safetyNumberForContact(contact: ContactSecurityStorage): ContactSafetyNumberResult {
            val remoteIdentity =
                if (contact.trustState == ContactTrustState.CHANGED) {
                    contact.pendingIdentityKey
                } else {
                    contact.identityKey
                }
            return remoteIdentity?.let { identity ->
                when (val result = computeSafetyNumber(contact, identity)) {
                    null -> {
                        ContactSafetyNumberResult.IdentityUnavailable
                    }

                    is CryptoResult.Failure -> {
                        ContactSafetyNumberResult.CryptographicFailure
                    }

                    is CryptoResult.Success -> {
                        ContactSafetyNumberResult.Available(
                            ContactSafetyNumber(
                                digits = result.value.digits,
                                scannableFingerprintBytes = result.value.qrPayload.copyBytes(),
                            ),
                        )
                    }
                }
            } ?: ContactSafetyNumberResult.IdentityUnavailable
        }

        override suspend fun confirmIdentityChange(
            contactId: ContactId,
            confirmation: IdentityChangeConfirmation,
        ): IdentityChangeConfirmationResult =
            when (val opened = databaseProvider.open()) {
                is DatabaseOpenResult.Opened -> {
                    val contact =
                        withContext(dispatchers.io) {
                            opened.database.contactStore.getSecurityByContactId(contactId)
                        }
                    contact?.let {
                        contactOperations.withContactLock(contactId) {
                            confirmPendingIdentity(opened.database, it, confirmation)
                        }
                    }
                        ?: IdentityChangeConfirmationResult.UnknownContact
                }

                is DatabaseOpenResult.OpenFailed,
                DatabaseOpenResult.PassphraseUnavailable,
                -> {
                    IdentityChangeConfirmationResult.PersistenceFailure
                }
            }

        private suspend fun confirmPendingIdentity(
            database: ValenceDatabase,
            contact: ContactSecurityStorage,
            confirmation: IdentityChangeConfirmation,
        ): IdentityChangeConfirmationResult {
            val pendingIdentity =
                contact.pendingIdentityKey.takeIf { contact.trustState == ContactTrustState.CHANGED }
            return pendingIdentity?.let { identity ->
                confirmationMaterial(contact, identity, confirmation)?.let { material ->
                    val result =
                        withContext(dispatchers.io) {
                            database.contactStore.confirmPendingIdentityWithRotationControl(
                                contactId = contact.contactId,
                                expectedIdentityKey = identity,
                                trustState = material.trustState,
                                safetyNumberHash = material.safetyNumberHash,
                                nowMillis = clock.nowMillis(),
                                replacementControl = replacementRotationControl(database, contact.contactId),
                            )
                        }
                    when (result) {
                        ContactIdentityConfirmationStoreResult.Confirmed -> {
                            outboundWorkScheduler.scheduleNow()
                            quarantineReplayer.replayForMailbox(contact.mailboxId)
                            IdentityChangeConfirmationResult.Confirmed
                        }

                        ContactIdentityConfirmationStoreResult.NoPendingIdentity -> {
                            IdentityChangeConfirmationResult.NoPendingIdentity
                        }

                        ContactIdentityConfirmationStoreResult.UnknownContact -> {
                            IdentityChangeConfirmationResult.UnknownContact
                        }

                        ContactIdentityConfirmationStoreResult.PersistenceFailure -> {
                            IdentityChangeConfirmationResult.PersistenceFailure
                        }
                    }
                } ?: IdentityChangeConfirmationResult.PersistenceFailure
            } ?: IdentityChangeConfirmationResult.NoPendingIdentity
        }

        @Suppress("ReturnCount")
        private suspend fun replacementRotationControl(
            database: ValenceDatabase,
            contactId: ContactId,
        ): ControlOutboxEnqueue? {
            val nowMillis = clock.nowMillis()
            if (database.outboxStore.pausedRotationControls(contactId, nowMillis).isEmpty()) return null
            val contact = database.contactStore.getSecurityByContactId(contactId) ?: return null
            if (contact.blocked) return null
            val account = database.keyStore.getAccountState() ?: return null
            val generation = account.nextDeliveryKeyGeneration - 1
            if (generation < MINIMUM_DELIVERY_KEY_GENERATION) return null
            val key = database.keyStore.getDeliveryKey() ?: return null
            val keyBytes = key.keyBytes.copyBytes()
            return try {
                val encodedKey = Base64.getUrlEncoder().withoutPadding().encodeToString(keyBytes)
                val controlId = UUID.randomUUID().toString()
                val payload =
                    when (
                        val result =
                            plaintextCodec.encodeControl(
                                PlaintextControl.DeliveryKeyRotation(encodedKey, generation),
                                MessageId(controlId),
                                nowMillis,
                            )
                    ) {
                        is PlaintextCodecResult.Success -> result.value
                        is PlaintextCodecResult.Failure -> return null
                    }
                try {
                    ControlOutboxEnqueue(
                        controlId = controlId,
                        contactId = contactId,
                        controlKind = "delivery_key_rotation",
                        generation = generation,
                        payloadBlob = ImmutableBytes(payload),
                        nextAttemptAtMillis = nowMillis,
                        expiresAtMillis = nowMillis + TimeUnit.DAYS.toMillis(ROTATION_CONTROL_TTL_DAYS),
                    )
                } finally {
                    payload.fill(0)
                }
            } finally {
                keyBytes.fill(0)
            }
        }

        private suspend fun confirmationMaterial(
            contact: ContactSecurityStorage,
            pendingIdentity: ImmutableBytes,
            confirmation: IdentityChangeConfirmation,
        ): IdentityConfirmationMaterial? =
            if (confirmation == IdentityChangeConfirmation.ACCEPT_UNVERIFIED) {
                IdentityConfirmationMaterial(ContactTrustState.TOFU, null)
            } else {
                when (val safetyNumber = computeSafetyNumber(contact, pendingIdentity)) {
                    null,
                    is CryptoResult.Failure,
                    -> {
                        null
                    }

                    is CryptoResult.Success -> {
                        when (val hash = fingerprintHasher.sha256(safetyNumber.value.qrPayload.copyBytes())) {
                            is CryptoResult.Failure -> {
                                null
                            }

                            is CryptoResult.Success -> {
                                IdentityConfirmationMaterial(
                                    ContactTrustState.VERIFIED,
                                    ImmutableBytes(hash.value.copyBytes()),
                                )
                            }
                        }
                    }
                }
            }

        private suspend fun computeSafetyNumber(
            contact: ContactSecurityStorage,
            remoteIdentity: ImmutableBytes,
        ): CryptoResult<com.lnight.valence.core.crypto.SafetyNumber>? =
            when (val result = operationFactory.openLocal()) {
                is SignalStateOperationResult.Failed -> {
                    null
                }

                is SignalStateOperationResult.Opened -> {
                    val operation = result.operation
                    try {
                        calculateSafetyNumber(operation, contact, remoteIdentity)
                    } finally {
                        operation.close()
                    }
                }
            }

        private suspend fun calculateSafetyNumber(
            operation: SignalStateOperation,
            contact: ContactSecurityStorage,
            remoteIdentity: ImmutableBytes,
        ): CryptoResult<com.lnight.valence.core.crypto.SafetyNumber>? =
            operation.localMailboxId?.let { localMailboxId ->
                when (val identity = keyStore.identityPublicKey(operation.stateStore)) {
                    is CryptoResult.Failure -> {
                        identity
                    }

                    is CryptoResult.Success -> {
                        withContext(dispatchers.default) {
                            safetyNumberGenerator.generate(
                                localStableId = localMailboxId.value.encodeToByteArray(),
                                localIdentityKey = identity.value.copyBytes(),
                                remoteStableId = contact.mailboxId.encodeToByteArray(),
                                remoteIdentityKey = remoteIdentity.copyBytes(),
                            )
                        }
                    }
                }
            }

        private data class IdentityConfirmationMaterial(
            val trustState: ContactTrustState,
            val safetyNumberHash: ImmutableBytes?,
        )

        private sealed interface BundleResult {
            data class Ready(
                val bundle: RemotePreKeyBundle,
            ) : BundleResult

            data class Failed(
                val failure: SessionSetupResult,
            ) : BundleResult
        }

        private sealed interface PreflightResult {
            data class Ready(
                val contact: ContactSecurityStorage,
                val localMailboxId: MailboxId,
            ) : PreflightResult

            data class Failed(
                val failure: SessionSetupResult,
            ) : PreflightResult
        }
    }
