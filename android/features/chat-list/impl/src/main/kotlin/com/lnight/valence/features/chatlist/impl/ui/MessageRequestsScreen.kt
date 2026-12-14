package com.lnight.valence.features.chatlist.impl.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lnight.valence.core.model.MessageRequestSummary
import com.lnight.valence.features.chatlist.api.AddContactTab
import com.lnight.valence.features.chatlist.impl.R
import com.lnight.valence.features.chatlist.impl.presentation.ChatListUiAction
import com.lnight.valence.features.chatlist.impl.presentation.ChatListUiState
import com.lnight.valence.features.chatlist.impl.presentation.MessageRequestUiResult
import java.text.DateFormat
import java.util.Date

@Composable
internal fun MessageRequestsScreen(
    state: ChatListUiState,
    onAction: (ChatListUiAction) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { onAction(ChatListUiAction.CloseMessageRequests) }) {
                Text(stringResource(R.string.message_requests_back))
            }
            Text(
                text = stringResource(R.string.message_requests_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
        when {
            state.selectedMessageRequest != null -> {
                MessageRequestDetail(
                    request = state.selectedMessageRequest,
                    result = state.messageRequestResult,
                    onAction = onAction,
                )
            }

            state.messageRequests.isEmpty() -> {
                Text(
                    text = stringResource(R.string.message_requests_empty),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }

            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(state.messageRequests, key = { it.senderMailboxId.value }) { request ->
                        MessageRequestRow(
                            request = request,
                            onClick = {
                                onAction(ChatListUiAction.SelectMessageRequest(request.senderMailboxId))
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageRequestRow(
    request: MessageRequestSummary,
    onClick: () -> Unit,
) {
    val displayName = request.displayName?.takeIf(String::isNotBlank) ?: request.senderMailboxId.value
    val rowDescription = stringResource(R.string.message_requests_open_detail, displayName)
    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = rowDescription
                }.clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SenderAvatar(displayName)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(displayName, style = MaterialTheme.typography.titleMedium)
                Text(request.preview.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                Text(
                    text =
                        stringResource(
                            R.string.message_requests_received,
                            requestTimestamp(request.receivedAtMillis),
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.message_requests_mailbox, request.senderMailboxId.value),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.message_requests_count, request.messageCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MessageRequestDetail(
    request: MessageRequestSummary,
    result: MessageRequestUiResult?,
    onAction: (ChatListUiAction) -> Unit,
) {
    val displayName = request.displayName?.takeIf(String::isNotBlank) ?: request.senderMailboxId.value
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SenderAvatar(displayName)
            Text(displayName, style = MaterialTheme.typography.titleLarge)
        }
        Text(
            text = stringResource(R.string.message_requests_mailbox, request.senderMailboxId.value),
            style = MaterialTheme.typography.bodyMedium,
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
            Text(
                text = stringResource(R.string.message_requests_privacy_warning, displayName),
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Text(
            text = request.preview.orEmpty(),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = stringResource(R.string.message_requests_received, requestTimestamp(request.receivedAtMillis)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        RequestResult(result)
        MessageRequestActions(request, result, onAction)
    }
}

@Composable
private fun MessageRequestActions(
    request: MessageRequestSummary,
    result: MessageRequestUiResult?,
    onAction: (ChatListUiAction) -> Unit,
) {
    if (result == MessageRequestUiResult.RequiresInvite || request.requiresInvite) {
        TextButton(
            onClick = {
                onAction(ChatListUiAction.CloseMessageRequests)
                onAction(ChatListUiAction.AddContact(AddContactTab.Paste))
            },
        ) {
            Text(stringResource(R.string.message_requests_import_invite))
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { onAction(ChatListUiAction.AcceptMessageRequest) }) {
            Text(stringResource(R.string.message_requests_accept))
        }
        OutlinedButton(onClick = { onAction(ChatListUiAction.DeclineMessageRequest) }) {
            Text(stringResource(R.string.message_requests_decline))
        }
        OutlinedButton(onClick = { onAction(ChatListUiAction.BlockMessageRequest) }) {
            Text(stringResource(R.string.message_requests_block))
        }
    }
}

@Composable
private fun RequestResult(result: MessageRequestUiResult?) {
    val message =
        when (result) {
            MessageRequestUiResult.RequiresInvite -> R.string.message_requests_requires_invite
            MessageRequestUiResult.IdentityChanged -> R.string.message_requests_identity_changed
            MessageRequestUiResult.ConflictingDeliveryKey -> R.string.message_requests_conflicting_key
            MessageRequestUiResult.ActionFailed -> R.string.message_requests_action_failed
            MessageRequestUiResult.ActionSucceeded -> R.string.message_requests_action_succeeded
            null -> null
        } ?: return
    Text(text = stringResource(message), color = MaterialTheme.colorScheme.error)
}

@Composable
private fun SenderAvatar(displayName: String) {
    val initials = displayName.trim().take(1).uppercase()
    val avatarDescription = stringResource(R.string.message_requests_sender_avatar, displayName)
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier =
            Modifier.semantics {
                contentDescription = avatarDescription
            },
    ) {
        Text(
            text = initials,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

private fun requestTimestamp(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))
