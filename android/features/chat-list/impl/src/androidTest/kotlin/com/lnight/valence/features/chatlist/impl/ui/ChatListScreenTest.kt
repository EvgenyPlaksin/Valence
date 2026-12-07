package com.lnight.valence.features.chatlist.impl.ui

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.lnight.valence.core.model.ConnectionState
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.chatlist.api.AddContactTab
import com.lnight.valence.features.chatlist.impl.R
import com.lnight.valence.features.chatlist.impl.presentation.ChatListUiAction
import com.lnight.valence.features.chatlist.impl.presentation.ChatListUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ChatListScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun fabShowsBothInvitePathsAndDispatchesSelectedTab() {
        val actions = mutableListOf<ChatListUiAction>()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val state = mutableStateOf(ChatListUiState(connectionState = ConnectionState.Connected, isLoading = false))
        composeRule.setContent {
            ValenceTheme(dynamicColor = false) {
                ChatListScreen(
                    state = state.value,
                    onAction = { action ->
                        actions.add(action)
                        if (action == ChatListUiAction.ToggleFab) {
                            state.value = state.value.copy(isFabExpanded = true)
                        }
                    },
                )
            }
        }

        composeRule.onNodeWithContentDescription(context.getString(R.string.chat_list_new_contact)).performClick()
        composeRule.mainClock.advanceTimeBy(900L)
        composeRule.onNodeWithText(context.getString(R.string.chat_list_scan_invite_qr)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.chat_list_paste_invite_link)).performClick()

        assertEquals(
            listOf(
                ChatListUiAction.ToggleFab,
                ChatListUiAction.AddContact(AddContactTab.Paste),
            ),
            actions,
        )
    }

    @Test
    fun connectionTooltipAndSearchControlsHaveLocalizedDescriptions() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        composeRule.setContent {
            ValenceTheme(dynamicColor = false) {
                ChatListScreen(
                    state = ChatListUiState(connectionState = ConnectionState.Connected, isLoading = false),
                    onAction = {},
                )
            }
        }

        composeRule
            .onNodeWithContentDescription(
                context.getString(
                    R.string.chat_list_connection_status,
                    context.getString(R.string.chat_list_connection_connected),
                ),
            ).performClick()
        composeRule.onNodeWithText(context.getString(R.string.chat_list_connection_connected)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(context.getString(R.string.chat_list_search)).assertIsDisplayed()
    }

    @Test
    fun unknownSenderRequestIndicatorOpensPasteInviteFlow() {
        val actions = mutableListOf<ChatListUiAction>()
        val context = ApplicationProvider.getApplicationContext<Context>()
        composeRule.setContent {
            ValenceTheme(dynamicColor = false) {
                ChatListScreen(
                    state =
                        ChatListUiState(
                            connectionState = ConnectionState.Connected,
                            isLoading = false,
                            unknownSenderRequestCount = 1,
                        ),
                    onAction = actions::add,
                )
            }
        }

        composeRule
            .onNodeWithText(
                context.resources.getQuantityString(R.plurals.chat_list_unknown_sender_requests, 1, 1),
            ).assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.chat_list_request_indicator_action))
            .performClick()

        assertEquals(
            listOf(ChatListUiAction.AddContact(AddContactTab.Paste)),
            actions,
        )
    }
}
