package com.lnight.valence.features.contacts.impl.domain

import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactDirectoryEntry
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.MailboxId
import org.junit.Assert.assertEquals
import org.junit.Test

class GroupContactsUseCaseTest {
    @Test
    fun `accented Latin names sort under their base letter and digits use number section`() {
        val sections =
            GroupContactsUseCase().invoke(
                listOf(
                    entry("1", "123 Contact"),
                    entry("2", "Élodie"),
                    entry("3", "Alice"),
                ),
            )

        assertEquals(listOf('A', 'E', '#'), sections.map { it.letter })
    }

    @Test
    fun `favorites remain in alphabetical sections`() {
        val sections =
            GroupContactsUseCase().invoke(
                listOf(
                    entry("1", "Zara", favorite = true),
                    entry("2", "Bob", favorite = true),
                ),
            )

        assertEquals(listOf("Bob", "Zara"), sections.flatMap { it.entries }.map { it.contact.displayName })
    }

    private fun entry(
        id: String,
        name: String,
        favorite: Boolean = false,
    ): ContactDirectoryEntry =
        ContactDirectoryEntry(
            contact =
                Contact(
                    id = ContactId(id),
                    mailboxId = MailboxId("mbx_$id"),
                    displayName = name,
                    createdAtMillis = 1,
                    trustState = ContactTrustState.VERIFIED,
                ),
            favorite = favorite,
            conversationId = null,
            mutedUntilMillis = null,
        )
}
