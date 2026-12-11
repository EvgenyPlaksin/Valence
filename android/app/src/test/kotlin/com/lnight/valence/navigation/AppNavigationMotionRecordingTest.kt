package com.lnight.valence.navigation

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoboVideoOptions
import com.github.takahirom.roborazzi.RoborazziRule
import com.github.takahirom.roborazzi.recordRoboVideo
import com.lnight.valence.core.model.ConnectionState
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.ConversationSummary
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.chatlist.impl.presentation.ChatListUiAction
import com.lnight.valence.features.chatlist.impl.presentation.ChatListUiState
import com.lnight.valence.features.chatlist.impl.ui.ChatListScreen
import com.lnight.valence.features.conversation.api.ConversationDestination
import com.lnight.valence.features.conversation.api.ConversationTransitionOrigin
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiState
import com.lnight.valence.features.conversation.impl.ui.ConversationScreen
import kotlinx.coroutines.delay
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.nio.file.Files
import java.nio.file.Paths
import java.util.concurrent.atomic.AtomicReference

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35], qualifiers = "w412dp-h892dp-mdpi")
class AppNavigationMotionRecordingTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val roborazziRule = RoborazziRule()

    @Test
    fun openingChatCapturesTheVisibleRowBounds() {
        val action = AtomicReference<ChatListUiAction?>()
        composeRule.setContent {
            ValenceTheme(darkTheme = false, dynamicColor = false) {
                ChatListScreen(state = chatListState(), onAction = action::set)
            }
        }
        composeRule.waitForIdle()

        composeRule
            .onNodeWithContentDescription("Maya Chen. Encrypted conversation preview")
            .performClick()
        composeRule.waitForIdle()

        val openConversation = action.get() as? ChatListUiAction.OpenConversation
        assertNotNull("Conversation row did not produce an open action", openConversation)
        assertNotNull("Conversation row did not provide its bounds", openConversation?.transitionOrigin)
    }

    @Test
    fun recordsChatListToConversationContainerTransformWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val gif = Paths.get("build/outputs/roborazzi/chat_list_to_conversation_transition.gif")
        Files.createDirectories(gif.parent)
        Files.deleteIfExists(gif)
        val pendingConversation = mutableStateOf<ConversationDestination?>(null)
        composeRule.setContent { NavigationMotionContent(pendingConversation) }
        composeRule.waitForIdle()

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = gif.toAbsolutePath().toString(),
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            val bounds =
                composeRule
                    .onNodeWithContentDescription("Maya Chen. Encrypted conversation preview")
                    .assertHasClickAction()
                    .fetchSemanticsNode()
                    .boundsInRoot
            composeRule.runOnIdle {
                pendingConversation.value =
                    ConversationDestination(
                        contactId = ContactId("maya"),
                        transitionOrigin =
                            ConversationTransitionOrigin(
                                left = bounds.left,
                                top = bounds.top,
                                right = bounds.right,
                                bottom = bounds.bottom,
                            ),
                    )
            }
            delay(900L)
            composeRule.onNodeWithText("Encrypted chat with Maya Chen").assertExists()
        }

        assertTrue("Navigation GIF was not recorded at ${gif.toAbsolutePath()}", gif.toFile().isFile)
    }
}

@Composable
private fun NavigationMotionContent(pendingConversation: MutableState<ConversationDestination?>) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
        ValenceTheme(darkTheme = false, dynamicColor = false) {
            val navController = rememberNavController()
            val slideOffsetPx = with(LocalDensity.current) { 40.dp.roundToPx() }
            LaunchedEffect(pendingConversation.value) {
                val destination = pendingConversation.value ?: return@LaunchedEffect
                delay(220L)
                if (pendingConversation.value == destination) {
                    navController.navigate(AppRoutes.conversation(destination.contactId))
                }
            }
            Box(Modifier.fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = AppRoutes.CHAT_LIST,
                    modifier = Modifier.fillMaxSize(),
                    enterTransition = {
                        valenceEnterTransition(pendingConversation.value != null, slideOffsetPx)
                    },
                    exitTransition = {
                        valenceExitTransition(pendingConversation.value != null, slideOffsetPx)
                    },
                    popEnterTransition = { valencePopEnterTransition(slideOffsetPx) },
                    popExitTransition = { valencePopExitTransition(slideOffsetPx) },
                ) {
                    composable(AppRoutes.CHAT_LIST) {
                        ChatListScreen(state = chatListState(), onAction = {})
                    }
                    composable(
                        route = AppRoutes.CONVERSATION_PATTERN,
                        arguments = listOf(navArgument(AppRoutes.CONTACT_ID_ARG) { type = NavType.StringType }),
                    ) {
                        ConversationScreen(state = conversationState(), onAction = {})
                    }
                }
                ConversationMorphOverlay(
                    origin = pendingConversation.value?.transitionOrigin,
                    onFinished = { origin ->
                        if (pendingConversation.value?.transitionOrigin == origin) pendingConversation.value = null
                    },
                )
            }
        }
    }
}

private fun chatListState() =
    ChatListUiState(
        recentConversations =
            listOf(
                ConversationSummary(
                    conversationId = ConversationId("conversation-maya"),
                    contactId = ContactId("maya"),
                    contactDisplayName = "Maya Chen",
                    contactTrustState = ContactTrustState.VERIFIED,
                    lastMessageAtMillis = 1_000L,
                    lastMessageKind = MessageKind.Text,
                    lastMessagePreview = "Encrypted conversation preview",
                    unreadCount = 0,
                    pinned = false,
                    mutedUntilMillis = null,
                    hasStaleDeliveryKey = false,
                    avatarStyleKey = MailboxId("mbx_maya").value.hashCode(),
                ),
            ),
        connectionState = ConnectionState.Connected,
        isLoading = false,
    )

private fun conversationState() =
    ConversationUiState(
        contactId = ContactId("maya"),
        contact =
            Contact(
                id = ContactId("maya"),
                mailboxId = MailboxId("mbx_maya"),
                displayName = "Maya Chen",
                createdAtMillis = 1_000L,
                trustState = ContactTrustState.VERIFIED,
            ),
    )
