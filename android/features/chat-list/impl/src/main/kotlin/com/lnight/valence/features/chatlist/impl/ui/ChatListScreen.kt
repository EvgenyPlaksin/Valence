@file:Suppress("MagicNumber")

package com.lnight.valence.features.chatlist.impl.ui

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lnight.valence.core.model.ConnectionState
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.ConversationSummary
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.MessageRequestSummary
import com.lnight.valence.core.uitheme.LocalValenceThemeColors
import com.lnight.valence.core.uitheme.ValenceCookieShape
import com.lnight.valence.core.uitheme.components.ValenceAvatarBadge
import com.lnight.valence.core.uitheme.components.ValenceConnectionDot
import com.lnight.valence.core.uitheme.components.ValenceContactEmblem
import com.lnight.valence.core.uitheme.components.ValenceEmptyState
import com.lnight.valence.core.uitheme.components.valenceAvatarStyleFromHash
import com.lnight.valence.features.chatlist.api.AddContactTab
import com.lnight.valence.features.chatlist.impl.R
import com.lnight.valence.features.chatlist.impl.presentation.ChatListError
import com.lnight.valence.features.chatlist.impl.presentation.ChatListUiAction
import com.lnight.valence.features.chatlist.impl.presentation.ChatListUiState
import com.lnight.valence.features.conversation.api.ConversationTransitionOrigin
import java.util.Date
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin
import com.lnight.valence.core.uitheme.R as ThemeR
import com.lnight.valence.core.uitheme.components.ValenceConnectionState as ThemeConnectionState

