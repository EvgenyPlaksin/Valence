package com.lnight.valence.features.conversation.impl.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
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
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiAction
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiState
import org.junit.Assert.assertEquals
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
class ConversationReplyInteractionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun tappingReplyQuoteRequestsJumpToOriginalMessage() {
        val state = conversationUiState()
        val originalId = state.messages.first().id
        val actions = mutableListOf<ConversationUiAction>()
        composeRule.setContent {
            ValenceTheme {
                ConversationScreen(
                    state = state,
                    onAction = actions::add,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("conversation-reply-quote").performClick()

        assertTrue(actions.contains(ConversationUiAction.JumpToReply(originalId)))
    }

    @Test
    fun jumpHighlightWaitsForCenteredScrollToSettle() {
        val state = conversationUiState()
        val targetId = state.messages.first().id
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            ValenceTheme {
                ConversationScreen(
                    state =
                        state.copy(
                            jumpRequestMessageId = targetId,
                            highlightedMessageId = targetId,
                        ),
                    onAction = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(16L)

        composeRule
            .onAllNodesWithTag("conversation-highlighted-message", useUnmergedTree = true)
            .assertCountEquals(0)
        composeRule.mainClock.advanceTimeBy(2_000L)

        composeRule
            .onNodeWithTag("conversation-highlighted-message", useUnmergedTree = true)
            .assertExists()
    }

    @Test
    fun partialSwipeDoesNotStartReply() {
        val actions = mutableListOf<ConversationUiAction>()
        composeRule.setContent {
            ValenceTheme {
                ConversationScreen(
                    state = conversationUiState(),
                    onAction = actions::add,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()

        composeRule
            .onNodeWithText("A reply")
            .performTouchInput {
                down(center)
                moveTo(center + Offset(28f, 0f), delayMillis = 200)
                up()
            }

        assertTrue(actions.none { it is ConversationUiAction.StartReply })
    }

    @Test
    @Config(qualifiers = "w412dp-h892dp-hdpi")
    fun replyThresholdUsesDpAtHigherDensities() {
        val actions = mutableListOf<ConversationUiAction>()
        composeRule.setContent {
            ValenceTheme {
                ConversationScreen(
                    state = conversationUiState(),
                    onAction = actions::add,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()

        val partialSwipe = with(composeRule.density) { 50.dp.toPx() }
        composeRule
            .onNodeWithText("A reply")
            .performTouchInput {
                down(center)
                moveTo(center + Offset(partialSwipe, 0f), delayMillis = 200)
                up()
            }

        assertTrue(actions.none { it is ConversationUiAction.StartReply })
    }

    @Test
    fun pendingAndFailedMessagesCannotBeRepliedTo() {
        val baseState = conversationUiState()
        val source = baseState.messages.first()
        val message =
            source.copy(
                id = MessageId("unsent"),
                direction = MessageDirection.Outbound,
                body = "Unsent message",
                serverSeq = null,
                serverTsMillis = null,
                receivedAtMillis = null,
            )
        val state = mutableStateOf(baseState)
        val actions = mutableListOf<ConversationUiAction>()
        composeRule.setContent {
            ValenceTheme {
                ConversationScreen(
                    state = state.value,
                    onAction = actions::add,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        listOf(MessageStatus.Pending, MessageStatus.Failed).forEach { status ->
            state.value =
                baseState.copy(
                    messages = listOf(message.copy(status = status)),
                    selectedMessageId = null,
                    isMessageActionsVisible = false,
                )
            composeRule.waitForIdle()
            composeRule
                .onNodeWithText("Unsent message")
                .performTouchInput {
                    down(center)
                    moveTo(center + Offset(80f, 0f), delayMillis = 200)
                    up()
                }
            assertTrue(actions.none { it is ConversationUiAction.StartReply })

            state.value =
                state.value.copy(
                    selectedMessageId = message.id,
                    isMessageActionsVisible = true,
                )
            composeRule.waitForIdle()
            composeRule.onAllNodesWithText("Reply").assertCountEquals(0)
        }
    }

    @Test
    fun clearingReplyHighlightDoesNotScrollTimelineToBottom() {
        val state = mutableStateOf(conversationUiState(includeHistory = true))
        composeRule.setContent {
            ValenceTheme {
                ConversationScreen(
                    state = state.value,
                    onAction = { action ->
                        when (action) {
                            is ConversationUiAction.JumpToReply -> {
                                state.value =
                                    state.value.copy(
                                        highlightedMessageId = action.messageId,
                                        jumpRequestMessageId = action.messageId,
                                    )
                            }

                            ConversationUiAction.ClearMessageHighlight -> {
                                state.value =
                                    state.value.copy(
                                        highlightedMessageId = null,
                                        jumpRequestMessageId = null,
                                    )
                            }

                            else -> {}
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("conversation-reply-quote").performClick()
        composeRule.waitForIdle()
        assertEquals(
            state.value.messages
                .first()
                .id,
            state.value.jumpRequestMessageId,
        )
        composeRule.mainClock.advanceTimeBy(120L)
        composeRule.onNodeWithText("History message 18").assertIsNotDisplayed()
        composeRule
            .onNodeWithTag("conversation-highlighted-message", useUnmergedTree = true)
            .assertExists()

        composeRule.onNodeWithText("History message 1").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("History message 18").assertIsNotDisplayed()
        composeRule
            .onAllNodesWithTag("conversation-highlighted-message", useUnmergedTree = true)
            .assertCountEquals(0)
    }

    private fun conversationUiState(includeHistory: Boolean = false): ConversationUiState {
        val conversationId = ConversationId("conversation")
        return ConversationUiState(
            contact =
                Contact(
                    id = ContactId("contact"),
                    mailboxId = MailboxId("mailbox"),
                    displayName = "Maya",
                    createdAtMillis = 1L,
                    trustState = ContactTrustState.VERIFIED,
                ),
            messages =
                conversationMessages(
                    originalMessage(conversationId),
                    includeHistory,
                ),
        )
    }

    private fun conversationMessages(
        original: Message,
        includeHistory: Boolean,
    ): List<Message> =
        buildList {
            add(original)
            if (includeHistory) {
                repeat(18) { index ->
                    add(
                        original.copy(
                            id = MessageId("history-$index"),
                            body = "History message ${index + 1}",
                            sentAtMillis = index + 2L,
                            serverSeq = index + 2L,
                            serverTsMillis = index + 2L,
                            receivedAtMillis = index + 2L,
                            createdAtMillis = index + 2L,
                        ),
                    )
                }
            }
            add(
                original.copy(
                    id = MessageId("reply"),
                    direction = MessageDirection.Outbound,
                    status = MessageStatus.Sent,
                    body = "A reply",
                    replyToId = original.id,
                    sentAtMillis = 2L,
                    serverSeq = null,
                    serverTsMillis = null,
                    receivedAtMillis = null,
                    createdAtMillis = 2L,
                ),
            )
        }

    private fun originalMessage(conversationId: ConversationId) =
        Message(
            id = MessageId("original"),
            conversationId = conversationId,
            direction = MessageDirection.Inbound,
            status = MessageStatus.Delivered,
            kind = MessageKind.Text,
            body = "Original message",
            replyToId = null,
            sentAtMillis = 1L,
            serverSeq = 1L,
            serverTsMillis = 1L,
            receivedAtMillis = 1L,
            createdAtMillis = 1L,
        )
}
