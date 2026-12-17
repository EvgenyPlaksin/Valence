@file:Suppress("MagicNumber")
@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.lnight.valence.features.conversation.impl.ui

import android.content.ClipData
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lnight.valence.core.model.AttachmentPresentation
import com.lnight.valence.core.model.AttachmentState
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageDirection
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.MessageStatus
import com.lnight.valence.core.model.VoiceMemoRecordingState
import com.lnight.valence.core.uitheme.components.ValenceContactEmblem
import com.lnight.valence.core.uitheme.components.valenceAvatarStyle
import com.lnight.valence.features.conversation.impl.R
import com.lnight.valence.features.conversation.impl.presentation.AttachmentPickerOption
import com.lnight.valence.features.conversation.impl.presentation.ConversationError
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiAction
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Date

@Composable
@Suppress("LongMethod")
fun ConversationScreen(
    state: ConversationUiState,
    onAction: (ConversationUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val contact = state.contact
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val currentHighlightedMessageId by rememberUpdatedState(state.highlightedMessageId)
    val currentOnAction by rememberUpdatedState(onAction)
    Box(
        modifier
            .fillMaxSize()
            .imePadding()
            .background(MaterialTheme.colorScheme.surface)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(pass = PointerEventPass.Initial)
                    if (currentHighlightedMessageId != null) {
                        currentOnAction(ConversationUiAction.ClearMessageHighlight)
                    }
                }
            },
    ) {
        Column(Modifier.fillMaxSize()) {
            ConversationHeader(state, onAction)
            if (state.error == ConversationError.ActionFailed) {
                Text(
                    text = stringResource(R.string.conversation_action_failed),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (contact?.trustState == ContactTrustState.CHANGED) {
                IdentityChangedBanner(contact.displayName, onAction)
            }
            if (state.hasStaleDeliveryKey && contact?.trustState != ContactTrustState.CHANGED) {
                StaleDeliveryKeyBanner(contact?.displayName.orEmpty(), onAction)
            }
            ConversationTimeline(
                state = state,
                onAction = onAction,
                imeVisible = imeVisible,
                modifier = Modifier.weight(1f),
            )
            if (contact?.blocked == true) {
                BlockedConversationBar(contact.displayName, onAction)
            } else {
                Composer(state, onAction)
            }
        }
        AnimatedVisibility(
            visible = state.isAttachmentSheetVisible,
            enter = EnterTransition.None,
            exit = ExitTransition.None,
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f))
                        .animateEnterExit(
                            enter = fadeIn(tween(240)),
                            exit = fadeOut(tween(280)),
                        ).clickableNoIndication { onAction(ConversationUiAction.ToggleAttachmentSheet) },
                )
                AttachmentSheet(
                    onAction = onAction,
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .animateEnterExit(
                                enter = slideInVertically { it },
                                exit = slideOutVertically(tween(360)) { it },
                            ),
                )
            }
        }
        AnimatedVisibility(
            visible = state.isSafetyNumberVisible,
            enter = EnterTransition.None,
            exit = ExitTransition.None,
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f))
                        .animateEnterExit(
                            enter = fadeIn(tween(240)),
                            exit = fadeOut(tween(280)),
                        ).clickableNoIndication { onAction(ConversationUiAction.CloseSafetyNumber) },
                )
                SafetyNumberSheet(
                    state = state,
                    onAction = onAction,
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .animateEnterExit(
                                enter = slideInVertically { it },
                                exit = slideOutVertically(tween(360)) { it },
                            ),
                )
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = state.isOverflowMenuVisible,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .testTag("conversation-overflow-dismiss-overlay")
                        .clickableNoIndication { onAction(ConversationUiAction.DismissOverflowMenu) },
                )
                Surface(
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 64.dp, end = 10.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shadowElevation = 12.dp,
                ) {
                    Column(Modifier.widthIn(min = 220.dp).padding(8.dp)) {
                        OverflowMenuItem(
                            icon = ConversationIcon.QrCode2,
                            label = stringResource(R.string.conversation_menu_verify),
                            onClick = {
                                onAction(ConversationUiAction.DismissOverflowMenu)
                                onAction(ConversationUiAction.OpenSafetyNumber)
                            },
                        )
                        OverflowMenuItem(
                            icon = ConversationIcon.Link,
                            label = stringResource(R.string.conversation_update_invite),
                            onClick = {
                                onAction(ConversationUiAction.DismissOverflowMenu)
                                onAction(ConversationUiAction.OpenAddContact)
                            },
                        )
                        OverflowMenuItem(
                            icon = ConversationIcon.Edit,
                            label = stringResource(R.string.conversation_menu_rename),
                            onClick = { onAction(ConversationUiAction.RequestRename) },
                        )
                        OverflowMenuItem(
                            icon =
                                if (state.isMuted) {
                                    ConversationIcon.NotificationsActive
                                } else {
                                    ConversationIcon.NotificationsOff
                                },
                            label =
                                stringResource(
                                    if (state.isMuted) {
                                        R.string.conversation_menu_unmute
                                    } else {
                                        R.string.conversation_menu_mute
                                    },
                                ),
                            onClick = { onAction(ConversationUiAction.ToggleMuted) },
                        )
                        HorizontalDivider(Modifier.padding(vertical = 6.dp))
                        OverflowMenuItem(
                            icon = ConversationIcon.Block,
                            label =
                                stringResource(
                                    if (contact?.blocked == true) {
                                        R.string.conversation_menu_unblock_contact
                                    } else {
                                        R.string.conversation_menu_block_contact
                                    },
                                ),
                            onClick = {
                                onAction(
                                    if (contact?.blocked == true) {
                                        ConversationUiAction.Unblock
                                    } else {
                                        ConversationUiAction.RequestBlock
                                    },
                                )
                            },
                        )
                        OverflowMenuItem(
                            icon = ConversationIcon.Delete,
                            label = stringResource(R.string.conversation_menu_delete),
                            color = MaterialTheme.colorScheme.error,
                            onClick = { onAction(ConversationUiAction.RequestDelete) },
                        )
                    }
                }
            }
        }
        ConversationActionDialogs(state, onAction)
        MessageActionOverlays(state, onAction)
        state.fullscreenImage?.let { image ->
            FullscreenImageViewer(image, state, onAction)
        }
    }
}