@Composable
fun ChatListScreen(
    state: ChatListUiState,
    onAction: (ChatListUiAction) -> Unit,
    modifier: Modifier = Modifier,
    scrollToTopRequest: Int = 0,
) {
    val colors = MaterialTheme.colorScheme
    val fabDescription = stringResource(R.string.chat_list_new_contact)
    val scrimAlpha by animateFloatAsState(
        targetValue = if (state.isFabExpanded) 0.5f else 0f,
        animationSpec = spring(stiffness = 420f),
        label = "chat-list-fab-scrim",
    )
    Box(modifier.fillMaxSize().background(colors.background)) {
        ChatListBody(state, onAction, scrollToTopRequest)
        LoadingIndicator(state, modifier = Modifier.align(Alignment.Center))
        ChatListActionOverlays(state, onAction)
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ChatListActionOverlays(
    state: ChatListUiState,
    onAction: (ChatListUiAction) -> Unit,
) {
    val selected = state.selectedConversation
    if (state.isConversationActionsVisible && selected != null) {
        ConversationActionsSheet(selected, onAction)
    }
    if (state.isBlockConfirmationVisible && selected != null) {
        ChatListBlockConfirmationDialog(selected.contactDisplayName, onAction)
    }
    if (state.isDeleteConfirmationVisible && selected != null) {
        ChatListDeleteConfirmationDialog(state, selected.contactDisplayName, onAction)
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ConversationActionsSheet(
    selected: ConversationSummary,
    onAction: (ChatListUiAction) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = { onAction(ChatListUiAction.DismissConversationActions) }) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            ActionSheetItem(
                label =
                    stringResource(
                        if (selected.pinned) R.string.chat_list_unpin else R.string.chat_list_pin,
                    ),
                onClick = { onAction(ChatListUiAction.TogglePinned) },
            )
            ActionSheetItem(
                label =
                    stringResource(
                        if (selected.isMuted) R.string.chat_list_unmute else R.string.chat_list_mute,
                    ),
                onClick = { onAction(ChatListUiAction.ToggleMuted) },
            )
            ActionSheetItem(
                label =
                    stringResource(
                        if (selected.isBlocked) R.string.chat_list_unblock else R.string.chat_list_block,
                    ),
                onClick = {
                    onAction(
                        if (selected.isBlocked) {
                            ChatListUiAction.Unblock
                        } else {
                            ChatListUiAction.RequestBlock
                        },
                    )
                },
            )
            ActionSheetItem(
                label = stringResource(R.string.chat_list_delete_chat),
                color = MaterialTheme.colorScheme.error,
                onClick = { onAction(ChatListUiAction.RequestDelete) },
            )
        }
    }
}

@Composable
private fun ChatListBlockConfirmationDialog(
    displayName: String,
    onAction: (ChatListUiAction) -> Unit,
) {
    AlertDialog(
        onDismissRequest = { onAction(ChatListUiAction.DismissBlockConfirmation) },
        title = { Text(stringResource(R.string.chat_list_block_title, displayName)) },
        text = { Text(stringResource(R.string.chat_list_block_body)) },
        confirmButton = {
            TextButton(onClick = { onAction(ChatListUiAction.ConfirmBlock) }) {
                Text(stringResource(R.string.chat_list_block_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = { onAction(ChatListUiAction.DismissBlockConfirmation) }) {
                Text(stringResource(R.string.chat_list_cancel))
            }
        },
    )
}

@Composable
private fun ChatListDeleteConfirmationDialog(
    state: ChatListUiState,
    displayName: String,
    onAction: (ChatListUiAction) -> Unit,
) {
    AlertDialog(
        onDismissRequest = { onAction(ChatListUiAction.DismissDeleteConfirmation) },
        title = { Text(stringResource(R.string.chat_list_delete_title, displayName)) },
        text = {
            Column {
                Text(stringResource(R.string.chat_list_delete_body))
                Row(
                    modifier =
                        Modifier.fillMaxWidth().clickable {
                            onAction(ChatListUiAction.SetRemoveContactOnDelete(!state.removeContactOnDelete))
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = state.removeContactOnDelete,
                        onCheckedChange = {
                            onAction(ChatListUiAction.SetRemoveContactOnDelete(it))
                        },
                    )
                    Text(stringResource(R.string.chat_list_delete_remove_contact))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onAction(ChatListUiAction.ConfirmDelete) }) {
                Text(stringResource(R.string.chat_list_delete_chat), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = { onAction(ChatListUiAction.DismissDeleteConfirmation) }) {
                Text(stringResource(R.string.chat_list_cancel))
            }
        },
    )
}

@Composable
private fun ActionSheetItem(
    label: String,
    color: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        color = color,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 14.dp),
        style = MaterialTheme.typography.bodyLarge,
    )
}

@Composable
private fun ChatListBody(
    state: ChatListUiState,
    onAction: (ChatListUiAction) -> Unit,
    scrollToTopRequest: Int,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        ChatListHeader(state, onAction)
        val requestCount = maxOf(state.unknownSenderRequestCount, state.messageRequests.size)
        if (requestCount > 0 && !state.searchExpanded) {
            UnknownSenderRequestIndicator(
                count = requestCount,
                requests = state.messageRequests,
                onClick = { onAction(ChatListUiAction.OpenMessageRequests) },
            )
        }
        val errorMessage =
            when (state.error) {
                ChatListError.LoadFailed -> R.string.chat_list_load_failed
                ChatListError.RequestCountLoadFailed -> R.string.chat_list_request_count_load_failed
                ChatListError.ActionFailed -> R.string.chat_list_action_failed
                null -> null
            }
        if (errorMessage != null) {
            Text(
                text = stringResource(errorMessage),
                color = colors.error,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }
        ConversationList(state, onAction, scrollToTopRequest, Modifier.weight(1f))
    }
}

@Composable
@Suppress("LongMethod")
private fun UnknownSenderRequestIndicator(
    count: Int,
    requests: List<MessageRequestSummary>,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    val actionDescription = stringResource(R.string.chat_list_request_indicator_action)
    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(shape)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics {
                    contentDescription = actionDescription
                },
        shape = shape,
        color = colors.secondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(78.dp).height(42.dp)) {
                val unknownInitial = stringResource(R.string.message_requests_unknown_initial)
                requests.take(3).forEachIndexed { index, request ->
                    Surface(
                        modifier =
                            Modifier
                                .offset(x = (index * 20).dp)
                                .size(38.dp)
                                .border(2.dp, colors.secondaryContainer, CircleShape),
                        shape = CircleShape,
                        color = colors.surfaceContainerHigh,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text =
                                    request.displayName
                                        ?.trim()
                                        ?.firstOrNull()
                                        ?.uppercaseChar()
                                        ?.toString()
                                        ?: unknownInitial,
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = stringResource(R.string.chat_list_message_request_count, count),
                    color = colors.onSecondaryContainer,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = requestNamesSummary(requests),
                    color = colors.onSecondaryContainer,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                painter = painterResource(ThemeR.drawable.ic_symbol_chevron_right),
                contentDescription = null,
                tint = colors.onSecondaryContainer,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun requestNamesSummary(requests: List<MessageRequestSummary>): String =
    when (requests.size) {
        0 -> {
            stringResource(R.string.chat_list_request_indicator_detail)
        }

        1 -> {
            stringResource(
                R.string.chat_list_request_indicator_one,
                requests.first().displayName ?: stringResource(R.string.message_requests_unknown_sender),
            )
        }

        2 -> {
            stringResource(
                R.string.chat_list_request_indicator_two,
                requests[0].displayName ?: stringResource(R.string.message_requests_unknown_sender),
                requests[1].displayName ?: stringResource(R.string.message_requests_unknown_sender),
            )
        }

        else -> {
            stringResource(
                R.string.chat_list_request_indicator_many,
                requests[0].displayName ?: stringResource(R.string.message_requests_unknown_sender),
                requests[1].displayName ?: stringResource(R.string.message_requests_unknown_sender),
                requests.size - 2,
            )
        }
    }

@Composable
private fun ChatListHeader(
    state: ChatListUiState,
    onAction: (ChatListUiAction) -> Unit,
) {
    AnimatedContent(
        targetState = state.searchExpanded,
        transitionSpec = {
            if (targetState) {
                (
                    fadeIn(tween(260)) +
                        scaleIn(
                            initialScale = 0.78f,
                            transformOrigin = TransformOrigin(0.5f, 0.5f),
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
                        )
                ) togetherWith
                    (
                        fadeOut(tween(90)) +
                            scaleOut(
                                targetScale = 0.94f,
                                transformOrigin = TransformOrigin(0.5f, 0.5f),
                            )
                    )
            } else {
                (
                    fadeIn(tween(220)) +
                        scaleIn(
                            initialScale = 0.94f,
                            transformOrigin = TransformOrigin(0.5f, 0.5f),
                        )
                ) togetherWith
                    (
                        fadeOut(tween(80)) +
                            scaleOut(
                                targetScale = 0.78f,
                                transformOrigin = TransformOrigin(0.5f, 0.5f),
                                animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
                            )
                    )
            }
        },
        label = "chat-list-header-search",
    ) { searchExpanded ->
        if (searchExpanded) {
            ChatSearchField(
                query = state.searchQuery,
                onQueryChanged = { onAction(ChatListUiAction.UpdateSearchQuery(it)) },
                onClose = { onAction(ChatListUiAction.CloseSearch) },
            )
        } else {
            ChatListTopBar(state, onAction)
        }
    }
}

@Composable
private fun ConversationList(
    state: ChatListUiState,
    onAction: (ChatListUiAction) -> Unit,
    scrollToTopRequest: Int,
    modifier: Modifier = Modifier,
) {
    val hasConversations = state.pinnedConversations.isNotEmpty() || state.recentConversations.isNotEmpty()
    val listState = rememberLazyListState()
    LaunchedEffect(scrollToTopRequest, hasConversations) {
        if (scrollToTopRequest > 0 && hasConversations) {
            listState.animateScrollToItem(0)
        }
    }
    if (!hasConversations) {
        when {
            state.isLoading || state.error != null -> {
                Box(modifier.fillMaxSize())
            }

            state.searchExpanded && state.searchQuery.isNotBlank() -> {
                EmptyFilteredChats(modifier.fillMaxSize())
            }

            else -> {
                EmptyChatListState(
                    onAddContact = { onAction(ChatListUiAction.AddContact(AddContactTab.Scan)) },
                    modifier = modifier.fillMaxSize(),
                )
            }
        }
        return
    }
    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding =
            androidx.compose.foundation.layout.PaddingValues(
                start = 12.dp,
                top = 4.dp,
                end = 12.dp,
                bottom = 120.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        chatListItems(state, onAction)
    }
}

private fun LazyListScope.chatListItems(
    state: ChatListUiState,
    onAction: (ChatListUiAction) -> Unit,
) {
    if (
        state.pinnedConversations.isNotEmpty() ||
        (state.searchQuery.isBlank() && state.recentConversations.isEmpty())
    ) {
        pinnedConversationSection(state, onAction)
    }
    if (state.recentConversations.isNotEmpty() || state.searchQuery.isBlank()) {
        recentConversationSection(state, onAction)
    }
}

private fun LazyListScope.pinnedConversationSection(
    state: ChatListUiState,
    onAction: (ChatListUiAction) -> Unit,
) {
    item { SectionTitle(stringResource(R.string.chat_list_pinned), pin = true) }
    if (state.pinnedConversations.isEmpty() && state.searchQuery.isBlank()) {
        item { EmptyPinnedListMessage() }
    } else {
        item {
            ConversationGroup(
                conversations = state.pinnedConversations,
                onOpen = { conversation, origin ->
                    onAction(ChatListUiAction.OpenConversation(conversation.contactId, origin))
                },
                onLongPress = { onAction(ChatListUiAction.ShowConversationActions(it)) },
            )
        }
    }
}

private fun LazyListScope.recentConversationSection(
    state: ChatListUiState,
    onAction: (ChatListUiAction) -> Unit,
) {
    item { SectionTitle(stringResource(R.string.chat_list_recent)) }
    if (state.recentConversations.isNotEmpty()) {
        item {
            ConversationGroup(
                conversations = state.recentConversations,
                onOpen = { conversation, origin ->
                    onAction(ChatListUiAction.OpenConversation(conversation.contactId, origin))
                },
                onLongPress = { onAction(ChatListUiAction.ShowConversationActions(it)) },
            )
        }
    }
}

@Composable
private fun EmptyChatListState(
    onAddContact: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.testTag("chat-list-empty-state")) {
        val viewportHeight = maxHeight
        val scrollState = rememberScrollState()
        val scrollModifier = if (viewportHeight < 480.dp) Modifier.verticalScroll(scrollState) else Modifier
        Column(
            Modifier.fillMaxSize().then(scrollModifier),
        ) {
            Box(
                Modifier.fillMaxWidth().heightIn(min = viewportHeight),
                contentAlignment = Alignment.Center,
            ) {
                ValenceEmptyState(
                    title = stringResource(R.string.chat_list_empty_title),
                    subtitle = stringResource(R.string.chat_list_empty_subtitle),
                    actionLabel = stringResource(R.string.add_contact_title),
                    onAction = onAddContact,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp),
                )
            }
        }
    }
}

@Composable
private fun EmptyFilteredChats(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier.padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            modifier = Modifier.size(72.dp),
            shape = CircleShape,
            color = colors.surfaceContainerHigh,
        ) {
            Box(contentAlignment = Alignment.Center) {
                FeatureIconImage(FeatureIcon.Search, colors.onSurfaceVariant, Modifier.size(30.dp))
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.chat_list_no_results),
            color = colors.onSurface,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.chat_list_no_results_subtitle),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun EmptyPinnedListMessage() {
    Text(
        text = stringResource(R.string.chat_list_no_pinned),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 12.dp),
    )
}

@Composable
private fun ChatListFabScrim(
    alpha: Float,
    onAction: (ChatListUiAction) -> Unit,
) {
    if (alpha > 0f) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = alpha))
                .clickable { onAction(ChatListUiAction.ToggleFab) },
        )
    }
}

