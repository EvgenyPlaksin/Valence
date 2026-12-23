@file:Suppress("MagicNumber")

package com.lnight.valence.features.chatlist.impl.ui

import android.content.ClipData
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.MessageRequestPreview
import com.lnight.valence.core.model.MessageRequestSummary
import com.lnight.valence.core.uitheme.LocalValenceThemeColors
import com.lnight.valence.core.uitheme.components.ValenceAvatar
import com.lnight.valence.core.uitheme.components.valenceAvatarStyleFromHash
import com.lnight.valence.features.chatlist.impl.R
import com.lnight.valence.features.chatlist.impl.presentation.ChatListUiAction
import com.lnight.valence.features.chatlist.impl.presentation.ChatListUiState
import com.lnight.valence.features.chatlist.impl.presentation.MessageRequestUiResult
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import com.lnight.valence.core.uitheme.R as ThemeR

private val linkPattern = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE)

@Composable
internal fun MessageRequestsScreen(
    state: ChatListUiState,
    onAction: (ChatListUiAction) -> Unit,
) {
    val selectedRequest = state.selectedMessageRequest
    var showDeclineAllConfirmation by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        shape = RectangleShape,
    ) {
        Column(Modifier.fillMaxSize()) {
            MessageRequestsTopBar(
                detail = selectedRequest != null,
                onBack = {
                    if (selectedRequest == null) {
                        onAction(ChatListUiAction.CloseMessageRequests)
                    } else {
                        onAction(ChatListUiAction.BackToMessageRequests)
                    }
                },
            )
            if (selectedRequest == null) {
                MessageRequestsList(
                    modifier = Modifier.weight(1f),
                    requests = state.messageRequests,
                    onSelect = { onAction(ChatListUiAction.SelectMessageRequest(it)) },
                    onDeclineAll = { showDeclineAllConfirmation = true },
                )
            } else {
                MessageRequestDetail(
                    modifier = Modifier.weight(1f),
                    request = selectedRequest,
                    result = state.messageRequestResult,
                    onAction = onAction,
                )
            }
        }
    }
    if (showDeclineAllConfirmation) {
        AlertDialog(
            onDismissRequest = { showDeclineAllConfirmation = false },
            title = { Text(stringResource(R.string.message_requests_decline_all_title)) },
            text = { Text(stringResource(R.string.message_requests_decline_all_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeclineAllConfirmation = false
                        onAction(ChatListUiAction.DeclineAllMessageRequests)
                    },
                ) {
                    Text(stringResource(R.string.message_requests_decline_all_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeclineAllConfirmation = false }) {
                    Text(stringResource(R.string.message_requests_cancel))
                }
            },
        )
    }
}

