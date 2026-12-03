package com.lnight.valence.features.chatlist.impl.presentation

import com.lnight.valence.core.model.ContactId

sealed interface AddContactUiEvent {
    data class OpenConversation(
        val contactId: ContactId,
    ) : AddContactUiEvent

    data object NavigateBack : AddContactUiEvent
}