@Composable
private fun ChatListFloatingActions(
    expanded: Boolean,
    description: String,
    onAction: (ChatListUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(end = 16.dp, bottom = 38.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ChatListSpeedDial(expanded, onAction)
        AddContactFab(expanded, description, onAction)
    }
}

@Composable
private fun ChatListSpeedDial(
    expanded: Boolean,
    onAction: (ChatListUiAction) -> Unit,
) {
    AnimatedVisibility(
        visible = expanded,
        enter =
            fadeIn(animationSpec = spring(stiffness = 420f)) +
                slideInVertically(animationSpec = spring(stiffness = 420f), initialOffsetY = { it / 2 }) +
                scaleIn(animationSpec = spring(dampingRatio = 0.62f)),
        exit =
            fadeOut(animationSpec = spring(stiffness = 420f)) +
                slideOutVertically(animationSpec = spring(stiffness = 420f), targetOffsetY = { it / 2 }) +
                scaleOut(animationSpec = spring(dampingRatio = 0.82f)),
    ) {
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SpeedDialItem(
                label = stringResource(R.string.chat_list_paste_invite_link),
                icon = FeatureIcon.Link,
                onClick = { onAction(ChatListUiAction.AddContact(AddContactTab.Paste)) },
            )
            SpeedDialItem(
                label = stringResource(R.string.chat_list_scan_invite_qr),
                icon = FeatureIcon.Qr,
                onClick = { onAction(ChatListUiAction.AddContact(AddContactTab.Scan)) },
            )
        }
    }
}