@Composable
@Suppress("LongMethod")
private fun VoiceMemoRecordingBar(
    state: ConversationUiState,
    cancelGesture: Boolean,
    onAction: (ConversationUiAction) -> Unit,
) {
    val recording = state.recordingState as VoiceMemoRecordingState.Recording
    Row(
        Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PulsingRecordDot()
        Text(
            text =
                stringResource(
                    R.string.conversation_recording_timer,
                    recording.durationMs / MILLIS_PER_MINUTE,
                    (recording.durationMs / MILLIS_PER_SECOND) % SECONDS_PER_MINUTE,
                ),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        MiniWaveform(recording.waveform, Modifier.weight(1f))
        if (state.isRecordingLocked) {
            val discardDescription = stringResource(R.string.conversation_discard_recording)
            IconButton(
                onClick = { onAction(ConversationUiAction.CancelVoiceMemoRecording) },
                modifier = Modifier.size(40.dp).semantics { contentDescription = discardDescription },
            ) {
                ConversationIcon(
                    ConversationIcon.Delete,
                    MaterialTheme.colorScheme.error,
                    Modifier.size(22.dp),
                )
            }
            val stopDescription = stringResource(R.string.conversation_send_voice_memo)
            IconButton(
                onClick = { onAction(ConversationUiAction.StopVoiceMemoRecording) },
                modifier =
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .semantics { contentDescription = stopDescription },
            ) {
                ConversationIcon(
                    ConversationIcon.Send,
                    MaterialTheme.colorScheme.onPrimary,
                    Modifier.size(22.dp),
                )
            }
        } else {
            Text(
                text = stringResource(R.string.conversation_slide_to_cancel),
                style = MaterialTheme.typography.labelSmall,
                color =
                    if (cancelGesture) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PulsingRecordDot() {
    val transition = rememberInfiniteTransition(label = "recordDot")
    val alpha by
        transition.animateFloat(
            initialValue = RECORD_DOT_MIN_ALPHA,
            targetValue = 1f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(RECORD_DOT_PULSE_MILLIS),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "recordDotAlpha",
        )
    Box(
        Modifier
            .size(8.dp)
            .alpha(alpha)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.error),
    )
}

@Composable
private fun MiniWaveform(
    samples: List<Int>,
    modifier: Modifier = Modifier,
) {
    val visibleSamples = samples.takeLast(MAX_MINI_WAVEFORM_BARS).ifEmpty { DEFAULT_WAVEFORM }
    Row(
        modifier = modifier.height(28.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        visibleSamples.forEachIndexed { index, sample ->
            Box(
                Modifier
                    .weight(1f)
                    .height((4 + sample.coerceIn(0, WAVEFORM_SCALE) * 0.18f).dp)
                    .clip(CircleShape)
                    .background(
                        MaterialTheme.colorScheme.primary.copy(
                            alpha =
                                WAVEFORM_MIN_ALPHA +
                                    (1f - WAVEFORM_MIN_ALPHA) * index / visibleSamples.size.coerceAtLeast(1),
                        ),
                    ),
            )
        }
    }
}

@Composable
@Suppress("LongMethod")
private fun FullscreenImageViewer(
    attachment: AttachmentPresentation,
    state: ConversationUiState,
    onAction: (ConversationUiAction) -> Unit,
) {
    val message = state.messages.firstOrNull { it.id == attachment.messageId }
    val sender =
        if (message?.direction == MessageDirection.Outbound) {
            stringResource(R.string.conversation_you)
        } else {
            state.contact?.displayName.orEmpty()
        }
    val context = LocalContext.current
    val title =
        stringResource(
            R.string.conversation_image_viewer_title,
            sender,
            formatTime(context, message?.sentAtMillis ?: 0L),
        )
    var zoom by remember(attachment.id) { mutableFloatStateOf(1f) }
    var pan by remember(attachment.id) { mutableStateOf(Offset.Zero) }
    val preview =
        remember(attachment.previewBytes) {
            attachment.previewBytes?.let { bytes ->
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
        }
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(IMAGE_VIEWER_BACKGROUND),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val closeDescription = stringResource(R.string.conversation_close_image_viewer)
                IconButton(
                    onClick = { onAction(ConversationUiAction.CloseImageViewer) },
                    modifier = Modifier.semantics { contentDescription = closeDescription },
                ) {
                    ConversationIcon(ConversationIcon.ArrowBack, Color.White, Modifier.size(24.dp))
                }
                Text(
                    text = title,
                    modifier = Modifier.weight(1f),
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val shareDescription = stringResource(R.string.conversation_share_attachment)
                IconButton(
                    onClick = { onAction(ConversationUiAction.RequestShareAttachment(attachment.blobId)) },
                    modifier = Modifier.semantics { contentDescription = shareDescription },
                ) {
                    ConversationIcon(ConversationIcon.Share, Color.White, Modifier.size(24.dp))
                }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(attachment.id) {
                        detectTransformGestures { _, panChange, zoomChange, _ ->
                            zoom = (zoom * zoomChange).coerceIn(MIN_IMAGE_ZOOM, MAX_IMAGE_ZOOM)
                            pan += panChange
                        }
                    }.pointerInput(attachment.id) {
                        detectTapGestures(
                            onDoubleTap = {
                                zoom = 1f
                                pan = Offset.Zero
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (preview != null) {
                    Image(
                        bitmap = preview,
                        contentDescription = stringResource(R.string.conversation_image_attachment_description),
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = zoom
                                    scaleY = zoom
                                    translationX = pan.x
                                    translationY = pan.y
                                },
                        contentScale = ContentScale.Fit,
                    )
                }
            }
        }
    }
}

@Composable
@Suppress("LongMethod")
private fun ConversationHeader(
    state: ConversationUiState,
    onAction: (ConversationUiAction) -> Unit,
) {
    val contact = state.contact
    val trustState = contact?.trustState
    val avatarStyle = valenceAvatarStyle(contact?.mailboxId?.value)
    Row(
        modifier =
            Modifier
                .fillFillWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .height(64.dp)
                .padding(horizontal = 4.dp)
                .testTag("conversation-header"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeaderIconButton(
            icon = ConversationIcon.ArrowBack,
            description = stringResource(R.string.conversation_back),
            onClick = { onAction(ConversationUiAction.NavigateBack) },
        )
        Row(
            modifier =
                Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Transparent),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ValenceContactEmblem(
                displayName = contact?.displayName,
                avatarStyle = avatarStyle,
                size = 42.dp,
            )
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(
                    text = contact?.displayName.orEmpty(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Box(
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .clickableNoIndication {
                                onAction(ConversationUiAction.OpenSafetyNumber)
                            },
                ) {
                    ConversationTrustPill(trustState, ConversationTrustPillStyle.Header)
                }
            }
        }
        HeaderIconButton(
            icon = ConversationIcon.More,
            description = stringResource(R.string.conversation_more_options),
            onClick = { onAction(ConversationUiAction.ToggleOverflowMenu) },
        )
    }
}

private fun Modifier.fillFillWidth(): Modifier = fillMaxWidth()

@Composable
private fun HeaderIconButton(
    icon: ConversationIcon,
    description: String,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier =
            Modifier
                .size(48.dp)
                .semantics { contentDescription = description },
    ) {
        ConversationIcon(
            icon = icon,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun IdentityChangedBanner(
    displayName: String,
    onAction: (ConversationUiAction) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, end = 12.dp, bottom = 4.dp)
                .testTag("conversation-identity-changed-banner"),
        shape = RoundedCornerShape(20.dp),
        color = scheme.errorContainer,
        contentColor = scheme.onErrorContainer,
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ConversationIcon(
                    icon = ConversationIcon.Warning,
                    tint = scheme.onErrorContainer,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.conversation_identity_changed_title, displayName),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = stringResource(R.string.conversation_identity_changed_body),
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(
                onClick = { onAction(ConversationUiAction.OpenSafetyNumber) },
                modifier = Modifier.padding(top = 10.dp),
            ) {
                Text(stringResource(R.string.conversation_verify_safety_number))
            }
        }
    }
}

@Composable
private fun StaleDeliveryKeyBanner(
    displayName: String,
    onAction: (ConversationUiAction) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        shape = RoundedCornerShape(20.dp),
        color = scheme.secondaryContainer,
        contentColor = scheme.onSecondaryContainer,
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ConversationIcon(
                    icon = ConversationIcon.KeyOff,
                    tint = scheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.conversation_delivery_key_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = stringResource(R.string.conversation_delivery_key_body, displayName),
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(
                onClick = { onAction(ConversationUiAction.OpenAddContact) },
                modifier = Modifier.padding(top = 10.dp),
            ) {
                Text(stringResource(R.string.conversation_update_invite))
            }
        }
    }
}

@Composable
private fun ConversationTimeline(
    state: ConversationUiState,
    onAction: (ConversationUiAction) -> Unit,
    imeVisible: Boolean,
    modifier: Modifier,
) {
    val listState = rememberLazyListState()
    val settledJumpMessageId =
        rememberConversationTimelineJumpState(
            listState = listState,
            state = state,
            imeVisible = imeVisible,
            onAction = onAction,
        )
    val contact = state.contact
    val dayChipBottomPadding = if (contact?.trustState == ContactTrustState.CHANGED) 8.dp else 4.dp
    if (state.shouldShowEmptyConversationIntro() && contact != null) {
        EmptyConversationTimelineIntro(
            modifier,
            dayChipBottomPadding,
            contact.displayName,
            contact.mailboxId.value,
        )
        return
    }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item {
            Box(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = dayChipBottomPadding),
                contentAlignment = Alignment.Center,
            ) {
                EncryptedDayChip()
            }
        }
        items(state.messages, key = { it.id.value }) { message ->
            val isHighlighted =
                state.highlightedMessageId == message.id &&
                    (state.jumpRequestMessageId == null || settledJumpMessageId == message.id)
            MessageBubble(message, state, isHighlighted, onAction)
        }
    }
}

@Composable
private fun rememberConversationTimelineJumpState(
    listState: LazyListState,
    state: ConversationUiState,
    imeVisible: Boolean,
    onAction: (ConversationUiAction) -> Unit,
): MessageId? {
    var isProgrammaticScroll by remember { mutableStateOf(false) }
    var settledJumpMessageId by remember { mutableStateOf<MessageId?>(null) }
    LaunchedEffect(state.messages.size, imeVisible) {
        if (state.messages.isNotEmpty() && state.jumpRequestMessageId == null) {
            isProgrammaticScroll = true
            try {
                listState.animateScrollToItem(state.messages.size)
            } finally {
                isProgrammaticScroll = false
            }
        }
    }
    LaunchedEffect(state.jumpRequestMessageId) {
        val targetId = state.jumpRequestMessageId ?: return@LaunchedEffect
        val targetIndex = state.messages.indexOfFirst { it.id == targetId }
        if (targetIndex >= 0) {
            settledJumpMessageId = null
            isProgrammaticScroll = true
            try {
                listState.animateScrollToCenteredItem(targetIndex + 1)
                settledJumpMessageId = targetId
            } finally {
                isProgrammaticScroll = false
            }
        }
    }
    LaunchedEffect(
        listState.isScrollInProgress,
        state.highlightedMessageId,
        state.jumpRequestMessageId,
        isProgrammaticScroll,
    ) {
        val isUserInitiatedScroll = listState.isScrollInProgress && !isProgrammaticScroll
        val hasDismissibleHighlight =
            state.highlightedMessageId != null && state.jumpRequestMessageId == null
        if (isUserInitiatedScroll && hasDismissibleHighlight) {
            onAction(ConversationUiAction.ClearMessageHighlight)
        }
    }
    return settledJumpMessageId
}

private suspend fun LazyListState.animateScrollToCenteredItem(itemIndex: Int) {
    animateScrollToItem(itemIndex)
    val targetItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == itemIndex } ?: return
    val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
    val targetCenter = targetItem.offset + targetItem.size / 2
    animateScrollBy((targetCenter - viewportCenter).toFloat())
    withFrameNanos { }
}

@Composable
private fun EmptyConversationTimelineIntro(
    modifier: Modifier,
    dayChipBottomPadding: androidx.compose.ui.unit.Dp,
    contactName: String,
    mailboxId: String,
) {
    Column(modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Box(
            Modifier.fillMaxWidth().padding(top = 8.dp, bottom = dayChipBottomPadding + 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            EncryptedDayChip()
        }
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(bottom = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            EmptyConversationIntro(contactName, mailboxId)
        }
    }
}

@Composable
private fun MessageActionOverlays(
    state: ConversationUiState,
    onAction: (ConversationUiAction) -> Unit,
) {
    val clipboard = LocalClipboard.current
    val coroutineScope = rememberCoroutineScope()
    val selectedMessage =
        state.selectedMessageId?.let { selectedId ->
            state.messages.firstOrNull { it.id == selectedId }
        }
    if (state.isMessageActionsVisible && selectedMessage != null) {
        ModalBottomSheet(onDismissRequest = { onAction(ConversationUiAction.DismissMessageActions) }) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                if (selectedMessage.status != MessageStatus.Pending && selectedMessage.status != MessageStatus.Failed) {
                    MessageActionItem(ConversationIcon.Reply, R.string.conversation_message_reply) {
                        onAction(ConversationUiAction.StartReplyFromMenu)
                    }
                }
                MessageActionItem(ConversationIcon.ContentCopy, R.string.conversation_message_copy) {
                    selectedMessage.body?.let { body ->
                        coroutineScope.launch {
                            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(null, body)))
                        }
                    }
                    onAction(ConversationUiAction.CopySelectedMessage)
                }
                MessageActionItem(
                    ConversationIcon.Delete,
                    R.string.conversation_message_delete,
                    MaterialTheme.colorScheme.error,
                ) {
                    onAction(ConversationUiAction.RequestDeleteSelectedMessage)
                }
            }
        }
    }
    if (state.isDeleteMessageConfirmationVisible) {
        AlertDialog(
            onDismissRequest = { onAction(ConversationUiAction.DismissDeleteSelectedMessage) },
            title = { Text(stringResource(R.string.conversation_message_delete_title)) },
            text = { Text(stringResource(R.string.conversation_message_delete_body)) },
            confirmButton = {
                TextButton(onClick = { onAction(ConversationUiAction.ConfirmDeleteSelectedMessage) }) {
                    Text(stringResource(R.string.conversation_message_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { onAction(ConversationUiAction.DismissDeleteSelectedMessage) }) {
                    Text(stringResource(R.string.conversation_cancel))
                }
            },
        )
    }
}

@Composable
private fun MessageActionItem(
    icon: ConversationIcon,
    labelResource: Int,
    color: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ConversationIcon(icon, color, Modifier.size(22.dp))
        Text(stringResource(labelResource), style = MaterialTheme.typography.bodyLarge, color = color)
    }
}

