@file:Suppress("MagicNumber")

package com.lnight.valence.features.chatlist.impl.ui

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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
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
import com.lnight.valence.core.uitheme.LocalValenceThemeColors
import com.lnight.valence.core.uitheme.ValenceCookieShape
import com.lnight.valence.core.uitheme.components.ValenceAvatar
import com.lnight.valence.core.uitheme.components.ValenceAvatarBadge
import com.lnight.valence.core.uitheme.components.ValenceAvatarShape
import com.lnight.valence.core.uitheme.components.ValenceConnectionDot
import com.lnight.valence.core.uitheme.components.ValencePastel
import com.lnight.valence.features.chatlist.api.AddContactTab
import com.lnight.valence.features.chatlist.impl.R
import com.lnight.valence.features.chatlist.impl.presentation.ChatListError
import com.lnight.valence.features.chatlist.impl.presentation.ChatListUiAction
import com.lnight.valence.features.chatlist.impl.presentation.ChatListUiState
import com.lnight.valence.features.conversation.api.ConversationTransitionOrigin
import java.text.DateFormat
import java.util.Date
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin
import com.lnight.valence.core.uitheme.components.ValenceConnectionState as ThemeConnectionState

@Composable
fun ChatListScreen(
    state: ChatListUiState,
    onAction: (ChatListUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val fabDescription = stringResource(R.string.chat_list_new_contact)
    val scrimAlpha by animateFloatAsState(
        targetValue = if (state.isFabExpanded) 0.5f else 0f,
        animationSpec = spring(stiffness = 420f),
        label = "chat-list-fab-scrim",
    )
    Box(modifier.fillMaxSize().background(colors.background)) {
        ChatListBody(state, onAction)
        ChatListFabScrim(scrimAlpha, onAction)
        ChatListFloatingActions(
            expanded = state.isFabExpanded,
            description = fabDescription,
            onAction = onAction,
            modifier = Modifier.align(Alignment.BottomEnd),
        )
        LoadingIndicator(state, modifier = Modifier.align(Alignment.Center))
    }
}

@Composable
private fun ChatListBody(
    state: ChatListUiState,
    onAction: (ChatListUiAction) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        ChatListTopBar(state, onAction)
        AnimatedVisibility(
            visible = state.searchExpanded,
            enter = fadeIn() + slideInVertically(initialOffsetY = { -it / 2 }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { -it / 2 }),
        ) {
            ChatSearchField(
                query = state.searchQuery,
                onQueryChanged = { onAction(ChatListUiAction.UpdateSearchQuery(it)) },
                onClose = { onAction(ChatListUiAction.CloseSearch) },
            )
        }
        if (state.error == ChatListError.LoadFailed) {
            Text(
                text = stringResource(R.string.chat_list_load_failed),
                color = colors.error,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }
        ConversationList(state, onAction, Modifier.weight(1f))
    }
}

@Composable
private fun ConversationList(
    state: ChatListUiState,
    onAction: (ChatListUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasConversations = state.pinnedConversations.isNotEmpty() || state.recentConversations.isNotEmpty()
    LazyColumn(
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
        chatListItems(state, onAction, hasConversations)
    }
}

private fun LazyListScope.chatListItems(
    state: ChatListUiState,
    onAction: (ChatListUiAction) -> Unit,
    hasConversations: Boolean,
) {
    if (!hasConversations && !state.isLoading) {
        item { EmptyChatListMessage(state.searchQuery.isNotBlank()) }
    }
    if (state.pinnedConversations.isNotEmpty() || state.searchQuery.isBlank()) {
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
            )
        }
    }
}

@Composable
private fun EmptyChatListMessage(searchActive: Boolean) {
    val colors = MaterialTheme.colorScheme
    Text(
        text = stringResource(if (searchActive) R.string.chat_list_no_results else R.string.chat_list_empty),
        color = colors.onSurfaceVariant,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth().padding(vertical = 56.dp, horizontal = 20.dp),
    )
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
            FeatureIconCanvas(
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
        Text(
            text = stringResource(R.string.chat_list_loading),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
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
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(connectionLabelResource(state.connectionState))) },
                    onClick = { connectionMenuExpanded = false },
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
    val colors = MaterialTheme.colorScheme
    val searchDescription = stringResource(R.string.chat_list_search_chats)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .height(56.dp)
                .clip(RoundedCornerShape(50))
                .background(colors.surfaceContainerHigh)
                .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FeatureIconCanvas(FeatureIcon.Search, colors.onSurfaceVariant, Modifier.size(24.dp).padding(4.dp))
        Spacer(Modifier.width(8.dp))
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
                    .semantics { contentDescription = searchDescription },
            colors =
                TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
        )
        FeatureIconButton(
            icon = FeatureIcon.Close,
            description = stringResource(R.string.chat_list_close_search),
            onClick = onClose,
        )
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
            FeatureIconCanvas(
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
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        conversations.forEachIndexed { index, conversation ->
            ConversationRow(
                conversation = conversation,
                isFirst = index == 0,
                isLast = index == conversations.lastIndex,
                onOpen = onOpen,
            )
        }
    }
}

