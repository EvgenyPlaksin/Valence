package com.lnight.valence.core.database

import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactDirectoryEntry
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.Conversation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Suppress("TooManyFunctions")
interface LocalContactStore {
    fun observeContacts(): Flow<List<Contact>>

    fun observeDirectory(): Flow<List<ContactDirectoryEntry>> = kotlinx.coroutines.flow.flowOf(emptyList())

    fun observeBlockedContacts(): Flow<List<Contact>> =
        observeContacts().map { contacts -> contacts.filter(Contact::blocked) }

    fun observeContact(contactId: ContactId): Flow<Contact?> = kotlinx.coroutines.flow.flowOf(null)

    suspend fun getContact(contactId: ContactId): Contact?

    suspend fun updateDisplayName(
        contactId: ContactId,
        newName: String,
    ): ContactStoreMutationResult = ContactStoreMutationResult.NotFound

    suspend fun getSecurityByMailboxId(mailboxId: String): ContactSecurityStorage?

    suspend fun getSecurityByContactId(contactId: ContactId): ContactSecurityStorage?

    suspend fun getAllSecurity(): List<ContactSecurityStorage>

    suspend fun putContact(
        contact: Contact,
        keys: ContactKeyStorage,
    )

    suspend fun insertPendingContact(
        contact: Contact,
        keys: ContactKeyStorage,
    ): ContactInsertResult

    suspend fun commitSessionSetup(
        contactId: ContactId,
        session: SignalSessionStorage,
        identityKey: ImmutableBytes,
        conversation: Conversation,
    ): ContactSessionCommitResult

    suspend fun commitControlSessionSetup(
        contactId: ContactId,
        session: SignalSessionStorage,
        identityKey: ImmutableBytes,
    ): ContactSessionCommitResult = ContactSessionCommitResult.PersistenceFailure

    suspend fun recordPendingIdentity(
        contactId: ContactId,
        identityKey: ImmutableBytes,
    ): ContactIdentityUpdateResult

    suspend fun confirmPendingIdentity(
        contactId: ContactId,
        expectedIdentityKey: ImmutableBytes,
        trustState: ContactTrustState,
        safetyNumberHash: ImmutableBytes?,
        nowMillis: Long,
    ): ContactIdentityConfirmationStoreResult

    suspend fun confirmPendingIdentityWithRotationControl(
        contactId: ContactId,
        expectedIdentityKey: ImmutableBytes,
        trustState: ContactTrustState,
        safetyNumberHash: ImmutableBytes?,
        nowMillis: Long,
        replacementControl: ControlOutboxEnqueue?,
    ): ContactIdentityConfirmationStoreResult =
        confirmPendingIdentity(contactId, expectedIdentityKey, trustState, safetyNumberHash, nowMillis)

    suspend fun verifyTofuSafetyNumber(
        contactId: ContactId,
        expectedIdentityKey: ImmutableBytes,
        safetyNumberHash: ImmutableBytes,
    ): ContactSafetyNumberVerificationStoreResult = ContactSafetyNumberVerificationStoreResult.UnknownContact

    suspend fun verifySafetyNumber(
        contactId: ContactId,
        expectedIdentityKey: ImmutableBytes,
        safetyNumberHash: ImmutableBytes,
    ): ContactSafetyNumberVerificationStoreResult = ContactSafetyNumberVerificationStoreResult.UnknownContact

    suspend fun updateDeliveryKeyAndResumeOutbox(
        contactId: ContactId,
        deliveryKey: ImmutableBytes,
        nowMillis: Long,
        displayNameOverride: String? = null,
        acceptedGeneration: Long? = null,
    ): ContactDeliveryKeyUpdateResult

    suspend fun setBlocked(
        contactId: ContactId,
        blocked: Boolean,
    ): ContactStoreMutationResult = ContactStoreMutationResult.NotFound

    suspend fun setFavorite(
        contactId: ContactId,
        favorite: Boolean,
    ): ContactStoreMutationResult = ContactStoreMutationResult.NotFound

    suspend fun deleteContact(contactId: ContactId): ContactStoreMutationResult = ContactStoreMutationResult.NotFound
}

enum class ContactStoreMutationResult {
    Updated,
    NotFound,
}

data class ContactSecurityStorage(
    val contactId: ContactId,
    val mailboxId: String,
    val identityKey: ImmutableBytes?,
    val pendingIdentityKey: ImmutableBytes?,
    val deliveryKey: ImmutableBytes?,
    val deliveryKeyRevision: Long = 0,
    val trustState: ContactTrustState,
    val blocked: Boolean = false,
    val acceptedDeliveryKeyGeneration: Long = 0,
)

enum class ContactInsertResult {
    Inserted,
    Duplicate,
}

enum class ContactIdentityUpdateResult {
    Recorded,
    AlreadyChanged,
    UnknownContact,
    IdentityUnchanged,
    IdentityNotPinned,
}

enum class ContactIdentityConfirmationStoreResult {
    Confirmed,
    NoPendingIdentity,
    UnknownContact,
    PersistenceFailure,
}

enum class ContactSafetyNumberVerificationStoreResult {
    Verified,
    NotTofu,
    UnknownContact,
    IdentityChanged,
}

enum class ContactSessionCommitResult {
    Committed,
    AlreadyEstablished,
    IdentityChanged,
    Blocked,
    UnknownContact,
    PersistenceFailure,
}

sealed interface ContactDeliveryKeyUpdateResult {
    data class Updated(
        val resumedOutboxCount: Int,
    ) : ContactDeliveryKeyUpdateResult

    data object UnknownContact : ContactDeliveryKeyUpdateResult
}
