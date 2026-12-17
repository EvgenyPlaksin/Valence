package com.lnight.valence.features.conversation.impl.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
            moveBy(Offset(-80f, 0f), delayMillis = 50)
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
