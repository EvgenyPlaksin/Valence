package com.lnight.valence.core.data

import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.crypto.CryptoResult
import com.lnight.valence.core.crypto.MailboxUuidMapper
import com.lnight.valence.core.crypto.SafetyNumberFingerprintHasher
import com.lnight.valence.core.database.ContactDeliveryKeyUpdateResult
import com.lnight.valence.core.database.ContactInsertResult
import com.lnight.valence.core.database.ContactKeyStorage
import com.lnight.valence.core.database.ContactSafetyNumberVerificationStoreResult
import com.lnight.valence.core.database.ContactStoreMutationResult
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.ImmutableBytes
import com.lnight.valence.core.database.RegistrationState
import com.lnight.valence.core.database.ValenceDatabase
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactDirectoryEntry
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactImportResult
import com.lnight.valence.core.model.ContactInvitePreview
import com.lnight.valence.core.model.ContactInvitePreviewResult
import com.lnight.valence.core.model.ContactSafetyNumberResult
import com.lnight.valence.core.model.ContactSafetyNumberVerificationResult
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.repository.ContactMutationResult
import com.lnight.valence.core.model.repository.ContactRepository
import com.lnight.valence.core.model.repository.OutboundWorkScheduler
import com.lnight.valence.core.model.repository.SessionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class ContactRepositoryImpl
    @Inject
    constructor(
        private val databaseProvider: ValenceDatabaseProvider,
        private val inviteCodec: ContactInviteCodec,
        private val identifierGenerator: ContactIdentifierGenerator,
        private val clock: Clock,
        private val dispatchers: DispatcherProvider,
        private val mailboxUuidMapper: MailboxUuidMapper,
        private val outboundWorkScheduler: OutboundWorkScheduler,
        private val quarantineReplayer: InboundQuarantineReplayer,
        private val sessionRepository: SessionRepository,
        private val fingerprintHasher: SafetyNumberFingerprintHasher,
        private val contactOperations: ContactOperationCoordinator,
    ) : ContactRepository {
        override fun observeContacts(): Flow<List<Contact>> =
            flow {
                when (val result = databaseProvider.open()) {
                    is DatabaseOpenResult.Opened -> emitAll(result.database.contactStore.observeContacts())
                    is DatabaseOpenResult.OpenFailed -> throw result.cause
                    DatabaseOpenResult.PassphraseUnavailable -> error("Database passphrase unavailable")
                }
            }

        override fun observeDirectory(): Flow<List<ContactDirectoryEntry>> =
            flow {
                when (val result = databaseProvider.open()) {
                    is DatabaseOpenResult.Opened -> emitAll(result.database.contactStore.observeDirectory())
                    is DatabaseOpenResult.OpenFailed -> throw result.cause
                    DatabaseOpenResult.PassphraseUnavailable -> error("Database passphrase unavailable")
                }
            }

        override fun observeBlockedContacts(): Flow<List<Contact>> =
            flow {
                when (val result = databaseProvider.open()) {
                    is DatabaseOpenResult.Opened -> emitAll(result.database.contactStore.observeBlockedContacts())
                    is DatabaseOpenResult.OpenFailed -> throw result.cause
                    DatabaseOpenResult.PassphraseUnavailable -> error("Database passphrase unavailable")
                }
            }

        override suspend fun findContact(contactId: ContactId): Contact? =
            withContext(dispatchers.io) {
                when (val result = databaseProvider.open()) {
                    is DatabaseOpenResult.Opened -> result.database.contactStore.getContact(contactId)
                    is DatabaseOpenResult.OpenFailed -> throw result.cause
                    DatabaseOpenResult.PassphraseUnavailable -> error("Database passphrase unavailable")
                }
            }

        override suspend fun updateDisplayName(
            contactId: ContactId,
            newName: String,
        ): ContactMutationResult =
            withContext(dispatchers.io) {
                when (val result = databaseProvider.open()) {
                    is DatabaseOpenResult.Opened -> {
                        when (result.database.contactStore.updateDisplayName(contactId, newName.trim())) {
                            ContactStoreMutationResult.Updated -> ContactMutationResult.Updated
                            ContactStoreMutationResult.NotFound -> ContactMutationResult.UnknownContact
                        }
                    }

                    is DatabaseOpenResult.OpenFailed -> {
                        throw result.cause
                    }

                    DatabaseOpenResult.PassphraseUnavailable -> {
                        error("Database passphrase unavailable")
                    }
                }
            }

        override suspend fun setBlocked(
            contactId: ContactId,
            blocked: Boolean,
        ): ContactMutationResult =
            withContext(dispatchers.io) {
                contactOperations.withContactLock(contactId) {
                    when (val result = databaseProvider.open()) {
                        is DatabaseOpenResult.Opened -> {
                            when (result.database.contactStore.setBlocked(contactId, blocked)) {
                                ContactStoreMutationResult.Updated -> ContactMutationResult.Updated
                                ContactStoreMutationResult.NotFound -> ContactMutationResult.UnknownContact
                            }
                        }

                        is DatabaseOpenResult.OpenFailed -> {
                            throw result.cause
                        }

                        DatabaseOpenResult.PassphraseUnavailable -> {
                            error("Database passphrase unavailable")
                        }
                    }
                }
            }

        override suspend fun setFavorite(
            contactId: ContactId,
            favorite: Boolean,
        ): ContactMutationResult =
            withContext(dispatchers.io) {
                when (val result = databaseProvider.open()) {
                    is DatabaseOpenResult.Opened -> {
                        when (result.database.contactStore.setFavorite(contactId, favorite)) {
                            ContactStoreMutationResult.Updated -> ContactMutationResult.Updated
                            ContactStoreMutationResult.NotFound -> ContactMutationResult.UnknownContact
                        }
                    }

                    is DatabaseOpenResult.OpenFailed -> {
                        throw result.cause
                    }

                    DatabaseOpenResult.PassphraseUnavailable -> {
                        error("Database passphrase unavailable")
                    }
                }
            }

        override suspend fun deleteContact(contactId: ContactId): ContactMutationResult =
            withContext(dispatchers.io) {
                contactOperations.withContactLock(contactId) {
                    when (val result = databaseProvider.open()) {
                        is DatabaseOpenResult.Opened -> {
                            when (result.database.contactStore.deleteContact(contactId)) {
                                ContactStoreMutationResult.Updated -> ContactMutationResult.Updated
                                ContactStoreMutationResult.NotFound -> ContactMutationResult.UnknownContact
                            }
                        }

                        is DatabaseOpenResult.OpenFailed -> {
                            throw result.cause
                        }

                        DatabaseOpenResult.PassphraseUnavailable -> {
                            error("Database passphrase unavailable")
                        }
                    }
                }
            }

        override suspend fun previewInvite(invite: String): ContactInvitePreviewResult {
            val parsed = inviteCodec.parse(invite) ?: return ContactInvitePreviewResult.InvalidInvite
            return try {
                withContext(dispatchers.io) { previewParsedInvite(parsed) }
            } finally {
                parsed.deliveryKey.fill(0)
            }
        }

        private suspend fun previewParsedInvite(parsed: ParsedContactInvite): ContactInvitePreviewResult =
            when (val result = databaseProvider.open()) {
                is DatabaseOpenResult.OpenFailed,
                DatabaseOpenResult.PassphraseUnavailable,
                -> {
                    ContactInvitePreviewResult.PersistenceFailure
                }

                is DatabaseOpenResult.Opened -> {
                    val database = result.database
                    val ownMailboxId =
                        database.keyStore
                            .getAccountState()
                            ?.takeIf { it.registrationState == RegistrationState.Registered }
                            ?.mailboxId
                            ?.let(::MailboxId)
                            ?: return ContactInvitePreviewResult.AccountUnavailable
                    if (ownMailboxId == parsed.mailboxId) {
                        ContactInvitePreviewResult.SelfContact
                    } else {
                        ContactInvitePreviewResult.Available(
                            ContactInvitePreview(
                                mailboxId = parsed.mailboxId,
                                displayName = parsed.displayName,
                                isExistingContact =
                                    database.contactStore.getSecurityByMailboxId(parsed.mailboxId.value) != null,
                            ),
                        )
                    }
                }
            }

        override suspend fun importInvite(
            invite: String,
            displayNameOverride: String?,
        ): ContactImportResult {
            val parsed = inviteCodec.parse(invite) ?: return ContactImportResult.InvalidInvite
            val sanitizedOverride =
                displayNameOverride
                    ?.let(inviteCodec::sanitizeDisplayName)
                    ?.takeIf(String::isNotBlank)
            return try {
                withContext(dispatchers.io) { importParsedInvite(parsed, sanitizedOverride) }
            } finally {
                parsed.deliveryKey.fill(0)
            }
        }

        @Suppress("CyclomaticComplexMethod", "LongMethod")
        override suspend fun verifyTofuSafetyNumber(contactId: ContactId): ContactSafetyNumberVerificationResult =
            contactOperations.withContactLock(contactId) {
                when (val opened = databaseProvider.open()) {
                    is DatabaseOpenResult.OpenFailed,
                    DatabaseOpenResult.PassphraseUnavailable,
                    -> {
                        ContactSafetyNumberVerificationResult.PersistenceFailure
                    }

                    is DatabaseOpenResult.Opened -> {
                        val database = opened.database
                        val contact =
                            withContext(dispatchers.io) {
                                database.contactStore.getSecurityByContactId(contactId)
                            } ?: return@withContactLock ContactSafetyNumberVerificationResult.UnknownContact
                        if (contact.trustState != ContactTrustState.TOFU) {
                            return@withContactLock ContactSafetyNumberVerificationResult.NotTofu
                        }
                        val expectedIdentityKey =
                            contact.identityKey
                                ?: return@withContactLock ContactSafetyNumberVerificationResult.IdentityUnavailable
                        when (val safetyNumber = sessionRepository.safetyNumber(contactId)) {
                            is ContactSafetyNumberResult.Available -> {
                                val fingerprintBytes = safetyNumber.value.scannableFingerprintBytes
                                val hashResult =
                                    try {
                                        withContext(dispatchers.default) {
                                            fingerprintHasher.sha256(fingerprintBytes)
                                        }
                                    } finally {
                                        fingerprintBytes.fill(0)
                                    }
                                when (hashResult) {
                                    is CryptoResult.Failure -> {
                                        ContactSafetyNumberVerificationResult.CryptographicFailure
                                    }

                                    is CryptoResult.Success -> {
                                        val hashBytes = hashResult.value.copyBytes()
                                        try {
                                            when (
                                                withContext(dispatchers.io) {
                                                    database.contactStore.verifyTofuSafetyNumber(
                                                        contactId = contactId,
                                                        expectedIdentityKey = expectedIdentityKey,
                                                        safetyNumberHash = ImmutableBytes(hashBytes),
                                                    )
                                                }
                                            ) {
                                                ContactSafetyNumberVerificationStoreResult.Verified -> {
                                                    ContactSafetyNumberVerificationResult.Verified
                                                }

                                                ContactSafetyNumberVerificationStoreResult.NotTofu -> {
                                                    ContactSafetyNumberVerificationResult.NotTofu
                                                }

                                                ContactSafetyNumberVerificationStoreResult.UnknownContact -> {
                                                    ContactSafetyNumberVerificationResult.UnknownContact
                                                }

                                                ContactSafetyNumberVerificationStoreResult.IdentityChanged -> {
                                                    ContactSafetyNumberVerificationResult.PersistenceFailure
                                                }
                                            }
                                        } finally {
                                            hashBytes.fill(0)
                                        }
                                    }
                                }
                            }

                            ContactSafetyNumberResult.UnknownContact -> {
                                ContactSafetyNumberVerificationResult.UnknownContact
                            }

                            ContactSafetyNumberResult.IdentityUnavailable -> {
                                ContactSafetyNumberVerificationResult.IdentityUnavailable
                            }

                            ContactSafetyNumberResult.CryptographicFailure -> {
                                ContactSafetyNumberVerificationResult.CryptographicFailure
                            }
                        }
                    }
                }
            }

        private suspend fun importParsedInvite(
            parsed: ParsedContactInvite,
            displayNameOverride: String?,
        ): ContactImportResult =
            when (val result = databaseProvider.open()) {
                is DatabaseOpenResult.OpenFailed,
                DatabaseOpenResult.PassphraseUnavailable,
                -> {
                    ContactImportResult.PersistenceFailure
                }

                is DatabaseOpenResult.Opened -> {
                    val imported = importWithDatabase(result.database, parsed, displayNameOverride)
                    if (imported is ContactImportResult.Added || imported is ContactImportResult.Updated) {
                        quarantineReplayer.replayForMailbox(parsed.mailboxId.value)
                    }
                    imported
                }
            }

        private suspend fun importWithDatabase(
            database: ValenceDatabase,
            parsed: ParsedContactInvite,
            displayNameOverride: String?,
        ): ContactImportResult {
            val ownMailboxId =
                database.keyStore
                    .getAccountState()
                    ?.takeIf { it.registrationState == RegistrationState.Registered }
                    ?.mailboxId
                    ?.let(::MailboxId)
                    ?: return ContactImportResult.AccountUnavailable
            return when {
                ownMailboxId == parsed.mailboxId -> {
                    ContactImportResult.SelfContact
                }

                mailboxUuidMapper.toUuid(parsed.mailboxId) == null -> {
                    ContactImportResult.InvalidInvite
                }

                else -> {
                    val existingContact = database.contactStore.getSecurityByMailboxId(parsed.mailboxId.value)
                    if (existingContact == null) {
                        insertPendingContact(database, parsed, displayNameOverride)
                    } else {
                        updateExistingContact(database, existingContact.contactId, parsed, displayNameOverride)
                    }
                }
            }
        }

        private suspend fun updateExistingContact(
            database: ValenceDatabase,
            contactId: ContactId,
            parsed: ParsedContactInvite,
            displayNameOverride: String?,
        ): ContactImportResult =
            when (
                val updated =
                    database.contactStore.updateDeliveryKeyAndResumeOutbox(
                        contactId,
                        ImmutableBytes(parsed.deliveryKey),
                        clock.nowMillis(),
                        displayNameOverride,
                        parsed.generation,
                    )
            ) {
                is ContactDeliveryKeyUpdateResult.Updated -> {
                    outboundWorkScheduler.scheduleNow()
                    ContactImportResult.Updated(contactId, updated.resumedOutboxCount)
                }

                ContactDeliveryKeyUpdateResult.UnknownContact -> {
                    ContactImportResult.PersistenceFailure
                }
            }

        private suspend fun insertPendingContact(
            database: ValenceDatabase,
            parsed: ParsedContactInvite,
            displayNameOverride: String?,
        ): ContactImportResult {
            val contactId = identifierGenerator.newContactId()
            val contact =
                Contact(
                    id = contactId,
                    mailboxId = parsed.mailboxId,
                    displayName = displayNameOverride ?: parsed.displayName,
                    createdAtMillis = clock.nowMillis(),
                    trustState = ContactTrustState.PENDING_TOFU,
                )
            return when (
                database.contactStore.insertPendingContact(
                    contact,
                    ContactKeyStorage(
                        contactId = contactId.value,
                        identityKey = null,
                        deliveryKey = ImmutableBytes(parsed.deliveryKey),
                        safetyNumberHash = null,
                        trustState = ContactTrustState.PENDING_TOFU,
                        acceptedDeliveryKeyGeneration = parsed.generation ?: 0,
                    ),
                )
            ) {
                ContactInsertResult.Inserted -> ContactImportResult.Added(contactId)
                ContactInsertResult.Duplicate -> ContactImportResult.Duplicate
            }
        }
    }