@Composable
private fun MessageRequestsTopBar(
    detail: Boolean,
    onBack: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(start = 4.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                painter = painterResource(ThemeR.drawable.ic_symbol_arrow_back),
                contentDescription =
                    stringResource(
                        if (detail) {
                            R.string.message_requests_back_to_requests
                        } else {
                            R.string.message_requests_back_to_chats
                        },
                    ),
            )
        }
        Text(
            text =
                stringResource(
                    if (detail) {
                        R.string.message_requests_detail_title
                    } else {
                        R.string.message_requests_title
                    },
                ),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
@Suppress("LongMethod")
private fun MessageRequestsList(
    modifier: Modifier,
    requests: List<MessageRequestSummary>,
    onSelect: (MailboxId) -> Unit,
    onDeclineAll: () -> Unit,
) {
    if (requests.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    painter = painterResource(ThemeR.drawable.ic_symbol_lock),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp),
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.message_requests_empty_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.message_requests_empty_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    } else {
        LazyColumn(
            modifier = modifier.fillMaxSize().testTag("message-request-list-scroll"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "privacy-header") {
                RequestsPrivacyHeader(
                    title = stringResource(R.string.message_requests_list_privacy_title),
                    body = stringResource(R.string.message_requests_list_privacy_body),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            items(requests, key = { it.senderMailboxId.value }) { request ->
                MessageRequestRow(
                    request = request,
                    onClick = { onSelect(request.senderMailboxId) },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
            item(key = "decline-all") {
                TextButton(
                    onClick = onDeclineAll,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 24.dp),
                ) {
                    Icon(
                        painter = painterResource(ThemeR.drawable.ic_symbol_delete_sweep),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.message_requests_decline_all))
                }
            }
        }
    }
}

@Composable
private fun RequestsPrivacyHeader(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(20.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                painter = painterResource(ThemeR.drawable.ic_symbol_lock),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 2.dp).size(20.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
@Suppress("LongMethod")
private fun MessageRequestRow(
    request: MessageRequestSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLink =
        request.preview?.let(linkPattern::containsMatchIn) == true ||
            request.messages.any { it.body?.let(linkPattern::containsMatchIn) == true }
    val senderName =
        request.displayName
            ?.takeUnless(String::isBlank)
            ?: stringResource(R.string.message_requests_unknown_sender)
    val openDescription = stringResource(R.string.message_requests_open_detail, senderName)
    val todayLabel = stringResource(R.string.message_requests_today)
    val yesterdayLabel = stringResource(R.string.message_requests_yesterday)
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .semantics { contentDescription = openDescription }
                .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SenderAvatar(
                name = request.displayName,
                mailboxId = request.senderMailboxId.value,
                size = 54.dp,
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = senderName,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = formatDate(request.receivedAtMillis, todayLabel, yesterdayLabel),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isLink) {
                        Icon(
                            painter = painterResource(ThemeR.drawable.ic_symbol_link),
                            contentDescription = null,
                            tint = LocalValenceThemeColors.current.warning,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text =
                            if (isLink) {
                                stringResource(R.string.message_requests_contains_link)
                            } else {
                                request.preview ?: stringResource(R.string.message_requests_no_preview)
                            },
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color =
                            if (isLink) {
                                LocalValenceThemeColors.current.warning
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (request.messageCount > 0) {
                        val countDescription =
                            stringResource(R.string.message_requests_message_count, request.messageCount)
                        Surface(
                            modifier =
                                Modifier.semantics {
                                    contentDescription = countDescription
                                },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .defaultMinSize(minWidth = 24.dp, minHeight = 24.dp)
                                        .padding(horizontal = 7.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = request.messageCount.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
@Suppress("LongMethod")
private fun MessageRequestDetail(
    modifier: Modifier,
    request: MessageRequestSummary,
    result: MessageRequestUiResult?,
    onAction: (ChatListUiAction) -> Unit,
) {
    var showNameDialog by remember(request.senderMailboxId) { mutableStateOf(false) }
    var showDeclineDialog by remember(request.senderMailboxId) { mutableStateOf(false) }
    var showBlockDialog by remember(request.senderMailboxId) { mutableStateOf(false) }
    var requestedName by remember(request.senderMailboxId) { mutableStateOf("") }
    val clipboard = LocalClipboard.current
    val coroutineScope = rememberCoroutineScope()
    Column(modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("message-request-detail-scroll")
                    .padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SenderDetails(
                request = request,
                onCopyMailboxId = {
                    coroutineScope.launch {
                        clipboard.setClipEntry(
                            ClipEntry(ClipData.newPlainText(null, request.senderMailboxId.value)),
                        )
                    }
                },
            )
            PreviewHeading()
            MessageRequestPreviewContent(
                request = request,
                todayLabel = stringResource(R.string.message_requests_today),
                yesterdayLabel = stringResource(R.string.message_requests_yesterday),
            )
            RequestDetailPrivacyNotice(
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            if (result != null) {
                MessageRequestResultNotice(result)
            }
            if (result == MessageRequestUiResult.RequiresInvite) {
                InviteRequired(onAction)
            }
            Spacer(Modifier.height(8.dp))
        }
        RequestActionFooter(
            onAccept = {
                if (request.displayName.isNullOrBlank()) {
                    requestedName = ""
                    showNameDialog = true
                } else {
                    onAction(ChatListUiAction.AcceptMessageRequest(request.displayName))
                }
            },
            onDecline = { showDeclineDialog = true },
            onBlock = { showBlockDialog = true },
        )
    }
    if (showNameDialog) {
        AlertDialog(
            onDismissRequest = { showNameDialog = false },
            title = { Text(stringResource(R.string.message_requests_name_contact_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.message_requests_name_contact_body))
                    OutlinedTextField(
                        value = requestedName,
                        onValueChange = { requestedName = it.take(64) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.message_requests_name_field_label)) },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showNameDialog = false
                        onAction(ChatListUiAction.AcceptMessageRequest(requestedName))
                    },
                ) {
                    Text(stringResource(R.string.message_requests_accept))
                }
            },
            dismissButton = {
                TextButton(onClick = { showNameDialog = false }) {
                    Text(stringResource(R.string.message_requests_cancel))
                }
            },
        )
    }
    if (showDeclineDialog) {
        ActionConfirmationDialog(
            title = stringResource(R.string.message_requests_decline_title),
            body = stringResource(R.string.message_requests_decline_body),
            confirm = stringResource(R.string.message_requests_decline),
            onDismiss = { showDeclineDialog = false },
            onConfirm = {
                showDeclineDialog = false
                onAction(ChatListUiAction.DeclineMessageRequest)
            },
        )
    }
    if (showBlockDialog) {
        ActionConfirmationDialog(
            title = stringResource(R.string.message_requests_block_title),
            body = stringResource(R.string.message_requests_block_body),
            confirm = stringResource(R.string.message_requests_block),
            onDismiss = { showBlockDialog = false },
            onConfirm = {
                showBlockDialog = false
                onAction(ChatListUiAction.BlockMessageRequest)
            },
        )
    }
}

@Composable
private fun MessageRequestResultNotice(result: MessageRequestUiResult) {
    val message =
        when (result) {
            MessageRequestUiResult.RequiresInvite -> R.string.message_requests_requires_invite
            MessageRequestUiResult.IdentityChanged -> R.string.message_requests_identity_changed
            MessageRequestUiResult.ConflictingDeliveryKey -> R.string.message_requests_conflicting_key
            MessageRequestUiResult.ActionFailed -> R.string.message_requests_action_failed
            MessageRequestUiResult.ActionSucceeded -> R.string.message_requests_action_succeeded
        }
    Text(
        text = stringResource(message),
        modifier = Modifier.padding(horizontal = 20.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
    )
}

@Composable
@Suppress("LongMethod")
private fun SenderDetails(
    request: MessageRequestSummary,
    onCopyMailboxId: () -> Unit,
) {
    val copyDescription = stringResource(R.string.message_requests_copy_mailbox)
    val hasLink =
        request.preview?.let(linkPattern::containsMatchIn) == true ||
            request.messages.any { it.body?.let(linkPattern::containsMatchIn) == true }
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SenderAvatar(
            name = request.displayName,
            mailboxId = request.senderMailboxId.value,
            size = 96.dp,
            dashed = true,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text =
                request.displayName?.takeUnless(String::isBlank)
                    ?: stringResource(R.string.message_requests_unknown_sender),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text =
                stringResource(
                    if (request.displayName.isNullOrBlank()) {
                        R.string.message_requests_no_nickname_shared
                    } else {
                        R.string.message_requests_nickname_chosen_by_sender
                    },
                ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = shortenedMailboxId(request.senderMailboxId.value),
                    style = MaterialTheme.typography.labelMedium,
                )
                IconButton(
                    onClick = onCopyMailboxId,
                    modifier =
                        Modifier.semantics {
                            contentDescription = copyDescription
                        },
                ) {
                    Icon(
                        painter = painterResource(ThemeR.drawable.ic_symbol_content_copy),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RequestStatusChip(
                icon = ThemeR.drawable.ic_symbol_person_add,
                text = stringResource(R.string.message_requests_not_in_contacts),
            )
            RequestStatusChip(
                icon =
                    if (hasLink) {
                        ThemeR.drawable.ic_symbol_link
                    } else {
                        ThemeR.drawable.ic_symbol_gpp_maybe
                    },
                text =
                    stringResource(
                        if (hasLink) {
                            R.string.message_requests_links_disabled
                        } else {
                            R.string.message_requests_unverified
                        },
                    ),
                warning = hasLink,
            )
        }
    }
}

@Composable
private fun RequestStatusChip(
    icon: Int,
    text: String,
    warning: Boolean = false,
) {
    val color =
        if (warning) {
            LocalValenceThemeColors.current.warning
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = color,
            )
        }
    }
}

@Composable
private fun PreviewHeading() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.message_requests_preview_title),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(ThemeR.drawable.ic_symbol_lock),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = stringResource(R.string.message_requests_read_receipts_off),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MessageRequestPreviewContent(
    request: MessageRequestSummary,
    todayLabel: String,
    yesterdayLabel: String,
) {
    val orderedMessages =
        remember(request.messages) {
            request.messages.sortedWith(
                compareBy<MessageRequestPreview> {
                    it.sentAtMillis.takeIf { sentAtMillis -> sentAtMillis > 0L } ?: it.receivedAtMillis
                }.thenBy(MessageRequestPreview::messageId),
            )
        }
    val lastMessageAt =
        orderedMessages.lastOrNull()?.let { message ->
            message.sentAtMillis.takeIf { it > 0L } ?: message.receivedAtMillis
        } ?: request.receivedAtMillis
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RequestPreviewDateChip(
                modifier = Modifier.align(Alignment.CenterHorizontally),
                timestamp = lastMessageAt,
                todayLabel = todayLabel,
                yesterdayLabel = yesterdayLabel,
            )
            if (orderedMessages.isEmpty()) {
                Text(
                    text = stringResource(R.string.message_requests_no_preview),
                    modifier = Modifier.padding(horizontal = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                orderedMessages.forEach { message ->
                    RequestMessageBubble(message)
                }
            }
        }
    }
}

@Composable
private fun RequestPreviewDateChip(
    modifier: Modifier,
    timestamp: Long,
    todayLabel: String,
    yesterdayLabel: String,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(ThemeR.drawable.ic_symbol_lock),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text =
                    stringResource(
                        R.string.message_requests_encrypted_day_chip,
                        formatDate(timestamp, todayLabel, yesterdayLabel),
                        formatTime(timestamp),
                    ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RequestMessageBubble(message: MessageRequestPreview) {
    val body =
        when (message.kind) {
            MessageKind.Attachment -> stringResource(R.string.message_requests_attachment_preview)
            MessageKind.System -> message.body ?: stringResource(R.string.message_requests_system_preview)
            MessageKind.Text -> message.body.orEmpty()
        }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start,
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth(0.9f)
                        .padding(start = 14.dp, top = 9.dp, end = 14.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                when {
                    message.kind == MessageKind.Attachment -> {
                        RequestAttachmentPreview()
                    }

                    body.isBlank() -> {
                        Text(
                            text = stringResource(R.string.message_requests_empty_message),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }

                    else -> {
                        DisabledLinkMessage(body)
                    }
                }
                Text(
                    text = formatTime(message.sentAtMillis.takeIf { it > 0L } ?: message.receivedAtMillis),
                    modifier = Modifier.align(Alignment.End),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DisabledLinkMessage(body: String) {
    val links = remember(body) { linkPattern.findAll(body).toList() }
    if (links.isEmpty()) {
        Text(body, style = MaterialTheme.typography.bodyMedium)
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            var startIndex = 0
            links.forEach { link ->
                val prefix = body.substring(startIndex, link.range.first).trim()
                if (prefix.isNotEmpty()) {
                    Text(prefix, style = MaterialTheme.typography.bodyMedium)
                }
                DisabledLink(link.value)
                startIndex = link.range.last + 1
            }
            val suffix = body.substring(startIndex).trim()
            if (suffix.isNotEmpty()) {
                Text(suffix, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun DisabledLink(url: String) {
    val warning = LocalValenceThemeColors.current.warning
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = warning.copy(alpha = 0.13f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(ThemeR.drawable.ic_symbol_link),
                contentDescription = stringResource(R.string.message_requests_disabled_link_accessibility),
                tint = warning,
                modifier = Modifier.size(18.dp),
            )
            Column {
                Text(
                    text = stringResource(R.string.message_requests_link_disabled_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = warning,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun RequestAttachmentPreview() {
    Row(
        modifier = Modifier.fillMaxWidth().testTag("message-request-locked-attachment"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Icon(
                painter = painterResource(ThemeR.drawable.ic_symbol_description),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(10.dp).size(20.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(R.string.message_requests_attachment_preview),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(ThemeR.drawable.ic_symbol_lock),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = stringResource(R.string.message_requests_attachment_access_notice),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RequestDetailPrivacyNotice(modifier: Modifier = Modifier) {
    val copy = stringResource(R.string.message_requests_detail_info)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            painter = painterResource(ThemeR.drawable.ic_symbol_lock),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp).size(16.dp),
        )
        Text(
            text = copy,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun InviteRequired(onAction: (ChatListUiAction) -> Unit) {
    FilledTonalButton(
        onClick = {
            onAction(ChatListUiAction.CloseMessageRequests)
            onAction(ChatListUiAction.AddContact(com.lnight.valence.features.chatlist.api.AddContactTab.Paste))
        },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
    ) {
        Text(stringResource(R.string.message_requests_import_invite))
    }
}

@Composable
private fun RequestActionFooter(
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onBlock: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onBlock,
                    modifier = Modifier.weight(1f).height(48.dp),
                    colors =
                        ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    border =
                        BorderStroke(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.5f),
                        ),
                ) {
                    Icon(
                        painter = painterResource(ThemeR.drawable.ic_symbol_block),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(stringResource(R.string.message_requests_block))
                }
                OutlinedButton(
                    onClick = onDecline,
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Icon(
                        painter = painterResource(ThemeR.drawable.ic_symbol_close),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(stringResource(R.string.message_requests_decline))
                }
            }
            Button(onClick = onAccept, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                Icon(
                    painter = painterResource(ThemeR.drawable.ic_symbol_done),
                    contentDescription = null,
                    modifier = Modifier.size(19.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.message_requests_accept))
            }
        }
    }
}

@Composable
private fun ActionConfirmationDialog(
    title: String,
    body: String,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirm)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.message_requests_cancel))
            }
        },
    )
}

@Composable
private fun SenderAvatar(
    name: String?,
    mailboxId: String,
    size: androidx.compose.ui.unit.Dp,
    dashed: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val unknownInitial = stringResource(R.string.message_requests_unknown_initial)
    val avatarText = remember(name, unknownInitial) { avatarInitials(name.orEmpty(), unknownInitial) }
    val avatarShape = remember(mailboxId) { valenceAvatarStyleFromHash(mailboxId.hashCode()).shape }
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier =
            modifier
                .size(size)
                .then(
                    if (dashed) {
                        Modifier.drawBehind {
                            val strokeWidth = 1.5.dp.toPx()
                            drawCircle(
                                color = outlineColor,
                                radius = this.size.minDimension / 2f - strokeWidth / 2f,
                                style =
                                    Stroke(
                                        width = strokeWidth,
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
                                    ),
                            )
                        }
                    } else {
                        Modifier
                    },
                ),
        contentAlignment = Alignment.Center,
    ) {
        ValenceAvatar(
            initials = avatarText,
            shape = avatarShape,
            staticColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            size = size * 0.78f,
        )
    }
}

private fun avatarInitials(
    value: String,
    unknownInitial: String,
): String =
    value
        .trim()
        .split(Regex("\\s+"))
        .filter(String::isNotBlank)
        .take(2)
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
        .joinToString("")
        .ifBlank { unknownInitial }

private fun shortenedMailboxId(mailboxId: String): String =
    if (mailboxId.length <= 13) mailboxId else "${mailboxId.take(8)}…${mailboxId.takeLast(4)}"

private fun formatDate(
    timestamp: Long,
    todayLabel: String,
    yesterdayLabel: String,
): String {
    val eventDate = Calendar.getInstance().apply { timeInMillis = timestamp }
    val today = Calendar.getInstance()
    val yesterday =
        Calendar.getInstance().apply {
            timeInMillis = today.timeInMillis
            add(Calendar.DAY_OF_YEAR, -1)
        }
    return when {
        sameCalendarDay(eventDate, today) -> todayLabel
        sameCalendarDay(eventDate, yesterday) -> yesterdayLabel
        else -> DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(timestamp))
    }
}

private fun sameCalendarDay(
    first: Calendar,
    second: Calendar,
): Boolean =
    first.get(Calendar.YEAR) == second.get(Calendar.YEAR) &&
        first.get(Calendar.DAY_OF_YEAR) == second.get(Calendar.DAY_OF_YEAR)

private fun formatTime(timestamp: Long): String = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(timestamp))
