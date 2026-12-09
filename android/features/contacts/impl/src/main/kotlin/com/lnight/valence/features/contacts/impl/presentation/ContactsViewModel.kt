package com.lnight.valence.features.contacts.impl.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnight.valence.core.model.ContactDirectoryEntry
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.features.contacts.impl.domain.DeleteDirectoryContactUseCase
import com.lnight.valence.features.contacts.impl.domain.GroupContactsUseCase
import com.lnight.valence.features.contacts.impl.domain.ObserveBlockedDirectoryUseCase
import com.lnight.valence.features.contacts.impl.domain.ObserveContactDirectoryUseCase
import com.lnight.valence.features.contacts.impl.domain.RenameDirectoryContactUseCase
import com.lnight.valence.features.contacts.impl.domain.SetContactFavoriteUseCase
import com.lnight.valence.features.contacts.impl.domain.SetDirectoryContactBlockedUseCase
import com.lnight.valence.features.contacts.impl.domain.SetDirectoryContactMutedUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.text.Normalizer
import javax.inject.Inject

@HiltViewModel
class ContactsViewModel
    @Inject
    constructor(
        private val observeDirectory: ObserveContactDirectoryUseCase,
        private val observeBlockedContacts: ObserveBlockedDirectoryUseCase,
        private val groupContacts: GroupContactsUseCase,
        private val setFavorite: SetContactFavoriteUseCase,
        private val renameContact: RenameDirectoryContactUseCase,
        private val setBlocked: SetDirectoryContactBlockedUseCase,
        private val deleteContact: DeleteDirectoryContactUseCase,
        private val setMuted: SetDirectoryContactMutedUseCase,
    ) : ViewModel() {
        private val mutableUiState = MutableStateFlow(ContactsUiState())
        val uiState = mutableUiState.asStateFlow()
        private val eventChannel = Channel<ContactsUiEvent>(Channel.BUFFERED)
        val events = eventChannel.receiveAsFlow()

        init {
            viewModelScope.launch {
                observeDirectory()
                    .collect { entries ->
                        update { state ->
                            state.copy(
                                directory = entries,
                                sections = groupContacts(filteredEntries(entries, state.searchQuery)),
                                isLoading = false,
                                error = state.error?.takeUnless { it == ContactsError.LoadFailed },
                            )
                        }
                    }
            }
            viewModelScope.launch {
                observeBlockedContacts().collect { contacts ->
                    update { it.copy(blockedContacts = contacts) }
                }
            }
        }

        @Suppress("CyclomaticComplexMethod", "LongMethod")
        fun onAction(action: ContactsUiAction) {
            when (action) {
                ContactsUiAction.ToggleSearch -> {
                    update { it.copy(searchOpen = true) }
                }

                ContactsUiAction.CloseSearch -> {
                    update {
                        it.copy(
                            searchOpen = false,
                            searchQuery = "",
                            sections = groupContacts(it.directory),
                        )
                    }
                }

                is ContactsUiAction.UpdateSearch -> {
                    update {
                        it.copy(
                            searchQuery = action.value,
                            sections = groupContacts(filteredEntries(it.directory, action.value)),
                        )
                    }
                }

                is ContactsUiAction.ShowContactActions -> {
                    update {
                        it.copy(
                            selectedContact = action.entry,
                            actionsVisible = true,
                            blockConfirmationVisible = false,
                            deleteConfirmationVisible = false,
                            renameVisible = false,
                        )
                    }
                }

                ContactsUiAction.DismissContactActions -> {
                    update { it.copy(actionsVisible = false) }
                }

                ContactsUiAction.OpenSelectedContact -> {
                    selectedContact()?.let {
                        update { it.copy(actionsVisible = false) }
                        emit(ContactsUiEvent.OpenConversation(it.contact.id))
                    }
                }

                ContactsUiAction.ToggleFavorite -> {
                    selectedContact()?.let { entry ->
                        mutateContact { setFavorite(entry.contact.id, !entry.favorite) }
                    }
                }

                ContactsUiAction.RequestRename -> {
                    selectedContact()?.let { entry ->
                        update {
                            it.copy(
                                actionsVisible = false,
                                renameVisible = true,
                                renameValue = entry.contact.displayName,
                            )
                        }
                    }
                }

                is ContactsUiAction.UpdateRename -> {
                    update { it.copy(renameValue = action.value.take(MAX_RENAME_LENGTH)) }
                }

                ContactsUiAction.DismissRename -> {
                    update { it.copy(renameVisible = false) }
                }

                ContactsUiAction.ConfirmRename -> {
                    renameSelectedContact()
                }

                ContactsUiAction.ToggleMute -> {
                    toggleMute()
                }

                ContactsUiAction.RequestBlock -> {
                    update {
                        it.copy(actionsVisible = false, blockConfirmationVisible = true)
                    }
                }

                ContactsUiAction.DismissBlockConfirmation -> {
                    update { it.copy(blockConfirmationVisible = false) }
                }

                ContactsUiAction.ConfirmBlock -> {
                    selectedContact()?.let { entry ->
                        mutateContact { setBlocked(entry.contact.id, true) }
                    }
                }

                ContactsUiAction.RequestDelete -> {
                    update {
                        it.copy(actionsVisible = false, deleteConfirmationVisible = true)
                    }
                }

                ContactsUiAction.DismissDeleteConfirmation -> {
                    update { it.copy(deleteConfirmationVisible = false) }
                }

                ContactsUiAction.ConfirmDelete -> {
                    selectedContact()?.let { entry ->
                        mutateContact { deleteContact(entry.contact.id) }
                    }
                }

                ContactsUiAction.ShowBlockedContacts -> {
                    update { it.copy(blockedSheetVisible = true) }
                }

                ContactsUiAction.DismissBlockedContacts -> {
                    update { it.copy(blockedSheetVisible = false) }
                }

                is ContactsUiAction.Unblock -> {
                    mutateContact { setBlocked(action.contactId, false) }
                }

                ContactsUiAction.DismissError -> {
                    update { it.copy(error = null) }
                }
            }
        }

        fun openAddContact() {
            emit(ContactsUiEvent.OpenAddContact)
        }

        fun openSettings() {
            emit(ContactsUiEvent.OpenSettings)
        }

        private fun renameSelectedContact() {
            val entry = selectedContact() ?: return
            val name = mutableUiState.value.renameValue.trim()
            if (name.isBlank()) return
            viewModelScope.launch {
                if (renameContact(entry.contact.id, name)) {
                    update { it.copy(renameVisible = false, renameValue = "") }
                } else {
                    failAction()
                }
            }
        }

        private fun toggleMute() {
            val entry = selectedContact() ?: return
            val conversationId = entry.conversationId ?: return
            viewModelScope.launch {
                if (setMuted(conversationId, entry.mutedUntilMillis == null)) {
                    update { it.copy(actionsVisible = false) }
                } else {
                    failAction()
                }
            }
        }

        private fun mutateContact(block: suspend () -> Boolean) {
            viewModelScope.launch {
                if (block()) {
                    update {
                        it.copy(
                            actionsVisible = false,
                            blockConfirmationVisible = false,
                            deleteConfirmationVisible = false,
                        )
                    }
                } else {
                    failAction()
                }
            }
        }

        private fun selectedContact(): ContactDirectoryEntry? = mutableUiState.value.selectedContact

        private fun filteredEntries(
            entries: List<ContactDirectoryEntry>,
            query: String,
        ): List<ContactDirectoryEntry> {
            if (query.isBlank()) return entries
            val normalizedQuery = normalize(query)
            return entries.filter { normalize(it.contact.displayName).contains(normalizedQuery) }
        }

        private fun normalize(value: String): String =
            Normalizer
                .normalize(value, Normalizer.Form.NFD)
                .replace(COMBINING_MARKS, "")
                .lowercase()

        private fun failAction() {
            update {
                it.copy(
                    actionsVisible = false,
                    blockConfirmationVisible = false,
                    deleteConfirmationVisible = false,
                    renameVisible = false,
                    error = ContactsError.ActionFailed,
                )
            }
        }

        private fun emit(event: ContactsUiEvent) {
            viewModelScope.launch { eventChannel.send(event) }
        }

        private inline fun update(transform: (ContactsUiState) -> ContactsUiState) {
            mutableUiState.value = transform(mutableUiState.value)
        }

        private companion object {
            const val MAX_RENAME_LENGTH = 64
            val COMBINING_MARKS = Regex("\\p{Mn}+")
        }
    }
