package com.lnight.valence.core.database

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.Outbox

data class StoredOutboxItem(
    val outbox: Outbox,
    val contactId: ContactId,
    val message: Message,
    val envelope: ImmutableBytes?,
)
