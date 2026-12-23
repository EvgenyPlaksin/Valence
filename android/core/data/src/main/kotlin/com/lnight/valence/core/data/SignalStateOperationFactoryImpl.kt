package com.lnight.valence.core.data

import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.crypto.CryptoBytes
import com.lnight.valence.core.crypto.CryptoKeyAliases.MASTER_WRAPPING_KEY
import com.lnight.valence.core.crypto.CryptoResult.Failure
import com.lnight.valence.core.crypto.CryptoResult.Success
import com.lnight.valence.core.crypto.KeyMaterialWrapper
import com.lnight.valence.core.crypto.MailboxUuidMapper
import com.lnight.valence.core.crypto.RegistrationKeyMaterial
import com.lnight.valence.core.crypto.SignalStateStore
import com.lnight.valence.core.crypto.WrappedKeyMaterial
import com.lnight.valence.core.database.ContactIdentityUpdateResult
import com.lnight.valence.core.database.ContactSecurityStorage
import com.lnight.valence.core.database.ContactSessionCommitResult
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.DatabaseOpenResult.OpenFailed
import com.lnight.valence.core.database.DatabaseOpenResult.Opened
import com.lnight.valence.core.database.DatabaseOpenResult.PassphraseUnavailable
import com.lnight.valence.core.database.IdentityKeyStorage
import com.lnight.valence.core.database.ImmutableBytes
import com.lnight.valence.core.database.InboundCommitResult
import com.lnight.valence.core.database.InboundDisposition
import com.lnight.valence.core.database.InboundMessageCommit
import com.lnight.valence.core.database.KyberPreKeyRole
import com.lnight.valence.core.database.KyberPreKeyStorage
import com.lnight.valence.core.database.LocalKeyStore
import com.lnight.valence.core.database.MessageMutationResult
import com.lnight.valence.core.database.OneTimePreKeyStorage
import com.lnight.valence.core.database.PendingSenderInboundCommit
import com.lnight.valence.core.database.PendingSenderInboundResult
import com.lnight.valence.core.database.PendingSenderSessionStorage
import com.lnight.valence.core.database.PreKeyIdReservation
import com.lnight.valence.core.database.PreKeyNamespace
import com.lnight.valence.core.database.RegistrationKeySetStorage
import com.lnight.valence.core.database.RegistrationState
import com.lnight.valence.core.database.SignalSessionStorage
import com.lnight.valence.core.database.SignedPreKeyStorage
import com.lnight.valence.core.database.ValenceDatabase
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.Conversation
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageDirection
import com.lnight.valence.core.model.MessageId
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class SignalStateOperationFactoryImpl
    @Inject
    constructor(
        private val databaseProvider: ValenceDatabaseProvider,
        private val wrapper: KeyMaterialWrapper,
        private val recordMapper: CryptoRecordStorageMapper,
        private val dispatchers: DispatcherProvider,
        private val mailboxUuidMapper: MailboxUuidMapper,
    ) : SignalStateOperationFactory {
        override suspend fun openLocal(): SignalStateOperationResult =
            withContext(dispatchers.io) {
                when (val databaseResult = databaseProvider.open()) {
                    is Opened -> loadOperation(databaseResult.database, null)

                    is OpenFailed,
                    PassphraseUnavailable,
                    -> SignalStateOperationResult.Failed(SignalStateOperationFailure.DatabaseUnavailable)
                }
            }

        override suspend fun openForContact(mailboxId: MailboxId): SignalStateOperationResult =
            withContext(dispatchers.io) {
                when (val databaseResult = databaseProvider.open()) {
                    is Opened -> {
                        val contact =
                            databaseResult.database.contactStore.getSecurityByMailboxId(mailboxId.value)
                                ?: return@withContext SignalStateOperationResult.Failed(
                                    SignalStateOperationFailure.UnknownContact,
                                )
                        if (contact.trustState == ContactTrustState.CHANGED) {
                            return@withContext SignalStateOperationResult.Failed(
                                SignalStateOperationFailure.IdentityChanged,
                            )
                        }
                        val uuid =
                            mailboxUuidMapper.toUuid(MailboxId(contact.mailboxId))
                                ?: return@withContext SignalStateOperationResult.Failed(
                                    SignalStateOperationFailure.InvalidContact,
                                )
                        val session = databaseResult.database.sessionStore.getSession(contact.contactId)
                        loadOperation(
                            databaseResult.database,
                            contact,
                            uuid.toString(),
                            listOf(contact),
                            listOfNotNull(session),
                        )
                    }

                    is OpenFailed,
                    PassphraseUnavailable,
                    -> {
                        SignalStateOperationResult.Failed(SignalStateOperationFailure.DatabaseUnavailable)
                    }
                }
            }

        override suspend fun openInboundSnapshot(): SignalStateOperationResult =
            withContext(dispatchers.io) {
                when (val databaseResult = databaseProvider.open()) {
                    is Opened -> {
                        val database = databaseResult.database
                        loadOperation(
                            database = database,
                            contact = null,
                            contacts = database.contactStore.getAllSecurity(),
                            sessions = database.sessionStore.getSessions(),
                            pendingSessions = database.messageRequestStore.pendingSessions(),
                        )
                    }

                    is OpenFailed,
                    PassphraseUnavailable,
                    -> {
                        SignalStateOperationResult.Failed(SignalStateOperationFailure.DatabaseUnavailable)
                    }
                }
            }

        private suspend fun loadOperation(
            database: ValenceDatabase,
            contact: ContactSecurityStorage?,
            sessionAddress: String? = null,
            contacts: List<ContactSecurityStorage> = listOfNotNull(contact),
            sessions: List<com.lnight.valence.core.database.SignalSessionStorage> = emptyList(),
            pendingSessions: List<PendingSenderSessionStorage> = emptyList(),
        ): SignalStateOperationResult {
            val store = LazySignalStateStore(wrapper)
            val keyStore = database.keyStore
            val identity = keyStore.getIdentityKey()
            val localMailboxId = keyStore.getAccountState()?.mailboxId?.let(::MailboxId)
            val identityLoaded =
                identity == null ||
                    (identity.keyStoreAlias == MASTER_WRAPPING_KEY && storeIdentity(store, identity))
            keyStore.getRegistrationId()?.let(store::putRegistrationId)
            val contactsByMailboxId = contacts.associateBy { it.mailboxId }
            val contactsById = contacts.associateBy { it.contactId }
            val activeSessionMailboxIds =
                sessions.mapNotNull { session -> contactsById[session.contactId]?.mailboxId }.toSet()
            val pendingWithoutActiveSession =
                pendingSessions.filterNot { it.senderMailboxId in activeSessionMailboxIds }
            val stateLoaded =
                identityLoaded &&
                    loadPreKeys(keyStore, store) &&
                    loadContactSessions(contacts, sessions, store) &&
                    loadPendingSessions(pendingWithoutActiveSession, contactsByMailboxId, store)
            return if (!stateLoaded) {
                store.clear()
                SignalStateOperationResult.Failed(SignalStateOperationFailure.KeyMaterialUnavailable)
            } else {
                SignalStateOperationResult.Opened(
                    Operation(
                        database = database,
                        contactId = contact?.contactId,
                        sessionAddress = sessionAddress,
                        localMailboxId = localMailboxId,
                        store = store,
                        recordMapper = recordMapper,
                        dispatchers = dispatchers,
                        sessionRevisions = sessions.associate { it.contactId to it.sessionRevision },
                        pendingSessionRevisions =
                            pendingWithoutActiveSession.associate {
                                it.senderMailboxId to it.expectedSessionRevision
                            },
                        contactsByMailboxId = contactsByMailboxId,
                        mailboxUuidMapper = mailboxUuidMapper,
                    ),
                )
            }
        }

        private suspend fun loadPreKeys(
            keyStore: LocalKeyStore,
            store: LazySignalStateStore,
        ): Boolean {
            for (record in keyStore.getOneTimePreKeys()) {
                store.addPreKey(record)
            }
            for (record in keyStore.getSignedPreKeys()) {
                store.addSignedPreKey(record)
            }
            for (record in keyStore.getKyberPreKeys()) {
                store.addKyberPreKey(record)
            }
            return true
        }

        @Suppress("ReturnCount")
        private fun loadContactSessions(
            contacts: List<ContactSecurityStorage>,
            sessions: List<com.lnight.valence.core.database.SignalSessionStorage>,
            store: LazySignalStateStore,
        ): Boolean {
            for (contact in contacts) {
                val address =
                    mailboxUuidMapper.toUuid(MailboxId(contact.mailboxId))?.toString()
                        ?: return false
                contact.identityKey?.let { store.saveRemoteIdentity(address, CryptoBytes(it.copyBytes())) }
            }
            val contactsById = contacts.associateBy { it.contactId }
            for (session in sessions) {
                val contact = contactsById[session.contactId] ?: return false
                val address =
                    mailboxUuidMapper.toUuid(MailboxId(contact.mailboxId))?.toString()
                        ?: return false
                store.addSession(address, session.recordBlob, session.recordIv)
            }
            return true
        }

        private fun loadPendingSessions(
            sessions: List<PendingSenderSessionStorage>,
            contactsByMailboxId: Map<String, ContactSecurityStorage>,
            store: LazySignalStateStore,
        ): Boolean =
            sessions.all { session ->
                loadPendingSession(session, contactsByMailboxId[session.senderMailboxId], store)
            }

        private fun loadPendingSession(
            session: PendingSenderSessionStorage,
            contact: ContactSecurityStorage?,
            store: LazySignalStateStore,
        ): Boolean {
            val mailboxId = MailboxId(session.senderMailboxId)
            val address = mailboxUuidMapper.toUuid(mailboxId)?.toString()
            val identityFailed =
                if (address == null) {
                    true
                } else if (contact?.identityKey != null) {
                    false
                } else {
                    store.saveRemoteIdentity(
                        address,
                        CryptoBytes(session.verifiedIdentityKey.copyBytes()),
                    )
                }
            if (address != null && !identityFailed) {
                store.addSession(address, session.recordBlob, session.recordIv)
            }
            return address != null && !identityFailed
        }

        private fun storeIdentity(
            store: LazySignalStateStore,
            identity: IdentityKeyStorage,
        ): Boolean {
            val value = unwrap(identity.wrappedPrivateKey, identity.wrapIv) ?: return false
            store.putIdentityKeyPair(value)
            return true
        }

        private fun unwrap(
            ciphertext: ImmutableBytes,
            iv: ImmutableBytes,
        ): CryptoBytes? =
            when (
                val result =
                    wrapper.unwrap(
                        WrappedKeyMaterial(
                            alias = MASTER_WRAPPING_KEY,
                            ciphertext = CryptoBytes(ciphertext.copyBytes()),
                            iv = CryptoBytes(iv.copyBytes()),
                        ),
                    )
            ) {
                is Failure -> null
                is Success -> CryptoBytes(result.value).also { result.value.fill(0) }
            }
    }

