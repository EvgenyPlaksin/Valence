package com.lnight.valence.core.data

import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.crypto.CryptoResult
import com.lnight.valence.core.crypto.MailboxUuidMapper
import com.lnight.valence.core.crypto.SafetyNumberFingerprintHasher
import com.lnight.valence.core.database.AccountStateStorage
import com.lnight.valence.core.database.ContactDeliveryKeyUpdateResult
import com.lnight.valence.core.database.ContactInsertResult
import com.lnight.valence.core.database.ContactKeyStorage
import com.lnight.valence.core.database.ContactSecurityStorage
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.ImmutableBytes
import com.lnight.valence.core.database.LocalContactStore
import com.lnight.valence.core.database.LocalKeyStore
import com.lnight.valence.core.database.RegistrationState
import com.lnight.valence.core.database.ValenceDatabase
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactImportResult
import com.lnight.valence.core.model.ContactInvitePreviewResult
import com.lnight.valence.core.model.ContactSafetyNumberResult
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.IdentityChangeConfirmation
import com.lnight.valence.core.model.IdentityChangeConfirmationResult
import com.lnight.valence.core.model.SessionSetupResult
import com.lnight.valence.core.model.repository.OutboundWorkScheduler
import com.lnight.valence.core.model.repository.SessionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy

class ContactRepositoryImplTest {
    private val mailboxId = "mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa"
    private val encodedDeliveryKey = "AAECAwQFBgcICQoLDA0ODw"

    @Test
    fun `invite import stores pending contact without identity or conversation`() =
        runBlocking {
            val harness = harness()

            val result =
                harness.repository.importInvite(
                    "valence://invite/v1?m=$mailboxId&d=$encodedDeliveryKey&n=Alice",
                )

            assertTrue(result is ContactImportResult.Added)
            assertEquals(ContactTrustState.PENDING_TOFU, harness.insertedContact?.trustState)
            assertNull(harness.insertedKeys?.identityKey)
            assertEquals(ContactTrustState.PENDING_TOFU, harness.insertedKeys?.trustState)
            assertEquals("Alice", harness.insertedContact?.displayName)
            assertArrayEquals(ByteArray(16) { it.toByte() }, harness.insertedKeys?.deliveryKey?.copyBytes())
            assertEquals(1, harness.insertCount)
            assertEquals(0, harness.conversationAccessCount)
        }

    @Test
    fun `blank invite nickname falls back to short mailbox id`() =
        runBlocking {
            val harness = harness()

            val result =
                harness.repository.importInvite(
                    "valence://invite/v1?m=$mailboxId&d=$encodedDeliveryKey&n=%20%20",
                )

            assertTrue(result is ContactImportResult.Added)
            assertEquals(mailboxId.takeLast(6), harness.insertedContact?.displayName)
        }

    @Test
    fun `invite preview returns sanitized details without importing contact`() =
        runBlocking {
            val harness = harness()

            val result =
                harness.repository.previewInvite(
                    "valence://invite/v1?m=$mailboxId&d=$encodedDeliveryKey&n=Alice%0A",
                )

            assertEquals(
                ContactInvitePreviewResult.Available(
                    com.lnight.valence.core.model.ContactInvitePreview(
                        mailboxId =
                            com.lnight.valence.core.model
                                .MailboxId(mailboxId),
                        displayName = "Alice",
                        isExistingContact = false,
                    ),
                ),
                result,
            )
            assertEquals(0, harness.insertCount)
            assertEquals(0, harness.conversationAccessCount)
        }

    @Test
    fun `invite import applies a nickname override to a new contact`() =
        runBlocking {
            val harness = harness()

            val result =
                harness.repository.importInvite(
                    "valence://invite/v1?m=$mailboxId&d=$encodedDeliveryKey&n=Alice",
                    "Alicia",
                )

            assertTrue(result is ContactImportResult.Added)
            assertEquals("Alicia", harness.insertedContact?.displayName)
        }

