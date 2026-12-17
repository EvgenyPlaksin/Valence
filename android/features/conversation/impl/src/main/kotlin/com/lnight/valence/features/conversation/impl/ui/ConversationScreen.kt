@file:Suppress("MagicNumber")
@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.lnight.valence.features.conversation.impl.ui

import android.content.ClipData
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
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
import androidx.compose.ui.semantics.onClick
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Date
import kotlin.math.abs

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
    VoiceMemoAutoAdvanceEffect(state, onAction)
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
        AnimatedVisibility(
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
    recording: VoiceMemoRecordingState.Recording,
    isLocked: Boolean,
    cancelGesture: Boolean,
    dragX: Float,
    onAction: (ConversationUiAction) -> Unit,
) {
    val cancelProgress = (-dragX / RECORDING_CANCEL_DISTANCE_DP).coerceIn(0f, 1f)
    val cancelOffset by
        animateDpAsState(
            targetValue = (dragX * RECORDING_CANCEL_FACTOR).dp,
            animationSpec = tween(RECORDING_DRAG_MILLIS),
            label = "recordCancelOffset",
        )
    val cancelAlpha by
        animateFloatAsState(
            targetValue = 1f - cancelProgress * RECORDING_CANCEL_FADE_FACTOR,
            animationSpec = tween(RECORDING_DRAG_MILLIS),
            label = "recordCancelAlpha",
        )
    Row(
        Modifier
            .fillMaxSize()
            .padding(start = if (isLocked) 6.dp else 16.dp, end = 62.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AnimatedVisibility(
            visible = isLocked,
            enter = fadeIn(tween(100)) + scaleIn(spring(dampingRatio = 0.42f, stiffness = 520f)),
            exit = fadeOut(tween(100)) + scaleOut(spring(dampingRatio = 0.58f, stiffness = 520f)),
        ) {
            RecordingDiscardButton(onClick = { onAction(ConversationUiAction.CancelVoiceMemoRecording) })
        }
        PulsingRecordDot()
        Text(
            text =
                stringResource(
                    R.string.conversation_recording_timer,
                    recording.durationMs / MILLIS_PER_MINUTE,
                    (recording.durationMs / MILLIS_PER_SECOND) % SECONDS_PER_MINUTE,
                ),
            modifier = Modifier.widthIn(min = RECORDING_TIMER_MIN_WIDTH.dp),
            fontSize = RECORDING_TIMER_TEXT_SIZE.sp,
            fontWeight = FontWeight(RECORDING_TIMER_TEXT_WEIGHT),
            color = MaterialTheme.colorScheme.onSurface,
        )
        MiniWaveform(recording.waveform, Modifier.weight(1f))
        if (!isLocked) {
            val transition = rememberInfiniteTransition(label = "recordCancelNudge")
            val nudgeProgress by
                transition.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec =
                        infiniteRepeatable(
                            animation = tween(RECORD_CANCEL_NUDGE_MILLIS),
                            repeatMode = RepeatMode.Reverse,
                        ),
                    label = "recordCancelOffset",
                )
            Row(
                modifier = Modifier.offset(x = cancelOffset).alpha(cancelAlpha),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ConversationIcon(
                    ConversationIcon.ArrowBack,
                    MaterialTheme.colorScheme.onSurfaceVariant,
                    Modifier
                        .size(18.dp)
                        .offset(x = (-RECORD_CANCEL_NUDGE_DP * nudgeProgress).dp)
                        .alpha(1f - nudgeProgress * RECORD_CANCEL_NUDGE_ALPHA),
                )
                Text(
                    text = stringResource(R.string.conversation_slide_to_cancel),
                    fontSize = RECORDING_CANCEL_TEXT_SIZE.sp,
                    color =
                        if (cancelGesture || cancelProgress > RECORDING_CANCEL_ERROR_PROGRESS) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun RecordingDiscardButton(onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by
        animateFloatAsState(
            targetValue = if (pressed) RECORDING_DISCARD_PRESSED_SCALE else 1f,
            animationSpec = spring(dampingRatio = 0.48f, stiffness = 520f),
            label = "recordDiscardScale",
        )
    val description = stringResource(R.string.conversation_discard_recording)
    Box(
        Modifier
            .size(40.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }.clip(CircleShape)
            .background(MaterialTheme.colorScheme.errorContainer)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        ConversationIcon(
            ConversationIcon.Delete,
            MaterialTheme.colorScheme.onErrorContainer,
            Modifier.size(20.dp),
        )
    }
}

@Composable
private fun PulsingRecordDot() {
    val transition = rememberInfiniteTransition(label = "recordDot")
    val alpha by
        transition.animateFloat(
            initialValue = 1f,
            targetValue = RECORD_DOT_MIN_ALPHA,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(RECORD_DOT_PULSE_MILLIS / 2),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "recordDotAlpha",
        )
    val scale by
        transition.animateFloat(
            initialValue = 1f,
            targetValue = RECORD_DOT_MIN_SCALE,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(RECORD_DOT_PULSE_MILLIS / 2),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "recordDotScale",
        )
    Box(
        Modifier
            .size(8.dp)
            .graphicsLayer {
                this.alpha = alpha
                scaleX = scale
                scaleY = scale
            }.clip(CircleShape)
            .background(MaterialTheme.colorScheme.error),
    )
}

@Composable
private fun MiniWaveform(
    samples: List<Int>,
    modifier: Modifier = Modifier,
) {
    val liveLevel = (samples.lastOrNull() ?: RECORDING_WAVEFORM_IDLE_LEVEL).coerceIn(0, WAVEFORM_SCALE) / 100f
    Box(
        modifier = modifier.height(RECORDING_WAVEFORM_HEIGHT.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(RECORDING_WAVEFORM_GAP.dp)) {
            repeat(MAX_MINI_WAVEFORM_BARS) { index ->
                val center = 1f - abs(index - (MAX_MINI_WAVEFORM_BARS - 1) / 2f) / MAX_MINI_WAVEFORM_BARS
                val variation = ((index * 7 + samples.size * 3) % 10) / 10f
                val targetScale =
                    (
                        liveLevel * (RECORDING_WAVEFORM_CENTER_BASE + RECORDING_WAVEFORM_CENTER_FACTOR * center) *
                            (RECORDING_WAVEFORM_VARIATION_BASE + variation * RECORDING_WAVEFORM_VARIATION_RANGE)
                    ).coerceIn(RECORDING_WAVEFORM_MIN_SCALE, 1f)
                val barScale by
                    animateFloatAsState(
                        targetValue = targetScale,
                        animationSpec = tween(RECORDING_WAVEFORM_ANIMATION_MILLIS, easing = LinearOutSlowInEasing),
                        label = "liveWaveformBar$index",
                    )
                Box(
                    Modifier
                        .width(RECORDING_WAVEFORM_BAR_WIDTH.dp)
                        .height(RECORDING_WAVEFORM_BAR_HEIGHT.dp)
                        .graphicsLayer { scaleY = barScale }
                        .clip(RoundedCornerShape(RECORDING_WAVEFORM_BAR_RADIUS.dp))
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}

@Composable
private fun RecordingLockHint(
    dragY: Float,
    lockThresholdDp: Float,
) {
    val isArmed = -dragY / lockThresholdDp > RECORDING_LOCK_ARM_PROGRESS
    val background by
        androidx.compose.animation.animateColorAsState(
            targetValue =
                if (isArmed) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
            label = "recordLockHintColor",
        )
    val tint =
        if (isArmed) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    val lockIcon = if (isArmed) ConversationIcon.Lock else ConversationIcon.LockOpen
    val lockHintShape = RoundedCornerShape(percent = 50)
    Column(
        Modifier
            .width(36.dp)
            .padding(top = 8.dp, bottom = 6.dp)
            .offset(y = (dragY * RECORDING_LOCK_DRAG_FACTOR).dp)
            .shadow(6.dp, lockHintShape, clip = true)
            .background(background, lockHintShape)
            .testTag(
                if (isArmed) {
                    "conversation-recording-lock-hint-armed"
                } else {
                    "conversation-recording-lock-hint-open"
                },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ConversationIcon(lockIcon, tint, Modifier.size(18.dp))
        PulsingLockHintArrow(tint)
    }
}

@Composable
private fun PulsingLockHintArrow(tint: Color) {
    val transition = rememberInfiniteTransition(label = "recordLockHint")
    val lift by
        transition.animateFloat(
            initialValue = 0f,
            targetValue = -RECORDING_LOCK_ARROW_LIFT_DP,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(RECORDING_LOCK_ARROW_CYCLE_MILLIS),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "recordLockHintLift",
        )
    val alpha by
        transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.5f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(RECORDING_LOCK_ARROW_CYCLE_MILLIS),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "recordLockHintLiftAlpha",
        )
    ConversationIcon(
        ConversationIcon.ChevronRight,
        tint,
        Modifier
            .size(18.dp)
            .graphicsLayer {
                rotationZ = -90f
                translationY = lift.dp.toPx()
                this.alpha = alpha
            },
    )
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
                            AttachmentCard(
                                message,
                                state,
                                contentColor,
                                message.direction == MessageDirection.Outbound,
                                onAction,
                            )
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
    outgoing: Boolean,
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
                        FileAttachmentBubble(attachment, reference, contentColor, outgoing, onAction)
                    }
                }

                reference.contentType.startsWith(AUDIO_CONTENT_TYPE) -> {
                    if (attachment != null) {
                        VoiceMemoBubble(attachment, state.playerState, contentColor, outgoing, onAction)
                    } else {
                        FileAttachmentBubble(null, reference, contentColor, outgoing, onAction)
                    }
                }

                else -> {
                    FileAttachmentBubble(attachment, reference, contentColor, outgoing, onAction)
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
    outgoing: Boolean,
    onAction: (ConversationUiAction) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val subtitleColor =
        if (outgoing) {
            contentColor.copy(alpha = 0.75f)
        } else {
            scheme.onSurfaceVariant
        }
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
    val fileInteraction = remember { MutableInteractionSource() }
    val filePressed by fileInteraction.collectIsPressedAsState()
    val fileScale by
        animateFloatAsState(
            targetValue = if (filePressed) FILE_BUBBLE_PRESSED_SCALE else 1f,
            animationSpec = spring(dampingRatio = 0.48f, stiffness = 520f),
            label = "fileBubblePressScale",
        )
    Row(
        modifier =
            Modifier
                .fillMaxWidth(FILE_BUBBLE_WIDTH)
                .padding(vertical = 6.dp)
                .clip(RoundedCornerShape(14.dp))
                .graphicsLayer {
                    scaleX = fileScale
                    scaleY = fileScale
                }.clickable(
                    interactionSource = fileInteraction,
                    indication = null,
                    enabled = isAvailable,
                    role = Role.Button,
                ) {
                    onAction(ConversationUiAction.RequestOpenAttachment(reference.blobId))
                }.padding(vertical = 4.dp)
                .testTag("conversation-file-attachment-${reference.blobId}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            modifier = Modifier.size(44.dp),
            shape = RoundedCornerShape(14.dp),
            color =
                if (outgoing) {
                    contentColor.copy(alpha = 0.16f)
                } else {
                    scheme.surfaceContainerHighest
                },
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
                color = contentColor,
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
                color = subtitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (state == AttachmentState.PENDING_DOWNLOAD) {
            androidx.compose.material3.CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
                color = if (outgoing) contentColor else scheme.primary,
            )
        } else if (isAvailable) {
            ConversationIcon(
                ConversationIcon.OpenInNew,
                if (outgoing) contentColor else scheme.onSurfaceVariant,
                Modifier.size(20.dp),
            )
        }
    }
}

@Composable
@Suppress("CyclomaticComplexMethod", "LongMethod")
private fun VoiceMemoBubble(
    attachment: AttachmentPresentation,
    playerState: com.lnight.valence.core.model.VoiceMemoPlayerState,
    contentColor: Color,
    outgoing: Boolean,
    onAction: (ConversationUiAction) -> Unit,
) {
    val path = attachment.localPath
    val active = path != null && playerState.filePath == path
    val isPlaying = active && playerState.isPlaying
    var pendingStartPosition by remember(path) { mutableStateOf<Int?>(null) }
    LaunchedEffect(active, isPlaying, pendingStartPosition) {
        if (active && isPlaying) {
            pendingStartPosition?.let { position ->
                onAction(ConversationUiAction.SeekVoiceMemo(position))
                pendingStartPosition = null
            }
        }
    }
    val progress by animateFloatAsState(
        targetValue =
            if (active && playerState.durationMs > 0) {
                playerState.currentPositionMs.toFloat() / playerState.durationMs
            } else {
                0f
            },
        animationSpec = tween(110),
        label = "voiceMemoPlaybackProgress",
    )
    val playDescription =
        stringResource(if (isPlaying) R.string.conversation_pause_voice_memo else R.string.conversation_play_voice_memo)
    val playInteraction = remember { MutableInteractionSource() }
    val playPressed by playInteraction.collectIsPressedAsState()
    val playScale by
        animateFloatAsState(
            targetValue = if (playPressed) PLAY_BUTTON_PRESSED_SCALE else 1f,
            animationSpec = spring(dampingRatio = 0.48f, stiffness = 520f),
            label = "voiceMemoPlayButtonScale",
        )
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
            interactionSource = playInteraction,
            modifier =
                Modifier
                    .size(44.dp)
                    .graphicsLayer {
                        scaleX = playScale
                        scaleY = playScale
                    }.clip(CircleShape)
                    .background(
                        if (outgoing) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    ).semantics { contentDescription = playDescription },
        ) {
            ConversationIcon(
                if (isPlaying) ConversationIcon.Pause else ConversationIcon.Play,
                if (outgoing) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.onPrimary
                },
                Modifier.size(25.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            VoiceMemoWaveform(
                samples = attachment.waveform.orEmpty(),
                progress = progress,
                enabled = path != null,
                outgoing = outgoing,
                testTag = "voice-memo-waveform-${attachment.blobId}",
                onSeek = { fraction ->
                    val duration =
                        if (active) {
                            playerState.durationMs
                        } else {
                            attachment.durationMs?.toInt() ?: 0
                        }
                    val position = (duration * fraction).toInt()
                    if (active && isPlaying) {
                        onAction(ConversationUiAction.SeekVoiceMemo(position))
                    } else if (path != null) {
                        val shouldStartPlayback = pendingStartPosition == null
                        pendingStartPosition = position
                        if (shouldStartPlayback) {
                            onAction(ConversationUiAction.PlayVoiceMemo(path))
                        }
                    }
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
        val speedScale = remember { Animatable(1f) }
        var previousSpeed by remember { mutableFloatStateOf(speed) }
        LaunchedEffect(speed) {
            if (previousSpeed != speed) {
                speedScale.snapTo(SPEED_CHIP_POP_START)
                speedScale.animateTo(1f, spring(dampingRatio = 0.46f, stiffness = 480f))
                previousSpeed = speed
            }
        }
        Box(
            Modifier
                .graphicsLayer {
                    scaleX = speedScale.value
                    scaleY = speedScale.value
                }.clip(CircleShape)
                .background(
                    if (outgoing) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                ).clickable(
                    enabled = active,
                    role = Role.Button,
                ) {
                    onAction(ConversationUiAction.CycleVoiceMemoSpeed)
                }.semantics { contentDescription = speedDescription }
                .padding(horizontal = 8.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(speedLabel, color = contentColor, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun VoiceMemoAutoAdvanceEffect(
    state: ConversationUiState,
    onAction: (ConversationUiAction) -> Unit,
) {
    val latestMessages = rememberUpdatedState(state.messages)
    val latestAttachments = rememberUpdatedState(state.attachments)
    val latestOnAction = rememberUpdatedState(onAction)
    val previousPlayerState = remember(state.conversationId) { mutableStateOf(state.playerState) }
    LaunchedEffect(state.playerState) {
        val previous = previousPlayerState.value
        val current = state.playerState
        previousPlayerState.value = current
        val completedPath =
            previous.filePath?.takeIf {
                previous.isPlaying &&
                    !current.isPlaying &&
                    current.filePath == it &&
                    current.durationMs > 0 &&
                    current.currentPositionMs >= current.durationMs
            } ?: return@LaunchedEffect
        nextVoiceMemoPath(latestMessages.value, latestAttachments.value, completedPath)?.let { nextPath ->
            latestOnAction.value(ConversationUiAction.PlayVoiceMemo(nextPath))
        }
    }
}

@Suppress("ReturnCount")
internal fun nextVoiceMemoPath(
    messages: List<Message>,
    attachments: List<AttachmentPresentation>,
    currentPath: String,
): String? {
    val currentAttachment = attachments.firstOrNull { it.localPath == currentPath } ?: return null
    val currentMessageIndex = messages.indexOfFirst { it.id == currentAttachment.messageId }
    if (currentMessageIndex < 0) return null
    val currentMessage = messages[currentMessageIndex]
    val currentReference =
        currentMessage.attachments.firstOrNull {
            it.blobId == currentAttachment.blobId && it.contentType.startsWith(AUDIO_CONTENT_TYPE)
        } ?: return null
    val attachmentByBlobId = attachments.associateBy(AttachmentPresentation::blobId)
    var foundCurrent = false
    for (message in messages.drop(currentMessageIndex)) {
        if (message.direction != currentMessage.direction) return null
        val voiceReferences = message.attachments.filter { it.contentType.startsWith(AUDIO_CONTENT_TYPE) }
        if (voiceReferences.isEmpty()) return null
        for (reference in voiceReferences) {
            if (!foundCurrent) {
                if (reference.blobId == currentReference.blobId) foundCurrent = true
                continue
            }
            return attachmentByBlobId[reference.blobId]?.localPath
        }
        if (!foundCurrent) return null
    }
    return null
}

@Composable
private fun VoiceMemoWaveform(
    samples: List<Int>,
    progress: Float,
    enabled: Boolean,
    outgoing: Boolean,
    testTag: String,
    onSeek: (Float) -> Unit,
) {
    val visible = normalizedVoiceMemoWaveform(samples)
    Box(
        Modifier
            .fillMaxWidth()
            .height(34.dp)
            .testTag(testTag)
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
                        .testTag("voice-memo-waveform-bar")
                        .background(
                            if (index.toFloat() / visible.size <= progress) {
                                if (outgoing) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            } else if (outgoing) {
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.35f)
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
    val cancelGestureState = remember { mutableStateOf(false) }
    var cancelGesture by cancelGestureState
    var shortTapVisible by remember { mutableStateOf(false) }
    var shortTapGeneration by remember { mutableStateOf(0) }
    val hapticFeedback = LocalHapticFeedback.current
    val composerScope = rememberCoroutineScope()
    val shortTapScale = remember { Animatable(1f) }
    val shortTapAuraAlpha = remember { Animatable(0f) }
    val gestureOffset = remember { mutableStateOf(Offset.Zero) }
    val latestRecordingState = rememberUpdatedState(state.recordingState)
    val latestRecordingLocked = rememberUpdatedState(state.isRecordingLocked)
    val latestMicrophoneMode = rememberUpdatedState(state.composerText.isBlank())
    val latestOnAction = rememberUpdatedState(onAction)
    val density = LocalDensity.current
    val cancelThreshold = with(density) { RECORDING_CANCEL_DISTANCE_DP.dp.toPx() }
    val lockThreshold = with(density) { RECORDING_LOCK_DISTANCE_DP.dp.toPx() }
    val recording = state.recordingState as? VoiceMemoRecordingState.Recording
    val isRecording = recording != null
    val isRecordingLocked = isRecording && state.isRecordingLocked
    val contentAlpha by
        animateFloatAsState(
            targetValue = if (isRecording) 0f else 1f,
            animationSpec = tween(RECORDING_CONTENT_FADE_MILLIS),
            label = "composerContentAlpha",
        )
    val contentOffset by
        animateDpAsState(
            targetValue = if (isRecording) (-RECORDING_CONTENT_OFFSET_DP).dp else 0.dp,
            animationSpec = tween(RECORDING_CONTENT_MOVE_MILLIS, easing = RECORDING_EMPHASIS_EASING),
            label = "composerContentOffset",
        )
    val dragX =
        with(density) {
            gestureOffset.value.x
                .toDp()
                .value
        }
    val dragY =
        with(density) {
            gestureOffset.value.y
                .toDp()
                .value
        }
    LaunchedEffect(shortTapGeneration) {
        if (shortTapGeneration > 0) {
            shortTapVisible = true
            delay(SHORT_TAP_FEEDBACK_MILLIS)
            shortTapVisible = false
        }
    }
    LaunchedEffect(isRecording, isRecordingLocked) {
        if (!isRecording || isRecordingLocked) {
            gestureOffset.value = Offset.Zero
            cancelGesture = false
        }
    }

    fun showShortTapFeedback() {
        shortTapGeneration++
        shortTapVisible = true
        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        composerScope.launch {
            launch {
                shortTapScale.snapTo(1f)
                shortTapScale.animateTo(SHORT_TAP_BUTTON_SCALE, spring(dampingRatio = 0.46f, stiffness = 520f))
                shortTapScale.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 620f))
            }
            launch {
                shortTapAuraAlpha.snapTo(0f)
                shortTapAuraAlpha.animateTo(SHORT_TAP_AURA_ALPHA, tween(SHORT_TAP_AURA_ENTER_MILLIS))
                shortTapAuraAlpha.animateTo(0f, tween(SHORT_TAP_AURA_EXIT_MILLIS))
            }
        }
    }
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
        AnimatedVisibility(
            visible = shortTapVisible,
            enter = fadeIn(tween(100)) + slideInVertically(tween(180)) { it / 2 },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(160)) { it / 3 },
            modifier = Modifier.align(Alignment.End).padding(end = 14.dp, bottom = 6.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
            ) {
                Text(
                    text = stringResource(R.string.conversation_voice_memo_too_short),
                    modifier =
                        Modifier
                            .testTag("conversation-voice-short-tap-feedback")
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        var displayedRecording by remember { mutableStateOf<VoiceMemoRecordingState.Recording?>(null) }
        androidx.compose.runtime.SideEffect {
            if (recording != null) displayedRecording = recording
        }
        Box(Modifier.fillMaxWidth()) {
            Surface(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .testTag("conversation-composer"),
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Box(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.fillMaxSize().padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val addAttachmentDescription = stringResource(R.string.conversation_add_attachment)
                        IconButton(
                            onClick = { onAction(ConversationUiAction.ToggleAttachmentSheet) },
                            enabled = !isRecording,
                            modifier =
                                Modifier
                                    .size(44.dp)
                                    .offset(x = contentOffset)
                                    .alpha(contentAlpha)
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
                                    .offset(x = contentOffset)
                                    .alpha(contentAlpha)
                                    .semantics { contentDescription = composerDescription },
                            enabled = !state.isMessagingPaused && !isRecording,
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
                        val buttonDescription =
                            stringResource(
                                when {
                                    isRecordingLocked -> R.string.conversation_send_voice_memo
                                    state.composerText.isBlank() -> R.string.conversation_record_voice_memo
                                    else -> R.string.conversation_send
                                },
                            )
                        val buttonScale by
                            animateFloatAsState(
                                targetValue =
                                    if (isRecording &&
                                        !isRecordingLocked
                                    ) {
                                        RECORDING_BUTTON_HOLD_SCALE
                                    } else {
                                        1f
                                    },
                                animationSpec = spring(dampingRatio = 0.42f, stiffness = 420f),
                                label = "recordButtonScale",
                            )
                        val buttonOffsetX by
                            animateDpAsState(
                                targetValue =
                                    if (isRecording && !isRecordingLocked) {
                                        (dragX * RECORDING_BUTTON_DRAG_X_FACTOR).dp
                                    } else {
                                        0.dp
                                    },
                                animationSpec = tween(RECORDING_DRAG_MILLIS),
                                label = "recordButtonOffsetX",
                            )
                        val buttonOffsetY by
                            animateDpAsState(
                                targetValue =
                                    if (isRecording && !isRecordingLocked) {
                                        (dragY * RECORDING_BUTTON_DRAG_Y_FACTOR).dp
                                    } else {
                                        0.dp
                                    },
                                animationSpec = tween(RECORDING_DRAG_MILLIS),
                                label = "recordButtonOffsetY",
                            )
                        val buttonIcon =
                            if (state.composerText.isBlank() && !isRecordingLocked) {
                                ConversationIcon.Mic
                            } else {
                                ConversationIcon.Send
                            }
                        val iconRotation = remember { Animatable(0f) }
                        var previousButtonIcon by remember { mutableStateOf(buttonIcon) }
                        LaunchedEffect(buttonIcon) {
                            if (previousButtonIcon != buttonIcon) {
                                previousButtonIcon = buttonIcon
                                iconRotation.snapTo(RECORDING_ICON_ENTER_ROTATION)
                                iconRotation.animateTo(0f, tween(RECORDING_ICON_MORPH_MILLIS))
                            }
                        }
                        val auraColor = MaterialTheme.colorScheme.primary
                        Box(
                            Modifier
                                .size(48.dp)
                                .voiceMemoGestureHandler(
                                    cancelThreshold = cancelThreshold,
                                    lockThreshold = lockThreshold,
                                    hapticFeedback = hapticFeedback,
                                    microphoneMode = latestMicrophoneMode,
                                    recordingState = latestRecordingState,
                                    recordingLocked = latestRecordingLocked,
                                    cancelGesture = cancelGestureState,
                                    gestureOffset = gestureOffset,
                                    onAction = latestOnAction,
                                    onShortTap = ::showShortTapFeedback,
                                ).offset(x = buttonOffsetX, y = buttonOffsetY)
                                .graphicsLayer {
                                    scaleX = buttonScale * shortTapScale.value
                                    scaleY = buttonScale * shortTapScale.value
                                }.drawBehind {
                                    val auraAlpha =
                                        if (isRecording && !isRecordingLocked) {
                                            RECORDING_BUTTON_GLOW_ALPHA
                                        } else {
                                            shortTapAuraAlpha.value
                                        }
                                    if (auraAlpha > 0f) {
                                        drawCircle(
                                            color = auraColor.copy(alpha = auraAlpha),
                                            radius = size.minDimension / 2f + RECORDING_BUTTON_GLOW_RADIUS_DP.dp.toPx(),
                                        )
                                    }
                                }.semantics {
                                    contentDescription = buttonDescription
                                    onClick(label = buttonDescription) {
                                        when {
                                            latestRecordingLocked.value ||
                                                latestRecordingState.value is VoiceMemoRecordingState.Recording -> {
                                                latestOnAction.value(ConversationUiAction.StopVoiceMemoRecording)
                                            }

                                            latestMicrophoneMode.value -> {
                                                latestOnAction.value(ConversationUiAction.RequestVoiceMemoPermission)
                                            }

                                            else -> {
                                                latestOnAction.value(ConversationUiAction.SendMessage)
                                            }
                                        }
                                        true
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                AnimatedContent(
                                    targetState = buttonIcon,
                                    transitionSpec = {
                                        (
                                            scaleIn(
                                                initialScale = RECORDING_ICON_ENTER_SCALE,
                                                animationSpec = tween(RECORDING_ICON_MORPH_MILLIS),
                                            ) + fadeIn(tween(RECORDING_ICON_MORPH_MILLIS))
                                        ) togetherWith (
                                            scaleOut(
                                                targetScale = RECORDING_ICON_EXIT_SCALE,
                                                animationSpec = tween(RECORDING_ICON_MORPH_MILLIS),
                                            ) + fadeOut(tween(RECORDING_ICON_MORPH_MILLIS))
                                        )
                                    },
                                    label = "composerSendIcon",
                                ) { icon ->
                                    ConversationIcon(
                                        icon = icon,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier =
                                            Modifier
                                                .size(22.dp)
                                                .graphicsLayer { rotationZ = iconRotation.value },
                                    )
                                }
                            }
                        }
                    }
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = isRecording,
                    modifier = Modifier.fillMaxSize(),
                    enter =
                        fadeIn(tween(RECORDING_BAR_FADE_MILLIS)) +
                            slideInHorizontally(
                                animationSpec = spring(dampingRatio = 0.42f, stiffness = 420f),
                            ) { with(density) { RECORDING_BAR_ENTER_OFFSET_DP.dp.roundToPx() } },
                    exit =
                        fadeOut(tween(RECORDING_BAR_EXIT_MILLIS)) +
                            slideOutHorizontally(
                                animationSpec = tween(RECORDING_BAR_EXIT_MILLIS, easing = RECORDING_EMPHASIS_EASING),
                            ) { with(density) { -RECORDING_BAR_EXIT_OFFSET_DP.dp.roundToPx() } },
                ) {
                    displayedRecording?.let { activeRecording ->
                        VoiceMemoRecordingBar(
                            recording = activeRecording,
                            isLocked = isRecordingLocked,
                            cancelGesture = cancelGesture,
                            dragX = dragX,
                            onAction = onAction,
                        )
                    }
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = isRecording && !isRecordingLocked,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-RECORDING_LOCK_HINT_END_DP).dp, y = (-RECORDING_LOCK_HINT_OFFSET_DP).dp),
                enter =
                    fadeIn(tween(RECORDING_LOCK_HINT_FADE_MILLIS)) +
                        scaleIn(
                            initialScale = RECORDING_LOCK_HINT_INITIAL_SCALE,
                            animationSpec = spring(dampingRatio = 0.44f, stiffness = 420f),
                        ) +
                        slideInVertically(tween(RECORDING_LOCK_HINT_MOVE_MILLIS)) { it / 3 },
                exit =
                    fadeOut(tween(RECORDING_LOCK_HINT_FADE_MILLIS)) +
                        scaleOut(
                            targetScale = RECORDING_LOCK_HINT_INITIAL_SCALE,
                            animationSpec = spring(dampingRatio = 0.6f, stiffness = 420f),
                        ),
            ) {
                RecordingLockHint(dragY, RECORDING_LOCK_DISTANCE_DP)
            }
        }
    }
}

private fun Modifier.voiceMemoGestureHandler(
    cancelThreshold: Float,
    lockThreshold: Float,
    hapticFeedback: androidx.compose.ui.hapticfeedback.HapticFeedback,
    microphoneMode: State<Boolean>,
    recordingState: State<VoiceMemoRecordingState>,
    recordingLocked: State<Boolean>,
    cancelGesture: MutableState<Boolean>,
    gestureOffset: MutableState<Offset>,
    onAction: State<(ConversationUiAction) -> Unit>,
    onShortTap: () -> Unit,
): Modifier =
    pointerInput(cancelThreshold, lockThreshold) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            try {
                cancelGesture.value = false
                gestureOffset.value = Offset.Zero
                if (recordingLocked.value || recordingState.value is VoiceMemoRecordingState.Recording) {
                    val released = awaitVoiceMemoPointerRelease(down)
                    if (released && recordingState.value is VoiceMemoRecordingState.Recording) {
                        onAction.value(ConversationUiAction.StopVoiceMemoRecording)
                    }
                    return@awaitEachGesture
                }
                if (!microphoneMode.value) {
                    if (awaitVoiceMemoPointerRelease(down)) {
                        onAction.value(ConversationUiAction.SendMessage)
                    }
                    return@awaitEachGesture
                }
                val longPress = awaitLongPressOrCancellation(down.id)
                if (longPress == null) {
                    onShortTap()
                    return@awaitEachGesture
                }
                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                onAction.value(ConversationUiAction.RequestVoiceMemoPermission)
                val outcome =
                    trackVoiceMemoGesture(
                        down = down,
                        longPress = longPress,
                        cancelThreshold = cancelThreshold,
                        lockThreshold = lockThreshold,
                        hapticFeedback = hapticFeedback,
                        recordingState = recordingState,
                        cancelGesture = cancelGesture,
                        gestureOffset = gestureOffset,
                        onAction = onAction,
                    )
                if (!outcome.locked && !outcome.canceled) {
                    val hasRecording = recordingState.value is VoiceMemoRecordingState.Recording
                    if (!outcome.releasedNormally || !hasRecording) {
                        onAction.value(ConversationUiAction.CancelVoiceMemoRecording)
                        if (outcome.releasedNormally) onShortTap()
                    } else if (outcome.recordedMillis < MIN_VOICE_MEMO_HOLD_MILLIS) {
                        onAction.value(ConversationUiAction.CancelVoiceMemoRecording)
                        onShortTap()
                    } else {
                        onAction.value(ConversationUiAction.StopVoiceMemoRecording)
                    }
                }
            } finally {
                cancelGesture.value = false
                gestureOffset.value = Offset.Zero
            }
        }
    }

private suspend fun AwaitPointerEventScope.awaitVoiceMemoPointerRelease(down: PointerInputChange): Boolean {
    var tracking = true
    var releasedNormally = false
    while (tracking) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == down.id }
        if (change == null) {
            tracking = false
        } else {
            change.consume()
            if (!change.pressed) {
                releasedNormally = event.type == PointerEventType.Release
                tracking = false
            }
        }
    }
    return releasedNormally
}

@Suppress("NestedBlockDepth")
private suspend fun AwaitPointerEventScope.trackVoiceMemoGesture(
    down: PointerInputChange,
    longPress: PointerInputChange,
    cancelThreshold: Float,
    lockThreshold: Float,
    hapticFeedback: androidx.compose.ui.hapticfeedback.HapticFeedback,
    recordingState: State<VoiceMemoRecordingState>,
    cancelGesture: MutableState<Boolean>,
    gestureOffset: MutableState<Offset>,
    onAction: State<(ConversationUiAction) -> Unit>,
): VoiceMemoGestureOutcome {
    var locked = false
    var canceled = false
    var releasedNormally = false
    var tracking = true
    var latestUptimeMillis = longPress.uptimeMillis
    try {
        while (tracking) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id }
            if (change == null) {
                tracking = false
            } else {
                latestUptimeMillis = change.uptimeMillis
                if (!locked && !canceled) {
                    val dx = change.position.x - down.position.x
                    val dy = change.position.y - down.position.y
                    when {
                        dx <= -cancelThreshold -> {
                            canceled = true
                            cancelGesture.value = true
                            gestureOffset.value = Offset.Zero
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                            onAction.value(ConversationUiAction.CancelVoiceMemoRecording)
                        }

                        dy <= -lockThreshold -> {
                            locked = true
                            gestureOffset.value = Offset.Zero
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                            onAction.value(ConversationUiAction.LockVoiceMemoRecording)
                        }

                        else -> {
                            gestureOffset.value = Offset(dx, dy)
                            cancelGesture.value = -dx / cancelThreshold > RECORDING_CANCEL_ERROR_PROGRESS
                        }
                    }
                }
                change.consume()
                if (!change.pressed) {
                    releasedNormally = event.type == PointerEventType.Release
                    tracking = false
                }
            }
        }
    } catch (cancellation: CancellationException) {
        if (!locked && !canceled) {
            onAction.value(ConversationUiAction.CancelVoiceMemoRecording)
        }
        throw cancellation
    }
    return VoiceMemoGestureOutcome(
        locked = locked,
        canceled = canceled,
        releasedNormally = releasedNormally,
        recordedMillis = latestUptimeMillis - longPress.uptimeMillis,
    )
}

private fun normalizedVoiceMemoWaveform(samples: List<Int>): List<Int> =
    if (samples.isEmpty()) {
        DEFAULT_VOICE_WAVEFORM
    } else {
        List(VOICE_WAVEFORM_BAR_COUNT) { index ->
            val sourcePosition = index.toFloat() * samples.lastIndex / (VOICE_WAVEFORM_BAR_COUNT - 1)
            val startIndex = sourcePosition.toInt()
            val endIndex = (startIndex + 1).coerceAtMost(samples.lastIndex)
            val fraction = sourcePosition - startIndex
            (
                samples[startIndex] +
                    (samples[endIndex] - samples[startIndex]) * fraction
            ).toInt().coerceIn(0, WAVEFORM_SCALE)
        }
    }

private data class VoiceMemoGestureOutcome(
    val locked: Boolean,
    val canceled: Boolean,
    val releasedNormally: Boolean,
    val recordedMillis: Long,
)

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

private const val RECORDING_CANCEL_DISTANCE_DP = 170f
private const val RECORDING_LOCK_DISTANCE_DP = 60f
private const val RECORDING_CANCEL_FACTOR = 0.6f
private const val RECORDING_CANCEL_FADE_FACTOR = 0.85f
private const val RECORDING_CANCEL_ERROR_PROGRESS = 0.7f
private const val RECORDING_CANCEL_TEXT_SIZE = 13
private const val RECORDING_DRAG_MILLIS = 110
private const val RECORDING_TIMER_MIN_WIDTH = 38
private const val RECORDING_TIMER_TEXT_SIZE = 14
private const val RECORDING_DISCARD_PRESSED_SCALE = 0.86f
private const val RECORDING_CONTENT_FADE_MILLIS = 200
private const val RECORDING_CONTENT_MOVE_MILLIS = 350
private const val RECORDING_CONTENT_OFFSET_DP = 24
private const val RECORDING_BUTTON_HOLD_SCALE = 1.28f
private const val RECORDING_BUTTON_DRAG_X_FACTOR = 0.6f
private const val RECORDING_BUTTON_DRAG_Y_FACTOR = 0.7f
private const val RECORDING_BUTTON_GLOW_ALPHA = 0.22f
private const val RECORDING_BUTTON_GLOW_RADIUS_DP = 8f
private const val RECORDING_ICON_ENTER_SCALE = 0.3f
private const val RECORDING_ICON_EXIT_SCALE = 0.3f
private const val RECORDING_ICON_ENTER_ROTATION = -60f
private const val RECORDING_ICON_MORPH_MILLIS = 380
private const val RECORDING_BAR_FADE_MILLIS = 200
private const val RECORDING_BAR_ENTER_MILLIS = 450
private const val RECORDING_BAR_ENTER_OFFSET_DP = 30
private const val RECORDING_BAR_EXIT_MILLIS = 280
private const val RECORDING_BAR_EXIT_OFFSET_DP = 48
private const val RECORDING_LOCK_HINT_OFFSET_DP = 72
private const val RECORDING_LOCK_HINT_END_DP = 16
private const val RECORDING_LOCK_HINT_FADE_MILLIS = 200
private const val RECORDING_LOCK_HINT_MOVE_MILLIS = 450
private const val RECORDING_LOCK_HINT_INITIAL_SCALE = 0.8f
private const val RECORDING_LOCK_ARM_PROGRESS = 0.85f
private const val RECORDING_LOCK_DRAG_FACTOR = 0.45f
private const val RECORDING_LOCK_ARROW_LIFT_DP = 3f
private const val RECORDING_LOCK_ARROW_CYCLE_MILLIS = 1_200
private const val RECORDING_TIMER_TEXT_WEIGHT = 650
private const val RECORD_DOT_MIN_ALPHA = 0.25f
private const val RECORD_DOT_MIN_SCALE = 0.7f
private const val RECORD_DOT_PULSE_MILLIS = 1_100
private const val MAX_MINI_WAVEFORM_BARS = 14
private const val IMAGE_CONTENT_TYPE = "image/"
private const val AUDIO_CONTENT_TYPE = "audio/"
private const val WAVEFORM_SCALE = 100
private const val WAVEFORM_MIN_ALPHA = 0.45f
private const val WAVEFORM_BAR_WIDTH = 2
private const val WAVEFORM_BAR_HEIGHT_FACTOR = 0.18f
private const val WAVEFORM_BAR_MIN_HEIGHT = 4f
private const val RECORDING_WAVEFORM_IDLE_LEVEL = 30
private const val RECORDING_WAVEFORM_HEIGHT = 28
private const val RECORDING_WAVEFORM_BAR_WIDTH = 3
private const val RECORDING_WAVEFORM_BAR_HEIGHT = 26
private const val RECORDING_WAVEFORM_BAR_RADIUS = 3
private const val RECORDING_WAVEFORM_GAP = 3
private const val RECORDING_WAVEFORM_MIN_SCALE = 0.12f
private const val RECORDING_WAVEFORM_CENTER_BASE = 0.5f
private const val RECORDING_WAVEFORM_CENTER_FACTOR = 0.7f
private const val RECORDING_WAVEFORM_VARIATION_BASE = 0.7f
private const val RECORDING_WAVEFORM_VARIATION_RANGE = 0.9f
private const val RECORDING_WAVEFORM_ANIMATION_MILLIS = 110
private const val RECORD_CANCEL_NUDGE_ALPHA = 0.5f
private const val RECORD_CANCEL_NUDGE_DP = 4f
private const val RECORD_CANCEL_NUDGE_MILLIS = 1_200
private const val MIN_VOICE_MEMO_HOLD_MILLIS = 350L
private const val SHORT_TAP_FEEDBACK_MILLIS = 1_500L
private const val SHORT_TAP_BUTTON_SCALE = 1.12f
private const val SHORT_TAP_AURA_ALPHA = 0.22f
private const val SHORT_TAP_AURA_ENTER_MILLIS = 80
private const val SHORT_TAP_AURA_EXIT_MILLIS = 320
private const val FILE_BUBBLE_WIDTH = 0.78f
private const val FILE_BUBBLE_PRESSED_SCALE = 0.96f
private const val PLAY_BUTTON_PRESSED_SCALE = 0.86f
private const val SPEED_CHIP_POP_START = 0.75f
private const val VOICE_WAVEFORM_BAR_COUNT = 34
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
private val RECORDING_EMPHASIS_EASING = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val DEFAULT_VOICE_WAVEFORM = List(VOICE_WAVEFORM_BAR_COUNT) { index -> 20 + index * 37 % 70 }
