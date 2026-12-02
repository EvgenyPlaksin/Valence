package com.lnight.valence.core.data

import com.lnight.valence.core.common.IdGenerator
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.MessageId
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

internal interface ContactIdentifierGenerator {
    fun newContactId(): ContactId

    fun newConversationId(): ConversationId
}

@Singleton
internal class UuidContactIdentifierGenerator
    @Inject
    constructor() : ContactIdentifierGenerator {
        override fun newContactId(): ContactId = ContactId(UUID.randomUUID().toString())

        override fun newConversationId(): ConversationId = ConversationId(UUID.randomUUID().toString())
    }

@Singleton
internal class UuidIdGenerator
    @Inject
    constructor() : IdGenerator {
        override fun newMessageId(): MessageId = MessageId(UUID.randomUUID().toString())

        override fun newConversationId(): ConversationId = ConversationId(UUID.randomUUID().toString())
    }
