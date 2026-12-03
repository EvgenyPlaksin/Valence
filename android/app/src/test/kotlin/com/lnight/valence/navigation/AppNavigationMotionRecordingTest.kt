package com.lnight.valence.navigation

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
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
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiState
import com.lnight.valence.features.conversation.impl.ui.ConversationScreen
import kotlinx.coroutines.delay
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

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-mdpi")
class AppNavigationMotionRecordingTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val roborazziRule = RoborazziRule()

    @Test
    fun recordsChatListToConversationContainerTransformWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val gif = Paths.get("build/outputs/roborazzi/chat_list_to_conversation_transition.gif")
        Files.createDirectories(gif.parent)
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
                ValenceTheme(darkTheme = false, dynamicColor = false) {
                    val navController = rememberNavController()
                    NavHost(
                        navController = navController,
                        startDestination = AppRoutes.CHAT_LIST,
                        modifier = Modifier,
                        enterTransition = { valenceEnterTransition() },
                        exitTransition = { valenceExitTransition() },
                        popEnterTransition = { valencePopEnterTransition() },
                        popExitTransition = { valencePopExitTransition() },
                    ) {
                        composable(AppRoutes.CHAT_LIST) {
                            ChatListScreen(
                                state = chatListState(),
                                onAction = { action ->
                                    if (action is ChatListUiAction.OpenConversation) {
                                        navController.navigate(AppRoutes.conversation(action.contactId))
                                    }
                                },
                            )
                        }
                        composable(
                            route = AppRoutes.CONVERSATION_PATTERN,
                            arguments = listOf(navArgument(AppRoutes.CONTACT_ID_ARG) { type = NavType.StringType }),
                        ) {
                            ConversationScreen(state = conversationState(), onAction = {})
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = gif.toString(),
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            composeRule.onNodeWithText("Maya Chen").performClick()
            delay(900L)
        }

        assertTrue("Navigation GIF was not recorded at ${gif.toAbsolutePath()}", gif.toFile().isFile)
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
                    avatarStyleKey = 5,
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