private fun ConversationUiState.shouldShowEmptyConversationIntro(): Boolean =
    messages.isEmpty() &&
        !isLoading &&
        error != ConversationError.LoadFailed

@Composable
private fun EncryptedDayChip() {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ConversationIcon(
                icon = ConversationIcon.Lock,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = stringResource(R.string.conversation_today_encrypted),
                modifier = Modifier.testTag("conversation-day-chip"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EmptyConversationIntro(
    displayName: String,
    contactKey: String,
) {
    val scheme = MaterialTheme.colorScheme
    val avatarStyle = valenceAvatarStyle(contactKey)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        color = scheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ValenceContactEmblem(
                displayName = displayName,
                avatarStyle = avatarStyle,
                size = 68.dp,
            )
            Text(
                text = stringResource(R.string.conversation_empty_title, displayName),
                color = scheme.onSurface,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Surface(
                shape = CircleShape,
                color = scheme.primaryContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ConversationIcon(
                        icon = ConversationIcon.Lock,
                        tint = scheme.onPrimaryContainer,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = stringResource(R.string.conversation_empty_security),
                        color = scheme.onPrimaryContainer,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Text(
                text = stringResource(R.string.conversation_no_messages),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

@Composable
@Suppress("CyclomaticComplexMethod", "LongMethod")
private fun MessageBubble(
    message: Message,
    state: ConversationUiState,
    isHighlighted: Boolean,
    onAction: (ConversationUiAction) -> Unit,
) {
    val context = LocalContext.current
    var drag by remember { mutableFloatStateOf(0f) }
    var resetDragAfterReply by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val displayedDrag by
        animateFloatAsState(
            targetValue = drag,
            animationSpec = spring(stiffness = Spring.StiffnessMedium),
            label = "messageReplySwipeOffset",
        )
    LaunchedEffect(resetDragAfterReply) {
        if (resetDragAfterReply) {
            delay(220L)
            drag = 0f
            resetDragAfterReply = false
        }
    }
    val bubbleColor =
        if (message.direction == MessageDirection.Outbound) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    val contentColor =
        if (message.direction == MessageDirection.Outbound) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    val density = LocalDensity.current
    val replyThreshold = with(density) { 56.dp.toPx() }
    val maxReplyDrag = with(density) { 72.dp.toPx() }
    val replyThresholdReached = drag >= replyThreshold
    val canReply = message.status != MessageStatus.Pending && message.status != MessageStatus.Failed
    val replyIndicatorColor by
        androidx.compose.animation.animateColorAsState(
            targetValue =
                if (replyThresholdReached) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
            animationSpec = tween(180),
            label = "message-reply-indicator-color",
        )
    val replyIconColor by
        androidx.compose.animation.animateColorAsState(
            targetValue =
                if (replyThresholdReached) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.primary
                },
            animationSpec = tween(180),
            label = "message-reply-icon-color",
        )
    val replyProgress = (displayedDrag / replyThreshold).coerceIn(0f, 1f)
    val highlightProgress by
        animateFloatAsState(
            targetValue = if (isHighlighted) 1f else 0f,
            animationSpec = tween(220),
            label = "message-highlight",
        )
    val highlightScale = remember(message.id) { Animatable(1f) }
    LaunchedEffect(isHighlighted) {
        if (isHighlighted) {
            highlightScale.snapTo(1f)
            highlightScale.animateTo(
                targetValue = 1.08f,
                animationSpec = spring(dampingRatio = 0.48f, stiffness = 520f),
            )
            highlightScale.animateTo(
                targetValue = 1.03f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
            )
        } else {
            highlightScale.animateTo(1f, animationSpec = tween(300))
        }
    }
    val highlightedBubbleColor =
        MaterialTheme.colorScheme.primary
            .copy(alpha = highlightProgress * 0.26f)
            .compositeOver(bubbleColor)
    Box(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Surface(
            modifier =
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 4.dp)
                    .size(32.dp)
                    .graphicsLayer {
                        alpha = replyProgress
                        scaleX = 0.4f + 0.6f * replyProgress
                        scaleY = 0.4f + 0.6f * replyProgress
                    }.testTag("conversation-reply-swipe-indicator"),
            shape = CircleShape,
            color = replyIndicatorColor,
        ) {
            Box(contentAlignment = Alignment.Center) {
                ConversationIcon(
                    ConversationIcon.Reply,
                    replyIconColor,
                    Modifier.size(18.dp),
                )
            }
        }
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = {},
                        onLongClick = {
                            onAction(ConversationUiAction.ShowMessageActions(message.id))
                        },
                    ).pointerInput(message.id, canReply, replyThreshold, maxReplyDrag) {
                        detectHorizontalDragGestures(
                            onDragStart = {
                                resetDragAfterReply = false
                                drag = 0f
                            },
                            onDragEnd = {
                                if (canReply && drag >= replyThreshold) {
                                    onAction(ConversationUiAction.StartReply(message.id))
                                    resetDragAfterReply = true
                                } else {
                                    drag = 0f
                                }
                            },
                            onDragCancel = {
                                resetDragAfterReply = false
                                drag = 0f
                            },
                            onHorizontalDrag = { _, delta ->
                                if (canReply) {
                                    drag = (drag + delta).coerceIn(0f, maxReplyDrag)
                                }
                            },
                        )
                    },
            horizontalArrangement =
                if (message.direction == MessageDirection.Outbound) Arrangement.End else Arrangement.Start,
        ) {
            Column(
                modifier =
                    Modifier
                        .widthIn(max = 300.dp)
                        .graphicsLayer { translationX = displayedDrag }
                        .testTag("conversation-message-bubble"),
                horizontalAlignment = Alignment.End,
            ) {
                Surface(
                    modifier =
                        Modifier
                            .graphicsLayer {
                                scaleX = highlightScale.value
                                scaleY = highlightScale.value
                            }.border(
                                width =
                                    if (message.status == MessageStatus.Failed) {
                                        2.dp
                                    } else {
                                        2.dp * highlightProgress
                                    },
                                color =
                                    if (message.status == MessageStatus.Failed) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary.copy(alpha = highlightProgress)
                                    },
                                shape = RoundedCornerShape(20.dp),
                            ).then(
                                if (isHighlighted) {
                                    Modifier.testTag("conversation-highlighted-message")
                                } else {
                                    Modifier
                                },
                            ),
                    shape = RoundedCornerShape(20.dp),
                    color = highlightedBubbleColor,
                    contentColor = contentColor,
                ) {
                    Column(Modifier.padding(start = 14.dp, top = 9.dp, end = 14.dp, bottom = 4.dp)) {
                        val reply = state.messages.firstOrNull { it.id == message.replyToId }
                        if (reply != null) {
                            QuotedReply(reply, state.contact?.displayName.orEmpty(), onAction)
                        } else if (message.replyToId != null) {
                            DeletedQuotedReply(onAction)
                        }
                        if (message.kind == MessageKind.Attachment) {
                            AttachmentCard(message, state, contentColor, onAction)
                        } else {
                            Text(
                                text = message.body.orEmpty(),
                                style = MaterialTheme.typography.bodyLarge,
                                fontSize = 15.sp,
                                lineHeight = 21.sp,
                            )
                        }
                        Row(
                            modifier = Modifier.align(Alignment.End),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = formatTime(context, message.sentAtMillis),
                                fontSize = 11.sp,
                                lineHeight = 13.sp,
                                color = contentColor.copy(alpha = 0.75f),
                            )
                            if (message.direction == MessageDirection.Outbound) {
                                StatusIcon(message.status)
                            }
                        }
                    }
                }
                if (message.status == MessageStatus.Failed) {
                    val failedLabel = stringResource(R.string.conversation_status_failed)
                    val retryLabel = stringResource(R.string.conversation_retry_message)
                    val retryDescription =
                        stringResource(
                            R.string.conversation_failed_retry,
                            failedLabel,
                            retryLabel,
                        )
                    Row(
                        modifier =
                            Modifier
                                .padding(top = 4.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickableNoIndication {
                                    onAction(ConversationUiAction.RetryMessage(message.id))
                                }.semantics { contentDescription = retryDescription }
                                .testTag("failed-message-retry-${message.id.value}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ConversationIcon(
                            icon = ConversationIcon.Refresh,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = retryDescription,
                            fontSize = 12.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuotedReply(
    reply: Message,
    contactDisplayName: String,
    onAction: (ConversationUiAction) -> Unit,
) {
    val quoteShape =
        RoundedCornerShape(
            topStart = 10.dp,
            topEnd = 12.dp,
            bottomEnd = 12.dp,
            bottomStart = 10.dp,
        )
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.07f),
        shape = quoteShape,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp)
                .clip(quoteShape)
                .clickable { onAction(ConversationUiAction.JumpToReply(reply.id)) }
                .testTag("conversation-reply-quote"),
    ) {
        Row(
            modifier = Modifier.padding(vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .width(3.dp)
                    .height(38.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.primary),
            )
            Column(Modifier.weight(1f).padding(end = 9.dp)) {
                Text(
                    text =
                        if (reply.direction == MessageDirection.Outbound) {
                            stringResource(R.string.conversation_you)
                        } else {
                            stringResource(R.string.conversation_bond_contact, contactDisplayName)
                        },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = reply.body.orEmpty(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 13.sp,
                )
            }
        }
    }
}

@Composable
private fun DeletedQuotedReply(onAction: (ConversationUiAction) -> Unit) {
    val quoteShape =
        RoundedCornerShape(
            topStart = 10.dp,
            topEnd = 12.dp,
            bottomEnd = 12.dp,
            bottomStart = 10.dp,
        )
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.07f),
        shape = quoteShape,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp)
                .clip(quoteShape)
                .clickable { onAction(ConversationUiAction.JumpToReply(MessageId("deleted-original"))) },
    ) {
        Text(
            stringResource(R.string.conversation_original_deleted),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            style = MaterialTheme.typography.bodySmall,
            fontStyle = FontStyle.Italic,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun AttachmentCard(
    message: Message,
    state: ConversationUiState,
    contentColor: Color,
    onAction: (ConversationUiAction) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        message.attachments.forEach { reference ->
            val attachment = state.attachments.firstOrNull { it.blobId == reference.blobId }
            when {
                reference.contentType.startsWith(IMAGE_CONTENT_TYPE) -> {
                    if (attachment?.previewBytes != null) {
                        ImageAttachmentBubble(attachment, message.body, onAction)
                    } else {
                        FileAttachmentBubble(attachment, reference, contentColor, onAction)
                    }
                }

                reference.contentType.startsWith(AUDIO_CONTENT_TYPE) -> {
                    if (attachment != null) {
                        VoiceMemoBubble(attachment, state.playerState, contentColor, onAction)
                    } else {
                        FileAttachmentBubble(null, reference, contentColor, onAction)
                    }
                }

                else -> {
                    FileAttachmentBubble(attachment, reference, contentColor, onAction)
                }
            }
        }
    }
}

@Composable
private fun ImageAttachmentBubble(
    attachment: AttachmentPresentation,
    caption: String?,
    onAction: (ConversationUiAction) -> Unit,
) {
    val preview =
        remember(attachment.previewBytes) {
            attachment.previewBytes?.let { bytes ->
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
        }
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(IMAGE_BUBBLE_HEIGHT.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickableNoIndication {
                    onAction(ConversationUiAction.OpenImageViewer(attachment.blobId))
                },
        ) {
            if (preview != null) {
                Image(
                    bitmap = preview,
                    contentDescription = stringResource(R.string.conversation_image_attachment_description),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            Surface(
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                color = Color.Black.copy(alpha = IMAGE_CHIP_ALPHA),
                shape = RoundedCornerShape(50),
            ) {
                Row(
                    Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    ConversationIcon(ConversationIcon.Lock, Color.White, Modifier.size(14.dp))
                    Text(
                        text =
                            stringResource(
                                R.string.conversation_image_attachment_size,
                                attachmentSize(attachment.sizeBytes),
                            ),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
        caption?.takeIf(String::isNotBlank)?.let {
            Text(
                text = it,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
@Suppress("LongMethod")
private fun FileAttachmentBubble(
    attachment: AttachmentPresentation?,
    reference: com.lnight.valence.core.model.AttachmentReference,
    contentColor: Color,
    onAction: (ConversationUiAction) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isAvailable = attachment?.localPath != null
    val state = attachment?.state
    val title = attachment?.fileName ?: reference.fileName ?: stringResource(R.string.conversation_unknown_file_type)
    val subtype =
        reference.contentType
            .substringAfter('/', "")
            .substringBefore(';')
            .uppercase()
            .ifBlank { stringResource(R.string.conversation_unknown_file_type) }
    val subtitle =
        stringResource(
            R.string.conversation_file_subtitle,
            attachmentSize(reference.sizeBytes),
            subtype,
        )
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickableNoIndication {
                    if (isAvailable) onAction(ConversationUiAction.RequestOpenAttachment(reference.blobId))
                }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            modifier = Modifier.size(44.dp),
            shape = RoundedCornerShape(14.dp),
            color = scheme.surfaceContainerHighest,
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ConversationIcon(ConversationIcon.File, contentColor, Modifier.size(22.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text =
                    when (state) {
                        AttachmentState.PENDING_DOWNLOAD -> stringResource(R.string.conversation_attachment_downloading)
                        AttachmentState.FAILED -> stringResource(R.string.conversation_attachment_failed_state)
                        else -> subtitle
                    },
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (state == AttachmentState.PENDING_DOWNLOAD) {
            androidx.compose.material3.CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
                color = scheme.primary,
            )
        } else if (isAvailable) {
            ConversationIcon(ConversationIcon.OpenInNew, scheme.onSurfaceVariant, Modifier.size(20.dp))
        }
    }
}

@Composable
@Suppress("CyclomaticComplexMethod", "LongMethod")
private fun VoiceMemoBubble(
    attachment: AttachmentPresentation,
    playerState: com.lnight.valence.core.model.VoiceMemoPlayerState,
    contentColor: Color,
    onAction: (ConversationUiAction) -> Unit,
) {
    val path = attachment.localPath
    val active = path != null && playerState.filePath == path
    val isPlaying = active && playerState.isPlaying
    val progress =
        if (active && playerState.durationMs > 0) {
            playerState.currentPositionMs.toFloat() / playerState.durationMs
        } else {
            0f
        }
    val playDescription =
        stringResource(if (isPlaying) R.string.conversation_pause_voice_memo else R.string.conversation_play_voice_memo)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(
            onClick = {
                if (path != null) {
                    onAction(
                        if (isPlaying) {
                            ConversationUiAction.PauseVoiceMemo
                        } else {
                            ConversationUiAction.PlayVoiceMemo(
                                path,
                            )
                        },
                    )
                }
            },
            enabled = path != null,
            modifier = Modifier.size(44.dp).semantics { contentDescription = playDescription },
        ) {
            ConversationIcon(
                if (isPlaying) ConversationIcon.Pause else ConversationIcon.Play,
                contentColor,
                Modifier.size(25.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            VoiceMemoWaveform(
                samples = attachment.waveform.orEmpty(),
                progress = progress,
                enabled = active,
                onSeek = { fraction ->
                    val duration = if (active) playerState.durationMs else attachment.durationMs?.toInt() ?: 0
                    onAction(ConversationUiAction.SeekVoiceMemo((duration * fraction).toInt()))
                },
            )
            Text(
                text =
                    stringResource(
                        R.string.conversation_voice_memo_position,
                        formatMediaDuration(if (active) playerState.currentPositionMs.toLong() else 0L),
                        formatMediaDuration(
                            if (active) playerState.durationMs.toLong() else attachment.durationMs ?: 0L,
                        ),
                    ),
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.72f),
            )
        }
        val speed = if (active) playerState.playbackSpeed else DEFAULT_PLAYBACK_SPEED
        val speedLabel = stringResource(playbackSpeedResource(speed))
        val speedDescription = stringResource(R.string.conversation_voice_memo_speed, speedLabel)
        TextButton(
            onClick = { if (active) onAction(ConversationUiAction.CycleVoiceMemoSpeed) },
            enabled = active,
            modifier = Modifier.semantics { contentDescription = speedDescription },
        ) {
            Text(speedLabel, color = contentColor)
        }
    }
}

@Composable
private fun VoiceMemoWaveform(
    samples: List<Int>,
    progress: Float,
    enabled: Boolean,
    onSeek: (Float) -> Unit,
) {
    val visible = samples.take(MAX_VOICE_WAVEFORM_BARS).ifEmpty { DEFAULT_WAVEFORM }
    Box(
        Modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(enabled, visible) {
                detectTapGestures { point ->
                    if (enabled && size.width > 0) onSeek((point.x / size.width).coerceIn(0f, 1f))
                }
            }.pointerInput(enabled, visible) {
                detectDragGestures(
                    onDragStart = { point ->
                        if (enabled && size.width > 0) onSeek((point.x / size.width).coerceIn(0f, 1f))
                    },
                    onDrag = { change, _ ->
                        if (enabled && size.width > 0) onSeek((change.position.x / size.width).coerceIn(0f, 1f))
                    },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            visible.forEachIndexed { index, sample ->
                Box(
                    Modifier
                        .width(WAVEFORM_BAR_WIDTH.dp)
                        .height((4 + sample.coerceIn(0, WAVEFORM_SCALE) * WAVEFORM_BAR_HEIGHT_FACTOR).dp)
                        .clip(CircleShape)
                        .background(
                            if (index.toFloat() / visible.size <= progress) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        ),
                )
            }
        }
    }
}

@Composable
private fun attachmentSize(sizeBytes: Long): String =
    if (sizeBytes >= BYTES_PER_MEGABYTE) {
        stringResource(R.string.conversation_size_megabytes, sizeBytes / BYTES_PER_MEGABYTE_FLOAT)
    } else {
        stringResource(R.string.conversation_size_kilobytes, sizeBytes / BYTES_PER_KILOBYTE_FLOAT)
    }

@Composable
private fun playbackSpeedResource(speed: Float): Int =
    when (speed) {
        1.5f -> R.string.conversation_voice_memo_speed_one_and_half
        2.0f -> R.string.conversation_voice_memo_speed_two
        else -> R.string.conversation_voice_memo_speed_one
    }

@Composable
private fun formatMediaDuration(durationMillis: Long): String {
    val seconds = durationMillis.coerceAtLeast(0L) / MILLIS_PER_SECOND
    return stringResource(
        R.string.conversation_media_duration,
        seconds / SECONDS_PER_MINUTE,
        seconds % SECONDS_PER_MINUTE,
    )
}

@Composable
private fun StatusIcon(status: MessageStatus) {
    val icon =
        when (status) {
            MessageStatus.Pending -> ConversationIcon.Schedule

            MessageStatus.Sent -> ConversationIcon.Done

            MessageStatus.Failed -> ConversationIcon.Error

            MessageStatus.Delivered,
            MessageStatus.Read,
            -> ConversationIcon.DoneAll
        }
    val description =
        when (status) {
            MessageStatus.Pending -> stringResource(R.string.conversation_icon_pending)
            MessageStatus.Sent -> stringResource(R.string.conversation_icon_sent)
            MessageStatus.Delivered -> stringResource(R.string.conversation_icon_delivered)
            MessageStatus.Read -> stringResource(R.string.conversation_icon_read)
            MessageStatus.Failed -> stringResource(R.string.conversation_icon_failed)
        }
    val tint =
        when (status) {
            MessageStatus.Delivered, MessageStatus.Read -> MaterialTheme.colorScheme.primary
            MessageStatus.Failed -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
        }
    ConversationIcon(
        icon = icon,
        tint = tint,
        modifier =
            Modifier
                .size(15.dp)
                .semantics { contentDescription = description },
    )
}

@Composable
@Suppress("CyclomaticComplexMethod", "LongMethod")
private fun Composer(
    state: ConversationUiState,
    onAction: (ConversationUiAction) -> Unit,
) {
    val textState = rememberTextFieldState(state.composerText)
    LaunchedEffect(state.composerText) {
        if (textState.text.toString() != state.composerText) {
            textState.edit { replace(0, length, state.composerText) }
        }
    }
    LaunchedEffect(textState.text) {
        val value = textState.text.toString()
        if (value != state.composerText) onAction(ConversationUiAction.UpdateComposerText(value))
    }
    val composerDescription = stringResource(R.string.conversation_compose_message)
    val replyBarEnterOffsetPx = with(LocalDensity.current) { 24.dp.roundToPx() }
    var cancelGesture by remember { mutableStateOf(false) }
    val hapticFeedback = LocalHapticFeedback.current
    val gestureThreshold = with(LocalDensity.current) { RECORDING_GESTURE_THRESHOLD.dp.toPx() }
    Column(
        Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        AnimatedVisibility(
            visible = state.replyTo != null,
            enter =
                slideInVertically(
                    animationSpec = spring(dampingRatio = 0.55f, stiffness = 520f),
                ) { replyBarEnterOffsetPx } +
                    scaleIn(
                        initialScale = 0.95f,
                        animationSpec = spring(dampingRatio = 0.55f, stiffness = 520f),
                    ) +
                    fadeIn(tween(120)),
            exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(200)),
        ) {
            state.replyTo?.let { reply ->
                Surface(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp)
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable {
                                onAction(ConversationUiAction.JumpToReply(reply.id))
                            },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    val replyAccentColor = MaterialTheme.colorScheme.primary
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .drawBehind {
                                val borderWidth = 4.dp.toPx()
                                val cornerRadius = 20.dp.toPx().coerceAtMost(size.height / 2f)
                                val innerRadiusX = (cornerRadius - borderWidth).coerceAtLeast(0f)
                                val curveControlFactor = 0.5523f
                                val outerCurveControl = cornerRadius * curveControlFactor
                                val innerCurveControlX = innerRadiusX * curveControlFactor
                                val innerCurveControlY = cornerRadius * curveControlFactor
                                val accentPath =
                                    Path().apply {
                                        moveTo(cornerRadius, 0f)
                                        cubicTo(
                                            cornerRadius - outerCurveControl,
                                            0f,
                                            0f,
                                            outerCurveControl,
                                            0f,
                                            cornerRadius,
                                        )
                                        lineTo(0f, size.height - cornerRadius)
                                        cubicTo(
                                            0f,
                                            size.height - cornerRadius + outerCurveControl,
                                            cornerRadius - outerCurveControl,
                                            size.height,
                                            cornerRadius,
                                            size.height,
                                        )
                                        cubicTo(
                                            cornerRadius - innerCurveControlX,
                                            size.height,
                                            borderWidth,
                                            size.height - cornerRadius + innerCurveControlY,
                                            borderWidth,
                                            size.height - cornerRadius,
                                        )
                                        lineTo(borderWidth, cornerRadius)
                                        cubicTo(
                                            borderWidth,
                                            cornerRadius - innerCurveControlY,
                                            cornerRadius - innerCurveControlX,
                                            0f,
                                            cornerRadius,
                                            0f,
                                        )
                                        close()
                                    }
                                drawPath(accentPath, replyAccentColor)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 18.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text =
                                        stringResource(
                                            R.string.conversation_reply_to_contact,
                                            if (reply.direction == MessageDirection.Outbound) {
                                                stringResource(R.string.conversation_you)
                                            } else {
                                                state.contact?.displayName.orEmpty()
                                            },
                                        ),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                )
                                Text(
                                    text = reply.body.orEmpty(),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                    lineHeight = 16.sp,
                                )
                            }
                            val cancelReplyDescription =
                                stringResource(R.string.conversation_cancel_reply)
                            Box(
                                Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .clickable(
                                        onClick = { onAction(ConversationUiAction.ClearReply) },
                                        role = Role.Button,
                                    ).semantics {
                                        contentDescription = cancelReplyDescription
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                ConversationIcon(
                                    ConversationIcon.Close,
                                    MaterialTheme.colorScheme.onSurface,
                                    Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        Surface(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .testTag("conversation-composer"),
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            if (state.recordingState is VoiceMemoRecordingState.Recording) {
                VoiceMemoRecordingBar(state, cancelGesture, onAction)
            } else {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val addAttachmentDescription = stringResource(R.string.conversation_add_attachment)
                    IconButton(
                        onClick = { onAction(ConversationUiAction.ToggleAttachmentSheet) },
                        modifier =
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .semantics { contentDescription = addAttachmentDescription },
                    ) {
                        ConversationIcon(
                            icon = ConversationIcon.Add,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    BasicTextField(
                        state = textState,
                        modifier =
                            Modifier
                                .weight(1f)
                                .padding(start = 12.dp, end = 4.dp)
                                .semantics { contentDescription = composerDescription },
                        enabled = !state.isMessagingPaused,
                        textStyle =
                            androidx.compose.ui.text.TextStyle(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 16.sp,
                            ),
                        decorator = { innerTextField ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (textState.text.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.conversation_encrypted_message),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 16.sp,
                                    )
                                }
                                innerTextField()
                            }
                        },
                    )
                    if (state.composerText.isBlank()) {
                        val microphoneDescription = stringResource(R.string.conversation_record_voice_memo)
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .pointerInput(state.isRecordingLocked) {
                                    var totalX = 0f
                                    var totalY = 0f
                                    var locked = state.isRecordingLocked
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            totalX = 0f
                                            totalY = 0f
                                            cancelGesture = false
                                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onAction(ConversationUiAction.RequestVoiceMemoPermission)
                                        },
                                        onDragEnd = {
                                            if (!locked) {
                                                if (cancelGesture) {
                                                    onAction(ConversationUiAction.CancelVoiceMemoRecording)
                                                } else {
                                                    onAction(ConversationUiAction.StopVoiceMemoRecording)
                                                }
                                            }
                                            cancelGesture = false
                                        },
                                        onDragCancel = {
                                            if (!locked) onAction(ConversationUiAction.CancelVoiceMemoRecording)
                                            cancelGesture = false
                                        },
                                        onDrag = { change, dragAmount ->
                                            totalX += dragAmount.x
                                            totalY += dragAmount.y
                                            if (!locked && totalY <= -gestureThreshold) {
                                                locked = true
                                                onAction(ConversationUiAction.LockVoiceMemoRecording)
                                                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                            } else if (!locked && totalX <= -gestureThreshold && !cancelGesture) {
                                                cancelGesture = true
                                                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                            } else if (totalX > -gestureThreshold) {
                                                cancelGesture = false
                                            }
                                            change.consume()
                                        },
                                    )
                                }.semantics { contentDescription = microphoneDescription },
                            contentAlignment = Alignment.Center,
                        ) {
                            ConversationIcon(
                                icon = ConversationIcon.Mic,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    } else {
                        val sendDescription = stringResource(R.string.conversation_send)
                        IconButton(
                            onClick = { onAction(ConversationUiAction.SendMessage) },
                            modifier =
                                Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .semantics { contentDescription = sendDescription },
                        ) {
                            ConversationIcon(
                                icon = ConversationIcon.Send,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverflowMenuItem(
    icon: ConversationIcon,
    label: String,
    color: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickableNoIndication(onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ConversationIcon(icon, color, Modifier.size(20.dp))
        Text(label, color = color)
    }
}

@Composable
private fun BlockedConversationBar(
    displayName: String,
    onAction: (ConversationUiAction) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 10.dp, vertical = 6.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.conversation_blocked_bar, displayName),
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = { onAction(ConversationUiAction.Unblock) }) {
                Text(stringResource(R.string.conversation_menu_unblock))
            }
        }
    }
}

@Composable
@Suppress("LongMethod")
private fun ConversationActionDialogs(
    state: ConversationUiState,
    onAction: (ConversationUiAction) -> Unit,
) {
    val displayName = state.contact?.displayName.orEmpty()
    if (state.isBlockConfirmationVisible) {
        AlertDialog(
            onDismissRequest = { onAction(ConversationUiAction.DismissBlockConfirmation) },
            title = { Text(stringResource(R.string.conversation_block_title, displayName)) },
            text = { Text(stringResource(R.string.conversation_block_body)) },
            confirmButton = {
                TextButton(onClick = { onAction(ConversationUiAction.ConfirmBlock) }) {
                    Text(stringResource(R.string.conversation_block_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { onAction(ConversationUiAction.DismissBlockConfirmation) }) {
                    Text(stringResource(R.string.conversation_cancel))
                }
            },
        )
    }
    if (state.isDeleteConfirmationVisible) {
        AlertDialog(
            onDismissRequest = { onAction(ConversationUiAction.DismissDeleteConfirmation) },
            title = { Text(stringResource(R.string.conversation_delete_title, displayName)) },
            text = {
                Column {
                    Text(stringResource(R.string.conversation_delete_body))
                    Row(
                        modifier =
                            Modifier.fillMaxWidth().clickable {
                                onAction(
                                    ConversationUiAction.SetRemoveContactOnDelete(!state.removeContactOnDelete),
                                )
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = state.removeContactOnDelete,
                            onCheckedChange = {
                                onAction(ConversationUiAction.SetRemoveContactOnDelete(it))
                            },
                        )
                        Text(stringResource(R.string.conversation_delete_remove_contact))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { onAction(ConversationUiAction.ConfirmDelete) }) {
                    Text(stringResource(R.string.conversation_menu_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { onAction(ConversationUiAction.DismissDeleteConfirmation) }) {
                    Text(stringResource(R.string.conversation_cancel))
                }
            },
        )
    }
    if (state.isRenameDialogVisible) {
        val isInspectionMode = LocalInspectionMode.current
        val nameField: @Composable () -> Unit = {
            OutlinedTextField(
                value = state.renameDisplayName,
                onValueChange = { onAction(ConversationUiAction.UpdateRenameDisplayName(it)) },
                modifier = Modifier.focusProperties { canFocus = !isInspectionMode },
                label = { Text(stringResource(R.string.conversation_rename_name_label)) },
                singleLine = true,
                readOnly = isInspectionMode,
            )
        }
        val actions: @Composable RowScope.() -> Unit = {
            TextButton(onClick = { onAction(ConversationUiAction.DismissRename) }) {
                Text(stringResource(R.string.conversation_cancel))
            }
            TextButton(
                onClick = { onAction(ConversationUiAction.ConfirmRename) },
                enabled = state.renameDisplayName.isNotBlank(),
            ) {
                Text(stringResource(R.string.conversation_rename_save))
            }
        }
        if (isInspectionMode) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)))
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp).widthIn(max = 560.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                    tonalElevation = 6.dp,
                ) {
                    Column(Modifier.padding(24.dp)) {
                        Text(
                            text = stringResource(R.string.conversation_rename_title),
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Box(Modifier.padding(top = 16.dp)) { nameField() }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                            horizontalArrangement = Arrangement.End,
                            content = actions,
                        )
                    }
                }
            }
        } else {
            AlertDialog(
                onDismissRequest = { onAction(ConversationUiAction.DismissRename) },
                title = { Text(stringResource(R.string.conversation_rename_title)) },
                text = { nameField() },
                confirmButton = {
                    TextButton(
                        onClick = { onAction(ConversationUiAction.ConfirmRename) },
                        enabled = state.renameDisplayName.isNotBlank(),
                    ) {
                        Text(stringResource(R.string.conversation_rename_save))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { onAction(ConversationUiAction.DismissRename) }) {
                        Text(stringResource(R.string.conversation_cancel))
                    }
                },
            )
        }
    }
}

@Composable
private fun AttachmentSheet(
    onAction: (ConversationUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth().navigationBarsPadding(),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )
            Text(
                text = stringResource(R.string.conversation_attachment_sheet_title),
                modifier = Modifier.padding(top = 18.dp, bottom = 16.dp),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AttachmentTile(
                    ConversationIcon.Gallery,
                    R.string.conversation_gallery,
                    AttachmentPickerOption.Gallery,
                    onAction,
                )
                AttachmentTile(
                    ConversationIcon.Camera,
                    R.string.conversation_camera,
                    AttachmentPickerOption.Camera,
                    onAction,
                )
                AttachmentTile(
                    ConversationIcon.File,
                    R.string.conversation_file,
                    AttachmentPickerOption.File,
                    onAction,
                )
            }
            Text(
                text = stringResource(R.string.conversation_attachment_note),
                modifier = Modifier.padding(top = 16.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RowScope.AttachmentTile(
    icon: ConversationIcon,
    labelResource: Int,
    option: AttachmentPickerOption,
    onAction: (ConversationUiAction) -> Unit,
) {
    Column(
        modifier =
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickableNoIndication {
                    onAction(ConversationUiAction.AttachmentOptionSelected(option))
                }.padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            modifier = Modifier.size(52.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ConversationIcon(icon, MaterialTheme.colorScheme.onPrimaryContainer, Modifier.size(24.dp))
            }
        }
        Text(
            text = stringResource(labelResource),
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun formatTime(
    context: android.content.Context,
    sentAtMillis: Long,
): String =
    android.text.format.DateFormat
        .getTimeFormat(context)
        .format(Date(sentAtMillis))

private fun Modifier.clickableNoIndication(onClick: () -> Unit): Modifier =
    clickable(
        interactionSource = MutableInteractionSource(),
        indication = null,
        onClick = onClick,
    )

private const val RECORDING_GESTURE_THRESHOLD = 72
private const val RECORD_DOT_MIN_ALPHA = 0.45f
private const val RECORD_DOT_PULSE_MILLIS = 600
private const val MAX_MINI_WAVEFORM_BARS = 10
private const val MAX_VOICE_WAVEFORM_BARS = 60
private const val IMAGE_CONTENT_TYPE = "image/"
private const val AUDIO_CONTENT_TYPE = "audio/"
private const val WAVEFORM_SCALE = 100
private const val WAVEFORM_MIN_ALPHA = 0.45f
private const val WAVEFORM_BAR_WIDTH = 2
private const val WAVEFORM_BAR_HEIGHT_FACTOR = 0.18f
private const val IMAGE_BUBBLE_HEIGHT = 200
private const val IMAGE_CHIP_ALPHA = 0.55f
private const val IMAGE_VIEWER_BACKGROUND = 0xFF0B0B14L
private const val MIN_IMAGE_ZOOM = 1f
private const val MAX_IMAGE_ZOOM = 5f
private const val MILLIS_PER_SECOND = 1000L
private const val MILLIS_PER_MINUTE = 60_000L
private const val SECONDS_PER_MINUTE = 60L
private const val BYTES_PER_MEGABYTE = 1_048_576L
private const val BYTES_PER_KILOBYTE_FLOAT = 1024f
private const val BYTES_PER_MEGABYTE_FLOAT = 1_048_576f
private const val DEFAULT_PLAYBACK_SPEED = 1.0f
private val DEFAULT_WAVEFORM = listOf(20, 45, 70, 38, 55, 80, 42, 24)
