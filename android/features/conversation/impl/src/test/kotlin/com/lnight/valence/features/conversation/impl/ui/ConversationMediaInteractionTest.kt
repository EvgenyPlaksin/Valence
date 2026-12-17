package com.lnight.valence.features.conversation.impl.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.VoiceMemoRecordingState
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiAction
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-mdpi")
class ConversationMediaInteractionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun holdingMicrophoneRequestsPermission() {
        val actions = mutableListOf<ConversationUiAction>()
        composeRule.setContent {
            MediaTestTheme {
                ConversationScreen(
                    mediaState(),
                    actions::add,
                    Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.onNodeWithContentDescription("Record voice memo").performTouchInput {
            down(center)
            advanceEventTime(600)
            up()
        }

        assertTrue(actions.contains(ConversationUiAction.RequestVoiceMemoPermission))
    }

    @Test
    fun shortTapShowsFeedbackWithoutStartingOrSendingRecording() {
        val actions = mutableListOf<ConversationUiAction>()
        composeRule.setContent {
            MediaTestTheme {
                ConversationScreen(
                    mediaState(),
                    actions::add,
                    Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false

        composeRule.onNodeWithContentDescription("Record voice memo").performTouchInput {
            down(center)
            advanceEventTime(100)
            up()
        }
        composeRule.mainClock.advanceTimeBy(120)
        composeRule.waitForIdle()

        assertTrue(actions.none { it == ConversationUiAction.CancelVoiceMemoRecording })
        assertTrue(actions.none { it == ConversationUiAction.RequestVoiceMemoPermission })
        assertTrue(actions.none { it == ConversationUiAction.StopVoiceMemoRecording })
        composeRule.onNodeWithText("Hold to record a voice memo").assertExists()
    }

    @Test
    fun holdUnderOneSecondCancelsInsteadOfSending() {
        val actions = mutableListOf<ConversationUiAction>()
        composeRule.setContent {
            MediaTestTheme {
                ConversationScreen(
                    mediaState(),
                    actions::add,
                    Modifier.fillMaxSize(),
                )
            }
        }

        composeRule.onNodeWithContentDescription("Record voice memo").performTouchInput {
            down(center)
            advanceEventTime(700)
            up()
        }

        assertTrue(actions.contains(ConversationUiAction.RequestVoiceMemoPermission))
        assertTrue(actions.contains(ConversationUiAction.CancelVoiceMemoRecording))
        assertTrue(actions.none { it == ConversationUiAction.StopVoiceMemoRecording })
    }

    @Test
    fun recordsAndSendsAfterPlatformHoldDelayAndMinimumClip() {
        val actions = mutableListOf<ConversationUiAction>()
        val state = mutableStateOf(mediaState())
        composeRule.setContent {
            MediaTestTheme {
                ConversationScreen(
                    state.value,
                    { action ->
                        actions += action
                        if (action == ConversationUiAction.RequestVoiceMemoPermission) {
                            state.value =
                                state.value.copy(
                                    recordingState = VoiceMemoRecordingState.Recording(350, listOf(10, 80)),
                                )
                        }
                    },
                    Modifier.fillMaxSize(),
                )
            }
        }

        composeRule.onNodeWithContentDescription("Record voice memo").performTouchInput {
            down(center)
            advanceEventTime(900)
            up()
        }

        assertTrue(actions.contains(ConversationUiAction.RequestVoiceMemoPermission))
        assertTrue(actions.contains(ConversationUiAction.StopVoiceMemoRecording))
        assertTrue(actions.none { it == ConversationUiAction.CancelVoiceMemoRecording })
    }

    @Test
    fun draggingLeftAfterHoldCancelsRecording() {
        val actions = mutableListOf<ConversationUiAction>()
        composeRule.setContent {
            MediaTestTheme {
                ConversationScreen(
                    mediaState(),
                    actions::add,
                    Modifier.fillMaxSize(),
                )
            }
        }

        composeRule.onNodeWithContentDescription("Record voice memo").performTouchInput {
            down(center)
            advanceEventTime(600)
            moveBy(Offset(-180f, 0f), delayMillis = 50)
            up()
        }

        assertTrue(actions.contains(ConversationUiAction.RequestVoiceMemoPermission))
        assertTrue(actions.contains(ConversationUiAction.CancelVoiceMemoRecording))
    }

    @Test
    fun draggingUpAfterHoldLocksRecording() {
        val actions = mutableListOf<ConversationUiAction>()
        composeRule.setContent {
            MediaTestTheme {
                ConversationScreen(
                    mediaState(),
                    actions::add,
                    Modifier.fillMaxSize(),
                )
            }
        }

        composeRule.onNodeWithContentDescription("Record voice memo").performTouchInput {
            down(center)
            advanceEventTime(600)
            moveBy(Offset(0f, -80f), delayMillis = 50)
            up()
        }

        assertTrue(actions.contains(ConversationUiAction.LockVoiceMemoRecording))
        assertTrue(actions.none { it == ConversationUiAction.StopVoiceMemoRecording })
    }

    @Test
    fun lockedRecordingSendButtonStopsAndSends() {
        val actions = mutableListOf<ConversationUiAction>()
        composeRule.setContent {
            MediaTestTheme {
                ConversationScreen(
                    mediaState().copy(
                        recordingState = VoiceMemoRecordingState.Recording(2_000, listOf(10, 80)),
                        isRecordingLocked = true,
                    ),
                    actions::add,
                    Modifier.fillMaxSize(),
                )
            }
        }

        composeRule.onNodeWithContentDescription("Send voice memo").performClick()

        assertTrue(actions.contains(ConversationUiAction.StopVoiceMemoRecording))
    }

    @Test
    fun lockedRecordingUsesPinnedPrototypeControls() {
        composeRule.setContent {
            MediaTestTheme {
                ConversationScreen(
                    mediaState().copy(
                        recordingState = VoiceMemoRecordingState.Recording(2_000, listOf(10, 80)),
                        isRecordingLocked = true,
                    ),
                    {},
                    Modifier.fillMaxSize(),
                )
            }
        }

        composeRule.onNodeWithContentDescription("Discard recording").assertExists()
        composeRule.onNodeWithContentDescription("Send voice memo").assertExists()
        composeRule.onNodeWithContentDescription("Pause voice memo recording").assertDoesNotExist()
    }

    @Test
    fun activeRecordingShowsOpenLockHint() {
        composeRule.setContent {
            MediaTestTheme {
                ConversationScreen(
                    mediaState().copy(
                        recordingState = VoiceMemoRecordingState.Recording(1_000L, listOf(10, 80)),
                    ),
                    {},
                    Modifier.fillMaxSize(),
                )
            }
        }

        composeRule.onNodeWithTag("conversation-recording-lock-hint-open").assertExists()
        composeRule.onNodeWithTag("conversation-recording-lock-hint-armed").assertDoesNotExist()
    }

    @Test
    fun upwardDragArmsLockHintBeforeLockingRecording() {
        val actions = mutableListOf<ConversationUiAction>()
        val state = mutableStateOf(mediaState())
        composeRule.setContent {
            MediaTestTheme {
                ConversationScreen(
                    state.value,
                    { action ->
                        actions += action
                        when (action) {
                            ConversationUiAction.RequestVoiceMemoPermission -> {
                                state.value =
                                    state.value.copy(
                                        recordingState = VoiceMemoRecordingState.Recording(500L, listOf(10, 80)),
                                    )
                            }

                            ConversationUiAction.LockVoiceMemoRecording -> {
                                state.value = state.value.copy(isRecordingLocked = true)
                            }

                            else -> {
                                Unit
                            }
                        }
                    },
                    Modifier.fillMaxSize(),
                )
            }
        }
        val recordButton = composeRule.onNodeWithContentDescription("Record voice memo")
        recordButton.performTouchInput {
            down(center)
            advanceEventTime(600)
            moveBy(Offset(0f, -55f), delayMillis = 100)
            advanceEventTime(100)
            moveBy(Offset(0f, -10f), delayMillis = 100)
            up()
        }
        assertTrue(actions.contains(ConversationUiAction.LockVoiceMemoRecording))
        assertTrue(state.value.isRecordingLocked)
    }

    @Test
    fun lockedRecordingDiscardButtonCancelsRecording() {
        val actions = mutableListOf<ConversationUiAction>()
        composeRule.setContent {
            MediaTestTheme {
                ConversationScreen(
                    mediaState().copy(
                        recordingState = VoiceMemoRecordingState.Recording(2_000, listOf(10, 80)),
                        isRecordingLocked = true,
                    ),
                    actions::add,
                    Modifier.fillMaxSize(),
                )
            }
        }

        composeRule.onNodeWithContentDescription("Discard recording").performClick()

        assertTrue(actions.contains(ConversationUiAction.CancelVoiceMemoRecording))
    }
}

@Composable
private fun MediaTestTheme(content: @Composable () -> Unit) {
    ValenceTheme(darkTheme = false, dynamicColor = false, content = content)
}

private fun mediaState() =
    ConversationUiState(
        contactId = ContactId("media-contact"),
        contact =
            Contact(
                id = ContactId("media-contact"),
                mailboxId = MailboxId("media-mailbox"),
                displayName = "Maya",
                createdAtMillis = 1L,
                trustState = ContactTrustState.VERIFIED,
            ),
    )
