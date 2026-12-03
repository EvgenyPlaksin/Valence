package com.lnight.valence.features.conversation.impl.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.features.chatlist.api.AddContactDestination
import com.lnight.valence.features.chatlist.api.AddContactNavigator
import com.lnight.valence.features.chatlist.api.AddContactTab
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiAction
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiEvent
import com.lnight.valence.features.conversation.impl.presentation.ConversationViewModel
import kotlinx.coroutines.flow.collect

@Composable
fun ConversationRoute(
    contactId: ContactId,
    viewModel: ConversationViewModel,
    addContactNavigator: AddContactNavigator,
    onBack: () -> Unit,
) {
    val state = viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(contactId) {
        viewModel.onAction(ConversationUiAction.Load(contactId))
    }
    LaunchedEffect(viewModel, addContactNavigator, onBack) {
        viewModel.events.collect { event ->
            when (event) {
                ConversationUiEvent.NavigateBack -> {
                    onBack()
                }

                ConversationUiEvent.OpenAddContactInPaste -> {
                    addContactNavigator.navigateTo(
                        AddContactDestination(initialTab = AddContactTab.Paste),
                    )
                }

                is ConversationUiEvent.ShowSnackbar -> {
                    return@collect
                }
            }
        }
    }
    ConversationScreen(state.value, viewModel::onAction)
}
