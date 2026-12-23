@file:Suppress("MagicNumber")
@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.lnight.valence.features.conversation.impl.ui

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.view.Window
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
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
import androidx.compose.ui.platform.LocalConfiguration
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
import androidx.core.view.WindowCompat
import com.lnight.valence.core.model.AttachmentPresentation
import com.lnight.valence.core.model.AttachmentReference
import com.lnight.valence.core.model.AttachmentState
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.ImageSendMode
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageDirection
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.MessageStatus
import com.lnight.valence.core.model.VoiceMemoRecordingState
import com.lnight.valence.core.uitheme.LocalValenceThemeColors
import com.lnight.valence.core.uitheme.components.ValenceContactEmblem
import com.lnight.valence.core.uitheme.components.valenceAvatarStyle
import com.lnight.valence.features.conversation.impl.R
import com.lnight.valence.features.conversation.impl.presentation.AttachmentPickerOption
import com.lnight.valence.features.conversation.impl.presentation.ConversationError
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiAction
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiState
import com.lnight.valence.features.conversation.impl.presentation.MAX_PENDING_IMAGES
import com.lnight.valence.features.conversation.impl.presentation.PendingImageSend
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
        if (state.error == ConversationError.ActionFailed || state.error == ConversationError.AttachmentsLoadFailed) {
            ActionFailureCard(
                error = state.error,
                modifier = Modifier.align(Alignment.Center).padding(24.dp).widthIn(max = 380.dp),
                onDismiss = { onAction(ConversationUiAction.DismissError) },
            )
        }
        AnimatedVisibility(
            visible = state.pendingImage != null,
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.96f, animationSpec = spring()),
            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.98f, animationSpec = spring()),
            modifier = Modifier.fillMaxSize(),
        ) {
            state.pendingImage?.let { pendingImage ->
                ImageSendPreviewScreen(
                    pendingImage = pendingImage,
                    contact = state.contact,
                    isSending = state.isSending,
                    onAction = onAction,
                )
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
            .offset(y = (dragY * RECORDING_LOCK_DRAG_FACTOR).dp)
            .shadow(6.dp, lockHintShape, clip = true)
            .background(background, lockHintShape)
            .testTag(
                if (isArmed) {
                    "conversation-recording-lock-hint-armed"
                } else {
                    "conversation-recording-lock-hint-open"
                },
            ).padding(top = RECORDING_LOCK_HINT_TOP_PADDING_DP.dp, bottom = 6.dp),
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
private fun ActionFailureCard(
    error: ConversationError?,
    modifier: Modifier,
    onDismiss: () -> Unit,
) {
    val dismissDescription = stringResource(R.string.conversation_dismiss_error)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ConversationIcon(ConversationIcon.Error, MaterialTheme.colorScheme.error, Modifier.size(22.dp))
            Text(
                text =
                    stringResource(
                        if (error == ConversationError.AttachmentsLoadFailed) {
                            R.string.conversation_attachments_load_failed
                        } else {
                            R.string.conversation_action_failed
                        },
                    ),
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyMedium,
            )
            IconButton(
                onClick = onDismiss,
                modifier =
                    Modifier.semantics {
                        contentDescription = dismissDescription
                    },
            ) {
                ConversationIcon(ConversationIcon.Close, MaterialTheme.colorScheme.onSurface, Modifier.size(20.dp))
            }
        }
    }
}

