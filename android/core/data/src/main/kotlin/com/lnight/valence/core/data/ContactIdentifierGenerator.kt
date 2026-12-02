package com.lnight.valence.core.data

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationId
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
