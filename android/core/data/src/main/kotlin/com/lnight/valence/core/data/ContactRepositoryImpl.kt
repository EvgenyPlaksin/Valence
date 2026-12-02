package com.lnight.valence.core.data

import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.crypto.MailboxUuidMapper
import com.lnight.valence.core.database.ContactInsertResult
import com.lnight.valence.core.database.ContactKeyStorage
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.ImmutableBytes
import com.lnight.valence.core.database.RegistrationState
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactImportResult
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.repository.ContactRepository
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
    ) : ContactRepository {
        override fun observeContacts(): Flow<List<Contact>> =
            flow {
                when (val result = databaseProvider.open()) {
                    is DatabaseOpenResult.Opened -> emitAll(result.database.contactStore.observeContacts())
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

        override suspend fun importInvite(invite: String): ContactImportResult {
            val parsed = inviteCodec.parse(invite) ?: return ContactImportResult.InvalidInvite
            return try {
                withContext(dispatchers.io) {
                    when (val result = databaseProvider.open()) {
                        is DatabaseOpenResult.OpenFailed,
                        DatabaseOpenResult.PassphraseUnavailable,
                        -> {
                            ContactImportResult.PersistenceFailure
                        }

                        is DatabaseOpenResult.Opened -> {
                            val database = result.database
                            val account = database.keyStore.getAccountState()
                            val ownMailboxId =
                                account
                                    ?.takeIf { it.registrationState == RegistrationState.Registered }
                                    ?.mailboxId
                                    ?.let(::MailboxId)
                                    ?: return@withContext ContactImportResult.AccountUnavailable
                            if (ownMailboxId == parsed.mailboxId) return@withContext ContactImportResult.SelfContact
                            if (mailboxUuidMapper.toUuid(parsed.mailboxId) == null) {
                                return@withContext ContactImportResult.InvalidInvite
                            }
                            if (database.contactStore.getSecurityByMailboxId(parsed.mailboxId.value) != null) {
                                return@withContext ContactImportResult.Duplicate
                            }
                            val contactId = identifierGenerator.newContactId()
                            val contact =
                                Contact(
                                    id = contactId,
                                    mailboxId = parsed.mailboxId,
                                    displayName = parsed.displayName,
                                    createdAtMillis = clock.nowMillis(),
                                    trustState = ContactTrustState.PENDING_TOFU,
                                )
                            when (
                                database.contactStore.insertPendingContact(
                                    contact,
                                    ContactKeyStorage(
                                        contactId = contactId.value,
                                        identityKey = null,
                                        deliveryKey = ImmutableBytes(parsed.deliveryKey),
                                        safetyNumberHash = null,
                                        trustState = ContactTrustState.PENDING_TOFU,
                                    ),
                                )
                            ) {
                                ContactInsertResult.Inserted -> ContactImportResult.Added(contactId)
                                ContactInsertResult.Duplicate -> ContactImportResult.Duplicate
                            }
                        }
                    }
                }
            } finally {
                parsed.deliveryKey.fill(0)
            }
        }
    }
