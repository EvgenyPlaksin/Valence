package com.lnight.valence.core.model.repository

import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactImportResult
import com.lnight.valence.core.model.ContactInvitePreviewResult
import com.lnight.valence.core.model.ContactSafetyNumberVerificationResult
import kotlinx.coroutines.flow.Flow

interface ContactRepository {
    fun observeContacts(): Flow<List<Contact>>

    suspend fun findContact(contactId: ContactId): Contact?

    suspend fun previewInvite(invite: String): ContactInvitePreviewResult

    suspend fun importInvite(
        invite: String,
        displayNameOverride: String? = null,
    ): ContactImportResult

    suspend fun verifyTofuSafetyNumber(contactId: ContactId): ContactSafetyNumberVerificationResult =
        ContactSafetyNumberVerificationResult.PersistenceFailure
}
