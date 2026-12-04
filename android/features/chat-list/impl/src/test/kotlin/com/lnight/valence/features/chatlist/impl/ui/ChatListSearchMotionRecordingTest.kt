package com.lnight.valence.features.chatlist.impl.ui

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoboVideoOptions
import com.github.takahirom.roborazzi.recordRoboVideo
import com.lnight.valence.core.model.ConnectionState
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.ConversationSummary
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.chatlist.impl.R
import com.lnight.valence.features.chatlist.impl.presentation.ChatListUiAction
import com.lnight.valence.features.chatlist.impl.presentation.ChatListUiState
import kotlinx.coroutines.delay
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-mdpi")
class ChatListSearchMotionRecordingTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Suppress("LongMethod")
    fun recordsChatListSearchBarGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val context = ApplicationProvider.getApplicationContext<Context>()
        val initialState =
            ChatListUiState(
                pinnedConversations = listOf(searchConversation("Maya Chen", pinned = true)),
                recentConversations = listOf(searchConversation("Riley Park")),
                connectionState = ConnectionState.Connected,
                isLoading = false,
            )
        val state = mutableStateOf(initialState)
        composeRule.setContent {
            ChatListSearchMotionTheme {
                ChatListScreen(
                    state = state.value,
                    onAction = { action ->
                        when (action) {
                            ChatListUiAction.ToggleSearch -> {
                                state.value = state.value.copy(searchExpanded = true)
                            }

                            ChatListUiAction.CloseSearch -> {
                                state.value =
                                    initialState.copy(
                                        searchExpanded = false,
                                        searchQuery = "",
                                    )
                            }

                            is ChatListUiAction.UpdateSearchQuery -> {
                                val query = action.value
                                val filtered =
                                    (initialState.pinnedConversations + initialState.recentConversations)
                                        .filter { it.contactDisplayName.contains(query, ignoreCase = true) }
                                state.value =
                                    state.value.copy(
                                        searchQuery = query,
                                        pinnedConversations = filtered.filter { it.pinned },
                                        recentConversations = filtered.filterNot { it.pinned },
                                    )
                            }

                            else -> {
                                Unit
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
            filePath = "build/outputs/roborazzi/chat_list_search_bar.gif",
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            composeRule
                .onNodeWithContentDescription(context.getString(R.string.chat_list_search))
                .performClick()
            delay(450L)
            composeRule
                .onNodeWithContentDescription(context.getString(R.string.chat_list_search_chats))
                .performTextInput("Maya")
            delay(500L)
            composeRule
                .onNodeWithContentDescription(context.getString(R.string.chat_list_clear_search))
                .performClick()
            delay(350L)
            composeRule
                .onNodeWithContentDescription(context.getString(R.string.chat_list_close_search))
                .performClick()
            delay(500L)
        }
    }
}

private fun searchConversation(
    name: String,
    pinned: Boolean = false,
) = ConversationSummary(
    conversationId = ConversationId("conversation-${name.hashCode()}"),
    contactId = ContactId("contact-${name.hashCode()}"),
    contactDisplayName = name,
    contactTrustState = ContactTrustState.VERIFIED,
    lastMessageAtMillis = 10_000L,
    lastMessageKind = MessageKind.Text,
    lastMessagePreview = "Encrypted conversation preview",
    unreadCount = 0,
    pinned = pinned,
    mutedUntilMillis = null,
    hasStaleDeliveryKey = false,
    avatarStyleKey = name.hashCode(),
)

@androidx.compose.runtime.Composable
private fun ChatListSearchMotionTheme(content: @androidx.compose.runtime.Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
        ValenceTheme(darkTheme = false, dynamicColor = false, content = content)
    }
}
