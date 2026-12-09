package com.lnight.valence.features.contacts.impl.presentation

import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactDirectoryEntry
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.features.contacts.impl.domain.ContactSection

data class ContactsUiState(
    val directory: List<ContactDirectoryEntry> = emptyList(),
    val sections: List<ContactSection> = emptyList(),
    val blockedContacts: List<Contact> = emptyList(),
    val searchOpen: Boolean = false,
    val searchQuery: String = "",
    val isLoading: Boolean = true,
    val selectedContact: ContactDirectoryEntry? = null,
    val actionsVisible: Boolean = false,
    val blockedSheetVisible: Boolean = false,
    val blockConfirmationVisible: Boolean = false,
    val deleteConfirmationVisible: Boolean = false,
    val renameVisible: Boolean = false,
    val renameValue: String = "",
    val error: ContactsError? = null,
) {
    val favorites: List<ContactDirectoryEntry>
        get() = directory.filter(ContactDirectoryEntry::favorite)
}

enum class ContactsError {
    LoadFailed,
    ActionFailed,
}

sealed interface ContactsUiAction {
    data object ToggleSearch : ContactsUiAction

    data object CloseSearch : ContactsUiAction

    data class UpdateSearch(
        val value: String,
    ) : ContactsUiAction

    data class ShowContactActions(
        val entry: ContactDirectoryEntry,
    ) : ContactsUiAction

    data object DismissContactActions : ContactsUiAction

    data object OpenSelectedContact : ContactsUiAction

    data object ToggleFavorite : ContactsUiAction

    data object RequestRename : ContactsUiAction

    data class UpdateRename(
        val value: String,
    ) : ContactsUiAction

    data object DismissRename : ContactsUiAction

    data object ConfirmRename : ContactsUiAction

    data object ToggleMute : ContactsUiAction

    data object RequestBlock : ContactsUiAction

    data object DismissBlockConfirmation : ContactsUiAction

    data object ConfirmBlock : ContactsUiAction

    data object RequestDelete : ContactsUiAction

    data object DismissDeleteConfirmation : ContactsUiAction

    data object ConfirmDelete : ContactsUiAction

    data object ShowBlockedContacts : ContactsUiAction

    data object DismissBlockedContacts : ContactsUiAction

    data class Unblock(
        val contactId: ContactId,
    ) : ContactsUiAction

    data object DismissError : ContactsUiAction
}

sealed interface ContactsUiEvent {
    data class OpenConversation(
        val contactId: ContactId,
    ) : ContactsUiEvent

    data object OpenAddContact : ContactsUiEvent

    data object OpenSettings : ContactsUiEvent
}