@Composable
private fun AddContactFab(
    expanded: Boolean,
    description: String,
    onAction: (ChatListUiAction) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = spring(dampingRatio = 0.62f),
        label = "chat-list-fab-rotation",
    )
    val scale by animateFloatAsState(
        targetValue = if (expanded) 0.86f else 1f,
        animationSpec = spring(dampingRatio = 0.62f),
        label = "chat-list-fab-scale",
    )
    val shapeProgress by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 240f),
        label = "chat-list-fab-shape",
    )
    val iconRotation by animateFloatAsState(
        targetValue = if (expanded) 45f else 0f,
        animationSpec = spring(dampingRatio = 0.62f),
        label = "chat-list-fab-icon-rotation",
    )
    val iconColor by animateColorAsState(
        targetValue = if (expanded) colors.onPrimaryContainer else colors.onPrimary,
        animationSpec = spring(),
        label = "chat-list-fab-icon-color",
    )
    val fabShape = MorphingFabShape(shapeProgress)
    val fabBrush = animatedFabBrush(expanded)
    val shadowColor = Color(0xFF0A0628).copy(alpha = 0.45f)
    Box(
        modifier =
            Modifier
                .size(84.dp)
                .graphicsLayer {
                    rotationZ = rotation
                    scaleX = scale
                    scaleY = scale
                }.dropShadow(
                    shape = fabShape,
                    shadow = Shadow(radius = 16.dp, color = shadowColor, offset = DpOffset(0.dp, 8.dp)),
                ).clip(fabShape)
                .background(fabBrush)
                .clickable { onAction(ChatListUiAction.ToggleFab) }
                .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(contentAlignment = Alignment.Center) {
            FeatureIconImage(
                icon = FeatureIcon.Add,
                color = iconColor,
                modifier = Modifier.size(34.dp).rotate(iconRotation),
            )
        }
    }
}

