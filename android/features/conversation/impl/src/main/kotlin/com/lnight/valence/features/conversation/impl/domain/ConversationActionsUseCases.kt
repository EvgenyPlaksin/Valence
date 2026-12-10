package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.repository.ContactMutationResult
import com.lnight.valence.core.model.repository.ContactRepository
import com.lnight.valence.core.model.repository.ConversationMutationResult
import com.lnight.valence.core.model.repository.ConversationRepository
import com.lnight.valence.core.model.repository.MessageDeletionResult
import com.lnight.valence.core.model.repository.MessageRepository
import javax.inject.Inject

class MarkConversationReadUseCase
    @Inject
    constructor(
        private val conversations: ConversationRepository,
    ) {
        suspend operator fun invoke(conversationId: ConversationId): Boolean =
            conversations.markConversationRead(conversationId) == ConversationMutationResult.Updated
    }

class SetConversationMutedUseCase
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

class SetConversationBlockedUseCase
    @Inject
    constructor(
        private val contacts: ContactRepository,
    ) {
        suspend operator fun invoke(
            contactId: ContactId,
            blocked: Boolean,
        ): Boolean = contacts.setBlocked(contactId, blocked) == ContactMutationResult.Updated
    }

class DeleteConversationUseCase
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

class DeleteMessageLocallyUseCase
    @Inject
    constructor(
        private val messages: MessageRepository,
    ) {
        suspend operator fun invoke(messageId: MessageId): Boolean =
            messages.deleteMessageLocally(messageId) == MessageDeletionResult.Deleted
    }