    @Test
    fun `invite import rejects self and updates existing mailbox delivery keys`() =
        runBlocking {
            val self = harness(ownMailboxId = mailboxId)
            assertEquals(
                ContactImportResult.SelfContact,
                self.repository.importInvite("valence://invite/v1?m=$mailboxId&d=$encodedDeliveryKey"),
            )
            assertEquals(0, self.insertCount)

            val duplicate = harness(existingMailboxId = mailboxId)
            assertEquals(
                ContactImportResult.Updated(ContactId("existing"), 2),
                duplicate.repository.importInvite("valence://invite/v1?m=$mailboxId&d=$encodedDeliveryKey"),
            )
            assertEquals(0, duplicate.insertCount)
            assertEquals(1, duplicate.deliveryKeyUpdateCount)
            assertNull(duplicate.updatedDisplayName)
            assertArrayEquals(ByteArray(16) { it.toByte() }, duplicate.updatedDeliveryKey?.copyBytes())
        }

    @Test
    fun `invite reimport applies only an explicit display name override`() =
        runBlocking {
            val existing = harness(existingMailboxId = mailboxId)

            val result =
                existing.repository.importInvite(
                    "valence://invite/v1?m=$mailboxId&d=$encodedDeliveryKey&n=Embedded",
                    "Local name",
                )

            assertTrue(result is ContactImportResult.Updated)
            assertEquals("Local name", existing.updatedDisplayName)
        }

    @Suppress("LongMethod", "ThrowsCount")
    private fun harness(
        ownMailboxId: String = "mbx_aaaaaaaaaaaaaaaaaaaaaaaaae",
        existingMailboxId: String? = null,
    ): Harness {
        var insertedContact: Contact? = null
        var insertedKeys: ContactKeyStorage? = null
        var insertCount = 0
        var conversationAccessCount = 0
        var deliveryKeyUpdateCount = 0
        var updatedDeliveryKey: ImmutableBytes? = null
        var updatedDisplayName: String? = null
        val localKeyStore =
            proxy(LocalKeyStore::class.java) { method, _ ->
                when (method.name.substringBefore('-')) {
                    "getAccountState" -> {
                        AccountStateStorage(
                            mailboxId = ownMailboxId,
                            registrationState = RegistrationState.Registered,
                            nextSignedPreKeyId = 1,
                            nextOneTimePreKeyId = 1,
                            nextKyberPreKeyId = 1,
                            pendingDeliveryKey = null,
                            pendingDeliveryKeyHash = null,
                            pendingDeliveryKeyCreatedAtMillis = null,
                        )
                    }

                    else -> {
                        throw UnsupportedOperationException(method.name)
                    }
                }
            }
        val localContactStore =
            proxy(LocalContactStore::class.java) { method, arguments ->
                when (method.name.substringBefore('-')) {
                    "getSecurityByMailboxId" -> {
                        existingMailboxId
                            ?.takeIf { it == arguments?.firstOrNull() }
                            ?.let {
                                ContactSecurityStorage(
                                    contactId = ContactId("existing"),
                                    mailboxId = it,
                                    identityKey = null,
                                    pendingIdentityKey = null,
                                    deliveryKey = ImmutableBytes(ByteArray(16)),
                                    trustState = ContactTrustState.PENDING_TOFU,
                                )
                            }
                    }

                    "insertPendingContact" -> {
                        insertedContact = arguments?.getOrNull(0) as Contact
                        insertedKeys = arguments.getOrNull(1) as ContactKeyStorage
                        insertCount += 1
                        ContactInsertResult.Inserted
                    }

                    "updateDeliveryKeyAndResumeOutbox" -> {
                        deliveryKeyUpdateCount += 1
                        updatedDeliveryKey = arguments?.getOrNull(1) as ImmutableBytes
                        updatedDisplayName = arguments.getOrNull(3) as String?
                        ContactDeliveryKeyUpdateResult.Updated(2)
                    }

                    else -> {
                        throw UnsupportedOperationException(method.name)
                    }
                }
            }
        val database =
            proxy(ValenceDatabase::class.java) { method, _ ->
                when (method.name) {
                    "getKeyStore" -> {
                        localKeyStore
                    }

                    "getContactStore" -> {
                        localContactStore
                    }

                    "getConversationStore" -> {
                        conversationAccessCount += 1
                        throw AssertionError("Invite import must not create a conversation")
                    }

                    "close" -> {
                        Unit
                    }

                    else -> {
                        throw UnsupportedOperationException(method.name)
                    }
                }
            }
        val provider =
            object : ValenceDatabaseProvider {
                override suspend fun open() = DatabaseOpenResult.Opened(database)

                override suspend fun close() = Unit
            }
        val repository =
            ContactRepositoryImpl(
                databaseProvider = provider,
                inviteCodec = ContactInviteCodec(MailboxUuidMapper()),
                identifierGenerator =
                    object : ContactIdentifierGenerator {
                        override fun newContactId() = ContactId("imported")

                        override fun newConversationId() =
                            com.lnight.valence.core.model
                                .ConversationId("unused")
                    },
                clock =
                    object : Clock {
                        override fun nowMillis() = 1L
                    },
                dispatchers =
                    object : DispatcherProvider {
                        override val main = Dispatchers.Unconfined
                        override val io = Dispatchers.Unconfined
                        override val default = Dispatchers.Unconfined
                    },
                mailboxUuidMapper = MailboxUuidMapper(),
                outboundWorkScheduler =
                    object : OutboundWorkScheduler {
                        override fun scheduleNow() = Unit

                        override fun scheduleAt(epochMillis: Long) = Unit
                    },
                quarantineReplayer =
                    object : InboundQuarantineReplayer {
                        override suspend fun replayForMailbox(mailboxId: String) = Unit
                    },
                sessionRepository =
                    object : SessionRepository {
                        override suspend fun ensureSession(contactId: com.lnight.valence.core.model.ContactId) =
                            SessionSetupResult.AlreadyEstablished

                        override suspend fun safetyNumber(contactId: com.lnight.valence.core.model.ContactId) =
                            ContactSafetyNumberResult.IdentityUnavailable

                        override suspend fun confirmIdentityChange(
                            contactId: com.lnight.valence.core.model.ContactId,
                            confirmation: IdentityChangeConfirmation,
                        ) = IdentityChangeConfirmationResult.NoPendingIdentity
                    },
                fingerprintHasher =
                    object : SafetyNumberFingerprintHasher {
                        override fun sha256(scannableFingerprintBytes: ByteArray) =
                            CryptoResult.Failure(com.lnight.valence.core.crypto.CryptoFailure.InvalidInput)
                    },
                contactOperations = ContactOperationCoordinator(),
            )
        return Harness(
            repository,
            { insertedContact },
            { insertedKeys },
            { insertCount },
            { conversationAccessCount },
            { deliveryKeyUpdateCount },
            { updatedDeliveryKey },
            { updatedDisplayName },
        )
    }