@Composable
@Suppress("CyclomaticComplexMethod", "LongMethod")
private fun ImageSendPreviewScreen(
    pendingImage: PendingImageSend,
    contact: com.lnight.valence.core.model.Contact?,
    isSending: Boolean,
    onAction: (ConversationUiAction) -> Unit,
) {
    val context = LocalContext.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val pagerState =
        rememberPagerState(
            initialPage = pendingImage.selectedIndex,
            pageCount = { pendingImage.attachments.size },
        )
    val selectedIndex = pagerState.currentPage.coerceIn(pendingImage.attachments.indices)
    val isHighDefinition = pendingImage.imageSendMode == ImageSendMode.HighDefinition
    val hdScale by
        animateFloatAsState(
            targetValue = if (isHighDefinition) 1f else 0.96f,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "imageHdScale",
        )
    var feedbackImageSendMode by remember { mutableStateOf<ImageSendMode?>(null) }
    var lastImageSendMode by remember { mutableStateOf(pendingImage.imageSendMode) }
    var isAddMoreSourceSheetVisible by remember { mutableStateOf(false) }
    val addMoreSourceSheetState =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues =
                setOf(
                    SheetValue.Hidden,
                    if (isLandscape) SheetValue.Expanded else SheetValue.PartiallyExpanded,
                    SheetValue.Expanded,
                ),
        )
    val scope = rememberCoroutineScope()
    LaunchedEffect(pendingImage.imageSendMode) {
        val imageSendMode = pendingImage.imageSendMode
        if (imageSendMode != lastImageSendMode) {
            lastImageSendMode = imageSendMode
            feedbackImageSendMode = imageSendMode
            delay(1_000L)
            if (feedbackImageSendMode == imageSendMode) feedbackImageSendMode = null
        }
    }
    LaunchedEffect(pendingImage.selectedIndex, pendingImage.attachments.size) {
        val target = pendingImage.selectedIndex.coerceIn(pendingImage.attachments.indices)
        if (pagerState.currentPage != target) pagerState.animateScrollToPage(target)
    }
    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage != pendingImage.selectedIndex) {
            onAction(ConversationUiAction.SelectPendingImage(pagerState.currentPage))
        }
    }
    Surface(
        modifier =
            Modifier
                .fillMaxSize()
                .testTag("send-media-preview"),
        color = MaterialTheme.colorScheme.surface,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val availableHeight = maxHeight
            val isCompactLayout = isLandscape || availableHeight < 480.dp
            if (isCompactLayout) {
                Row(Modifier.fillMaxSize()) {
                    ImageSendPreviewPager(
                        pendingImage = pendingImage,
                        pagerState = pagerState,
                        selectedIndex = selectedIndex,
                        isSending = isSending,
                        onAction = onAction,
                        modifier = Modifier.weight(1f).fillMaxHeight().padding(16.dp),
                    )
                    Column(
                        modifier =
                            Modifier
                                .widthIn(min = 280.dp, max = 320.dp)
                                .fillMaxHeight()
                                .then(
                                    if (availableHeight < 360.dp) {
                                        Modifier.verticalScroll(rememberScrollState())
                                    } else {
                                        Modifier
                                    },
                                ),
                    ) {
                        ImageSendPreviewHeader(
                            contact = contact,
                            isHighDefinition = isHighDefinition,
                            isSending = isSending,
                            hdScale = hdScale,
                            onAction = onAction,
                        )
                        ImageSendPreviewFooter(
                            pendingImage = pendingImage,
                            selectedIndex = selectedIndex,
                            isSending = isSending,
                            pagerState = pagerState,
                            scope = scope,
                            onAction = onAction,
                            onAddMore = { isAddMoreSourceSheetVisible = true },
                            balanceLandscape = isLandscape && availableHeight >= 360.dp,
                            modifier =
                                Modifier
                                    .then(
                                        if (isLandscape && availableHeight >= 360.dp) {
                                            Modifier.weight(1f).fillMaxWidth()
                                        } else {
                                            Modifier.fillMaxWidth()
                                        },
                                    ).windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                        )
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    ImageSendPreviewHeader(
                        contact = contact,
                        isHighDefinition = isHighDefinition,
                        isSending = isSending,
                        hdScale = hdScale,
                        onAction = onAction,
                    )
                    ImageSendPreviewPager(
                        pendingImage = pendingImage,
                        pagerState = pagerState,
                        selectedIndex = selectedIndex,
                        isSending = isSending,
                        onAction = onAction,
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                    ImageSendPreviewFooter(
                        pendingImage = pendingImage,
                        selectedIndex = selectedIndex,
                        isSending = isSending,
                        pagerState = pagerState,
                        scope = scope,
                        onAction = onAction,
                        onAddMore = { isAddMoreSourceSheetVisible = true },
                        balanceLandscape = false,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                                .padding(horizontal = 20.dp)
                                .padding(bottom = 12.dp),
                    )
                }
            }
            AnimatedVisibility(
                visible = feedbackImageSendMode != null,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = 68.dp, end = 16.dp)
                        .testTag("send-media-hd-feedback-row"),
                enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.94f, animationSpec = tween(180)),
                exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.94f, animationSpec = tween(180)),
            ) {
                feedbackImageSendMode?.let { ImageSendModeFeedback(it) }
            }
        }
        if (isAddMoreSourceSheetVisible) {
            ModalBottomSheet(
                onDismissRequest = { isAddMoreSourceSheetVisible = false },
                sheetState = addMoreSourceSheetState,
            ) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 24.dp)
                            .testTag("send-media-source-sheet-content"),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.conversation_image_add_source_title),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    ImageSendSourceChoice(
                        label = stringResource(R.string.conversation_image_source_gallery),
                        icon = ConversationIcon.Gallery,
                        testTag = "send-media-add-source-gallery",
                        onClick = {
                            isAddMoreSourceSheetVisible = false
                            onAction(ConversationUiAction.AddMoreImages)
                        },
                    )
                    ImageSendSourceChoice(
                        label = stringResource(R.string.conversation_image_source_camera),
                        icon = ConversationIcon.Camera,
                        testTag = "send-media-add-source-camera",
                        onClick = {
                            isAddMoreSourceSheetVisible = false
                            onAction(
                                ConversationUiAction.AttachmentOptionSelected(AttachmentPickerOption.Camera),
                            )
                        },
                    )
                }
            }
            BackHandler(enabled = true) { isAddMoreSourceSheetVisible = false }
        }
    }
}

@Composable
@Suppress("LongMethod")
private fun ImageSendPreviewHeader(
    contact: com.lnight.valence.core.model.Contact?,
    isHighDefinition: Boolean,
    isSending: Boolean,
    hdScale: Float,
    onAction: (ConversationUiAction) -> Unit,
) {
    val context = LocalContext.current
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .height(44.dp)
                .testTag("send-media-preview-header"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = { if (!isSending) onAction(ConversationUiAction.DismissImagePreview) },
            enabled = !isSending,
            modifier =
                Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .testTag("send-media-dismiss")
                    .semantics {
                        contentDescription = context.getString(R.string.conversation_close_image_preview)
                    },
        ) {
            ConversationIcon(ConversationIcon.Close, MaterialTheme.colorScheme.onSurface, Modifier.size(24.dp))
        }
        Surface(
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ValenceContactEmblem(
                    displayName = contact?.displayName,
                    avatarStyle = valenceAvatarStyle(contact?.id?.value),
                    size = 28.dp,
                )
                Text(
                    text = stringResource(R.string.conversation_image_send_to, contact?.displayName.orEmpty()),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Surface(
            modifier =
                Modifier
                    .graphicsLayer {
                        scaleX = hdScale
                        scaleY = hdScale
                    }.testTag("send-media-hd-toggle")
                    .clip(CircleShape)
                    .then(
                        if (isHighDefinition) {
                            Modifier
                        } else {
                            Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        },
                    ).clickable(enabled = !isSending) {
                        onAction(
                            ConversationUiAction.SetImageSendMode(
                                if (isHighDefinition) ImageSendMode.Standard else ImageSendMode.HighDefinition,
                            ),
                        )
                    }.semantics(mergeDescendants = true) {
                        contentDescription =
                            context.getString(
                                if (isHighDefinition) {
                                    R.string.conversation_image_hd_on_accessibility
                                } else {
                                    R.string.conversation_image_hd_off_accessibility
                                },
                            )
                    },
            shape = CircleShape,
            color =
                if (isHighDefinition) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
            contentColor =
                if (isHighDefinition) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.conversation_image_hd_badge),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    color =
                        if (isHighDefinition) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                AnimatedHdSlash(
                    visible = !isHighDefinition,
                    tint =
                        if (isHighDefinition) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    modifier = Modifier.size(width = 28.dp, height = 24.dp),
                    testTag = "send-media-hd-slash",
                )
            }
        }
    }
}

