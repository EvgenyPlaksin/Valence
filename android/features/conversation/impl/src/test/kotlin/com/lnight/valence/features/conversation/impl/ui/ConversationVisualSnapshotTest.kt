package com.lnight.valence.features.conversation.impl.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.lnight.valence.core.model.AttachmentPresentation
import com.lnight.valence.core.model.AttachmentReference
import com.lnight.valence.core.model.AttachmentState
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageDirection
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.MessageStatus
import com.lnight.valence.core.model.VoiceMemoPlayerState
import com.lnight.valence.core.model.VoiceMemoRecordingState
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiAction
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiState
import com.lnight.valence.features.conversation.impl.presentation.SafetyNumberCameraPermission
import com.lnight.valence.features.conversation.impl.presentation.SafetyNumberScanState
import com.lnight.valence.features.conversation.impl.presentation.SafetyNumberTab
import com.lnight.valence.features.conversation.impl.presentation.SafetyNumberUiState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.util.TimeZone
import android.graphics.Color as AndroidColor

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-mdpi")
@Suppress("LargeClass")
class ConversationVisualSnapshotTest {
    private lateinit var initialTimeZone: TimeZone

    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val roborazziRule = RoborazziRule()

    @Before
    fun useUtcForSnapshots() {
        initialTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    @After
    fun restoreTimeZone() {
        TimeZone.setDefault(initialTimeZone)
    }

    @Test
    fun conversationRestingRendersInLightTheme() =
        captureConversation(restingState(), false, "conversation/resting_light.png")

    @Test
    fun conversationRestingRendersInDarkTheme() =
        captureConversation(restingState(), true, "conversation/resting_dark.png")

    @Test
    fun pushToTalkRecordingRendersInLightAndDarkThemes() {
        val recordingState =
            restingState().copy(
                composerText = "",
                recordingState = VoiceMemoRecordingState.Recording(12_000L, listOf(14, 72, 48, 96, 38, 65)),
            )
        captureConversationVariants(
            listOf(
                Triple(recordingState, false, "conversation/recording_push_to_talk_light.png"),
                Triple(recordingState, true, "conversation/recording_push_to_talk_dark.png"),
            ),
        )
    }

    @Test
    fun lockedRecordingRendersInLightAndDarkThemes() {
        val recordingState =
            restingState().copy(
                composerText = "",
                isRecordingLocked = true,
                recordingState = VoiceMemoRecordingState.Recording(24_000L, listOf(22, 84, 40, 100, 54, 72)),
            )
        captureConversationVariants(
            listOf(
                Triple(recordingState, false, "conversation/recording_locked_light.png"),
                Triple(recordingState, true, "conversation/recording_locked_dark.png"),
            ),
        )
    }

    @Test
    fun shortTapFeedbackRendersInLightTheme() {
        composeRule.setContent {
            SnapshotTheme(false) {
                ConversationScreen(
                    state = restingState(),
                    onAction = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        composeRule
            .onNodeWithContentDescription("Record voice memo")
            .performTouchInput {
                down(center)
                advanceEventTime(100)
                up()
            }
        composeRule.mainClock.advanceTimeBy(120)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Hold to record a voice memo").assertIsDisplayed()
        composeRule.onRoot().captureRoboImage(snapshotPath("conversation/voice_short_tap_light.png"))
    }

    @Test
    fun imageBubblesRenderIncomingAndOutgoingInBothThemes() {
        captureConversationVariants(
            listOf(MessageDirection.Inbound to "incoming", MessageDirection.Outbound to "outgoing")
                .flatMap { (direction, name) ->
                    listOf(
                        Triple(mediaState("image/jpeg", direction), false, "conversation/image_${name}_light.png"),
                        Triple(mediaState("image/jpeg", direction), true, "conversation/image_${name}_dark.png"),
                    )
                },
        )
    }

    @Test
    fun fileBubblesRenderIncomingAndOutgoingInBothThemes() {
        captureConversationVariants(
            listOf(MessageDirection.Inbound to "incoming", MessageDirection.Outbound to "outgoing")
                .flatMap { (direction, name) ->
                    listOf(
                        Triple(mediaState("application/pdf", direction), false, "conversation/file_${name}_light.png"),
                        Triple(mediaState("application/pdf", direction), true, "conversation/file_${name}_dark.png"),
                    )
                },
        )
    }

    @Test
    fun fileBubbleShowsSanitizedFilenameAndSizeType() {
        composeRule.setContent {
            SnapshotTheme(false) {
                ConversationScreen(
                    state = mediaState("application/pdf", MessageDirection.Outbound),
                    onAction = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        composeRule.onNodeWithText("architecture-notes.pdf").assertIsDisplayed()
        composeRule.onNodeWithText("1.4 MB · PDF").assertIsDisplayed()
    }

    @Test
    fun voiceMemoBubblesRenderIdlePlayingAndScrubbedInBothThemes() {
        val idle = mediaState("audio/mp4", MessageDirection.Inbound)
        val playing =
            idle.copy(
                playerState =
                    VoiceMemoPlayerState(
                        isPlaying = true,
                        currentPositionMs = 12_000,
                        durationMs = 42_000,
                        playbackSpeed = 1.0f,
                        filePath = idle.attachments.single().localPath,
                    ),
            )
        val scrubbed =
            playing.copy(
                playerState = playing.playerState.copy(currentPositionMs = 28_000, playbackSpeed = 1.5f),
            )
        captureConversationVariants(
            listOf(
                Triple(idle, false, "conversation/voice_idle_light.png"),
                Triple(idle, true, "conversation/voice_idle_dark.png"),
                Triple(playing, false, "conversation/voice_playing_light.png"),
                Triple(playing, true, "conversation/voice_playing_dark.png"),
                Triple(scrubbed, false, "conversation/voice_scrubbed_light.png"),
                Triple(scrubbed, true, "conversation/voice_scrubbed_dark.png"),
            ),
        )
    }

    @Test
    fun voiceMemoWaveformRendersThirtyFourBars() {
        composeRule.setContent {
            SnapshotTheme(false) {
                ConversationScreen(
                    state = mediaState("audio/mp4", MessageDirection.Inbound),
                    onAction = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        composeRule
            .onAllNodesWithTag("voice-memo-waveform-bar", useUnmergedTree = true)
            .assertCountEquals(34)
    }

    @Test
    fun voiceMemoSpeedChipDispatchesCycleAction() {
        val media = mediaState("audio/mp4", MessageDirection.Inbound)
        val attachmentPath = media.attachments.single().localPath
        val state =
            mutableStateOf(
                media.copy(
                    playerState =
                        VoiceMemoPlayerState(
                            durationMs = 42_000,
                            filePath = attachmentPath,
                        ),
                ),
            )
        val actions = mutableListOf<ConversationUiAction>()
        composeRule.setContent {
            SnapshotTheme(false) {
                ConversationScreen(
                    state = state.value,
                    onAction = { action ->
                        actions += action
                        if (action == ConversationUiAction.CycleVoiceMemoSpeed) {
                            val nextSpeed =
                                when (state.value.playerState.playbackSpeed) {
                                    1f -> 1.5f
                                    1.5f -> 2f
                                    else -> 1f
                                }
                            state.value =
                                state.value.copy(
                                    playerState = state.value.playerState.copy(playbackSpeed = nextSpeed),
                                )
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        composeRule.onNodeWithContentDescription("Playback speed 1x").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Playback speed 1.5x").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Playback speed 2x").performClick()

        assertEquals(
            listOf(
                ConversationUiAction.CycleVoiceMemoSpeed,
                ConversationUiAction.CycleVoiceMemoSpeed,
                ConversationUiAction.CycleVoiceMemoSpeed,
            ),
            actions,
        )
    }

    @Test
    fun fullscreenImageViewerRendersInBothThemes() {
        val image = mediaState("image/jpeg", MessageDirection.Inbound)
        val viewer = image.copy(fullscreenImage = image.attachments.single())
        captureConversationVariants(
            listOf(
                Triple(viewer, false, "conversation/image_viewer_light.png"),
                Triple(viewer, true, "conversation/image_viewer_dark.png"),
            ),
        )
    }

    @Test
    fun attachmentPickerRendersInBothThemes() {
        val picker = restingState().copy(isAttachmentSheetVisible = true)
        captureConversationVariants(
            listOf(
                Triple(picker, false, "conversation/attachment_picker_light.png"),
                Triple(picker, true, "conversation/attachment_picker_dark.png"),
            ),
        )
    }

    @Test
    @Config(sdk = [35], qualifiers = "w892dp-h412dp-land-mdpi")
    fun safetyNumberSheetRendersInLandscape() {
        composeRule.setContent {
            SnapshotTheme(false) {
                ConversationScreen(
                    state = safetyState(ContactTrustState.VERIFIED),
                    onAction = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Verify Safety Number").assertIsDisplayed()
        composeRule.onRoot().captureRoboImage(snapshotPath("conversation/safety_landscape.png"))
    }

    @Test
    fun emptyConversationIntroRendersInLightTheme() =
        captureConversation(
            restingState().copy(messages = emptyList()),
            false,
            "conversation/empty_light.png",
        )

    @Test
    fun emptyConversationIntroRendersInDarkTheme() =
        captureConversation(
            restingState().copy(messages = emptyList()),
            true,
            "conversation/empty_dark.png",
        )

    @Test
    fun failedMessageRetryNoteDispatchesRetryAction() {
        val actions = mutableListOf<ConversationUiAction>()
        composeRule.setContent {
            SnapshotTheme(false) {
                ConversationScreen(
                    state = restingState(),
                    onAction = actions::add,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        composeRule
            .onNodeWithTag("failed-message-retry-message-3")
            .performClick()

        assertEquals(
            ConversationUiAction.RetryMessage(MessageId("message-3")),
            actions.single(),
        )
    }

    @Test
    fun swipingRightOnMessageStartsReply() {
        val actions = mutableListOf<ConversationUiAction>()
        composeRule.setContent {
            SnapshotTheme(false) {
                ConversationScreen(
                    state = restingState(),
                    onAction = actions::add,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        composeRule
            .onNodeWithText("Morning! Did you get a chance to look at the relay design?")
            .performTouchInput {
                down(center)
                moveTo(center + Offset(72f, 0f), delayMillis = 200)
                up()
            }

        assertEquals(
            ConversationUiAction.StartReply(MessageId("message-1")),
            actions.single(),
        )
    }

    @Test
    fun conversationReplyBarRendersInLightTheme() =
        captureConversation(
            restingState().copy(replyTo = restingState().messages.first()),
            false,
            "conversation/reply_light.png",
        )

    @Test
    fun conversationReplyBarRendersInDarkTheme() =
        captureConversation(
            restingState().copy(replyTo = restingState().messages.first()),
            true,
            "conversation/reply_dark.png",
        )

    @Test
    fun quotedMessageBubbleRendersInLightTheme() =
        captureConversation(quotedMessageState(), false, "conversation/quote_light.png")

    @Test
    fun quotedMessageBubbleRendersInDarkTheme() =
        captureConversation(quotedMessageState(), true, "conversation/quote_dark.png")

    @Test
    fun deletedQuotedMessageRendersWithRoundedClip() =
        captureConversation(
            deletedQuotedMessageState(),
            false,
            "conversation/deleted_quote_light.png",
        )

    @Test
    fun messageActionsMenuRendersInLightTheme() =
        captureConversation(
            restingState().copy(
                selectedMessageId = MessageId("message-1"),
                isMessageActionsVisible = true,
            ),
            false,
            "conversation/message-actions_light.png",
        )

    @Test
    fun conversationOverflowMenuRendersWithIcons() =
        captureConversation(
            restingState().copy(isOverflowMenuVisible = true),
            false,
            "conversation/overflow-menu_light.png",
        )

    @Test
    fun deleteMessageConfirmationRendersInLightTheme() =
        captureConversation(
            restingState().copy(
                selectedMessageId = MessageId("message-1"),
                isDeleteMessageConfirmationVisible = true,
            ),
            false,
            "conversation/delete-message-confirmation_light.png",
        )

    @Test
    fun jumpedToMessageRendersHighlightedInLightTheme() =
        captureConversation(
            restingState().copy(highlightedMessageId = MessageId("message-1")),
            false,
            "conversation/reply-jump-highlight_light.png",
        )

    @Test
    fun touchingTimelineClearsMessageHighlight() {
        val actions = mutableListOf<ConversationUiAction>()
        composeRule.setContent {
            SnapshotTheme(false) {
                ConversationScreen(
                    state = restingState().copy(highlightedMessageId = MessageId("message-1")),
                    onAction = actions::add,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        composeRule
            .onNodeWithText("Morning! Did you get a chance to look at the relay design?")
            .performClick()

        assertTrue(actions.contains(ConversationUiAction.ClearMessageHighlight))
    }

    @Test
    fun quotedMessageDisplaysContactName() {
        composeRule.setContent {
            SnapshotTheme(false) {
                ConversationScreen(
                    state = quotedMessageState(),
                    onAction = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        composeRule.onAllNodesWithText("Maya Chen").assertCountEquals(2)
    }

    @Test
    fun renameContactDialogRendersInLightTheme() {
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalInspectionMode provides true) {
                SnapshotTheme(false) {
                    ConversationScreen(
                        state =
                            restingState().copy(
                                messages = restingState().messages.filterNot { it.status == MessageStatus.Failed },
                                isRenameDialogVisible = true,
                                renameDisplayName = "Maya Chen",
                            ),
                        onAction = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(snapshotPath("conversation/rename-contact_light.png"))
    }

    @Test
    fun pendingOutboundMessageShowsPendingStatusIcon() {
        composeRule.setContent {
            SnapshotTheme(false) {
                ConversationScreen(
                    state =
                        restingState().copy(
                            messages =
                                restingState().messages.map { message ->
                                    if (message.id == MessageId("message-3")) {
                                        message.copy(status = MessageStatus.Pending)
                                    } else {
                                        message
                                    }
                                },
                        ),
                    onAction = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        composeRule.onNodeWithContentDescription("Message pending").assertExists()
    }

    @Test
    fun emptyComposerShowsEncryptedMessageHint() {
        composeRule.setContent {
            SnapshotTheme(false) {
                ConversationScreen(
                    state = restingState(),
                    onAction = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        composeRule.onNodeWithText("Encrypted message…").assertExists()
    }

    @Test
    fun dayChipHasEqualSpacingAboveAndBelow() {
        composeRule.setContent {
            SnapshotTheme(false) {
                ConversationScreen(
                    state = restingState(),
                    onAction = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        val headerBottom =
            composeRule
                .onNodeWithTag("conversation-header")
                .fetchSemanticsNode()
                .boundsInRoot.bottom
        val dayChip = composeRule.onNodeWithTag("conversation-day-chip").fetchSemanticsNode()
        val firstMessage =
            composeRule
                .onAllNodesWithTag("conversation-message-bubble", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .first()
        val expectedSpacing = with(composeRule.density) { 14.dp.toPx() }

        assertEquals(
            expectedSpacing,
            dayChip.boundsInRoot.top - headerBottom,
            1f,
        )
        assertEquals(
            expectedSpacing,
            firstMessage.boundsInRoot.top - dayChip.boundsInRoot.bottom,
            1f,
        )
    }

    @Test
    fun overflowMenuDismissesOnOutsideTapAndShowsAvailableActions() {
        val state = mutableStateOf(restingState().copy(isOverflowMenuVisible = true))
        composeRule.setContent {
            SnapshotTheme(false) {
                ConversationScreen(
                    state = state.value,
                    onAction = { action ->
                        if (action == ConversationUiAction.DismissOverflowMenu) {
                            state.value = state.value.copy(isOverflowMenuVisible = false)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        composeRule.onNodeWithText("Verify safety number").assertExists()
        composeRule.onNodeWithText("Update Invite").assertExists()
        composeRule.onNodeWithText("Mute").assertExists()
        composeRule.onNodeWithText("Block contact").assertExists()
        composeRule.onNodeWithText("Delete chat").assertExists()
        composeRule.onRoot().captureRoboImage(snapshotPath("conversation/overflow_light.png"))

        composeRule.onNodeWithTag("conversation-overflow-dismiss-overlay").performClick()

        composeRule.onAllNodesWithText("Verify safety number").assertCountEquals(0)
    }

    @Test
    fun blockedConversationBarRendersInLightTheme() =
        captureConversation(
            restingState().copy(contact = restingState().contact?.copy(blocked = true)),
            false,
            "conversation/blocked_light.png",
        )

    @Test
    fun blockedConversationBarRendersInDarkTheme() =
        captureConversation(
            restingState().copy(contact = restingState().contact?.copy(blocked = true)),
            true,
            "conversation/blocked_dark.png",
        )

    @Test
    fun blockConfirmationDialogRendersInLightTheme() =
        captureConversation(
            restingState().copy(isBlockConfirmationVisible = true),
            false,
            "conversation/block-confirmation_light.png",
        )

    @Test
    fun deleteConfirmationDialogWithContactCheckboxRendersInLightTheme() =
        captureConversation(
            restingState().copy(isDeleteConfirmationVisible = true),
            false,
            "conversation/delete-confirmation_light.png",
        )

    @Test
    fun safetyInstructionsUseUnambiguousWording() {
        composeRule.setContent {
            SnapshotTheme(false) {
                ConversationScreen(
                    state = safetyState(ContactTrustState.TOFU),
                    onAction = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        composeRule
            .onNodeWithText(
                "Compare these numbers or scan the QR code with Maya Chen in person or on another trusted call. " +
                    "If they match, your encryption has not been tampered with.",
            ).assertExists()
    }

    @Test
    fun conversationAttachmentSheetRendersInLightTheme() =
        captureConversation(
            restingState().copy(isAttachmentSheetVisible = true),
            false,
            "conversation/attachment-light.png",
        )

    @Test
    fun conversationAttachmentSheetRendersInDarkTheme() =
        captureConversation(
            restingState().copy(isAttachmentSheetVisible = true),
            true,
            "conversation/attachment-dark.png",
        )

    @Test
    fun conversationIdentityChangedRendersInLightTheme() =
        captureConversation(changedState(), false, "conversation/identity-changed_light.png")

    @Test
    fun conversationIdentityChangedRendersInDarkTheme() =
        captureConversation(changedState(), true, "conversation/identity-changed_dark.png")

    @Test
    fun identityChangedBannerHasCompactGapBeforeDayChip() {
        composeRule.setContent {
            SnapshotTheme(false) {
                ConversationScreen(
                    state = changedState(),
                    onAction = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        val bannerBottom =
            composeRule
                .onNodeWithTag("conversation-identity-changed-banner")
                .fetchSemanticsNode()
                .boundsInRoot.bottom
        val dayChipTop =
            composeRule
                .onNodeWithTag("conversation-day-chip")
                .fetchSemanticsNode()
                .boundsInRoot.top
        val firstMessage =
            composeRule
                .onAllNodesWithTag("conversation-message-bubble", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .first()
        val dayChipBottom =
            composeRule
                .onNodeWithTag("conversation-day-chip")
                .fetchSemanticsNode()
                .boundsInRoot.bottom

        assertEquals(
            with(composeRule.density) { 18.dp.toPx() },
            dayChipTop - bannerBottom,
            1f,
        )
        assertEquals(
            with(composeRule.density) { 18.dp.toPx() },
            firstMessage.boundsInRoot.top - dayChipBottom,
            1f,
        )
    }

    @Test
    fun conversationStaleKeyRendersInLightTheme() =
        captureConversation(restingState().copy(hasStaleDeliveryKey = true), false, "conversation/stale-key_light.png")

    @Test
    fun conversationStaleKeyRendersInDarkTheme() =
        captureConversation(restingState().copy(hasStaleDeliveryKey = true), true, "conversation/stale-key_dark.png")

    @Test
    fun safetyNumberTofuRendersInLightTheme() =
        captureConversation(safetyState(ContactTrustState.TOFU), false, "conversation/safety-tofu_light.png")

    @Test
    fun safetyNumberTofuRendersInDarkTheme() =
        captureConversation(safetyState(ContactTrustState.TOFU), true, "conversation/safety-tofu_dark.png")

    @Test
    fun safetyNumberChangedRendersInLightTheme() =
        captureConversation(safetyState(ContactTrustState.CHANGED), false, "conversation/safety-changed_light.png")

    @Test
    fun safetyNumberChangedRendersInDarkTheme() =
        captureConversation(safetyState(ContactTrustState.CHANGED), true, "conversation/safety-changed_dark.png")

    @Test
    fun safetyNumberVerifiedRendersInLightTheme() =
        captureConversation(safetyState(ContactTrustState.VERIFIED), false, "conversation/safety-verified_light.png")

    @Test
    fun safetyNumberVerifiedRendersInDarkTheme() =
        captureConversation(safetyState(ContactTrustState.VERIFIED), true, "conversation/safety-verified_dark.png")

    @Test
    fun safetyNumberShowCodeRendersInLightTheme() =
        captureConversation(
            safetyState(ContactTrustState.TOFU).copy(
                safetyNumber =
                    safetyState(ContactTrustState.TOFU).safetyNumber.copy(
                        selectedTab = SafetyNumberTab.ShowCode,
                    ),
            ),
            false,
            "conversation/safety-show-code_light.png",
        )

    @Test
    fun safetyNumberShowCodeRendersInDarkTheme() =
        captureConversation(
            safetyState(ContactTrustState.TOFU).copy(
                safetyNumber =
                    safetyState(ContactTrustState.TOFU).safetyNumber.copy(
                        selectedTab = SafetyNumberTab.ShowCode,
                    ),
            ),
            true,
            "conversation/safety-show-code_dark.png",
        )

    @Test
    fun safetyNumberScannerRendersInLightTheme() =
        captureConversation(
            safetyState(ContactTrustState.TOFU).copy(
                safetyNumber =
                    safetyState(ContactTrustState.TOFU).safetyNumber.copy(
                        selectedTab = SafetyNumberTab.ScanCode,
                        cameraPermission = SafetyNumberCameraPermission.Granted,
                        scanState = SafetyNumberScanState.Active,
                    ),
            ),
            false,
            "conversation/safety-scanner_light.png",
        )

    @Test
    fun safetyNumberScannerRendersInDarkTheme() =
        captureConversation(
            safetyState(ContactTrustState.TOFU).copy(
                safetyNumber =
                    safetyState(ContactTrustState.TOFU).safetyNumber.copy(
                        selectedTab = SafetyNumberTab.ScanCode,
                        cameraPermission = SafetyNumberCameraPermission.Granted,
                        scanState = SafetyNumberScanState.Active,
                    ),
            ),
            true,
            "conversation/safety-scanner_dark.png",
        )

    @Test
    fun safetyNumberPermissionRendersInLightTheme() =
        captureConversation(
            safetyState(ContactTrustState.TOFU).copy(
                safetyNumber =
                    safetyState(ContactTrustState.TOFU).safetyNumber.copy(
                        selectedTab = SafetyNumberTab.ScanCode,
                        cameraPermission = SafetyNumberCameraPermission.Denied,
                    ),
            ),
            false,
            "conversation/safety-permission_light.png",
        )

    @Test
    fun safetyNumberPermissionRendersInDarkTheme() =
        captureConversation(
            safetyState(ContactTrustState.TOFU).copy(
                safetyNumber =
                    safetyState(ContactTrustState.TOFU).safetyNumber.copy(
                        selectedTab = SafetyNumberTab.ScanCode,
                        cameraPermission = SafetyNumberCameraPermission.Denied,
                    ),
            ),
            true,
            "conversation/safety-permission_dark.png",
        )

    @Test
    fun safetyNumberMismatchRendersInLightTheme() =
        captureConversation(
            safetyState(ContactTrustState.TOFU).copy(
                safetyNumber =
                    safetyState(ContactTrustState.TOFU).safetyNumber.copy(
                        selectedTab = SafetyNumberTab.ScanCode,
                        cameraPermission = SafetyNumberCameraPermission.Granted,
                        scanState = SafetyNumberScanState.Mismatch,
                    ),
            ),
            false,
            "conversation/safety-mismatch_light.png",
        )

    @Test
    fun safetyNumberMismatchRendersInDarkTheme() =
        captureConversation(
            safetyState(ContactTrustState.TOFU).copy(
                safetyNumber =
                    safetyState(ContactTrustState.TOFU).safetyNumber.copy(
                        selectedTab = SafetyNumberTab.ScanCode,
                        cameraPermission = SafetyNumberCameraPermission.Granted,
                        scanState = SafetyNumberScanState.Mismatch,
                    ),
            ),
            true,
            "conversation/safety-mismatch_dark.png",
        )

    @Test
    fun swipeToReplyRevealKeyframesRenderInLightTheme() {
        composeRule.mainClock.autoAdvance = false
        val state = mutableStateOf(restingState())
        composeRule.setContent {
            SnapshotTheme(false) {
                ConversationScreen(
                    state = state.value,
                    onAction = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(16L)
        state.value = restingState().copy(replyTo = restingState().messages.first())
        composeRule.mainClock.advanceTimeBy(260L)
        composeRule.onRoot().captureRoboImage(snapshotPath("conversation/reply-reveal-260ms_light.png"))
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.onRoot().captureRoboImage(snapshotPath("conversation/reply-reveal-560ms_light.png"))
    }

    @Test
    fun verifyButtonMorphKeyframesRenderInDarkTheme() {
        composeRule.mainClock.autoAdvance = false
        val state = mutableStateOf(safetyState(ContactTrustState.TOFU))
        composeRule.setContent {
            SnapshotTheme(true) {
                ConversationScreen(
                    state = state.value,
                    onAction = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(16L)
        state.value =
            safetyState(ContactTrustState.TOFU).copy(
                safetyNumber =
                    safetyState(ContactTrustState.TOFU).safetyNumber.copy(isVerifying = true),
            )
        composeRule.mainClock.advanceTimeBy(380L)
        composeRule.onRoot().captureRoboImage(snapshotPath("conversation/verify-morph-380ms_dark.png"))
        composeRule.mainClock.advanceTimeBy(620L)
        state.value = safetyState(ContactTrustState.VERIFIED)
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.onRoot().captureRoboImage(snapshotPath("conversation/verify-morph-1416ms_dark.png"))
    }

    private fun captureConversation(
        state: ConversationUiState,
        dark: Boolean,
        path: String,
    ) = captureConversationVariants(listOf(Triple(state, dark, path)))

    private fun captureConversationVariants(snapshots: List<Triple<ConversationUiState, Boolean, String>>) {
        val displayed = mutableStateOf(snapshots.first())
        composeRule.setContent {
            val current = displayed.value
            SnapshotTheme(current.second) {
                ConversationScreen(
                    state = current.first,
                    onAction = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        snapshots.forEach { (_, _, path) ->
            displayed.value = snapshots.first { it.third == path }
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(snapshotPath(path))
        }
    }

    private fun mediaState(
        contentType: String,
        direction: MessageDirection,
    ): ConversationUiState {
        val messageId = MessageId("media-message")
        val blobId = "media-blob"
        val path = "/private/attachments/media-file"
        val reference =
            AttachmentReference(
                blobId = blobId,
                key = "test-key",
                contentType = contentType,
                sizeBytes = 1_468_006,
                fileName = if (contentType == "application/pdf") "architecture-notes.pdf" else "media-file",
                digest = "test-digest",
                durationMs = if (contentType.startsWith("audio/")) 42_000L else null,
                waveform = if (contentType.startsWith("audio/")) listOf(16, 48, 88, 42, 75, 30, 94, 55) else null,
            )
        val presentation =
            AttachmentPresentation(
                id = "attachment",
                messageId = messageId,
                blobId = blobId,
                contentType = contentType,
                sizeBytes = reference.sizeBytes,
                fileName = reference.fileName,
                durationMs = reference.durationMs,
                waveform = reference.waveform,
                state = AttachmentState.DOWNLOADED,
                localPath = path,
                previewBytes = if (contentType.startsWith("image/")) samplePreviewBytes() else null,
            )
        val message =
            Message(
                id = messageId,
                conversationId =
                    com.lnight.valence.core.model
                        .ConversationId("conversation"),
                direction = direction,
                status = if (direction == MessageDirection.Outbound) MessageStatus.Read else MessageStatus.Delivered,
                kind = MessageKind.Attachment,
                body = if (contentType.startsWith("image/")) "Whiteboard from this morning" else null,
                replyToId = null,
                sentAtMillis = 2_000L,
                serverSeq = if (direction == MessageDirection.Inbound) 2L else null,
                serverTsMillis = 2_000L,
                receivedAtMillis = if (direction == MessageDirection.Inbound) 2_000L else null,
                createdAtMillis = 2_000L,
                attachments = listOf(reference),
            )
        return restingState().copy(messages = listOf(message), attachments = listOf(presentation))
    }

    private fun samplePreviewBytes(): ByteArray =
        ByteArrayOutputStream().use { output ->
            val bitmap = Bitmap.createBitmap(96, 72, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(AndroidColor.rgb(62, 138, 158))
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)
            bitmap.recycle()
            output.toByteArray()
        }

    @Suppress("LongMethod")
    private fun restingState(): ConversationUiState {
        val fileReference =
            AttachmentReference(
                blobId = "document-blob",
                key = "test-key",
                contentType = "application/pdf",
                sizeBytes = 430_080L,
                fileName = "architecture-notes.pdf",
                digest = "test-digest",
            )
        val filePresentation =
            AttachmentPresentation(
                id = "document-attachment",
                messageId = MessageId("message-2"),
                blobId = fileReference.blobId,
                contentType = fileReference.contentType,
                sizeBytes = fileReference.sizeBytes,
                fileName = fileReference.fileName,
                durationMs = null,
                waveform = null,
                state = AttachmentState.DOWNLOADED,
                localPath = "/private/attachments/architecture-notes.pdf",
                previewBytes = null,
            )
        return ConversationUiState(
            contactId =
                com.lnight.valence.core.model
                    .ContactId("maya"),
            contact =
                Contact(
                    id =
                        com.lnight.valence.core.model
                            .ContactId("maya"),
                    mailboxId = MailboxId("mbx_maya"),
                    displayName = "Maya Chen",
                    createdAtMillis = 1L,
                    trustState = ContactTrustState.VERIFIED,
                ),
            messages =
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
                        kind = MessageKind.Attachment,
                        body = "architecture-notes.pdf",
                        replyToId = null,
                        sentAtMillis = 2_000L,
                        serverSeq = null,
                        serverTsMillis = 2_000L,
                        receivedAtMillis = null,
                        createdAtMillis = 2_000L,
                        attachments = listOf(fileReference),
                    ),
                    Message(
                        id = MessageId("message-3"),
                        conversationId =
                            com.lnight.valence.core.model
                                .ConversationId("conversation"),
                        direction = MessageDirection.Outbound,
                        status = MessageStatus.Failed,
                        kind = MessageKind.Text,
                        body = "Draft threat model attached below",
                        replyToId = null,
                        sentAtMillis = 3_000L,
                        serverSeq = null,
                        serverTsMillis = null,
                        receivedAtMillis = null,
                        createdAtMillis = 3_000L,
                    ),
                ),
            attachments = listOf(filePresentation),
        )
    }

    private fun changedState(): ConversationUiState =
        restingState().copy(
            contact = restingState().contact?.copy(trustState = ContactTrustState.CHANGED),
        )

    private fun quotedMessageState(): ConversationUiState {
        val messages = restingState().messages
        val quote = messages.first()
        return restingState().copy(
            messages =
                listOf(
                    quote,
                    messages.last().copy(
                        id = MessageId("quoted-message"),
                        status = MessageStatus.Sent,
                        kind = MessageKind.Text,
                        body = "I'll review it this afternoon.",
                        replyToId = quote.id,
                    ),
                ),
        )
    }

    private fun deletedQuotedMessageState(): ConversationUiState {
        val reply =
            restingState().messages.last().copy(
                id = MessageId("deleted-quote"),
                body = "Reply to a deleted message",
                replyToId = MessageId("deleted-original"),
            )
        return restingState().copy(messages = listOf(reply))
    }

    private fun safetyState(trustState: ContactTrustState): ConversationUiState =
        restingState().copy(
            contact = restingState().contact?.copy(trustState = trustState),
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

    private fun snapshotPath(path: String): String = "src/test/snapshots/images/$path"
}

@Composable
private fun SnapshotTheme(
    dark: Boolean,
    content: @Composable () -> Unit,
) {
    ValenceTheme(darkTheme = dark, content = content)
}
