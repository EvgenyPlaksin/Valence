package com.lnight.valence.core.model.repository

import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactDirectoryEntry
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactImportResult
import com.lnight.valence.core.model.ContactInvitePreviewResult
import com.lnight.valence.core.model.ContactSafetyNumberVerificationResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface ContactRepository {
    fun observeContacts(): Flow<List<Contact>>

    fun observeDirectory(): Flow<List<ContactDirectoryEntry>> = kotlinx.coroutines.flow.flowOf(emptyList())

    fun observeBlockedContacts(): Flow<List<Contact>> =
        observeContacts().map { contacts -> contacts.filter(Contact::blocked) }

    suspend fun findContact(contactId: ContactId): Contact?

    suspend fun updateDisplayName(
        contactId: ContactId,
        newName: String,
    ): ContactMutationResult = ContactMutationResult.UnknownContact

    suspend fun previewInvite(invite: String): ContactInvitePreviewResult

    suspend fun importInvite(
        invite: String,
        displayNameOverride: String? = null,
    ): ContactImportResult

    suspend fun setBlocked(
        contactId: ContactId,
        blocked: Boolean,
    ): ContactMutationResult = ContactMutationResult.UnknownContact

    suspend fun setFavorite(
        contactId: ContactId,
        favorite: Boolean,
    ): ContactMutationResult = ContactMutationResult.UnknownContact

    suspend fun deleteContact(contactId: ContactId): ContactMutationResult = ContactMutationResult.UnknownContact

    suspend fun verifyTofuSafetyNumber(contactId: ContactId): ContactSafetyNumberVerificationResult =
        ContactSafetyNumberVerificationResult.PersistenceFailure
}

sealed interface ContactMutationResult {
    data object Updated : ContactMutationResult

    data object UnknownContact : ContactMutationResult
}