@Composable
@Suppress("LongMethod")
private fun ImageSendPreviewPager(
    pendingImage: PendingImageSend,
    pagerState: androidx.compose.foundation.pager.PagerState,
    selectedIndex: Int,
    isSending: Boolean,
    onAction: (ConversationUiAction) -> Unit,
    modifier: Modifier,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            userScrollEnabled = !isSending,
        ) { page ->
            val attachment = pendingImage.attachments[page]
            val image = rememberPreviewBitmap(attachment.previewBytes, HERO_IMAGE_PREVIEW_DIMENSION)
            val imageAspectRatio = image?.let { it.width.toFloat() / it.height } ?: 1f
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val displayWidth =
                    if (maxWidth / imageAspectRatio <= maxHeight) {
                        maxWidth
                    } else {
                        maxHeight * imageAspectRatio
                    }
                val displayHeight = displayWidth / imageAspectRatio
                Box(
                    Modifier
                        .size(displayWidth, displayHeight)
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .testTag("send-media-preview-frame"),
                ) {
                    PreviewImage(
                        image = image,
                        contentDescription = stringResource(R.string.conversation_image_attachment_description),
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .padding(10.dp)
                                .clip(RoundedCornerShape(20.dp)),
                        contentScale = ContentScale.Fit,
                    )
                    if (pendingImage.attachments.size > 1) {
                        Surface(
                            modifier = Modifier.align(Alignment.TopEnd).padding(14.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        ) {
                            Text(
                                text =
                                    stringResource(
                                        R.string.conversation_image_page_count,
                                        selectedIndex + 1,
                                        pendingImage.attachments.size,
                                    ),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
@Suppress("LongMethod")
private fun ImageSendPreviewFooter(
    pendingImage: PendingImageSend,
    selectedIndex: Int,
    isSending: Boolean,
    pagerState: androidx.compose.foundation.pager.PagerState,
    scope: kotlinx.coroutines.CoroutineScope,
    onAction: (ConversationUiAction) -> Unit,
    onAddMore: () -> Unit,
    balanceLandscape: Boolean,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val success = LocalValenceThemeColors.current.success
    val captionTextState = rememberTextFieldState(pendingImage.caption)
    LaunchedEffect(pendingImage.caption) {
        if (captionTextState.text.toString() != pendingImage.caption) {
            captionTextState.edit { replace(0, length, pendingImage.caption) }
        }
    }
    LaunchedEffect(captionTextState.text) {
        val value = captionTextState.text.toString()
        if (value != pendingImage.caption) onAction(ConversationUiAction.UpdateImageCaption(value))
    }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (balanceLandscape) {
            Spacer(Modifier.weight(1f))
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.testTag("send-media-privacy-chip"),
                shape = CircleShape,
                color = success.copy(alpha = 0.12f),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ConversationIcon(ConversationIcon.Lock, success, Modifier.size(14.dp))
                    Text(
                        stringResource(R.string.conversation_image_metadata_stripped),
                        color = success,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.foundation.lazy.LazyRow(
                modifier = Modifier.weight(1f).height(64.dp).testTag("send-media-thumbnail-strip"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(pendingImage.attachments.size) { index ->
                    val attachment = pendingImage.attachments[index]
                    val isActive = index == selectedIndex
                    Box(
                        Modifier
                            .size(64.dp)
                            .testTag("send-media-thumbnail-container-$index"),
                    ) {
                        Box(
                            Modifier
                                .align(Alignment.Center)
                                .size(56.dp)
                                .then(
                                    if (isActive) {
                                        Modifier.border(
                                            2.5.dp,
                                            MaterialTheme.colorScheme.primary,
                                            RoundedCornerShape(14.dp),
                                        )
                                    } else {
                                        Modifier
                                    },
                                ).clip(RoundedCornerShape(14.dp)),
                        ) {
                            PreviewImage(
                                bytes = attachment.previewBytes,
                                contentDescription = null,
                                modifier =
                                    Modifier
                                        .fillMaxSize()
                                        .padding(2.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .testTag("send-media-thumbnail-$index")
                                        .clickable(enabled = !isSending) {
                                            onAction(ConversationUiAction.SelectPendingImage(index))
                                            scope.launch { pagerState.animateScrollToPage(index) }
                                        }.semantics {
                                            contentDescription =
                                                context.getString(
                                                    R.string.conversation_image_thumbnail_description,
                                                    index + 1,
                                                )
                                        },
                                contentScale = ContentScale.Crop,
                                maxImageDimension = THUMBNAIL_PREVIEW_DIMENSION,
                            )
                        }
                        if (pendingImage.attachments.size > 1) {
                            Surface(
                                modifier =
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .size(22.dp)
                                        .testTag("send-media-remove-$index")
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                        .clickable(enabled = !isSending) {
                                            onAction(ConversationUiAction.RemovePendingImage(index))
                                        }.semantics {
                                            contentDescription =
                                                context.getString(
                                                    R.string.conversation_image_remove_accessibility,
                                                    index + 1,
                                                )
                                        },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                shadowElevation = 2.dp,
                            ) {
                                ConversationIcon(
                                    ConversationIcon.Close,
                                    MaterialTheme.colorScheme.onSurface,
                                    Modifier.padding(5.dp),
                                )
                            }
                        }
                    }
                }
                if (pendingImage.attachments.size < MAX_PENDING_IMAGES) {
                    item {
                        Surface(
                            modifier =
                                Modifier
                                    .size(56.dp)
                                    .testTag("send-media-add")
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable(enabled = !isSending, onClick = onAddMore)
                                    .semantics {
                                        contentDescription =
                                            context.getString(R.string.conversation_image_add_accessibility)
                                    },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ) {
                            ConversationIcon(
                                ConversationIcon.Add,
                                MaterialTheme.colorScheme.onSurfaceVariant,
                                Modifier.padding(16.dp),
                            )
                        }
                    }
                }
            }
        }
        if (balanceLandscape) {
            Spacer(Modifier.weight(1f))
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                BasicTextField(
                    state = captionTextState,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 17.dp)
                            .testTag("send-media-caption"),
                    enabled = !isSending,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    textStyle =
                        MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                    decorator = { innerTextField ->
                        Box {
                            if (pendingImage.caption.isEmpty()) {
                                Text(
                                    stringResource(R.string.conversation_image_caption_hint),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                            innerTextField()
                        }
                    },
                )
            }
            Surface(
                modifier =
                    Modifier
                        .size(56.dp)
                        .testTag("send-media-send")
                        .clip(CircleShape)
                        .clickable(enabled = !isSending) {
                            onAction(ConversationUiAction.SendPendingImage)
                        }.semantics {
                            contentDescription =
                                context.getString(
                                    if (isSending) {
                                        R.string.conversation_image_sending
                                    } else {
                                        R.string.conversation_send
                                    },
                                )
                        },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
            ) {
                if (isSending) {
                    CircularProgressIndicator(
                        modifier =
                            Modifier
                                .padding(14.dp)
                                .size(28.dp)
                                .testTag("send-media-send-progress"),
                        color = MaterialTheme.colorScheme.onPrimary,
                        trackColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.24f),
                        strokeWidth = 3.dp,
                    )
                } else {
                    ConversationIcon(
                        ConversationIcon.Send,
                        MaterialTheme.colorScheme.onPrimary,
                        Modifier.padding(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ImageSendSourceChoice(
    label: String,
    icon: ConversationIcon,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().testTag(testTag).clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ConversationIcon(icon, MaterialTheme.colorScheme.onSurfaceVariant, Modifier.size(24.dp))
            Text(
                text = label,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleSmall,
            )
        }
    }
}

@Composable
private fun ImageSendModeFeedback(
    imageSendMode: ImageSendMode,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val isHighDefinition = imageSendMode == ImageSendMode.HighDefinition
    Surface(
        modifier =
            modifier
                .testTag("send-media-hd-feedback")
                .semantics(mergeDescendants = true) {
                    contentDescription =
                        context.getString(
                            if (isHighDefinition) {
                                R.string.conversation_image_hd_on_accessibility
                            } else {
                                R.string.conversation_image_hd_off_accessibility
                            },
                        )
                },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HighDefinitionStatusIcon(
                isHighDefinition = isHighDefinition,
                tint =
                    if (isHighDefinition) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                modifier = Modifier.size(16.dp),
            )
            Text(
                text =
                    stringResource(
                        if (isHighDefinition) {
                            R.string.conversation_image_hd_details
                        } else {
                            R.string.conversation_image_standard_details
                        },
                    ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun HighDefinitionStatusIcon(
    isHighDefinition: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        ConversationIcon(ConversationIcon.HighDefinition, tint, Modifier.fillMaxSize())
        AnimatedHdSlash(
            visible = !isHighDefinition,
            tint = tint,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun AnimatedHdSlash(
    visible: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    testTag: String? = null,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(120)) + scaleIn(initialScale = 0f, animationSpec = tween(220)),
        exit = fadeOut(tween(120)) + scaleOut(targetScale = 0f, animationSpec = tween(220)),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val taggedModifier = testTag?.let { Modifier.testTag(it) } ?: Modifier
            Box(
                Modifier
                    .fillMaxWidth(0.9f)
                    .height(2.dp)
                    .graphicsLayer { rotationZ = -42f }
                    .background(tint)
                    .then(taggedModifier),
            )
        }
    }
}

@Composable
private fun PreviewImage(
    bytes: ByteArray?,
    contentDescription: String?,
    modifier: Modifier,
    contentScale: ContentScale,
    maxImageDimension: Int = DEFAULT_PREVIEW_BITMAP_DIMENSION,
) {
    PreviewImage(rememberPreviewBitmap(bytes, maxImageDimension), contentDescription, modifier, contentScale)
}

@Composable
private fun PreviewImage(
    image: ImageBitmap?,
    contentDescription: String?,
    modifier: Modifier,
    contentScale: ContentScale,
) {
    if (image != null) {
        Image(image, contentDescription, modifier, contentScale = contentScale)
    } else {
        Box(
            modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            ConversationIcon(ConversationIcon.Gallery, MaterialTheme.colorScheme.onSurfaceVariant, Modifier.size(28.dp))
        }
    }
}

@Composable
private fun rememberPreviewBitmap(
    bytes: ByteArray?,
    maxDimension: Int = DEFAULT_PREVIEW_BITMAP_DIMENSION,
): ImageBitmap? =
    remember(bytes, maxDimension) {
        bytes?.let { imageBytes ->
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                null
            } else {
                var sampleSize = 1
                while (
                    maxOf(
                        bounds.outWidth / (sampleSize * PREVIEW_SAMPLE_SIZE_FACTOR),
                        bounds.outHeight / (sampleSize * PREVIEW_SAMPLE_SIZE_FACTOR),
                    ) >=
                    maxDimension * MIN_SAMPLED_PREVIEW_EDGE_RATIO
                ) {
                    sampleSize *= PREVIEW_SAMPLE_SIZE_FACTOR
                }
                BitmapFactory
                    .decodeByteArray(
                        imageBytes,
                        0,
                        imageBytes.size,
                        BitmapFactory.Options().apply { inSampleSize = sampleSize },
                    )?.asImageBitmap()
            }
        }
    }

@Composable
@Suppress("CyclomaticComplexMethod", "LongMethod")
private fun FullscreenImageViewer(
    attachment: AttachmentPresentation,
    state: ConversationUiState,
    onAction: (ConversationUiAction) -> Unit,
) {
    val message = state.messages.firstOrNull { it.id == attachment.messageId }
    val viewerImages =
        message
            ?.attachments
            .orEmpty()
            .filter { it.contentType.startsWith(IMAGE_CONTENT_TYPE) }
            .map { reference ->
                state.attachments.firstOrNull { it.blobId == reference.blobId }
                    ?: attachment.takeIf { it.blobId == reference.blobId }
                    ?: AttachmentPresentation(
                        id = reference.blobId,
                        messageId = attachment.messageId,
                        blobId = reference.blobId,
                        contentType = reference.contentType,
                        sizeBytes = reference.sizeBytes,
                        fileName = reference.fileName,
                        durationMs = reference.durationMs,
                        waveform = reference.waveform,
                        state = AttachmentState.PENDING_DOWNLOAD,
                        localPath = null,
                        previewBytes = null,
                    )
            }.ifEmpty { listOf(attachment) }
    val initialPage = viewerImages.indexOfFirst { it.blobId == attachment.blobId }.coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { viewerImages.size })
    val visibleAttachment = viewerImages.getOrElse(pagerState.currentPage) { attachment }
    val sender =
        if (message?.direction == MessageDirection.Outbound) {
            stringResource(R.string.conversation_you)
        } else {
            state.contact?.displayName.orEmpty()
        }
    val context = LocalContext.current
    val window = remember(context) { context.findActivityWindow() }
    val lightStatusBarsBeforeViewer =
        remember(window) {
            window?.let {
                WindowCompat.getInsetsController(it, it.decorView).isAppearanceLightStatusBars
            }
        }
    SideEffect {
        window?.let { WindowCompat.getInsetsController(it, it.decorView).isAppearanceLightStatusBars = false }
    }
    DisposableEffect(window) {
        onDispose {
            if (window != null && lightStatusBarsBeforeViewer != null) {
                WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars =
                    lightStatusBarsBeforeViewer
            }
        }
    }
    var isChromeVisible by remember(attachment.id) { mutableStateOf(true) }
    var isCaptionExpanded by remember(attachment.id) { mutableStateOf(false) }
    val title =
        stringResource(
            R.string.conversation_image_viewer_title,
            sender,
            formatTime(context, message?.sentAtMillis ?: 0L),
        )
    var zoom by remember(visibleAttachment.id) { mutableFloatStateOf(1f) }
    var pan by remember(visibleAttachment.id) { mutableStateOf(Offset.Zero) }
    LaunchedEffect(pagerState.currentPage) {
        zoom = 1f
        pan = Offset.Zero
    }
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(IMAGE_VIEWER_BACKGROUND),
    ) {
        Box(Modifier.fillMaxSize()) {
            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down =
                                awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial,
                                )
                            var movement = 0f
                            var event: androidx.compose.ui.input.pointer.PointerEvent
                            do {
                                event = awaitPointerEvent(PointerEventPass.Initial)
                                event.changes.forEach { change ->
                                    movement =
                                        maxOf(
                                            movement,
                                            (change.position - down.position).getDistance(),
                                        )
                                }
                            } while (event.changes.any { it.pressed })
                            if (movement < viewConfiguration.touchSlop) {
                                isChromeVisible = !isChromeVisible
                            }
                        }
                    },
            ) {
                val density = LocalDensity.current
                val viewportWidth = with(density) { maxWidth.toPx() }
                val viewportHeight = with(density) { maxHeight.toPx() }
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize().testTag("conversation-image-viewer-pager"),
                    userScrollEnabled = zoom <= 1f,
                ) { page ->
                    val pageAttachment = viewerImages[page]
                    val pagePreview =
                        remember(pageAttachment.previewBytes) {
                            pageAttachment.previewBytes?.let { bytes ->
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                            }
                        }
                    Box(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(pageAttachment.id, pagePreview, viewportWidth, viewportHeight) {
                                fun centerOf(
                                    changes: List<PointerInputChange>,
                                    usePreviousPosition: Boolean,
                                ): Offset {
                                    val points =
                                        changes.map { change ->
                                            if (usePreviousPosition) change.previousPosition else change.position
                                        }
                                    return Offset(
                                        points.sumOf { it.x.toDouble() }.toFloat() / points.size,
                                        points.sumOf { it.y.toDouble() }.toFloat() / points.size,
                                    )
                                }

                                fun averageRadius(
                                    changes: List<PointerInputChange>,
                                    center: Offset,
                                    usePreviousPosition: Boolean,
                                ): Float {
                                    val total =
                                        changes.sumOf { change ->
                                            val position =
                                                if (usePreviousPosition) change.previousPosition else change.position
                                            kotlin.math.sqrt(
                                                (
                                                    (position.x - center.x) * (position.x - center.x) +
                                                        (position.y - center.y) * (position.y - center.y)
                                                ).toDouble(),
                                            )
                                        }
                                    return (total / changes.size).toFloat()
                                }
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    do {
                                        val event = awaitPointerEvent()
                                        val pressed = event.changes.filter { it.pressed }
                                        if (pressed.size > 1) {
                                            val previousCenter = centerOf(pressed, true)
                                            val currentCenter = centerOf(pressed, false)
                                            val previousRadius = averageRadius(pressed, previousCenter, true)
                                            val currentRadius = averageRadius(pressed, currentCenter, false)
                                            val zoomChange =
                                                if (previousRadius > 0f) {
                                                    currentRadius / previousRadius
                                                } else {
                                                    1f
                                                }
                                            val nextZoom = (zoom * zoomChange).coerceIn(MIN_IMAGE_ZOOM, MAX_IMAGE_ZOOM)
                                            zoom = nextZoom
                                            if (pagePreview != null) {
                                                val fitScale =
                                                    minOf(
                                                        viewportWidth / pagePreview.width,
                                                        viewportHeight / pagePreview.height,
                                                    )
                                                pan =
                                                    constrainImagePan(
                                                        requestedPan = pan + currentCenter - previousCenter,
                                                        zoom = nextZoom,
                                                        viewportWidthPx = viewportWidth,
                                                        viewportHeightPx = viewportHeight,
                                                        imageWidthPx = pagePreview.width,
                                                        imageHeightPx = pagePreview.height,
                                                        fitScale = fitScale,
                                                    )
                                            } else {
                                                pan = Offset.Zero
                                            }
                                            pressed.forEach(PointerInputChange::consume)
                                        } else if (zoom > 1f && pressed.size == 1) {
                                            val change = pressed.single()
                                            val panChange = change.position - change.previousPosition
                                            if (pagePreview != null) {
                                                val fitScale =
                                                    minOf(
                                                        viewportWidth / pagePreview.width,
                                                        viewportHeight / pagePreview.height,
                                                    )
                                                pan =
                                                    constrainImagePan(
                                                        requestedPan = pan + panChange,
                                                        zoom = zoom,
                                                        viewportWidthPx = viewportWidth,
                                                        viewportHeightPx = viewportHeight,
                                                        imageWidthPx = pagePreview.width,
                                                        imageHeightPx = pagePreview.height,
                                                        fitScale = fitScale,
                                                    )
                                            }
                                            change.consume()
                                        }
                                    } while (event.changes.any { it.pressed })
                                }
                            }.pointerInput(pageAttachment.id) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        zoom = if (zoom > 1f) 1f else 2f
                                        if (zoom == 1f) pan = Offset.Zero
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (pagePreview != null) {
                            Image(
                                bitmap = pagePreview,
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
                        } else if (pageAttachment.state == AttachmentState.PENDING_DOWNLOAD) {
                            androidx.compose.material3.CircularProgressIndicator(color = Color.White)
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = isChromeVisible,
                modifier = Modifier.align(Alignment.TopCenter),
                enter = fadeIn(tween(160)),
                exit = fadeOut(tween(140)),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.65f))
                        .statusBarsPadding()
                        .height(56.dp)
                        .padding(horizontal = 8.dp)
                        .testTag("conversation-image-viewer-top-bar"),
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
                    if (viewerImages.size > 1) {
                        Text(
                            text =
                                stringResource(
                                    R.string.conversation_image_page_count,
                                    pagerState.currentPage + 1,
                                    viewerImages.size,
                                ),
                            color = Color.White.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.testTag("conversation-image-viewer-page-count"),
                        )
                    }
                    val shareDescription = stringResource(R.string.conversation_share_attachment)
                    IconButton(
                        onClick = { onAction(ConversationUiAction.RequestShareAttachment(visibleAttachment.blobId)) },
                        modifier = Modifier.semantics { contentDescription = shareDescription },
                    ) {
                        ConversationIcon(ConversationIcon.Share, Color.White, Modifier.size(24.dp))
                    }
                }
            }
            val caption = message?.body?.takeIf(String::isNotBlank)
            if (caption != null) {
                val captionDescription =
                    stringResource(
                        if (isCaptionExpanded) {
                            R.string.conversation_image_caption_collapse
                        } else {
                            R.string.conversation_image_caption_expand
                        },
                    )
                val captionMaxHeight =
                    (LocalConfiguration.current.screenHeightDp.dp * 0.4f).coerceIn(140.dp, 420.dp)
                AnimatedVisibility(
                    visible = isChromeVisible,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    enter = fadeIn(tween(160)),
                    exit = fadeOut(tween(140)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                    ) {
                        Surface(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.BottomCenter)
                                    .animateContentSize()
                                    .clip(RoundedCornerShape(24.dp))
                                    .clickable(
                                        interactionSource = null,
                                        indication = null,
                                        role = Role.Button,
                                    ) {
                                        isCaptionExpanded = !isCaptionExpanded
                                    }.semantics { contentDescription = captionDescription }
                                    .testTag("conversation-image-viewer-caption"),
                            shape = RoundedCornerShape(24.dp),
                            color = Color(0xEB14131E),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        ) {
                            Text(
                                text = caption,
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = captionMaxHeight)
                                        .verticalScroll(rememberScrollState())
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                color = Color(0xFFF4F2FA),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = if (isCaptionExpanded) Int.MAX_VALUE else 3,
                                overflow = if (isCaptionExpanded) TextOverflow.Clip else TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivityWindow(): Window? =
    when (this) {
        is Activity -> window
        is ContextWrapper -> baseContext.findActivityWindow()
        else -> null
    }

internal fun constrainImagePan(
    requestedPan: Offset,
    zoom: Float,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    imageWidthPx: Int,
    imageHeightPx: Int,
    fitScale: Float = minOf(viewportWidthPx / imageWidthPx, viewportHeightPx / imageHeightPx),
): Offset {
    val maxPanX = ((imageWidthPx * fitScale * zoom - viewportWidthPx) / 2f).coerceAtLeast(0f)
    val maxPanY = ((imageHeightPx * fitScale * zoom - viewportHeightPx) / 2f).coerceAtLeast(0f)
    return Offset(
        requestedPan.x.coerceIn(-maxPanX, maxPanX),
        requestedPan.y.coerceIn(-maxPanY, maxPanY),
    )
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
    val messageShape =
        if (message.attachments.count { it.contentType.startsWith(IMAGE_CONTENT_TYPE) } > 1) {
            RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomEnd = if (message.direction == MessageDirection.Outbound) 6.dp else 20.dp,
                bottomStart = if (message.direction == MessageDirection.Inbound) 6.dp else 20.dp,
            )
        } else {
            RoundedCornerShape(20.dp)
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
                                shape = messageShape,
                            ).then(
                                if (isHighlighted) {
                                    Modifier.testTag("conversation-highlighted-message")
                                } else {
                                    Modifier
                                },
                            ),
                    shape = messageShape,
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
                        if (message.kind == MessageKind.Attachment || message.attachments.isNotEmpty()) {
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
    val imageReferences = message.attachments.filter { it.contentType.startsWith(IMAGE_CONTENT_TYPE) }
    val otherReferences = message.attachments.filterNot { it.contentType.startsWith(IMAGE_CONTENT_TYPE) }
    val imagePresentations =
        imageReferences.map { reference ->
            imageAttachmentPresentation(reference, message.id, state.attachments)
        }
    val firstImageBlobId = imageReferences.firstOrNull()?.blobId
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (imageReferences.size > 1) {
            ImageAttachmentGrid(
                attachments = imagePresentations,
                caption = message.body,
                onAction = onAction,
            )
        } else {
            imageReferences.forEach { reference ->
                val attachment = state.attachments.firstOrNull { it.blobId == reference.blobId }
                if (attachment?.previewBytes != null) {
                    ImageAttachmentBubble(
                        attachment,
                        message.body.takeIf { reference.blobId == firstImageBlobId },
                        onAction,
                    )
                } else {
                    FileAttachmentBubble(attachment, reference, contentColor, outgoing, onAction)
                }
            }
        }
        otherReferences.forEach { reference ->
            val attachment = state.attachments.firstOrNull { it.blobId == reference.blobId }
            if (reference.contentType.startsWith(AUDIO_CONTENT_TYPE)) {
                if (attachment != null) {
                    VoiceMemoBubble(
                        attachment = attachment,
                        playerState = state.playerState,
                        playbackSpeed = state.voiceMemoPlaybackSpeeds[attachment.blobId] ?: 1.0f,
                        contentColor = contentColor,
                        outgoing = outgoing,
                        onAction = onAction,
                    )
                } else {
                    FileAttachmentBubble(null, reference, contentColor, outgoing, onAction)
                }
            } else {
                FileAttachmentBubble(attachment, reference, contentColor, outgoing, onAction)
            }
        }
    }
}

private fun imageAttachmentPresentation(
    reference: AttachmentReference,
    messageId: MessageId,
    attachments: List<AttachmentPresentation>,
): AttachmentPresentation =
    attachments.firstOrNull { it.blobId == reference.blobId }
        ?: AttachmentPresentation(
            id = reference.blobId,
            messageId = messageId,
            blobId = reference.blobId,
            contentType = reference.contentType,
            sizeBytes = reference.sizeBytes,
            fileName = reference.fileName,
            durationMs = reference.durationMs,
            waveform = reference.waveform,
            state = AttachmentState.PENDING_DOWNLOAD,
            localPath = null,
            previewBytes = null,
        )

@Composable
private fun ImageAttachmentGrid(
    attachments: List<AttachmentPresentation>,
    caption: String?,
    onAction: (ConversationUiAction) -> Unit,
) {
    val totalSize = attachments.sumOf(AttachmentPresentation::sizeBytes)
    Column(
        modifier = Modifier.fillMaxWidth().widthIn(max = 280.dp).clip(RoundedCornerShape(16.dp)),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        when (attachments.size) {
            2 -> TwoImageGrid(attachments, totalSize, onAction)
            3 -> ThreeImageGrid(attachments, totalSize, onAction)
            else -> FourImageGrid(attachments, totalSize, onAction)
        }
        caption?.takeIf(String::isNotBlank)?.let {
            Text(
                text = it,
                modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 6.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun TwoImageGrid(
    attachments: List<AttachmentPresentation>,
    totalSize: Long,
    onAction: (ConversationUiAction) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(168.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        attachments.forEachIndexed { index, attachment ->
            ImageGridTile(
                attachment = attachment,
                imageCount = attachments.size,
                totalSize = totalSize,
                showSize = index == 0,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onAction = onAction,
            )
        }
    }
}

@Composable
private fun ThreeImageGrid(
    attachments: List<AttachmentPresentation>,
    totalSize: Long,
    onAction: (ConversationUiAction) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(210.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        ImageGridTile(
            attachment = attachments[0],
            imageCount = attachments.size,
            totalSize = totalSize,
            showSize = true,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            onAction = onAction,
        )
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            attachments.drop(1).forEach { attachment ->
                ImageGridTile(
                    attachment = attachment,
                    imageCount = attachments.size,
                    totalSize = totalSize,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    onAction = onAction,
                )
            }
        }
    }
}

@Composable
private fun FourImageGrid(
    attachments: List<AttachmentPresentation>,
    totalSize: Long,
    onAction: (ConversationUiAction) -> Unit,
) {
    attachments.take(4).chunked(2).forEachIndexed { rowIndex, rowAttachments ->
        Row(
            modifier = Modifier.fillMaxWidth().height(116.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            rowAttachments.forEachIndexed { columnIndex, attachment ->
                val index = rowIndex * 2 + columnIndex
                ImageGridTile(
                    attachment = attachment,
                    imageCount = attachments.size,
                    totalSize = totalSize,
                    showSize = index == 0,
                    overflowCount = if (index == 3 && attachments.size > 4) attachments.size - 4 else 0,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onAction = onAction,
                )
            }
        }
    }
}

@Composable
private fun ImageGridTile(
    attachment: AttachmentPresentation,
    imageCount: Int,
    totalSize: Long,
    modifier: Modifier,
    onAction: (ConversationUiAction) -> Unit,
    showSize: Boolean = false,
    overflowCount: Int = 0,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(4.dp))
            .clickableNoIndication {
                onAction(ConversationUiAction.OpenImageViewer(attachment.blobId))
            }.testTag("conversation-image-grid-${attachment.blobId}"),
        contentAlignment = Alignment.Center,
    ) {
        PreviewImage(
            bytes = attachment.previewBytes,
            contentDescription = stringResource(R.string.conversation_image_attachment_description),
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        if (showSize) ImageGridMetadata(imageCount, totalSize)
        ImageGridTransferStatus(attachment.state)
        if (overflowCount > 0) ImageGridOverflow(overflowCount)
    }
}

@Composable
private fun BoxScope.ImageGridMetadata(
    imageCount: Int,
    totalSize: Long,
) {
    Surface(
        modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
        color = Color.Black.copy(alpha = 0.55f),
        shape = CircleShape,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ConversationIcon(ConversationIcon.Lock, Color.White, Modifier.size(12.dp))
            Text(
                text =
                    stringResource(
                        R.string.conversation_image_group_metadata,
                        imageCount,
                        attachmentSize(totalSize),
                    ),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun BoxScope.ImageGridTransferStatus(state: AttachmentState) {
    when (state) {
        AttachmentState.PENDING_DOWNLOAD -> {
            androidx.compose.material3.CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                color = Color.White,
                strokeWidth = 2.dp,
            )
        }

        AttachmentState.FAILED -> {
            ConversationIcon(ConversationIcon.Error, Color.White, Modifier.size(24.dp))
        }

        else -> {}
    }
}

@Composable
private fun ImageGridOverflow(overflowCount: Int) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.conversation_image_group_more, overflowCount),
            color = Color.White,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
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
                .heightIn(max = 280.dp)
                .aspectRatio(1.35f)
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
    playbackSpeed: Float,
    contentColor: Color,
    outgoing: Boolean,
    onAction: (ConversationUiAction) -> Unit,
) {
    val path = attachment.localPath
    val active = path != null && playerState.filePath == path
    val isPlaying = active && playerState.isPlaying
    var pendingStartPosition by remember(path) { mutableStateOf<Int?>(null) }
    var awaitingStartPosition by remember(path) { mutableStateOf(false) }
    val durationMs =
        playerState.durationMs.takeIf { active && it > 0 }
            ?: attachment.durationMs?.toInt()
            ?: 0
    val isCompleted = active && !isPlaying && durationMs > 0 && playerState.currentPositionMs >= durationMs
    val currentPositionMs = pendingStartPosition ?: if (active) playerState.currentPositionMs else 0
    LaunchedEffect(
        path,
        active,
        isPlaying,
        playerState.currentPositionMs,
        pendingStartPosition,
        awaitingStartPosition,
    ) {
        val isPlayingRequestedMemo = awaitingStartPosition && active && isPlaying
        val hasReachedRequestedPosition =
            pendingStartPosition?.let { playerState.currentPositionMs >= it } == true
        if (isPlayingRequestedMemo && hasReachedRequestedPosition) {
            pendingStartPosition = null
            awaitingStartPosition = false
        }
    }
    val progress by animateFloatAsState(
        targetValue =
            if (durationMs > 0) {
                currentPositionMs.toFloat() / durationMs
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
                            awaitingStartPosition = pendingStartPosition != null
                            ConversationUiAction.PlayVoiceMemo(path, pendingStartPosition ?: 0)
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
                    val position = (durationMs * fraction).toInt()
                    if (active && !isCompleted) {
                        onAction(ConversationUiAction.SeekVoiceMemo(position))
                    } else if (path != null) {
                        pendingStartPosition = position
                    }
                },
            )
            Text(
                text =
                    stringResource(
                        R.string.conversation_voice_memo_position,
                        formatMediaDuration(currentPositionMs.toLong()),
                        formatMediaDuration(durationMs.toLong()),
                    ),
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.72f),
            )
        }
        val speed = playbackSpeed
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
                    enabled = path != null,
                    role = Role.Button,
                ) {
                    onAction(ConversationUiAction.CycleVoiceMemoSpeed(attachment.blobId))
                }.semantics { contentDescription = speedDescription }
                .testTag("voice-memo-speed-${attachment.blobId}")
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
    val currentOnSeek by rememberUpdatedState(onSeek)
    Box(
        Modifier
            .fillMaxWidth()
            .height(34.dp)
            .testTag(testTag)
            .pointerInput(enabled) {
                awaitEachGesture {
                    handleVoiceMemoWaveformGesture(enabled) { currentOnSeek(it) }
                }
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

private suspend fun AwaitPointerEventScope.handleVoiceMemoWaveformGesture(
    enabled: Boolean,
    onSeek: (Float) -> Unit,
) {
    val down = awaitFirstDown(requireUnconsumed = false)
    val width = size.width
    if (!enabled || width <= 0) return
    var dragging = false
    var finished = false
    while (!finished) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
        if (change == null) {
            finished = true
        } else {
            val positionX = change.position.x
            if (change.pressed) {
                if (!dragging && abs(positionX - down.position.x) > viewConfiguration.touchSlop) {
                    dragging = true
                }
                if (dragging) {
                    onSeek((positionX / width).coerceIn(0f, 1f))
                    change.consume()
                }
            } else {
                if (!dragging) onSeek((positionX / width).coerceIn(0f, 1f))
                finished = true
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
                    if (isRecording && !isRecordingLocked) {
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
                        Modifier.fillMaxSize().padding(start = 6.dp, end = 60.dp),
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
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 6.dp)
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
private const val RECORDING_LOCK_HINT_END_DP = 8
private const val RECORDING_LOCK_HINT_TOP_PADDING_DP = 12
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
private const val DEFAULT_PREVIEW_BITMAP_DIMENSION = 560
private const val HERO_IMAGE_PREVIEW_DIMENSION = 2_048
private const val THUMBNAIL_PREVIEW_DIMENSION = 128
private const val PREVIEW_SAMPLE_SIZE_FACTOR = 2
private const val MIN_SAMPLED_PREVIEW_EDGE_RATIO = 0.75f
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
private val RECORDING_EMPHASIS_EASING = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val DEFAULT_VOICE_WAVEFORM = List(VOICE_WAVEFORM_BAR_COUNT) { index -> 20 + index * 37 % 70 }