@Composable
private fun animatedFabBrush(expanded: Boolean): Brush {
    val colors = MaterialTheme.colorScheme
    val backgroundStart by animateColorAsState(
        targetValue = if (expanded) colors.primaryContainer else colors.primary,
        animationSpec = tween(300),
        label = "chat-list-fab-background-start",
    )
    val backgroundEnd by animateColorAsState(
        targetValue =
            if (expanded) {
                colors.primaryContainer
            } else {
                colors.primaryContainer.copy(alpha = 0.45f).compositeOver(colors.primary)
            },
        animationSpec = tween(300),
        label = "chat-list-fab-background-end",
    )
    return Brush.linearGradient(listOf(backgroundStart, backgroundEnd))
}

private class MorphingFabShape(
    private val progress: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val radius = 45.5 + (40.0 - 45.5) * progress
        val amplitude = 0.075 * (1f - progress)
        val path = Path()
        repeat(96) { index ->
            val angle = 2.0 * PI * index / 96 - PI / 2.0
            val radialDistance = radius * (1.0 + amplitude * cos(8 * (angle + PI / 2.0)))
            val xPercent = round((50.0 + radialDistance * cos(angle)) * 100.0) / 100.0
            val yPercent = round((50.0 + radialDistance * sin(angle)) * 100.0) / 100.0
            val x = (xPercent * size.width / 100.0).toFloat()
            val y = (yPercent * size.height / 100.0).toFloat()
            if (index == 0) {
                path.moveTo(x, y)
            } else {
                path.lineTo(x, y)
            }
        }
        path.close()
        return Outline.Generic(path)
    }
}

