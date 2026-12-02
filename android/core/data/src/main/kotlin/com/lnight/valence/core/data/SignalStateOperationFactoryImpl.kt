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
import com.lnight.valence.core.database.InboundMessageCommit
import com.lnight.valence.core.database.KyberPreKeyRole
import com.lnight.valence.core.database.KyberPreKeyStorage
import com.lnight.valence.core.database.LocalKeyStore
import com.lnight.valence.core.database.MessageMutationResult
import com.lnight.valence.core.database.OneTimePreKeyStorage
import com.lnight.valence.core.database.PreKeyIdReservation
import com.lnight.valence.core.database.PreKeyNamespace
import com.lnight.valence.core.database.RegistrationKeySetStorage
import com.lnight.valence.core.database.RegistrationState
import com.lnight.valence.core.database.SignalSessionStorage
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
                        loadOperation(databaseResult.database, contact, uuid.toString())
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
        ): SignalStateOperationResult {
            val store = InMemorySignalStateStore()
            val keyStore = database.keyStore
            val identity = keyStore.getIdentityKey()
            val localMailboxId = keyStore.getAccountState()?.mailboxId?.let(::MailboxId)
            val identityLoaded =
                identity == null ||
                    (identity.keyStoreAlias == MASTER_WRAPPING_KEY && storeIdentity(store, identity))
            keyStore.getRegistrationId()?.let(store::putRegistrationId)
            val stateLoaded =
                identityLoaded &&
                    loadPreKeys(keyStore, store) &&
                    loadContactSession(database, contact, sessionAddress, store)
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
                    ),
                )
            }
        }

        private suspend fun loadPreKeys(
            keyStore: LocalKeyStore,
            store: InMemorySignalStateStore,
        ): Boolean {
            var loaded = true
            for (record in keyStore.getOneTimePreKeys()) {
                val value = unwrap(record.wrappedPrivateKey, record.wrapIv)
                if (value == null) {
                    loaded = false
                    break
                }
                store.putPreKey(record.preKeyId, value)
            }
            if (loaded) {
                for (record in keyStore.getSignedPreKeys()) {
                    val value = unwrap(record.wrappedPrivateKey, record.wrapIv)
                    if (value == null) {
                        loaded = false
                        break
                    }
                    store.putSignedPreKey(record.preKeyId, value)
                }
            }
            if (loaded) {
                for (record in keyStore.getKyberPreKeys()) {
                    val value = unwrap(record.wrappedPrivateKey, record.wrapIv)
                    if (value == null) {
                        loaded = false
                        break
                    }
                    store.putKyberPreKey(record.preKeyId, value, record.role)
                }
            }
            return loaded
        }

        private suspend fun loadContactSession(
            database: ValenceDatabase,
            contact: ContactSecurityStorage?,
            sessionAddress: String?,
            store: InMemorySignalStateStore,
        ): Boolean {
            if (contact == null || sessionAddress == null) return true
            contact.identityKey?.let { store.saveRemoteIdentity(sessionAddress, CryptoBytes(it.copyBytes())) }
            val session = database.sessionStore.getSession(contact.contactId)
            var loaded = true
            if (session != null) {
                val value = unwrap(session.recordBlob, session.recordIv)
                if (value == null) {
                    loaded = false
                } else {
                    store.putSession(sessionAddress, value)
                }
            }
            return loaded
        }

        private fun storeIdentity(
            store: InMemorySignalStateStore,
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

private class Operation(
    private val database: ValenceDatabase,
    private val contactId: ContactId?,
    private val sessionAddress: String?,
    override val localMailboxId: MailboxId?,
    private val store: InMemorySignalStateStore,
    private val recordMapper: CryptoRecordStorageMapper,
    private val dispatchers: DispatcherProvider,
) : SignalStateOperation {
    private var closed = false

    override val stateStore: SignalStateStore
        get() {
            check(!closed)
            return store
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

    override suspend fun commitInbound(message: Message): SignalStateCommitResult =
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
                val consumedEc = store.consumedOneTimePreKeyIds.singleOrNull()
                val consumedKyber = store.consumedOneTimeKyberPreKeyIds.singleOrNull()
                if (store.consumedOneTimePreKeyIds.size > 1 || store.consumedOneTimeKyberPreKeyIds.size > 1) {
                    return@withContext SignalStateCommitResult.KeyMaterialUnavailable
                }
                when (
                    database.messageStore.commitInbound(
                        InboundMessageCommit(
                            message = message,
                            session =
                                SignalSessionStorage(
                                    contactId = contact,
                                    recordBlob = ImmutableBytes(wrappedSession.ciphertext.copyBytes()),
                                    recordIv = ImmutableBytes(wrappedSession.iv.copyBytes()),
                                    recordVersion = 1,
                                    updatedAtMillis = message.receivedAtMillis ?: message.createdAtMillis,
                                ),
                            consumedOneTimePreKeyId = consumedEc,
                            consumedOneTimeKyberPreKeyId = consumedKyber,
                        ),
                    )
                ) {
                    InboundCommitResult.Stored -> SignalStateCommitResult.Committed
                    InboundCommitResult.Duplicate -> SignalStateCommitResult.Duplicate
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

    override suspend fun recordPendingIdentity(identityKey: CryptoBytes): ContactIdentityUpdateResult =
        try {
            withContext(dispatchers.io) {
                val contact = contactId ?: return@withContext ContactIdentityUpdateResult.UnknownContact
                database.contactStore.recordPendingIdentity(contact, ImmutableBytes(identityKey.copyBytes()))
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
                        ),
                        ImmutableBytes(envelope),
                    )
                ) {
                    MessageMutationResult.Updated -> SignalStateCommitResult.Committed
                    MessageMutationResult.MissingMessage -> SignalStateCommitResult.MissingMessage
                    MessageMutationResult.MissingOutbox -> SignalStateCommitResult.MissingOutbox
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
private class InMemorySignalStateStore : SignalStateStore {
    private var identityKeyPair: ByteArray? = null
    private var registrationId: Int? = null
    private val remoteIdentities = mutableMapOf<String, ByteArray>()
    private val sessions = mutableMapOf<String, ByteArray>()
    private val preKeys = mutableMapOf<Int, ByteArray>()
    private val signedPreKeys = mutableMapOf<Int, ByteArray>()
    private val kyberPreKeys = mutableMapOf<Int, ByteArray>()
    private val kyberRoles = mutableMapOf<Int, KyberPreKeyRole>()
    private val removedOneTimePreKeys = mutableSetOf<Int>()
    private val usedKyberPreKeys = mutableSetOf<Int>()
    var identityChanged = false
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

    override fun getSession(address: String): CryptoBytes? = sessions[address]?.let(::CryptoBytes)

    override fun putSession(
        address: String,
        serialized: CryptoBytes,
    ) {
        sessions.putAndWipe(address, serialized.copyBytes())
    }

    override fun deleteSession(address: String) {
        sessions.remove(address)?.fill(0)
    }

    override fun getPreKey(id: Int): CryptoBytes? = preKeys[id]?.let(::CryptoBytes)

    override fun putPreKey(
        id: Int,
        serialized: CryptoBytes,
    ) {
        preKeys.putAndWipe(id, serialized.copyBytes())
    }

    override fun removePreKey(id: Int) {
        if (preKeys.remove(id) != null) removedOneTimePreKeys.add(id)
    }

    override fun getSignedPreKey(id: Int): CryptoBytes? = signedPreKeys[id]?.let(::CryptoBytes)

    override fun getSignedPreKeys(): List<CryptoBytes> = signedPreKeys.values.map(::CryptoBytes)

    override fun putSignedPreKey(
        id: Int,
        serialized: CryptoBytes,
    ) {
        signedPreKeys.putAndWipe(id, serialized.copyBytes())
    }

    override fun removeSignedPreKey(id: Int) {
        signedPreKeys.remove(id)?.fill(0)
    }

    override fun getKyberPreKey(id: Int): CryptoBytes? = kyberPreKeys[id]?.let(::CryptoBytes)

    override fun getKyberPreKeys(): List<CryptoBytes> = kyberPreKeys.values.map(::CryptoBytes)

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
        preKeys.values.forEach { it.fill(0) }
        preKeys.clear()
        signedPreKeys.values.forEach { it.fill(0) }
        signedPreKeys.clear()
        kyberPreKeys.values.forEach { it.fill(0) }
        kyberPreKeys.clear()
        kyberRoles.clear()
        removedOneTimePreKeys.clear()
        usedKyberPreKeys.clear()
        registrationId = null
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