@Composable
private fun ConversationRow(
    conversation: ConversationSummary,
    isFirst: Boolean,
    isLast: Boolean,
    onOpen: (ConversationSummary, ConversationTransitionOrigin?) -> Unit,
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
    warning
        ?: conversation.lastMessagePreview
        ?: when (conversation.lastMessageKind) {
            MessageKind.Attachment -> stringResource(R.string.chat_list_attachment_preview)
            MessageKind.System -> stringResource(R.string.chat_list_system_preview)
            else -> stringResource(R.string.chat_list_start_conversation)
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
) {
    val shapes = ValenceAvatarShape.entries
    val pastels = ValencePastel.entries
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
                }.clickable { onOpen(conversation) }
                .semantics(mergeDescendants = true) { contentDescription = description }
                .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ValenceAvatar(
            initials = conversation.contactDisplayName.take(2).uppercase(),
            shape = shapes[Math.floorMod(conversation.avatarStyleKey, shapes.size)],
            pastel = pastels[Math.floorMod(conversation.avatarStyleKey / 7, pastels.size)],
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
            Text(
                text = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(timestamp)),
                color = if (conversation.unreadCount > 0) colors.primary else colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (conversation.unreadCount > 0) FontWeight.SemiBold else FontWeight.Normal,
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
    when {
        conversation.unreadCount > 0 -> {
            UnreadCountBadge(conversation.unreadCount)
        }

        conversation.mutedUntilMillis != null -> {
            FeatureIconCanvas(
                FeatureIcon.Muted,
                MaterialTheme.colorScheme.outline,
                Modifier.padding(start = 8.dp).size(18.dp).alpha(0.9f),
            )
        }
    }
}

@Composable
private fun UnreadCountBadge(unreadCount: Int) {
    if (unreadCount > 0) {
        val colors = MaterialTheme.colorScheme
        val description = stringResource(R.string.chat_list_unread_count, unreadCount)
        Spacer(Modifier.width(8.dp))
        Surface(
            modifier = Modifier.padding(start = 8.dp).height(22.dp),
            shape = CircleShape,
            color = colors.primary,
        ) {
            Text(
                text = unreadCount.toString(),
                color = colors.onPrimary,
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
            FeatureIconCanvas(icon, MaterialTheme.colorScheme.onPrimaryContainer, Modifier.size(20.dp))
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
            FeatureIconCanvas(icon, MaterialTheme.colorScheme.onSurfaceVariant, Modifier.size(22.dp))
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

internal enum class FeatureIcon {
    Add,
    Back,
    Close,
    Link,
    Muted,
    Paste,
    Pin,
    Qr,
    Search,
    Settings,
    Torch,
    PersonAdd,
    Check,
    Key,
}

@Composable
internal fun FeatureIconCanvas(
    icon: FeatureIcon,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val stroke = size.minDimension * 0.09f
        drawFeatureIcon(icon, color, stroke)
    }
}

private fun DrawScope.drawFeatureIcon(
    icon: FeatureIcon,
    color: Color,
    stroke: Float,
) {
    when (icon) {
        FeatureIcon.Add -> drawAddIcon(color, stroke)
        FeatureIcon.Back -> drawBackIcon(color, stroke)
        FeatureIcon.Check -> drawCheckIcon(color, stroke)
        FeatureIcon.Close -> drawCloseIcon(color, stroke)
        else -> drawExtendedFeatureIcon(icon, color, stroke)
    }
}

private fun DrawScope.drawExtendedFeatureIcon(
    icon: FeatureIcon,
    color: Color,
    stroke: Float,
) {
    when (icon) {
        FeatureIcon.Key -> drawKeyIcon(color, stroke)
        FeatureIcon.Link -> drawLinkIcon(color, stroke)
        FeatureIcon.Muted -> drawMutedIcon(color, stroke)
        FeatureIcon.Paste -> drawPasteIcon(color, stroke)
        FeatureIcon.PersonAdd -> drawPersonAddIcon(color, stroke)
        FeatureIcon.Pin -> drawPinIcon(color, stroke)
        FeatureIcon.Qr -> drawQrIcon(color, stroke)
        FeatureIcon.Search -> drawSearchIcon(color, stroke)
        FeatureIcon.Settings -> drawSettingsIcon(color, stroke)
        FeatureIcon.Torch -> drawTorchIcon(color, stroke)
        else -> Unit
    }
}

private fun DrawScope.drawAddIcon(
    color: Color,
    stroke: Float,
) {
    drawLine(color, Offset(size.width / 2f, size.height * 0.2f), Offset(size.width / 2f, size.height * 0.8f), stroke)
    drawLine(color, Offset(size.width * 0.2f, size.height / 2f), Offset(size.width * 0.8f, size.height / 2f), stroke)
}

private fun DrawScope.drawBackIcon(
    color: Color,
    stroke: Float,
) {
    val centerY = size.height / 2f
    val path =
        Path().apply {
            moveTo(size.width * 0.72f, size.height * 0.2f)
            lineTo(size.width * 0.38f, centerY)
            lineTo(size.width * 0.72f, size.height * 0.8f)
            moveTo(size.width * 0.4f, centerY)
            lineTo(size.width * 0.86f, centerY)
        }
    drawPath(path, color, style = Stroke(stroke))
}

private fun DrawScope.drawCheckIcon(
    color: Color,
    stroke: Float,
) {
    val path =
        Path().apply {
            moveTo(size.width * 0.18f, size.height / 2f)
            lineTo(size.width * 0.42f, size.height * 0.72f)
            lineTo(size.width * 0.84f, size.height * 0.28f)
        }
    drawPath(path, color, style = Stroke(stroke))
}

private fun DrawScope.drawCloseIcon(
    color: Color,
    stroke: Float,
) {
    drawLine(
        color,
        Offset(size.width * 0.24f, size.height * 0.24f),
        Offset(size.width * 0.76f, size.height * 0.76f),
        stroke,
    )
    drawLine(
        color,
        Offset(size.width * 0.76f, size.height * 0.24f),
        Offset(size.width * 0.24f, size.height * 0.76f),
        stroke,
    )
}

private fun DrawScope.drawLinkIcon(
    color: Color,
    stroke: Float,
) {
    val centerY = size.height / 2f
    drawCircle(color, size.minDimension * 0.2f, Offset(size.width * 0.36f, centerY), style = Stroke(stroke))
    drawCircle(color, size.minDimension * 0.2f, Offset(size.width * 0.64f, centerY), style = Stroke(stroke))
    drawLine(color, Offset(size.width * 0.42f, centerY), Offset(size.width * 0.58f, centerY), stroke)
}

private fun DrawScope.drawMutedIcon(
    color: Color,
    stroke: Float,
) {
    val path =
        Path().apply {
            moveTo(size.width * 0.18f, size.height * 0.4f)
            lineTo(size.width * 0.36f, size.height * 0.4f)
            lineTo(size.width * 0.6f, size.height * 0.2f)
            lineTo(size.width * 0.6f, size.height * 0.8f)
            lineTo(size.width * 0.36f, size.height * 0.6f)
            lineTo(size.width * 0.18f, size.height * 0.6f)
            close()
            moveTo(size.width * 0.68f, size.height * 0.34f)
            lineTo(size.width * 0.88f, size.height * 0.66f)
            moveTo(size.width * 0.88f, size.height * 0.34f)
            lineTo(size.width * 0.68f, size.height * 0.66f)
        }
    drawPath(path, color, style = Stroke(stroke))
}

private fun DrawScope.drawPasteIcon(
    color: Color,
    stroke: Float,
) {
    drawRoundRect(
        color,
        topLeft = Offset(size.width * 0.22f, size.height * 0.16f),
        size = Size(size.width * 0.56f, size.height * 0.68f),
        cornerRadius = CornerRadius(stroke * 2f),
        style = Stroke(stroke),
    )
    drawLine(
        color,
        Offset(size.width * 0.34f, size.height * 0.4f),
        Offset(size.width * 0.66f, size.height * 0.4f),
        stroke,
    )
    drawLine(
        color,
        Offset(size.width * 0.34f, size.height * 0.56f),
        Offset(size.width * 0.62f, size.height * 0.56f),
        stroke,
    )
}

private fun DrawScope.drawPersonAddIcon(
    color: Color,
    stroke: Float,
) {
    drawCircle(
        color,
        size.minDimension * 0.14f,
        Offset(size.width * 0.34f, size.height * 0.3f),
        style = Stroke(stroke, cap = StrokeCap.Round),
    )
    val shoulders =
        Path().apply {
            moveTo(size.width * 0.1f, size.height * 0.82f)
            cubicTo(
                size.width * 0.1f,
                size.height * 0.63f,
                size.width * 0.2f,
                size.height * 0.52f,
                size.width * 0.35f,
                size.height * 0.52f,
            )
            cubicTo(
                size.width * 0.49f,
                size.height * 0.52f,
                size.width * 0.57f,
                size.height * 0.6f,
                size.width * 0.61f,
                size.height * 0.72f,
            )
        }
    drawPath(shoulders, color, style = Stroke(stroke, cap = StrokeCap.Round))
    drawLine(
        color,
        Offset(size.width * 0.79f, size.height * 0.39f),
        Offset(size.width * 0.79f, size.height * 0.69f),
        stroke,
        cap = StrokeCap.Round,
    )
    drawLine(
        color,
        Offset(size.width * 0.64f, size.height * 0.54f),
        Offset(size.width * 0.94f, size.height * 0.54f),
        stroke,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawKeyIcon(
    color: Color,
    stroke: Float,
) {
    val centerY = size.height / 2f
    drawCircle(color, size.minDimension * 0.18f, Offset(size.width * 0.3f, centerY), style = Stroke(stroke))
    drawLine(color, Offset(size.width * 0.48f, centerY), Offset(size.width * 0.88f, centerY), stroke)
    drawLine(color, Offset(size.width * 0.7f, centerY), Offset(size.width * 0.7f, size.height * 0.68f), stroke)
    drawLine(color, Offset(size.width * 0.82f, centerY), Offset(size.width * 0.82f, size.height * 0.62f), stroke)
}

private fun DrawScope.drawPinIcon(
    color: Color,
    stroke: Float,
) {
    val centerX = size.width / 2f
    val path =
        Path().apply {
            moveTo(size.width * 0.34f, size.height * 0.18f)
            lineTo(size.width * 0.66f, size.height * 0.18f)
            lineTo(size.width * 0.6f, size.height * 0.45f)
            lineTo(size.width * 0.72f, size.height * 0.58f)
            lineTo(size.width * 0.28f, size.height * 0.58f)
            lineTo(size.width * 0.4f, size.height * 0.45f)
            close()
            moveTo(centerX, size.height * 0.58f)
            lineTo(centerX, size.height * 0.88f)
        }
    drawPath(path, color, style = Stroke(stroke))
}

private fun DrawScope.drawQrIcon(
    color: Color,
    stroke: Float,
) {
    val blockSize = size.minDimension * 0.31f
    listOf(
        Offset(size.width * 0.1f, size.height * 0.1f),
        Offset(size.width * 0.59f, size.height * 0.1f),
        Offset(size.width * 0.1f, size.height * 0.59f),
    ).forEach { topLeft ->
        drawRect(color, topLeft, Size(blockSize, blockSize), style = Stroke(stroke))
        drawRect(
            color,
            Offset(topLeft.x + blockSize * 0.28f, topLeft.y + blockSize * 0.28f),
            Size(blockSize * 0.44f, blockSize * 0.44f),
        )
    }
    drawRect(color, Offset(size.width * 0.61f, size.height * 0.61f), Size(size.width * 0.12f, size.height * 0.12f))
    drawRect(color, Offset(size.width * 0.8f, size.height * 0.8f), Size(size.width * 0.1f, size.height * 0.1f))
}

private fun DrawScope.drawSearchIcon(
    color: Color,
    stroke: Float,
) {
    drawCircle(
        color,
        size.minDimension * 0.29f,
        Offset(size.width * 0.42f, size.height * 0.42f),
        style = Stroke(stroke),
    )
    drawLine(
        color,
        Offset(size.width * 0.62f, size.height * 0.62f),
        Offset(size.width * 0.86f, size.height * 0.86f),
        stroke,
    )
}

private fun DrawScope.drawSettingsIcon(
    color: Color,
    stroke: Float,
) {
    val centerX = size.width / 2f
    val centerY = size.height / 2f
    drawCircle(color, size.minDimension * 0.18f, Offset(centerX, centerY), style = Stroke(stroke))
    repeat(8) { index ->
        val angle = index * (Math.PI / 4.0)
        drawLine(
            color,
            Offset(
                centerX + (cos(angle) * size.width * 0.25).toFloat(),
                centerY + (sin(angle) * size.height * 0.25).toFloat(),
            ),
            Offset(
                centerX + (cos(angle) * size.width * 0.39).toFloat(),
                centerY + (sin(angle) * size.height * 0.39).toFloat(),
            ),
            stroke,
        )
    }
}

private fun DrawScope.drawTorchIcon(
    color: Color,
    stroke: Float,
) {
    val centerX = size.width / 2f
    drawCircle(
        color,
        size.minDimension * 0.25f,
        Offset(centerX, size.height * 0.38f),
        style = Stroke(stroke),
    )
    drawLine(
        color,
        Offset(size.width * 0.4f, size.height * 0.68f),
        Offset(size.width * 0.6f, size.height * 0.68f),
        stroke,
    )
    drawLine(
        color,
        Offset(size.width * 0.43f, size.height * 0.8f),
        Offset(size.width * 0.57f, size.height * 0.8f),
        stroke,
    )
}