@Composable
private fun LoadingIndicator(
    state: ChatListUiState,
    modifier: Modifier = Modifier,
) {
    val hasConversations = state.pinnedConversations.isNotEmpty() || state.recentConversations.isNotEmpty()
    if (state.isLoading && !hasConversations) {
        Column(
            modifier = modifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(40.dp),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 3.dp,
            )
            Text(
                text = stringResource(R.string.chat_list_loading),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
private fun ChatListTopBar(
    state: ChatListUiState,
    onAction: (ChatListUiAction) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val connectionDescription =
        stringResource(
            R.string.chat_list_connection_status,
            stringResource(connectionLabelResource(state.connectionState)),
        )
    var connectionMenuExpanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.chat_list_title),
            color = colors.onSurface,
            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 28.sp, letterSpacing = (-0.84).sp),
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.weight(1f).padding(start = 12.dp),
        )
        Box {
            Surface(
                modifier =
                    Modifier
                        .clip(CircleShape)
                        .clickable { connectionMenuExpanded = true }
                        .semantics { contentDescription = connectionDescription },
                color = Color.Transparent,
            ) {
                ValenceConnectionDot(
                    state.connectionState.toThemeConnectionState(),
                    Modifier.padding(12.dp),
                )
            }
            DropdownMenu(
                expanded = connectionMenuExpanded,
                onDismissRequest = { connectionMenuExpanded = false },
                shape = RoundedCornerShape(10.dp),
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(connectionLabelResource(state.connectionState))) },
                    onClick = { connectionMenuExpanded = false },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        FeatureIconButton(
            icon = FeatureIcon.Search,
            description = stringResource(R.string.chat_list_search),
            onClick = { onAction(ChatListUiAction.ToggleSearch) },
        )
        FeatureIconButton(
            icon = FeatureIcon.Settings,
            description = stringResource(R.string.chat_list_settings),
            onClick = { onAction(ChatListUiAction.OpenSettings) },
        )
    }
}

@Composable
private fun ChatSearchField(
    query: String,
    onQueryChanged: (String) -> Unit,
    onClose: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(focusRequester) {
        focusRequester.requestFocus()
    }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FeatureIconButton(
            icon = FeatureIcon.Back,
            description = stringResource(R.string.chat_list_close_search),
            onClick = onClose,
        )
        Spacer(Modifier.width(4.dp))
        SearchInputPill(query, onQueryChanged, focusRequester, Modifier.weight(1f))
    }
}