    private fun <T : Any> proxy(
        type: Class<T>,
        handler: (java.lang.reflect.Method, Array<out Any?>?) -> Any?,
    ): T {
        val invocationHandler =
            InvocationHandler { proxy, method, arguments ->
                when (method.name) {
                    "toString" -> type.simpleName
                    "hashCode" -> System.identityHashCode(proxy)
                    "equals" -> proxy === arguments?.firstOrNull()
                    else -> handler(method, arguments)
                }
            }
        return requireNotNull(type.cast(Proxy.newProxyInstance(type.classLoader, arrayOf(type), invocationHandler)))
    }

    private class Harness(
        val repository: ContactRepositoryImpl,
        private val contact: () -> Contact?,
        private val keys: () -> ContactKeyStorage?,
        private val inserts: () -> Int,
        private val conversationAccesses: () -> Int,
        private val deliveryKeyUpdates: () -> Int,
        private val updatedKey: () -> ImmutableBytes?,
        private val displayName: () -> String?,
    ) {
        val insertedContact get() = contact()
        val insertedKeys get() = keys()
        val insertCount get() = inserts()
        val conversationAccessCount get() = conversationAccesses()
        val deliveryKeyUpdateCount get() = deliveryKeyUpdates()
        val updatedDeliveryKey get() = updatedKey()
        val updatedDisplayName get() = displayName()
    }
}
