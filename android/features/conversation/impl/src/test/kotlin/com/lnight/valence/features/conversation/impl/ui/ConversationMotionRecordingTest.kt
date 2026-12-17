@file:Suppress("TooManyFunctions")

package com.lnight.valence.features.conversation.impl.ui

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoboVideoOptions
import com.github.takahirom.roborazzi.recordRoboVideo
import com.lnight.valence.core.model.AttachmentPresentation
import com.lnight.valence.core.model.AttachmentReference
import com.lnight.valence.core.model.AttachmentState
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageDirection
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.MessageStatus
import com.lnight.valence.core.model.VoiceMemoPlayerState
import com.lnight.valence.core.model.VoiceMemoRecordingState
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.conversation.impl.R
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiAction
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiState
import com.lnight.valence.features.conversation.impl.presentation.SafetyNumberCameraPermission
import com.lnight.valence.features.conversation.impl.presentation.SafetyNumberScanState
import com.lnight.valence.features.conversation.impl.presentation.SafetyNumberTab
import com.lnight.valence.features.conversation.impl.presentation.SafetyNumberUiState
import kotlinx.coroutines.delay
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.nio.file.Files
import java.nio.file.Paths
import java.util.TimeZone

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-mdpi")
@Suppress("LargeClass")
class ConversationMotionRecordingTest {
    private lateinit var initialTimeZone: TimeZone

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun useUtcForRecording() {
        initialTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    @After
    fun restoreTimeZone() {
        TimeZone.setDefault(initialTimeZone)
    }

    @Test
    fun recordsSwipeReplyAndReplyBarGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val state = mutableStateOf(motionRestingState())
        composeRule.setContent {
            ConversationMotionTheme {
                ConversationScreen(
                    state = state.value,
                    onAction = { action ->
                        if (action is ConversationUiAction.StartReply) {
                            state.value =
                                state.value.copy(
                                    replyTo = state.value.messages.firstOrNull { it.id == action.messageId },
                                )
                        }
                    },
                    modifier = Modifier,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = "build/outputs/roborazzi/conversation_reply_bar.gif",
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            val message = composeRule.onNodeWithText("Morning! Did you get a chance to look at the relay design?")
            message.performTouchInput { down(center) }
            repeat(2) {
                message.performTouchInput { moveBy(Offset(12f, 0f), delayMillis = 100) }
                delay(100L)
            }
            delay(300L)
            repeat(4) {
                message.performTouchInput { moveBy(Offset(12f, 0f), delayMillis = 100) }
                delay(100L)
            }
            delay(250L)
            message.performTouchInput { up() }
            delay(700L)
        }
    }

    @Test
    fun recordsReplyJumpGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val gif = Paths.get("build/outputs/roborazzi/conversation_reply_jump.gif")
        Files.createDirectories(gif.parent)
        Files.deleteIfExists(gif)
        val state = mutableStateOf(motionReplyJumpState())
        composeRule.setContent {
            ConversationMotionTheme {
                ConversationScreen(
                    state = state.value,
                    onAction = { action ->
                        when (action) {
                            is ConversationUiAction.JumpToReply -> {
                                state.value =
                                    state.value.copy(
                                        jumpRequestMessageId = action.messageId,
                                        highlightedMessageId = action.messageId,
                                    )
                            }

                            ConversationUiAction.ClearMessageHighlight -> {
                                state.value =
                                    state.value.copy(
                                        jumpRequestMessageId = null,
                                        highlightedMessageId = null,
                                    )
                            }

                            else -> {}
                        }
                    },
                    modifier = Modifier,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = gif.toAbsolutePath().toString(),
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            composeRule
                .onNodeWithTag("conversation-reply-quote")
                .performClick()
            delay(1_000L)
            composeRule.onRoot().performTouchInput {
                down(center)
                up()
            }
            delay(500L)
        }
        assertTrue("Conversation reply-jump GIF was not recorded at ${gif.toAbsolutePath()}", gif.toFile().isFile)
    }

    @Test
    fun recordsAttachmentSheetGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val state = mutableStateOf(motionRestingState())
        composeRule.setContent {
            ConversationMotionTheme {
                ConversationScreen(
                    state = state.value,
                    onAction = { action ->
                        if (action == ConversationUiAction.ToggleAttachmentSheet) {
                            state.value =
                                state.value.copy(isAttachmentSheetVisible = !state.value.isAttachmentSheetVisible)
                        }
                    },
                    modifier = Modifier,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = "build/outputs/roborazzi/conversation_attachment_sheet.gif",
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            state.value = state.value.copy(isAttachmentSheetVisible = true)
            delay(700L)
        }
    }

    @Test
    fun recordsSafetySheetEntranceGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val state =
            mutableStateOf(
                motionSafetyState(ContactTrustState.TOFU).copy(
                    isSafetyNumberVisible = false,
                ),
            )
        composeRule.setContent {
            ConversationMotionTheme {
                ConversationScreen(
                    state = state.value,
                    onAction = {},
                    modifier = Modifier,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = "build/outputs/roborazzi/conversation_safety_sheet.gif",
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            state.value =
                state.value.copy(
                    isSafetyNumberVisible = true,
                    safetyNumber = state.value.safetyNumber,
                )
            delay(700L)
        }
    }

    @Test
    fun recordsRenameContactDialogGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val initialState = motionRestingState()
        val state =
            mutableStateOf(
                initialState.copy(contact = initialState.contact?.copy(displayName = "Maya")),
            )
        val handleAction: (ConversationUiAction) -> Unit = { action ->
            when (action) {
                ConversationUiAction.RequestRename -> {
                    state.value =
                        state.value.copy(
                            isOverflowMenuVisible = false,
                            isRenameDialogVisible = true,
                            renameDisplayName =
                                state.value.contact
                                    ?.displayName
                                    .orEmpty(),
                        )
                }

                is ConversationUiAction.UpdateRenameDisplayName -> {
                    state.value = state.value.copy(renameDisplayName = action.value)
                }

                ConversationUiAction.ConfirmRename -> {
                    state.value =
                        state.value.copy(
                            isRenameDialogVisible = false,
                            renameDisplayName = "",
                        )
                }

                else -> {}
            }
        }
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                ConversationMotionTheme {
                    ConversationScreen(
                        state = state.value,
                        onAction = handleAction,
                        modifier = Modifier,
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = "build/outputs/roborazzi/conversation_rename_contact.gif",
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            state.value = state.value.copy(isOverflowMenuVisible = true)
            delay(450L)
            handleAction(ConversationUiAction.RequestRename)
            delay(500L)
            handleAction(ConversationUiAction.UpdateRenameDisplayName("Maya Chen"))
            delay(500L)
            handleAction(ConversationUiAction.ConfirmRename)
            delay(450L)
        }
    }

    @Test
    fun recordsSafetyQrScanVerifyGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val gif =
            Paths
                .get("build/outputs/roborazzi/safety_qr_scan_verify.gif")
                .toAbsolutePath()
        Files.createDirectories(gif.parent)
        Files.deleteIfExists(gif)
        val state =
            mutableStateOf(
                motionSafetyState(ContactTrustState.TOFU).copy(
                    safetyNumber =
                        motionSafetyState(ContactTrustState.TOFU).safetyNumber.copy(
                            selectedTab = SafetyNumberTab.ScanCode,
                            cameraPermission = SafetyNumberCameraPermission.Granted,
                            scanState = SafetyNumberScanState.Active,
                        ),
                ),
            )
        composeRule.setContent {
            ConversationMotionTheme {
                ConversationScreen(
                    state = state.value,
                    onAction = {},
                    modifier = Modifier,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = gif.toString(),
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            delay(500L)
            state.value =
                state.value.copy(
                    safetyNumber =
                        state.value.safetyNumber.copy(
                            scanState = SafetyNumberScanState.Match,
                            trustState = ContactTrustState.VERIFIED,
                        ),
                )
            delay(500L)
            state.value =
                state.value.copy(
                    contact = state.value.contact?.copy(trustState = ContactTrustState.VERIFIED),
                    safetyNumber =
                        state.value.safetyNumber.copy(
                            selectedTab = SafetyNumberTab.ShowCode,
                        ),
                )
            delay(700L)
        }
    }

    @Test
    fun recordsVerifyButtonMorphGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val state = mutableStateOf(motionSafetyState(ContactTrustState.TOFU))
        composeRule.setContent {
            ConversationMotionTheme {
                ConversationScreen(
                    state = state.value,
                    onAction = {},
                    modifier = Modifier,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = "build/outputs/roborazzi/conversation_verify_morph.gif",
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            state.value =
                state.value.copy(
                    safetyNumber =
                        state.value.safetyNumber.copy(
                            isVerifying = true,
                        ),
                )
            delay(900L)
            state.value =
                state.value.copy(
                    contact = state.value.contact?.copy(trustState = ContactTrustState.VERIFIED),
                    safetyNumber =
                        state.value.safetyNumber.copy(
                            isVerifying = false,
                            trustState = ContactTrustState.VERIFIED,
                        ),
                )
            delay(620L)
        }
    }

    @Test
    fun recordsIdentityChangedToVerifiedGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val state = mutableStateOf(motionSafetyState(ContactTrustState.CHANGED))
        composeRule.setContent {
            ConversationMotionTheme {
                ConversationScreen(
                    state = state.value,
                    onAction = {},
                    modifier = Modifier,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = "build/outputs/roborazzi/conversation_identity_changed_verified.gif",
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            state.value =
                state.value.copy(
                    contact = state.value.contact?.copy(trustState = ContactTrustState.VERIFIED),
                    isSafetyNumberVisible = false,
                    safetyNumber =
                        state.value.safetyNumber.copy(
                            trustState = ContactTrustState.VERIFIED,
                        ),
                )
            delay(700L)
        }
    }

    @Test
    @Suppress("LongMethod")
    fun recordsMessageSendStatusGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pendingMessage =
            Message(
                id = MessageId("message-send"),
                conversationId = ConversationId("conversation"),
                direction = MessageDirection.Outbound,
                status = MessageStatus.Pending,
                kind = MessageKind.Text,
                body = "A private message",
                replyToId = null,
                sentAtMillis = 3_000L,
                serverSeq = null,
                serverTsMillis = null,
                receivedAtMillis = null,
                createdAtMillis = 3_000L,
            )
        val state =
            mutableStateOf(
                ConversationUiState(
                    contactId = ContactId("maya"),
                    contact = motionContact(ContactTrustState.VERIFIED),
                ),
            )
        composeRule.setContent {
            ConversationMotionTheme {
                ConversationScreen(
                    state = state.value,
                    onAction = { action ->
                        when (action) {
                            is ConversationUiAction.UpdateComposerText -> {
                                state.value = state.value.copy(composerText = action.value)
                            }

                            ConversationUiAction.SendMessage -> {
                                val body = state.value.composerText
                                if (body.isNotBlank()) {
                                    state.value =
                                        state.value.copy(
                                            composerText = "",
                                            messages = listOf(pendingMessage.copy(body = body)),
                                        )
                                }
                            }

                            else -> {
                            }
                        }
                    },
                    modifier = Modifier,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = "build/outputs/roborazzi/conversation_message_send.gif",
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            composeRule
                .onNodeWithContentDescription(context.getString(R.string.conversation_compose_message))
                .performTextInput("A private message")
            delay(300L)
            composeRule
                .onNodeWithContentDescription(context.getString(R.string.conversation_send))
                .performClick()
            delay(500L)
            state.value =
                state.value.copy(
                    messages = state.value.messages.map { it.copy(status = MessageStatus.Sent) },
                )
            delay(500L)
            state.value =
                state.value.copy(
                    messages = state.value.messages.map { it.copy(status = MessageStatus.Delivered) },
                )
            delay(700L)
        }
    }

    @Test
    @Suppress("LongMethod")
    fun recordsVoiceMemoRecordingAndSendGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val state = mutableStateOf(motionRestingState().copy(composerText = ""))
        val output = prepareMotionGif("conversation_voice_memo_send.gif")
        composeRule.setContent {
            ConversationMotionTheme {
                ConversationScreen(
                    state = state.value,
                    onAction = {},
                    modifier = Modifier,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = output,
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            state.value =
                state.value.copy(
                    recordingState =
                        VoiceMemoRecordingState.Recording(
                            1_000L,
                            listOf(24, 58, 84, 36, 76),
                        ),
                )
            delay(1_000L)
            val media = motionVoiceMemoAttachment()
            state.value =
                state.value.copy(
                    recordingState = VoiceMemoRecordingState.Idle,
                    messages = state.value.messages + media.first,
                    attachments = listOf(media.second),
                )
            delay(1_000L)
        }
        assertTrue(state.value.messages.any { it.attachments.isNotEmpty() })
    }

    @Test
    @Suppress("LongMethod")
    fun recordsVoiceMemoRecordingAndDiscardGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val state = mutableStateOf(motionRestingState().copy(composerText = ""))
        val output = prepareMotionGif("conversation_voice_memo_discard.gif")
        composeRule.setContent {
            ConversationMotionTheme {
                ConversationScreen(
                    state = state.value,
                    onAction = {},
                    modifier = Modifier,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = output,
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            state.value =
                state.value.copy(
                    recordingState =
                        VoiceMemoRecordingState.Recording(
                            2_000L,
                            listOf(18, 88, 52, 94, 30),
                        ),
                )
            delay(1_000L)
            state.value =
                state.value.copy(
                    recordingState = VoiceMemoRecordingState.Idle,
                    isRecordingLocked = false,
                )
            delay(700L)
        }
        assertTrue(state.value.recordingState is VoiceMemoRecordingState.Idle)
    }

    @Test
    @Suppress("LongMethod")
    fun recordsVoiceRecordingAndLockAnimationGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val state = mutableStateOf(motionRestingState().copy(composerText = ""))
        val output = prepareMotionGif("conversation_voice_recording.gif")
        composeRule.setContent {
            ConversationMotionTheme {
                ConversationScreen(
                    state = state.value,
                    onAction = { action ->
                        when (action) {
                            ConversationUiAction.RequestVoiceMemoPermission -> {
                                state.value =
                                    state.value.copy(
                                        recordingState =
                                            VoiceMemoRecordingState.Recording(
                                                250L,
                                                listOf(24, 58, 84, 36, 76, 43, 91, 32, 70, 53, 88, 41, 65, 29),
                                            ),
                                    )
                            }

                            ConversationUiAction.LockVoiceMemoRecording -> {
                                state.value = state.value.copy(isRecordingLocked = true)
                            }

                            else -> {}
                        }
                    },
                    modifier = Modifier,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = output,
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            state.value =
                state.value.copy(
                    recordingState =
                        VoiceMemoRecordingState.Recording(
                            250L,
                            listOf(24, 58, 84, 36, 76, 43, 91, 32, 70, 53, 88, 41, 65, 29),
                        ),
                    isRecordingLocked = false,
                )
            delay(4_000L)
            state.value =
                state.value.copy(
                    recordingState = VoiceMemoRecordingState.Idle,
                    isRecordingLocked = false,
                )
            delay(300L)
            val recordButton = composeRule.onNodeWithContentDescription("Record voice memo")
            recordButton.performTouchInput {
                down(center)
                advanceEventTime(600)
                moveBy(Offset(0f, -55f), delayMillis = 100)
            }
            delay(4_000L)
            recordButton.performTouchInput {
                moveBy(Offset(0f, -10f), delayMillis = 100)
                up()
            }
            delay(400L)
        }
        assertTrue(Files.size(Paths.get(output)) > 0L)
    }

    @Test
    @Suppress("LongMethod")
    fun recordsVoiceMemoSlideToCancelGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val state = mutableStateOf(motionRestingState().copy(composerText = ""))
        val actions = mutableListOf<ConversationUiAction>()
        val output = prepareMotionGif("conversation_voice_slide_to_cancel.gif")
        composeRule.setContent {
            ConversationMotionTheme {
                ConversationScreen(
                    state = state.value,
                    onAction = { action ->
                        actions += action
                        when (action) {
                            ConversationUiAction.RequestVoiceMemoPermission -> {
                                state.value =
                                    state.value.copy(
                                        recordingState =
                                            VoiceMemoRecordingState.Recording(
                                                250L,
                                                listOf(24, 58, 84, 36, 76, 43, 91, 32, 70, 53, 88, 41, 65, 29),
                                            ),
                                    )
                            }

                            ConversationUiAction.CancelVoiceMemoRecording -> {
                                state.value =
                                    state.value.copy(
                                        recordingState = VoiceMemoRecordingState.Idle,
                                        isRecordingLocked = false,
                                    )
                            }

                            else -> {}
                        }
                    },
                    modifier = Modifier,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = output,
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            val recordButton = composeRule.onNodeWithContentDescription("Record voice memo")
            recordButton.performTouchInput {
                down(center)
                advanceEventTime(600)
                moveBy(Offset(-120f, 0f), delayMillis = 100)
            }
            delay(4_000L)
            recordButton.performTouchInput {
                moveBy(Offset(-60f, 0f), delayMillis = 100)
                up()
            }
            delay(500L)
        }
        assertTrue(actions.contains(ConversationUiAction.RequestVoiceMemoPermission))
        assertTrue(actions.contains(ConversationUiAction.CancelVoiceMemoRecording))
        assertTrue(state.value.recordingState is VoiceMemoRecordingState.Idle)
        assertTrue(Files.size(Paths.get(output)) > 0L)
    }

    @Test
    @Suppress("LongMethod")
    fun recordsVoicePlaybackProgressAndSpeedAnimationGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val (message, attachment) = motionVoiceMemoAttachment()
        val state =
            mutableStateOf(
                motionRestingState().copy(
                    messages = listOf(message),
                    attachments = listOf(attachment),
                ),
            )
        val output = prepareMotionGif("conversation_voice_playback.gif")
        composeRule.setContent {
            ConversationMotionTheme {
                ConversationScreen(
                    state = state.value,
                    onAction = {},
                    modifier = Modifier,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = output,
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            repeat(12) { frame ->
                state.value =
                    state.value.copy(
                        playerState =
                            VoiceMemoPlayerState(
                                isPlaying = frame < 8,
                                currentPositionMs = frame * 200,
                                durationMs = 3_000,
                                playbackSpeed =
                                    if (frame < 7) {
                                        1f
                                    } else if (frame < 10) {
                                        1.5f
                                    } else {
                                        2f
                                    },
                                filePath = attachment.localPath,
                            ),
                    )
                delay(110L)
            }
            delay(450L)
        }
        assertTrue(Files.size(Paths.get(output)) > 0L)
    }

    @Test
    @Suppress("LongMethod")
    fun recordsVoiceMemoQueueAutoAdvanceGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val (baseMessage, baseAttachment) = motionVoiceMemoAttachment()
        val entries =
            (0..2).map { index ->
                val messageId = MessageId("queue-message-$index")
                val blobId = "queue-blob-$index"
                val path = "/private/attachments/queue-$index.m4a"
                val reference =
                    baseMessage.attachments.single().copy(
                        blobId = blobId,
                        fileName = "voice-$index.m4a",
                    )
                val message =
                    baseMessage.copy(
                        id = messageId,
                        sentAtMillis = 30_000L + index * 1_000L,
                        createdAtMillis = 30_000L + index * 1_000L,
                        attachments = listOf(reference),
                    )
                val attachment =
                    baseAttachment.copy(
                        id = "queue-attachment-$index",
                        messageId = messageId,
                        blobId = blobId,
                        fileName = reference.fileName,
                        localPath = path,
                    )
                Triple(message, attachment, path)
            }
        val state =
            mutableStateOf(
                motionRestingState().copy(
                    messages = entries.map { it.first },
                    attachments = entries.map { it.second },
                    playerState =
                        VoiceMemoPlayerState(
                            isPlaying = true,
                            durationMs = 3_000,
                            filePath = entries.first().third,
                        ),
                ),
            )
        val output = prepareMotionGif("conversation_voice_memo_queue.gif")
        composeRule.setContent {
            ConversationMotionTheme {
                ConversationScreen(
                    state = state.value,
                    onAction = { action ->
                        if (action is ConversationUiAction.PlayVoiceMemo) {
                            state.value =
                                state.value.copy(
                                    playerState =
                                        VoiceMemoPlayerState(
                                            isPlaying = true,
                                            durationMs = 3_000,
                                            filePath = action.filePath,
                                        ),
                                )
                        }
                    },
                    modifier = Modifier,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = output,
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            entries.forEach { (_, _, path) ->
                repeat(30) { frame ->
                    state.value =
                        state.value.copy(
                            playerState =
                                VoiceMemoPlayerState(
                                    isPlaying = true,
                                    currentPositionMs = (frame + 1) * 100,
                                    durationMs = 3_000,
                                    filePath = path,
                                ),
                        )
                    delay(100L)
                }
                state.value =
                    state.value.copy(
                        playerState =
                            VoiceMemoPlayerState(
                                currentPositionMs = 3_000,
                                durationMs = 3_000,
                                filePath = path,
                            ),
                    )
                delay(100L)
            }
        }
        assertTrue(Files.size(Paths.get(output)) > 0L)
    }

    @Test
    fun recordsVoiceShortTapFeedbackGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val output = prepareMotionGif("conversation_voice_short_tap.gif")
        composeRule.setContent {
            ConversationMotionTheme {
                ConversationScreen(
                    state = motionRestingState().copy(composerText = ""),
                    onAction = {},
                    modifier = Modifier,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = output,
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            composeRule.onNodeWithContentDescription("Record voice memo").performTouchInput {
                down(center)
                advanceEventTime(100)
                up()
            }
            delay(700L)
        }
        assertTrue(Files.size(Paths.get(output)) > 0L)
    }
}

private fun motionRestingState(): ConversationUiState =
    ConversationUiState(
        contactId = ContactId("maya"),
        contact = motionContact(ContactTrustState.VERIFIED),
        messages = motionMessages(),
    )

private fun motionReplyJumpState(): ConversationUiState {
    val original = motionMessages().first()
    val reply = motionMessages().last()
    val messages =
        buildList {
            add(original)
            repeat(14) { index ->
                add(
                    original.copy(
                        id = MessageId("middle-$index"),
                        direction = MessageDirection.Outbound,
                        status = MessageStatus.Sent,
                        body = "Message ${index + 2}",
                        sentAtMillis = (index + 2) * 1_000L,
                        serverSeq = null,
                        serverTsMillis = null,
                        receivedAtMillis = null,
                        createdAtMillis = (index + 2) * 1_000L,
                    ),
                )
            }
            add(
                reply.copy(
                    id = MessageId("reply"),
                    status = MessageStatus.Sent,
                    body = "A reply to the first message",
                    replyToId = original.id,
                    sentAtMillis = 20_000L,
                    createdAtMillis = 20_000L,
                ),
            )
        }
    return ConversationUiState(
        contactId = ContactId("maya"),
        contact = motionContact(ContactTrustState.VERIFIED),
        messages = messages,
    )
}

private fun motionSafetyState(trustState: ContactTrustState): ConversationUiState =
    ConversationUiState(
        contactId = ContactId("maya"),
        contact = motionContact(trustState),
        messages = motionMessages(),
        isSafetyNumberVisible = true,
        safetyNumber =
            SafetyNumberUiState(
                digits =
                    listOf(
                        "48291",
                        "03942",
                        "77105",
                        "61830",
                        "29457",
                        "18064",
                        "93726",
                        "50418",
                        "37592",
                        "84013",
                        "66209",
                        "15873",
                    ),
                qrPayloadBase64 = "VkFMRU5DRS1TTjp2MTowMTIzNDU2Nzg5",
                trustState = trustState,
            ),
    )

private fun motionContact(trustState: ContactTrustState): Contact =
    Contact(
        id = ContactId("maya"),
        mailboxId = MailboxId("mbx_maya"),
        displayName = "Maya Chen",
        createdAtMillis = 1L,
        trustState = trustState,
    )

private fun prepareMotionGif(fileName: String): String {
    val output = Paths.get("build/outputs/roborazzi", fileName)
    Files.createDirectories(output.parent)
    Files.deleteIfExists(output)
    return output.toString()
}

private fun motionVoiceMemoAttachment(): Pair<Message, AttachmentPresentation> {
    val messageId = MessageId("voice-memo-message")
    val blobId = "voice-memo-blob"
    val path = "/private/attachments/voice-memo.m4a"
    val reference =
        AttachmentReference(
            blobId = blobId,
            key = "test-key",
            contentType = "audio/mp4",
            sizeBytes = 84_000L,
            fileName = "voice-memo.m4a",
            digest = "test-digest",
            durationMs = 3_000L,
            waveform = listOf(24, 58, 84, 36, 76),
        )
    return Message(
        id = messageId,
        conversationId = ConversationId("conversation"),
        direction = MessageDirection.Outbound,
        status = MessageStatus.Sent,
        kind = MessageKind.Attachment,
        body = null,
        replyToId = null,
        sentAtMillis = 30_000L,
        serverSeq = null,
        serverTsMillis = null,
        receivedAtMillis = null,
        createdAtMillis = 30_000L,
        attachments = listOf(reference),
    ) to
        AttachmentPresentation(
            id = "voice-memo-attachment",
            messageId = messageId,
            blobId = blobId,
            contentType = reference.contentType,
            sizeBytes = reference.sizeBytes,
            fileName = reference.fileName,
            durationMs = reference.durationMs,
            waveform = reference.waveform,
            state = AttachmentState.UPLOADED,
            localPath = path,
            previewBytes = null,
        )
}

private fun motionMessages(): List<Message> =
    listOf(
        Message(
            id = MessageId("message-1"),
            conversationId =
                com.lnight.valence.core.model
                    .ConversationId("conversation"),
            direction = MessageDirection.Inbound,
            status = MessageStatus.Delivered,
            kind = MessageKind.Text,
            body = "Morning! Did you get a chance to look at the relay design?",
            replyToId = null,
            sentAtMillis = 1_000L,
            serverSeq = 1L,
            serverTsMillis = 1_000L,
            receivedAtMillis = 1_000L,
            createdAtMillis = 1_000L,
        ),
        Message(
            id = MessageId("message-2"),
            conversationId =
                com.lnight.valence.core.model
                    .ConversationId("conversation"),
            direction = MessageDirection.Outbound,
            status = MessageStatus.Read,
            kind = MessageKind.Text,
            body = "I'll review the relay design notes this afternoon.",
            replyToId = null,
            sentAtMillis = 2_000L,
            serverSeq = null,
            serverTsMillis = 2_000L,
            receivedAtMillis = null,
            createdAtMillis = 2_000L,
        ),
    )

@androidx.compose.runtime.Composable
private fun ConversationMotionTheme(content: @androidx.compose.runtime.Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
        ValenceTheme(darkTheme = false, dynamicColor = false, content = content)
    }
}