@Composable
private fun SearchInputPill(
    query: String,
    onQueryChanged: (String) -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val searchDescription = stringResource(R.string.chat_list_search_chats)
    Surface(
        modifier = modifier.height(56.dp),
        shape = CircleShape,
        color = colors.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FeatureIconImage(
                FeatureIcon.Search,
                colors.onSurfaceVariant,
                Modifier.size(22.dp),
            )
            Spacer(Modifier.width(10.dp))
            TextField(
                value = query,
                onValueChange = onQueryChanged,
                singleLine = true,
                placeholder = {
                    Text(
                        text = stringResource(R.string.chat_list_search_chats),
                        color = colors.onSurfaceVariant,
                    )
                },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .semantics { contentDescription = searchDescription },
                colors =
                    TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
            )
            if (query.isNotEmpty()) {
                FeatureIconButton(
                    icon = FeatureIcon.Close,
                    description = stringResource(R.string.chat_list_clear_search),
                    onClick = { onQueryChanged("") },
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(
    label: String,
    pin: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 10.dp, top = 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (pin) {
            FeatureIconImage(
                FeatureIcon.Pin,
                MaterialTheme.colorScheme.primary,
                Modifier.size(16.dp),
            )
        }
        Text(
            text = label,
            color = if (pin) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun ConversationGroup(
    conversations: List<ConversationSummary>,
    onOpen: (ConversationSummary, ConversationTransitionOrigin?) -> Unit,
    onLongPress: (ConversationSummary) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        conversations.forEachIndexed { index, conversation ->
            ConversationRow(
                conversation = conversation,
                isFirst = index == 0,
                isLast = index == conversations.lastIndex,
                onOpen = onOpen,
                onLongPress = onLongPress,
            )
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun ConversationRow(
    conversation: ConversationSummary,
    isFirst: Boolean,
    isLast: Boolean,
    onOpen: (ConversationSummary, ConversationTransitionOrigin?) -> Unit,
    onLongPress: (ConversationSummary) -> Unit,
) {
    val warning = conversationWarning(conversation)
    val messagePreview = conversationPreview(conversation, warning)
    val description = conversationDescription(conversation, messagePreview)
    val colors = MaterialTheme.colorScheme
    val originCornerRadius =
        with(LocalDensity.current) {
            (if (isFirst || isLast) 24.dp else 8.dp).toPx()
        }
    var transitionOrigin by remember(conversation.contactId) { mutableStateOf<ConversationTransitionOrigin?>(null) }
    Surface(
        shape =
            RoundedCornerShape(
                topStart = if (isFirst) 24.dp else 8.dp,
                topEnd = if (isFirst) 24.dp else 8.dp,
                bottomStart = if (isLast) 24.dp else 8.dp,
                bottomEnd = if (isLast) 24.dp else 8.dp,
            ),
        color = if (conversation.pinned) colors.surfaceContainer else colors.surfaceContainerLow,
    ) {
        ConversationRowContent(
            conversation = conversation,
            messagePreview = messagePreview,
            warning = warning,
            badge = conversationAvatarBadge(conversation.contactTrustState),
            description = description,
            onOriginCaptured = { transitionOrigin = it.copy(cornerRadius = originCornerRadius) },
            onOpen = { onOpen(it, transitionOrigin) },
            onLongPress = onLongPress,
        )
    }
}

@Composable
private fun conversationWarning(conversation: ConversationSummary): String? =
    when {
        conversation.contactTrustState == ContactTrustState.CHANGED -> {
            stringResource(
                R.string.chat_list_identity_changed,
            )
        }

        conversation.hasStaleDeliveryKey -> {
            stringResource(R.string.chat_list_delivery_key_out_of_date)
        }

        else -> {
            null
        }
    }

@Composable
private fun conversationPreview(
    conversation: ConversationSummary,
    warning: String?,
): String =
    if (conversation.isBlocked) {
        stringResource(R.string.chat_list_blocked)
    } else {
        warning
            ?: conversation.lastMessagePreview
            ?: when (conversation.lastMessageKind) {
                MessageKind.Attachment -> stringResource(R.string.chat_list_attachment_preview)
                MessageKind.System -> stringResource(R.string.chat_list_system_preview)
                else -> stringResource(R.string.chat_list_start_conversation)
            }
    }

@Composable
private fun conversationDescription(
    conversation: ConversationSummary,
    messagePreview: String,
): String =
    stringResource(
        R.string.chat_list_conversation_description,
        conversation.contactDisplayName,
        messagePreview,
    ) +
        if (conversation.mutedUntilMillis != null) {
            stringResource(R.string.chat_list_muted)
        } else {
            ""
        }

private fun conversationAvatarBadge(trustState: ContactTrustState): ValenceAvatarBadge? =
    when (trustState) {
        ContactTrustState.VERIFIED -> ValenceAvatarBadge.Verified
        ContactTrustState.CHANGED -> ValenceAvatarBadge.Changed
        ContactTrustState.PENDING_TOFU, ContactTrustState.TOFU -> null
    }

@Composable
private fun ConversationRowContent(
    conversation: ConversationSummary,
    messagePreview: String,
    warning: String?,
    badge: ValenceAvatarBadge?,
    description: String,
    onOriginCaptured: (ConversationTransitionOrigin) -> Unit,
    onOpen: (ConversationSummary) -> Unit,
    onLongPress: (ConversationSummary) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coordinates ->
                    val bounds = coordinates.boundsInRoot()
                    onOriginCaptured(
                        ConversationTransitionOrigin(
                            left = bounds.left,
                            top = bounds.top,
                            right = bounds.right,
                            bottom = bounds.bottom,
                        ),
                    )
                }.combinedClickable(
                    onClick = { onOpen(conversation) },
                    onLongClick = { onLongPress(conversation) },
                ).semantics(mergeDescendants = true) { contentDescription = description }
                .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ValenceContactEmblem(
            displayName = conversation.contactDisplayName,
            avatarStyle = valenceAvatarStyleFromHash(conversation.avatarStyleKey),
            badge = badge,
            size = 48.dp,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            ConversationHeading(conversation)
            ConversationPreviewLine(conversation, messagePreview, warning)
        }
    }
}

@Composable
private fun ConversationHeading(conversation: ConversationSummary) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = conversation.contactDisplayName,
            color = colors.onSurface,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        conversation.lastMessageAtMillis?.let { timestamp ->
            val emphasizeUnread = conversation.unreadCount > 0 && !conversation.isMuted
            Text(
                text = DateFormat.getTimeFormat(context).format(Date(timestamp)),
                color = if (emphasizeUnread) colors.primary else colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (emphasizeUnread) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
    }
}

@Composable
private fun ConversationPreviewLine(
    conversation: ConversationSummary,
    messagePreview: String,
    warning: String?,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = messagePreview,
            color =
                when {
                    warning != null -> LocalValenceThemeColors.current.warning
                    conversation.unreadCount > 0 -> colors.onSurface
                    else -> colors.onSurfaceVariant
                },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight =
                if (warning == null && conversation.unreadCount > 0) {
                    FontWeight.Medium
                } else {
                    FontWeight.Normal
                },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        ConversationRowTrailing(conversation)
    }
}

@Composable
private fun ConversationRowTrailing(conversation: ConversationSummary) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (conversation.isMuted) {
            FeatureIconImage(
                FeatureIcon.Muted,
                MaterialTheme.colorScheme.outline,
                Modifier.padding(start = 8.dp).size(18.dp).alpha(0.9f),
                contentDescription = stringResource(R.string.chat_list_muted_indicator),
            )
        }
        if (conversation.unreadCount > 0) {
            UnreadCountBadge(conversation.unreadCount, conversation.isMuted)
        }
    }
}

@Composable
private fun UnreadCountBadge(
    unreadCount: Int,
    isMuted: Boolean,
) {
    if (unreadCount > 0) {
        val colors = MaterialTheme.colorScheme
        val description = stringResource(R.string.chat_list_unread_count, unreadCount)
        Spacer(Modifier.width(if (isMuted) 8.dp else 16.dp))
        Surface(
            modifier = Modifier.height(22.dp),
            shape = CircleShape,
            color = if (isMuted) colors.surfaceContainerHighest else colors.primary,
        ) {
            Text(
                text = unreadCount.toString(),
                color = if (isMuted) colors.onSurfaceVariant else colors.onPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { contentDescription = description }.padding(horizontal = 7.dp),
            )
        }
    }
}

@Composable
private fun SpeedDialItem(
    label: String,
    icon: FeatureIcon,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick),
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primaryContainer,
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.height(56.dp).padding(start = 18.dp, end = 22.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FeatureIconImage(icon, MaterialTheme.colorScheme.onPrimaryContainer, Modifier.size(20.dp))
            Text(
                text = label,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
            )
        }
    }
}

@Composable
private fun FeatureIconButton(
    icon: FeatureIcon,
    description: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier =
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick)
                .semantics { contentDescription = description },
        color = Color.Transparent,
    ) {
        Box(contentAlignment = Alignment.Center) {
            FeatureIconImage(icon, MaterialTheme.colorScheme.onSurfaceVariant, Modifier.size(22.dp))
        }
    }
}

