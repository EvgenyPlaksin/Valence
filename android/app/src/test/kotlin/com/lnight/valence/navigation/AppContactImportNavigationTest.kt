package com.lnight.valence.navigation

import android.app.Application
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.features.chatlist.api.AddContactTab
import com.lnight.valence.features.conversation.api.ConversationDestination
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class AppContactImportNavigationTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun startingChatAfterContactImportReturnsToChatListOnBack() {
        composeRule.setContent {
            val navController = rememberNavController()
            NavHost(navController = navController, startDestination = AppRoutes.CHAT_LIST) {
                composable(AppRoutes.CHAT_LIST) {
                    Button(onClick = { navController.navigate(AppRoutes.addContact(AddContactTab.Paste)) }) {
                        Text("Open Add Contact")
                    }
                }
                composable(
                    route = AppRoutes.ADD_CONTACT_PATTERN,
                    arguments = listOf(navArgument(AppRoutes.INITIAL_TAB_ARG) { type = NavType.StringType }),
                ) {
                    Button(
                        onClick = {
                            navController.navigateToConversation(
                                ConversationDestination(ContactId("contact")),
                            )
                        },
                    ) {
                        Text("Start Chat")
                    }
                }
                composable(
                    route = AppRoutes.CONVERSATION_PATTERN,
                    arguments = listOf(navArgument(AppRoutes.CONTACT_ID_ARG) { type = NavType.StringType }),
                ) {
                    Button(onClick = { navController.popBackStack() }) {
                        Text("Back")
                    }
                }
            }
        }

        composeRule.onNodeWithText("Open Add Contact").performClick()
        composeRule.onNodeWithText("Start Chat").performClick()
        composeRule.onNodeWithText("Back").performClick()

        composeRule.onNodeWithText("Open Add Contact").assertExists()
        composeRule.onAllNodesWithText("Start Chat").assertCountEquals(0)
    }
}
