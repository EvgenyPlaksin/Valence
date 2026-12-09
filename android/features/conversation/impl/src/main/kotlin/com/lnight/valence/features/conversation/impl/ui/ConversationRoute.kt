package com.lnight.valence.features.conversation.impl.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.features.chatlist.api.AddContactDestination
import com.lnight.valence.features.chatlist.api.AddContactNavigator
import com.lnight.valence.features.chatlist.api.AddContactTab
import com.lnight.valence.features.conversation.impl.R
import com.lnight.valence.features.conversation.impl.presentation.ConversationSnackbar
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiAction
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiEvent
import com.lnight.valence.features.conversation.impl.presentation.ConversationViewModel
import kotlinx.coroutines.flow.collect

@Composable
@Suppress("CyclomaticComplexMethod")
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
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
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
                    val message =
                        when (event.message) {
                            ConversationSnackbar.MessageQueued -> R.string.conversation_message_queued
                            ConversationSnackbar.MessageRetryQueued -> R.string.conversation_retry_queued
                            ConversationSnackbar.MessageRetryFailed -> R.string.conversation_retry_failed
                            ConversationSnackbar.AttachmentPickerDeferred -> R.string.conversation_attachment_deferred
                            ConversationSnackbar.TrustVerified -> R.string.conversation_trust_verified
                            ConversationSnackbar.TrustAccepted -> R.string.conversation_trust_accepted
                            ConversationSnackbar.TrustUpdateFailed -> R.string.conversation_trust_update_failed
                            ConversationSnackbar.MessageCopied -> R.string.conversation_message_copied
                            ConversationSnackbar.MessageDeleted -> R.string.conversation_message_deleted
                            ConversationSnackbar.MessageDeleteFailed -> R.string.conversation_message_delete_failed
                            ConversationSnackbar.OriginalMessageNotFound -> R.string.conversation_original_not_found
                        }
                    snackbarHostState.showSnackbar(context.resources.getString(message))
                }
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        ConversationScreen(state.value, viewModel::onAction)
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}