private fun ConnectionState.toThemeConnectionState(): ThemeConnectionState =
    when (this) {
        ConnectionState.Connected -> ThemeConnectionState.Connected

        is ConnectionState.Connecting -> ThemeConnectionState.Connecting

        is ConnectionState.Backoff,
        ConnectionState.Disconnected,
        -> ThemeConnectionState.Offline
    }

private fun connectionLabelResource(state: ConnectionState): Int =
    when (state) {
        ConnectionState.Connected -> R.string.chat_list_connection_connected
        is ConnectionState.Connecting -> R.string.chat_list_connection_connecting
        is ConnectionState.Backoff -> R.string.chat_list_connection_backoff
        ConnectionState.Disconnected -> R.string.chat_list_connection_disconnected
    }

internal enum class FeatureIcon(
    val resource: Int,
) {
    Add(ThemeR.drawable.ic_symbol_add),
    Back(ThemeR.drawable.ic_symbol_arrow_back),
    Check(ThemeR.drawable.ic_symbol_check_circle),
    Close(ThemeR.drawable.ic_symbol_close),
    Key(ThemeR.drawable.ic_symbol_key),
    Link(ThemeR.drawable.ic_symbol_link),
    Muted(ThemeR.drawable.ic_symbol_notifications_off),
    Paste(ThemeR.drawable.ic_symbol_content_paste),
    PersonAdd(ThemeR.drawable.ic_symbol_person_add),
    Pin(ThemeR.drawable.ic_symbol_push_pin),
    Qr(ThemeR.drawable.ic_symbol_qr_code_scanner),
    Search(ThemeR.drawable.ic_symbol_search),
    Settings(ThemeR.drawable.ic_symbol_settings),
    TorchOn(ThemeR.drawable.ic_symbol_flashlight_on),
    TorchOff(ThemeR.drawable.ic_symbol_flashlight_off),
}

@Composable
internal fun FeatureIconImage(
    icon: FeatureIcon,
    color: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    Icon(
        painter = painterResource(icon.resource),
        contentDescription = contentDescription,
        modifier = modifier,
        tint = color,
    )
}
