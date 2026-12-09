package com.lnight.valence.features.contacts.impl.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.features.contacts.api.ContactsNavigator
import com.lnight.valence.features.contacts.impl.presentation.ContactsUiEvent
import com.lnight.valence.features.contacts.impl.presentation.ContactsViewModel
import kotlinx.coroutines.flow.collect

@Composable
fun ContactsRoute(
    viewModel: ContactsViewModel,
    navigator: ContactsNavigator,
    onAddContact: () -> Unit,
    scrollToTopRequest: Int = 0,
) {
    val state = viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel, navigator) {
        viewModel.events.collect { event ->
            when (event) {
                is ContactsUiEvent.OpenConversation -> navigator.openConversation(event.contactId)
                ContactsUiEvent.OpenAddContact -> navigator.openAddContact()
                ContactsUiEvent.OpenSettings -> navigator.openSettings()
            }
        }
    }
    ContactsScreen(
        state = state.value,
        onAction = viewModel::onAction,
        onAddContact = onAddContact,
        onSettings = viewModel::openSettings,
        onOpenContact = { contactId -> navigator.openConversation(contactId) },
        scrollToTopRequest = scrollToTopRequest,
    )
}