@Suppress("TooManyFunctions")
private class Operation(
    private val database: ValenceDatabase,
    private val contactId: ContactId?,
    private val sessionAddress: String?,
    override val localMailboxId: MailboxId?,
    private val store: LazySignalStateStore,
    private val recordMapper: CryptoRecordStorageMapper,
    private val dispatchers: DispatcherProvider,
    private val sessionRevisions: Map<ContactId, Long>,
    private val pendingSessionRevisions: Map<String, Long?>,
    private val contactsByMailboxId: Map<String, ContactSecurityStorage>,
    private val mailboxUuidMapper: MailboxUuidMapper,
) : SignalStateOperation {
    private var closed = false

    override val stateStore: SignalStateStore
        get() {
            check(!closed)
            return store
        }

    override val hasKeyMaterialFailure: Boolean
        get() = store.hasKeyMaterialFailure

    override fun contactForMailbox(mailboxId: MailboxId): ContactSecurityStorage? = contactsByMailboxId[mailboxId.value]

    override fun hasSessionForMailbox(mailboxId: MailboxId): Boolean {
        val address = mailboxUuidMapper.toUuid(mailboxId)?.toString() ?: return false
        return store.getSession(address) != null
    }

    override suspend fun reservePreKeyIds(
        namespace: PreKeyNamespace,
        count: Int,
    ): PreKeyIdReservation =
        withContext(dispatchers.io) {
            database.keyStore.reservePreKeyIds(namespace, count)
        }

    override suspend fun persistRegistrationMaterial(
        material: RegistrationKeyMaterial,
        mailboxId: String,
        deliveryKey: CryptoBytes,
    ): SignalStateCommitResult =
        try {
            withContext(dispatchers.io) {
                val identityPair =
                    store.getIdentityKeyPair() ?: return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                val wrappedIdentity =
                    recordMapper.wrap(identityPair) ?: return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                val signedPreKey =
                    recordMapper.toSignedPreKeyStorage(
                        material.signedPreKey.id,
                        material.signedPreKey.publicKey,
                        material.signedPreKey.signature,
                        store.getSignedPreKey(material.signedPreKey.id),
                        material.createdAtMillis,
                    )
                        ?: return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                val kyberPreKeys =
                    listOf(material.lastResortKyberPreKey to KyberPreKeyRole.LastResort) +
                        material.oneTimeKyberPreKeys.map { it to KyberPreKeyRole.OneTime }
                val wrappedKyber = mutableListOf<KyberPreKeyStorage>()
                for ((key, role) in kyberPreKeys) {
                    wrappedKyber +=
                        recordMapper.toKyberPreKeyStorage(
                            key,
                            role,
                            store.getKyberPreKey(key.id),
                            material.createdAtMillis,
                        )
                            ?: return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                }
                val oneTimePreKeys = mutableListOf<OneTimePreKeyStorage>()
                for (key in material.oneTimePreKeys) {
                    oneTimePreKeys +=
                        recordMapper.toOneTimePreKeyStorage(key, store.getPreKey(key.id))
                            ?: return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                }
                database.keyStore.putRegistrationKeySet(
                    RegistrationKeySetStorage(
                        identityKey =
                            IdentityKeyStorage(
                                publicKey = ImmutableBytes(material.identityKey.copyBytes()),
                                wrappedPrivateKey = ImmutableBytes(wrappedIdentity.ciphertext.copyBytes()),
                                wrapIv = ImmutableBytes(wrappedIdentity.iv.copyBytes()),
                                keyStoreAlias = MASTER_WRAPPING_KEY,
                                createdAtMillis = material.createdAtMillis,
                            ),
                        registrationId = material.registrationId,
                        signedPreKey = signedPreKey,
                        kyberPreKeys = wrappedKyber,
                        oneTimePreKeys = oneTimePreKeys,
                        retiredAtMillis = material.createdAtMillis,
                        mailboxId = mailboxId,
                        deliveryKey = ImmutableBytes(deliveryKey.copyBytes()),
                    ),
                )
                SignalStateCommitResult.Committed
            }
        } finally {
            close()
        }

    override suspend fun commitInbound(request: InboundCommitRequest): SignalStateCommitResult =
        try {
            withContext(dispatchers.io) {
                val address =
                    mailboxUuidMapper.toUuid(request.contact.mailboxId.let(::MailboxId))?.toString()
                        ?: return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                val serializedSession =
                    store.mutatedSession(address)
                        ?: return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                val wrappedSession =
                    recordMapper.wrap(serializedSession)
                        ?: return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                val consumedEc = store.consumedOneTimePreKeyIds.singleOrNull()
                val consumedKyber = store.consumedOneTimeKyberPreKeyIds.singleOrNull()
                if (store.consumedOneTimePreKeyIds.size > 1 || store.consumedOneTimeKyberPreKeyIds.size > 1) {
                    return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                }
                when (
                    database.messageStore.commitInbound(
                        InboundMessageCommit(
                            serverSeq = request.serverSeq,
                            serverTsMillis = request.serverTsMillis,
                            contactId = request.contact.contactId,
                            identityKey = ImmutableBytes(request.identityKey.copyBytes()),
                            expectedSessionRevision = sessionRevisions[request.contact.contactId],
                            session =
                                SignalSessionStorage(
                                    contactId = request.contact.contactId,
                                    recordBlob = ImmutableBytes(wrappedSession.ciphertext.copyBytes()),
                                    recordIv = ImmutableBytes(wrappedSession.iv.copyBytes()),
                                    recordVersion = 1,
                                    updatedAtMillis = request.committedAtMillis,
                                    sessionRevision = sessionRevisions[request.contact.contactId] ?: 0,
                                ),
                            message = request.message,
                            control = request.control,
                            deliveryReceiptCandidate = request.deliveryReceiptCandidate,
                            disposition = request.disposition,
                            consumedOneTimePreKeyId = consumedEc,
                            consumedOneTimeKyberPreKeyId = consumedKyber,
                            quarantinedServerSeq = request.quarantinedServerSeq,
                            committedAtMillis = request.committedAtMillis,
                            allowSettledReplay = request.allowSettledReplay,
                        ),
                    )
                ) {
                    is InboundCommitResult.Committed -> SignalStateCommitResult.Committed

                    is InboundCommitResult.AlreadySettled -> SignalStateCommitResult.Duplicate

                    InboundCommitResult.SessionConflict -> SignalStateCommitResult.SessionConflict

                    InboundCommitResult.IdentityChanged -> SignalStateCommitResult.IdentityChanged

                    InboundCommitResult.NotBlocked -> SignalStateCommitResult.NotBlocked

                    InboundCommitResult.UnknownContact,
                    InboundCommitResult.MissingConsumedPreKey,
                    -> SignalStateCommitResult.KeyMaterialUnavailable
                }
            }
        } finally {
            close()
        }

    override suspend fun commitPendingSenderInbound(request: PendingSenderInboundRequest): SignalStateCommitResult =
        try {
            withContext(dispatchers.io) {
                val address =
                    mailboxUuidMapper.toUuid(request.senderMailboxId)?.toString()
                        ?: return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                val serializedSession =
                    store.mutatedSession(address)
                        ?: return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                val wrappedSession =
                    recordMapper.wrap(serializedSession)
                        ?: return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                val consumedEc = store.consumedOneTimePreKeyIds.singleOrNull()
                val consumedKyber = store.consumedOneTimeKyberPreKeyIds.singleOrNull()
                if (store.consumedOneTimePreKeyIds.size > 1 || store.consumedOneTimeKyberPreKeyIds.size > 1) {
                    return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                }
                when (
                    database.inboundStore.commitPendingSenderInbound(
                        PendingSenderInboundCommit(
                            serverSeq = request.serverSeq,
                            serverTsMillis = request.serverTsMillis,
                            senderMailboxId = request.senderMailboxId.value,
                            session =
                                PendingSenderSessionStorage(
                                    senderMailboxId = request.senderMailboxId.value,
                                    verifiedIdentityKey = ImmutableBytes(request.identityKey.copyBytes()),
                                    recordBlob = ImmutableBytes(wrappedSession.ciphertext.copyBytes()),
                                    recordIv = ImmutableBytes(wrappedSession.iv.copyBytes()),
                                    recordVersion = 1,
                                    expectedSessionRevision = pendingSessionRevisions[request.senderMailboxId.value],
                                    updatedAtMillis = request.committedAtMillis,
                                    expiresAtMillis = request.expiresAtMillis,
                                ),
                            request = request.messageRequest,
                            consumedOneTimePreKeyId = consumedEc,
                            consumedOneTimeKyberPreKeyId = consumedKyber,
                            disposition = request.disposition,
                            committedAtMillis = request.committedAtMillis,
                        ),
                    )
                ) {
                    is PendingSenderInboundResult.Committed -> SignalStateCommitResult.Committed
                    is PendingSenderInboundResult.AlreadySettled -> SignalStateCommitResult.Duplicate
                    PendingSenderInboundResult.SessionConflict -> SignalStateCommitResult.SessionConflict
                    PendingSenderInboundResult.CapacityExceeded -> SignalStateCommitResult.CapacityExceeded
                    PendingSenderInboundResult.Blocked -> SignalStateCommitResult.NotBlocked
                    PendingSenderInboundResult.MissingConsumedPreKey -> SignalStateCommitResult.KeyMaterialUnavailable
                }
            }
        } finally {
            close()
        }

    override suspend fun commitSessionSetup(
        identityKey: CryptoBytes,
        conversationId: ConversationId,
        nowMillis: Long,
    ): ContactSessionCommitResult =
        try {
            withContext(dispatchers.io) {
                val contact = contactId ?: return@withContext ContactSessionCommitResult.UnknownContact
                val address = sessionAddress ?: return@withContext ContactSessionCommitResult.UnknownContact
                val serializedSession =
                    store.getSession(address) ?: return@withContext ContactSessionCommitResult.PersistenceFailure
                val wrappedSession =
                    recordMapper.wrap(serializedSession)
                        ?: return@withContext ContactSessionCommitResult.PersistenceFailure
                database.contactStore.commitSessionSetup(
                    contactId = contact,
                    session =
                        SignalSessionStorage(
                            contactId = contact,
                            recordBlob = ImmutableBytes(wrappedSession.ciphertext.copyBytes()),
                            recordIv = ImmutableBytes(wrappedSession.iv.copyBytes()),
                            recordVersion = 1,
                            updatedAtMillis = nowMillis,
                            sessionRevision = sessionRevisions[contact] ?: 0,
                        ),
                    identityKey = ImmutableBytes(identityKey.copyBytes()),
                    conversation =
                        Conversation(
                            id = conversationId,
                            contactId = contact,
                            lastMessageId = null,
                            lastMessageAtMillis = null,
                            unreadCount = 0,
                            pinned = false,
                            mutedUntilMillis = null,
                        ),
                )
            }
        } finally {
            close()
        }

    override suspend fun commitControlSessionSetup(
        identityKey: CryptoBytes,
        nowMillis: Long,
    ): ContactSessionCommitResult =
        try {
            withContext(dispatchers.io) {
                val contact = contactId ?: return@withContext ContactSessionCommitResult.UnknownContact
                val address = sessionAddress ?: return@withContext ContactSessionCommitResult.UnknownContact
                val serializedSession =
                    store.getSession(address) ?: return@withContext ContactSessionCommitResult.PersistenceFailure
                val wrappedSession =
                    recordMapper.wrap(serializedSession)
                        ?: return@withContext ContactSessionCommitResult.PersistenceFailure
                database.contactStore.commitControlSessionSetup(
                    contactId = contact,
                    session =
                        SignalSessionStorage(
                            contactId = contact,
                            recordBlob = ImmutableBytes(wrappedSession.ciphertext.copyBytes()),
                            recordIv = ImmutableBytes(wrappedSession.iv.copyBytes()),
                            recordVersion = 1,
                            updatedAtMillis = nowMillis,
                            sessionRevision = sessionRevisions[contact] ?: 0,
                        ),
                    identityKey = ImmutableBytes(identityKey.copyBytes()),
                )
            }
        } finally {
            close()
        }

    override suspend fun recordPendingIdentity(
        contactId: ContactId,
        identityKey: CryptoBytes,
    ): ContactIdentityUpdateResult =
        try {
            withContext(dispatchers.io) {
                database.contactStore.recordPendingIdentity(contactId, ImmutableBytes(identityKey.copyBytes()))
            }
        } finally {
            close()
        }

    override suspend fun sealOutbound(
        messageId: MessageId,
        envelope: ByteArray,
        updatedAtMillis: Long,
    ): SignalStateCommitResult =
        try {
            withContext(dispatchers.io) {
                if (store.identityChanged) return@withContext SignalStateCommitResult.IdentityChanged
                val contact = contactId ?: return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                val address = sessionAddress ?: return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                val serializedSession =
                    store.getSession(address)
                        ?: return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                val wrappedSession =
                    recordMapper.wrap(serializedSession)
                        ?: return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                when (
                    database.messageStore.sealOutbound(
                        messageId,
                        SignalSessionStorage(
                            contactId = contact,
                            recordBlob = ImmutableBytes(wrappedSession.ciphertext.copyBytes()),
                            recordIv = ImmutableBytes(wrappedSession.iv.copyBytes()),
                            recordVersion = 1,
                            updatedAtMillis = updatedAtMillis,
                            sessionRevision = sessionRevisions[contact] ?: 0,
                        ),
                        ImmutableBytes(envelope),
                    )
                ) {
                    MessageMutationResult.Updated -> SignalStateCommitResult.Committed
                    MessageMutationResult.MissingMessage -> SignalStateCommitResult.MissingMessage
                    MessageMutationResult.MissingOutbox -> SignalStateCommitResult.MissingOutbox
                    MessageMutationResult.SessionConflict -> SignalStateCommitResult.SessionConflict
                }
            }
        } finally {
            close()
        }

    override suspend fun sealControlOutbound(
        controlId: String,
        envelope: ByteArray,
        updatedAtMillis: Long,
    ): SignalStateCommitResult =
        try {
            withContext(dispatchers.io) {
                if (store.identityChanged) return@withContext SignalStateCommitResult.IdentityChanged
                val contact = contactId ?: return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                val address = sessionAddress ?: return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                val serializedSession =
                    store.getSession(address)
                        ?: return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                val wrappedSession =
                    recordMapper.wrap(serializedSession)
                        ?: return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                when (
                    database.outboxStore.sealControlOutbound(
                        controlId,
                        SignalSessionStorage(
                            contactId = contact,
                            recordBlob = ImmutableBytes(wrappedSession.ciphertext.copyBytes()),
                            recordIv = ImmutableBytes(wrappedSession.iv.copyBytes()),
                            recordVersion = 1,
                            updatedAtMillis = updatedAtMillis,
                            sessionRevision = sessionRevisions[contact] ?: 0,
                        ),
                        ImmutableBytes(envelope),
                    )
                ) {
                    MessageMutationResult.Updated -> SignalStateCommitResult.Committed
                    MessageMutationResult.SessionConflict -> SignalStateCommitResult.SessionConflict
                    MessageMutationResult.MissingOutbox -> SignalStateCommitResult.MissingOutbox
                    MessageMutationResult.MissingMessage -> SignalStateCommitResult.MissingMessage
                }
            }
        } finally {
            close()
        }

    override suspend fun sealControlBatchOutbound(
        controlIds: List<String>,
        envelope: ByteArray,
        updatedAtMillis: Long,
    ): SignalStateCommitResult =
        try {
            withContext(dispatchers.io) {
                if (store.identityChanged) return@withContext SignalStateCommitResult.IdentityChanged
                val contact = contactId ?: return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                val address = sessionAddress ?: return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                val serializedSession =
                    store.getSession(address)
                        ?: return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                val wrappedSession =
                    recordMapper.wrap(serializedSession)
                        ?: return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                when (
                    database.outboxStore.sealControlBatchOutbound(
                        controlIds,
                        SignalSessionStorage(
                            contactId = contact,
                            recordBlob = ImmutableBytes(wrappedSession.ciphertext.copyBytes()),
                            recordIv = ImmutableBytes(wrappedSession.iv.copyBytes()),
                            recordVersion = 1,
                            updatedAtMillis = updatedAtMillis,
                            sessionRevision = sessionRevisions[contact] ?: 0,
                        ),
                        ImmutableBytes(envelope),
                    )
                ) {
                    MessageMutationResult.Updated -> SignalStateCommitResult.Committed
                    MessageMutationResult.SessionConflict -> SignalStateCommitResult.SessionConflict
                    MessageMutationResult.MissingOutbox -> SignalStateCommitResult.MissingOutbox
                    MessageMutationResult.MissingMessage -> SignalStateCommitResult.MissingMessage
                }
            }
        } finally {
            close()
        }

    override fun close() {
        if (!closed) {
            closed = true
            store.clear()
        }
    }
}

