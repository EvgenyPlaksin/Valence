package com.lnight.valence.features.chatlist.impl.domain

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.repository.ContactMutationResult
import com.lnight.valence.core.model.repository.ContactRepository
import com.lnight.valence.core.model.repository.ConversationMutationResult
import com.lnight.valence.core.model.repository.ConversationRepository
import javax.inject.Inject

class SetChatPinnedUseCase
    @Inject
    constructor(
        private val conversations: ConversationRepository,
    ) {
        suspend operator fun invoke(
            conversationId: ConversationId,
            pinned: Boolean,
        ): Boolean = conversations.setPinned(conversationId, pinned) == ConversationMutationResult.Updated
    }

class SetChatMutedUseCase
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

class SetChatBlockedUseCase
    @Inject
    constructor(
        private val contacts: ContactRepository,
    ) {
        suspend operator fun invoke(
            contactId: ContactId,
            blocked: Boolean,
        ): Boolean = contacts.setBlocked(contactId, blocked) == ContactMutationResult.Updated
    }

class DeleteChatUseCase
    @Inject
    constructor(
        private val conversations: ConversationRepository,
        private val contacts: ContactRepository,
    ) {
        suspend operator fun invoke(
            conversationId: ConversationId,
            contactId: ContactId,
            removeContact: Boolean,
        ): Boolean =
            if (removeContact) {
                contacts.deleteContact(contactId) == ContactMutationResult.Updated
            } else {
                conversations.deleteConversation(conversationId) == ConversationMutationResult.Updated
            }
    }
