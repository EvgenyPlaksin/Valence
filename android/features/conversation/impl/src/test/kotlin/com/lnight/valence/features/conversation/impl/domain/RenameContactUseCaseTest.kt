package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactImportResult
import com.lnight.valence.core.model.ContactInvitePreviewResult
import com.lnight.valence.core.model.repository.ContactMutationResult
import com.lnight.valence.core.model.repository.ContactRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RenameContactUseCaseTest {
    @Test
    fun `contact display name is trimmed before persistence`() =
        runBlocking {
            val repository = FakeContactRepository()

            val result = RenameContactUseCase(repository)(ContactId("contact-1"), "  Maya  ")

            assertTrue(result)
            assertEquals(ContactId("contact-1"), repository.updatedContactId)
            assertEquals("Maya", repository.updatedDisplayName)
        }

    @Test
    fun `blank contact display name is rejected without persistence`() =
        runBlocking {
            val repository = FakeContactRepository()

            val result = RenameContactUseCase(repository)(ContactId("contact-1"), " \n ")

            assertFalse(result)
            assertEquals(null, repository.updatedDisplayName)
        }

    private class FakeContactRepository : ContactRepository {
        var updatedContactId: ContactId? = null
        var updatedDisplayName: String? = null

        override fun observeContacts(): Flow<List<Contact>> = emptyFlow()

        override suspend fun findContact(contactId: ContactId): Contact? = null

        override suspend fun updateDisplayName(
            contactId: ContactId,
            newName: String,
        ): ContactMutationResult {
            updatedContactId = contactId
            updatedDisplayName = newName
            return ContactMutationResult.Updated
        }

        override suspend fun previewInvite(invite: String): ContactInvitePreviewResult =
            ContactInvitePreviewResult.InvalidInvite

        override suspend fun importInvite(
            invite: String,
            displayNameOverride: String?,
        ): ContactImportResult = ContactImportResult.InvalidInvite

        override suspend fun setBlocked(
            contactId: ContactId,
            blocked: Boolean,
        ): ContactMutationResult = ContactMutationResult.UnknownContact
    }
}