@Suppress("TooManyFunctions")
private class LazySignalStateStore(
    private val wrapper: KeyMaterialWrapper,
) : SignalStateStore {
    private var identityKeyPair: ByteArray? = null
    private var registrationId: Int? = null
    private val remoteIdentities = mutableMapOf<String, ByteArray>()
    private val sessionRecords = mutableMapOf<String, WrappedSessionRecord>()
    private val sessions = mutableMapOf<String, ByteArray>()
    private val mutatedSessions = mutableSetOf<String>()
    private val preKeyRecords = mutableMapOf<Int, OneTimePreKeyStorage>()
    private val preKeys = mutableMapOf<Int, ByteArray>()
    private val signedPreKeyRecords = mutableMapOf<Int, SignedPreKeyStorage>()
    private val signedPreKeys = mutableMapOf<Int, ByteArray>()
    private val kyberPreKeyRecords = mutableMapOf<Int, KyberPreKeyStorage>()
    private val kyberPreKeys = mutableMapOf<Int, ByteArray>()
    private val kyberRoles = mutableMapOf<Int, KyberPreKeyRole>()
    private val removedOneTimePreKeys = mutableSetOf<Int>()
    private val usedKyberPreKeys = mutableSetOf<Int>()
    var identityChanged = false
        private set
    var hasKeyMaterialFailure = false
        private set

    val consumedOneTimePreKeyIds: Set<Int>
        get() = removedOneTimePreKeys.toSet()

    val consumedOneTimeKyberPreKeyIds: Set<Int>
        get() = usedKyberPreKeys.filterTo(mutableSetOf()) { kyberRoles[it] == KyberPreKeyRole.OneTime }

    override fun getIdentityKeyPair(): CryptoBytes? = identityKeyPair?.let(::CryptoBytes)

    override fun putIdentityKeyPair(serialized: CryptoBytes) {
        identityKeyPair?.fill(0)
        identityKeyPair = serialized.copyBytes()
    }

    override fun getRegistrationId(): Int? = registrationId

    override fun putRegistrationId(registrationId: Int) {
        this.registrationId = registrationId
    }

    override fun getRemoteIdentity(address: String): CryptoBytes? = remoteIdentities[address]?.let(::CryptoBytes)

    override fun saveRemoteIdentity(
        address: String,
        identityKey: CryptoBytes,
    ): Boolean {
        val existing = remoteIdentities[address]
        if (existing != null && !existing.contentEquals(identityKey.copyBytes())) {
            identityChanged = true
            return true
        }
        if (existing == null) remoteIdentities[address] = identityKey.copyBytes()
        return false
    }

    override fun getSession(address: String): CryptoBytes? = loadSession(address)?.let(::CryptoBytes)

    fun addSession(
        address: String,
        recordBlob: ImmutableBytes,
        recordIv: ImmutableBytes,
    ) {
        sessionRecords[address] =
            WrappedSessionRecord(
                recordBlob = recordBlob,
                recordIv = recordIv,
            )
    }

    fun mutatedSession(address: String): CryptoBytes? {
        if (address !in mutatedSessions) return null
        return getSession(address)
    }

    @Suppress("ReturnCount")
    private fun loadSession(address: String): ByteArray? {
        sessions[address]?.let { return it }
        val record = sessionRecords[address] ?: return null
        return unwrap(record.recordBlob, record.recordIv)?.copyBytes()?.also { sessions[address] = it }
    }

    private data class WrappedSessionRecord(
        val recordBlob: ImmutableBytes,
        val recordIv: ImmutableBytes,
    )

    override fun putSession(
        address: String,
        serialized: CryptoBytes,
    ) {
        sessions.putAndWipe(address, serialized.copyBytes())
        mutatedSessions += address
    }

    override fun deleteSession(address: String) {
        sessions.remove(address)?.fill(0)
        mutatedSessions += address
    }

    override fun getPreKey(id: Int): CryptoBytes? =
        loadKey(id, preKeyRecords[id]?.let { it.wrappedPrivateKey to it.wrapIv }, preKeys)?.let(::CryptoBytes)

    fun addPreKey(record: OneTimePreKeyStorage) {
        preKeyRecords[record.preKeyId] = record
    }

    override fun putPreKey(
        id: Int,
        serialized: CryptoBytes,
    ) {
        preKeys.putAndWipe(id, serialized.copyBytes())
    }

    override fun removePreKey(id: Int) {
        if (preKeyRecords.remove(id) != null || preKeys.containsKey(id)) removedOneTimePreKeys.add(id)
        preKeys.remove(id)?.fill(0)
    }

    override fun getSignedPreKey(id: Int): CryptoBytes? =
        loadKey(
            id,
            signedPreKeyRecords[id]?.let { it.wrappedPrivateKey to it.wrapIv },
            signedPreKeys,
        )?.let(::CryptoBytes)

    override fun getSignedPreKeys(): List<CryptoBytes> = signedPreKeyRecords.keys.mapNotNull { getSignedPreKey(it) }

    fun addSignedPreKey(record: SignedPreKeyStorage) {
        signedPreKeyRecords[record.preKeyId] = record
    }

    override fun putSignedPreKey(
        id: Int,
        serialized: CryptoBytes,
    ) {
        signedPreKeys.putAndWipe(id, serialized.copyBytes())
    }

    override fun removeSignedPreKey(id: Int) {
        signedPreKeyRecords.remove(id)
        signedPreKeys.remove(id)?.fill(0)
    }

    override fun getKyberPreKey(id: Int): CryptoBytes? =
        loadKey(id, kyberPreKeyRecords[id]?.let { it.wrappedPrivateKey to it.wrapIv }, kyberPreKeys)?.let(::CryptoBytes)

    override fun getKyberPreKeys(): List<CryptoBytes> = kyberPreKeyRecords.keys.mapNotNull { getKyberPreKey(it) }

    fun addKyberPreKey(record: KyberPreKeyStorage) {
        kyberPreKeyRecords[record.preKeyId] = record
        kyberRoles[record.preKeyId] = record.role
    }

    override fun putKyberPreKey(
        id: Int,
        serialized: CryptoBytes,
    ) {
        kyberPreKeys.putAndWipe(id, serialized.copyBytes())
    }

    fun putKyberPreKey(
        id: Int,
        serialized: CryptoBytes,
        role: KyberPreKeyRole,
    ) {
        putKyberPreKey(id, serialized)
        kyberRoles[id] = role
    }

    override fun markKyberPreKeyUsed(
        id: Int,
        signedPreKeyId: Int,
        baseKey: CryptoBytes,
    ) {
        usedKyberPreKeys.add(id)
    }

    fun clear() {
        identityKeyPair?.fill(0)
        identityKeyPair = null
        remoteIdentities.values.forEach { it.fill(0) }
        remoteIdentities.clear()
        sessions.values.forEach { it.fill(0) }
        sessions.clear()
        sessionRecords.clear()
        mutatedSessions.clear()
        preKeys.values.forEach { it.fill(0) }
        preKeys.clear()
        preKeyRecords.clear()
        signedPreKeys.values.forEach { it.fill(0) }
        signedPreKeys.clear()
        signedPreKeyRecords.clear()
        kyberPreKeys.values.forEach { it.fill(0) }
        kyberPreKeys.clear()
        kyberPreKeyRecords.clear()
        kyberRoles.clear()
        removedOneTimePreKeys.clear()
        usedKyberPreKeys.clear()
        registrationId = null
        hasKeyMaterialFailure = false
    }

    @Suppress("ReturnCount")
    private fun loadKey(
        id: Int,
        record: Pair<ImmutableBytes, ImmutableBytes>?,
        cache: MutableMap<Int, ByteArray>,
    ): ByteArray? {
        cache[id]?.let { return it }
        record ?: return null
        return unwrap(record.first, record.second)?.copyBytes()?.also { cache[id] = it }
    }

    private fun unwrap(
        ciphertext: ImmutableBytes,
        iv: ImmutableBytes,
    ): CryptoBytes? =
        when (
            val result =
                wrapper.unwrap(
                    WrappedKeyMaterial(
                        alias = MASTER_WRAPPING_KEY,
                        ciphertext = CryptoBytes(ciphertext.copyBytes()),
                        iv = CryptoBytes(iv.copyBytes()),
                    ),
                )
        ) {
            is Failure -> {
                hasKeyMaterialFailure = true
                null
            }

            is Success -> {
                CryptoBytes(result.value).also { result.value.fill(0) }
            }
        }

    private fun MutableMap<String, ByteArray>.putAndWipe(
        key: String,
        value: ByteArray,
    ) {
        put(key, value)?.fill(0)
    }

    private fun MutableMap<Int, ByteArray>.putAndWipe(
        key: Int,
        value: ByteArray,
    ) {
        put(key, value)?.fill(0)
    }
}
