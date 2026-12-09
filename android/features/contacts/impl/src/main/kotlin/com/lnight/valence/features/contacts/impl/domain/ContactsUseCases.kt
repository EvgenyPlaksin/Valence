package com.lnight.valence.features.contacts.impl.domain

import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactDirectoryEntry
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.repository.ContactMutationResult
import com.lnight.valence.core.model.repository.ContactRepository
import com.lnight.valence.core.model.repository.ConversationMutationResult
import com.lnight.valence.core.model.repository.ConversationRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveContactDirectoryUseCase
    @Inject
    constructor(
        private val contacts: ContactRepository,
    ) {
        operator fun invoke(): Flow<List<ContactDirectoryEntry>> = contacts.observeDirectory()
    }

class ObserveBlockedDirectoryUseCase
    @Inject
    constructor(
        private val contacts: ContactRepository,
    ) {
        operator fun invoke(): Flow<List<Contact>> = contacts.observeBlockedContacts()
    }

class SetContactFavoriteUseCase
    @Inject
    constructor(
        private val contacts: ContactRepository,
    ) {
        suspend operator fun invoke(
            contactId: ContactId,
            favorite: Boolean,
        ): Boolean = contacts.setFavorite(contactId, favorite) == ContactMutationResult.Updated
    }

class RenameDirectoryContactUseCase
    @Inject
    constructor(
        private val contacts: ContactRepository,
    ) {
        suspend operator fun invoke(
            contactId: ContactId,
            name: String,
        ): Boolean = contacts.updateDisplayName(contactId, name.trim()) == ContactMutationResult.Updated
    }

class SetDirectoryContactBlockedUseCase
    @Inject
    constructor(
        private val contacts: ContactRepository,
    ) {
        suspend operator fun invoke(
            contactId: ContactId,
            blocked: Boolean,
        ): Boolean = contacts.setBlocked(contactId, blocked) == ContactMutationResult.Updated
    }

class DeleteDirectoryContactUseCase
    @Inject
    constructor(
        private val contacts: ContactRepository,
    ) {
        suspend operator fun invoke(contactId: ContactId): Boolean =
            contacts.deleteContact(contactId) == ContactMutationResult.Updated
    }

class SetDirectoryContactMutedUseCase
    @Inject
    constructor(
        private val conversations: ConversationRepository,
    ) {
        suspend operator fun invoke(
            conversationId: ConversationId,
            muted: Boolean,
        ): Boolean =
            conversations.setMutedUntil(
                conversationId,
                if (muted) Long.MAX_VALUE else null,
            ) == ConversationMutationResult.Updated
    }
