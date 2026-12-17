package com.lnight.valence.features.conversation.impl.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import com.lnight.valence.core.model.AttachmentPresentation
import com.lnight.valence.core.model.AttachmentReference
import com.lnight.valence.core.model.AttachmentState
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageDirection
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.MessageStatus
import com.lnight.valence.core.model.VoiceMemoPlayerState
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiAction
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-mdpi")
class ConversationVoiceMemoQueueTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Suppress("LongMethod")
    fun completionPlaysOnlyFollowingContiguousMemosFromTheSameSender() {
        val (messages, attachments) =
            listOf(
                MessageDirection.Inbound,
                MessageDirection.Outbound,
                MessageDirection.Inbound,
                MessageDirection.Inbound,
                MessageDirection.Inbound,
            ).toVoiceMemoSequence()
        val paths = attachments.mapNotNull(AttachmentPresentation::localPath)
        val state =
            mutableStateOf(
                ConversationUiState(
                    messages = messages,
                    attachments = attachments,
                    playerState =
                        VoiceMemoPlayerState(
                            isPlaying = true,
                            durationMs = 1_000,
                            filePath = paths[0],
                        ),
                ),
            )
        val playedPaths = mutableListOf<String>()
        composeRule.setContent {
            ValenceTheme(darkTheme = false, dynamicColor = false) {
                ConversationScreen(
                    state = state.value,
                    onAction = { action ->
                        if (action is ConversationUiAction.PlayVoiceMemo) {
                            playedPaths += action.filePath
                            state.value =
                                state.value.copy(
                                    playerState =
                                        VoiceMemoPlayerState(
                                            isPlaying = true,
                                            durationMs = 1_000,
                                            filePath = action.filePath,
                                        ),
                                )
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()

        paths.forEach { path ->
            composeRule.runOnIdle {
                state.value =
                    state.value.copy(
                        playerState =
                            VoiceMemoPlayerState(
                                isPlaying = true,
                                durationMs = 1_000,
                                filePath = path,
                            ),
                    )
            }
            composeRule.waitForIdle()
            composeRule.runOnIdle {
                state.value =
                    state.value.copy(
                        playerState =
                            VoiceMemoPlayerState(
                                currentPositionMs = 1_000,
                                durationMs = 1_000,
                                filePath = path,
                            ),
                    )
            }
            composeRule.waitForIdle()
        }

        assertEquals(paths.drop(3), playedPaths)
    }

    @Test
    fun tappingWaveformStartsPlaybackAtTappedPosition() {
        val (messages, attachments) = listOf(MessageDirection.Inbound).toVoiceMemoSequence()
        val attachment = attachments.single()
        val path = attachment.localPath.orEmpty()
        val state = mutableStateOf(ConversationUiState(messages = messages, attachments = attachments))
        val actions = mutableListOf<ConversationUiAction>()
        composeRule.setContent {
            ValenceTheme(darkTheme = false, dynamicColor = false) {
                ConversationScreen(
                    state = state.value,
                    onAction = { action ->
                        actions += action
                        when (action) {
                            is ConversationUiAction.PlayVoiceMemo -> {
                                state.value =
                                    state.value.copy(
                                        playerState =
                                            VoiceMemoPlayerState(
                                                isPlaying = true,
                                                durationMs = 1_000,
                                                filePath = action.filePath,
                                            ),
                                    )
                            }

                            is ConversationUiAction.SeekVoiceMemo -> {
                                state.value =
                                    state.value.copy(
                                        playerState =
                                            state.value.playerState.copy(currentPositionMs = action.positionMs),
                                    )
                            }

                            else -> {
                                Unit
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()

        composeRule
            .onNodeWithTag(
                "voice-memo-waveform-${attachment.blobId}",
                useUnmergedTree = true,
            ).performTouchInput {
                down(Offset(center.x * 1.5f, center.y))
                up()
            }
        composeRule.waitForIdle()

        assertEquals(
            listOf(
                ConversationUiAction.PlayVoiceMemo(path),
                ConversationUiAction.SeekVoiceMemo(750),
            ),
            actions,
        )
    }

    @Test
    @Suppress("LongMethod")
    fun swipingWaveformStartsPlaybackAtLastSwipedPosition() {
        val (messages, attachments) = listOf(MessageDirection.Inbound).toVoiceMemoSequence()
        val attachment = attachments.single()
        val path = attachment.localPath.orEmpty()
        val state = mutableStateOf(ConversationUiState(messages = messages, attachments = attachments))
        val actions = mutableListOf<ConversationUiAction>()
        composeRule.setContent {
            ValenceTheme(darkTheme = false, dynamicColor = false) {
                ConversationScreen(
                    state = state.value,
                    onAction = { action ->
                        actions += action
                        when (action) {
                            is ConversationUiAction.PlayVoiceMemo -> {
                                state.value =
                                    state.value.copy(
                                        playerState =
                                            VoiceMemoPlayerState(
                                                isPlaying = true,
                                                durationMs = 1_000,
                                                filePath = action.filePath,
                                            ),
                                    )
                            }

                            is ConversationUiAction.SeekVoiceMemo -> {
                                state.value =
                                    state.value.copy(
                                        playerState =
                                            state.value.playerState.copy(currentPositionMs = action.positionMs),
                                    )
                            }

                            else -> {
                                Unit
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()

        composeRule
            .onNodeWithTag(
                "voice-memo-waveform-${attachment.blobId}",
                useUnmergedTree = true,
            ).performTouchInput {
                down(Offset(center.x * 0.5f, center.y))
                moveTo(Offset(center.x * 1.5f, center.y), delayMillis = 150)
                up()
            }
        composeRule.waitForIdle()

        assertEquals(1, actions.count { it is ConversationUiAction.PlayVoiceMemo })
        assertEquals(ConversationUiAction.SeekVoiceMemo(750), actions.last())
    }

    private fun List<MessageDirection>.toVoiceMemoSequence(): Pair<List<Message>, List<AttachmentPresentation>> {
        val messages = mutableListOf<Message>()
        val attachments = mutableListOf<AttachmentPresentation>()
        forEachIndexed { index, direction ->
            val messageId = MessageId("voice-message-$index")
            val blobId = "voice-blob-$index"
            val path = "/attachments/voice-$index.m4a"
            val reference =
                AttachmentReference(
                    blobId = blobId,
                    key = "test-key",
                    contentType = "audio/mp4",
                    sizeBytes = 1_000L,
                    fileName = "voice-$index.m4a",
                    durationMs = 1_000L,
                    waveform = listOf(20, 60, 90),
                )
            messages +=
                Message(
                    id = messageId,
                    conversationId = ConversationId("voice-queue"),
                    direction = direction,
                    status = MessageStatus.Sent,
                    kind = MessageKind.Attachment,
                    body = null,
                    replyToId = null,
                    sentAtMillis = index * 1_000L,
                    serverSeq = index.toLong(),
                    serverTsMillis = null,
                    receivedAtMillis = null,
                    createdAtMillis = index * 1_000L,
                    attachments = listOf(reference),
                )
            attachments +=
                AttachmentPresentation(
                    id = "attachment-$index",
                    messageId = messageId,
                    blobId = blobId,
                    contentType = reference.contentType,
                    sizeBytes = reference.sizeBytes,
                    fileName = reference.fileName,
                    durationMs = reference.durationMs,
                    waveform = reference.waveform,
                    state = AttachmentState.DOWNLOADED,
                    localPath = path,
                    previewBytes = null,
                )
        }
        return messages to attachments
    }
}
