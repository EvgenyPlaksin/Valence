package com.lnight.valence.features.conversation.impl.ui

import android.content.Context
import android.view.WindowInsets
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.filters.SdkSuppress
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
import com.lnight.valence.features.conversation.impl.R
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@SdkSuppress(minSdkVersion = 30)
class ConversationImeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun conversationContextAndComposerRemainVisibleWhenKeyboardOpens() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        composeRule.setContent {
            ValenceTheme(dynamicColor = false) {
                ConversationScreen(
                    state = conversationWithPendingMessage(),
                    onAction = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        val composerDescription = context.getString(R.string.conversation_compose_message)
        composeRule
            .onNodeWithContentDescription(composerDescription)
            .performClick()
            .performTextInput("draft")
        composeRule.waitUntil(5_000) {
            composeRule.activity.window.decorView.rootWindowInsets
                ?.isVisible(WindowInsets.Type.ime()) == true
        }

        composeRule.onNodeWithText("Alice").assertIsDisplayed()
        composeRule.onNodeWithText("Hello Alice").assertIsDisplayed()
        composeRule.onNodeWithContentDescription(composerDescription).assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.conversation_send))
            .assertIsDisplayed()

        val imeBottom =
            composeRule.activity.window.decorView.rootWindowInsets
                .getInsets(WindowInsets.Type.ime())
                .bottom
        val keyboardTop = composeRule.activity.window.decorView.height - imeBottom
        val composerBottom =
            composeRule
                .onNodeWithContentDescription(composerDescription)
                .fetchSemanticsNode()
                .boundsInWindow
                .bottom
        assertTrue(composerBottom <= keyboardTop)
    }

    private fun conversationWithPendingMessage(): ConversationUiState {
        val contactId = ContactId("alice")
        val conversationId = ConversationId("conversation")
        return ConversationUiState(
            contactId = contactId,
            contact =
                Contact(
                    id = contactId,
                    mailboxId = MailboxId("mbx_test_contact"),
                    displayName = "Alice",
                    createdAtMillis = 1L,
                    trustState = ContactTrustState.TOFU,
                ),
            messages =
                listOf(
                    Message(
                        id = MessageId("message-hello"),
                        conversationId = conversationId,
                        direction = MessageDirection.Outbound,
                        status = MessageStatus.Pending,
                        kind = MessageKind.Text,
                        body = "Hello Alice",
                        replyToId = null,
                        sentAtMillis = 1_000L,
                        serverSeq = null,
                        serverTsMillis = null,
                        receivedAtMillis = null,
                        createdAtMillis = 1_000L,
                    ),
                ),
        )
    }
}
