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
import com.lnight.valence.features.chatlist.impl.presentation.ChatListUiAction
import com.lnight.valence.features.chatlist.impl.presentation.ChatListUiState
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-mdpi")
class ChatListFabMotionRecordingTest {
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
    fun recordsChatListFabSpeedDialGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val context = ApplicationProvider.getApplicationContext<Context>()
        val state =
            mutableStateOf(
                ChatListUiState(
                    pinnedConversations =
                        listOf(
                            conversation("Maya Chen", ContactTrustState.VERIFIED, pinned = true, unread = 2),
                        ),
                    recentConversations =
                        listOf(
                            conversation(
                                "Riley Park",
                                ContactTrustState.CHANGED,
                                stale = true,
                                preview = "Recent message",
                            ),
                            conversation("Sam Rivera", ContactTrustState.TOFU, stale = true),
                            conversation("Noor Ali", ContactTrustState.TOFU, muted = true, unread = 1),
                        ),
                    connectionState = ConnectionState.Connected,
                    isLoading = false,
                ),
            )
        composeRule.setContent {
            ChatListMotionTheme {
                ChatListScreen(
                    state = state.value,
                    onAction = { action ->
                        if (action == ChatListUiAction.ToggleFab) {
                            state.value = state.value.copy(isFabExpanded = !state.value.isFabExpanded)
                        }
                    },
                    modifier = Modifier,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = "build/outputs/roborazzi/chat_list_fab_speed_dial.gif",
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            composeRule
                .onNodeWithContentDescription(
                    context.getString(com.lnight.valence.features.chatlist.impl.R.string.chat_list_new_contact),
                ).performClick()
            delay(700L)
        }
    }
}

private fun conversation(
    name: String,
    trust: ContactTrustState,
    pinned: Boolean = false,
    stale: Boolean = false,
    muted: Boolean = false,
    unread: Int = 0,
    preview: String? = null,
) = ConversationSummary(
    conversationId = ConversationId("conversation-${name.hashCode()}"),
    contactId = ContactId("contact-${name.hashCode()}"),
    contactDisplayName = name,
    contactTrustState = trust,
    lastMessageAtMillis = 10_000L,
    lastMessageKind = MessageKind.Text,
    lastMessagePreview = preview ?: "Encrypted conversation preview",
    unreadCount = unread,
    pinned = pinned,
    mutedUntilMillis = if (muted) 20_000L else null,
    hasStaleDeliveryKey = stale,
    avatarStyleKey = name.hashCode(),
)

@androidx.compose.runtime.Composable
private fun ChatListMotionTheme(content: @androidx.compose.runtime.Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
        ValenceTheme(darkTheme = false, dynamicColor = false, content = content)
    }
}
