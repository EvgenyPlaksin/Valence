package com.lnight.valence.navigation

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.ConversationSummary
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.uitheme.ValenceTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35], qualifiers = "w412dp-h892dp-mdpi")
class HomeBottomNavigationSnapshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val roborazziRule = RoborazziRule()

    @Test
    fun chatsBottomNavigationRendersInLightTheme() = captureNavigation(true, false, "home-chats_light.png")

    @Test
    fun chatsBottomNavigationRendersInDarkTheme() = captureNavigation(true, true, "home-chats_dark.png")

    @Test
    fun contactsBottomNavigationRendersInLightTheme() = captureNavigation(false, false, "home-contacts_light.png")

    @Test
    fun contactsBottomNavigationRendersInDarkTheme() = captureNavigation(false, true, "home-contacts_dark.png")

    @Test
    fun unreadBadgeCapsAtNinetyNinePlus() {
        composeRule.setContent {
            ValenceTheme(darkTheme = false, dynamicColor = false) {
                HomeBottomNavigation(
                    selectedChats = true,
                    unreadCount = 101,
                    expanded = false,
                    onChats = {},
                    onContacts = {},
                    onToggleFab = {},
                    onScan = {},
                    onPaste = {},
                )
            }
        }

        composeRule.onNodeWithText("99+", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onRoot().captureRoboImage("src/test/snapshots/images/navigation/home-chats-overflow_light.png")
    }

    @Test
    fun mutedUnreadMessagesAreExcludedFromChatsBadge() {
        val unreadCount =
            chatsTabUnreadCount(
                listOf(
                    conversationSummary("muted", unreadCount = 5, isMuted = true),
                    conversationSummary("unmuted", unreadCount = 2, isMuted = false),
                ),
            )
        composeRule.setContent {
            ValenceTheme(darkTheme = false, dynamicColor = false) {
                HomeBottomNavigation(
                    selectedChats = true,
                    unreadCount = unreadCount,
                    expanded = false,
                    onChats = {},
                    onContacts = {},
                    onToggleFab = {},
                    onScan = {},
                    onPaste = {},
                )
            }
        }

        assertEquals(2, unreadCount)
        composeRule.onNodeWithText("2", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("7", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun homeNavigationIsHiddenForMessageRequestScreens() {
        assertFalse(shouldShowHomeBottomNavigation(AppRoutes.CHAT_LIST, messageRequestsVisible = true))
        assertTrue(shouldShowHomeBottomNavigation(AppRoutes.CHAT_LIST, messageRequestsVisible = false))
        assertTrue(shouldShowHomeBottomNavigation(AppRoutes.CONTACTS, messageRequestsVisible = true))
    }

    @Test
    fun allMutedUnreadMessagesHideChatsBadge() {
        val unreadCount =
            chatsTabUnreadCount(
                listOf(conversationSummary("muted", unreadCount = 5, isMuted = true)),
            )
        composeRule.setContent {
            ValenceTheme(darkTheme = false, dynamicColor = false) {
                HomeBottomNavigation(
                    selectedChats = true,
                    unreadCount = unreadCount,
                    expanded = false,
                    onChats = {},
                    onContacts = {},
                    onToggleFab = {},
                    onScan = {},
                    onPaste = {},
                )
            }
        }

        composeRule.onNodeWithText("5", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun expandedHomeFabRendersOptionsAndScrim() {
        composeRule.setContent {
            ValenceTheme(darkTheme = false, dynamicColor = false) {
                HomeBottomNavigation(
                    selectedChats = true,
                    unreadCount = 4,
                    expanded = true,
                    onChats = {},
                    onContacts = {},
                    onToggleFab = {},
                    onScan = {},
                    onPaste = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Scan Invite QR").assertIsDisplayed()
        composeRule.onNodeWithText("Paste Invite Link").assertIsDisplayed()
        composeRule.onRoot().captureRoboImage("src/test/snapshots/images/navigation/home-fab-expanded_light.png")
    }

    @Test
    fun navigationBarLeavesRoomForItsContentsAndSystemInsets() {
        composeRule.setContent {
            ValenceTheme(darkTheme = false, dynamicColor = false) {
                HomeBottomNavigation(
                    selectedChats = true,
                    unreadCount = 0,
                    expanded = false,
                    onChats = {},
                    onContacts = {},
                    onToggleFab = {},
                    onScan = {},
                    onPaste = {},
                )
            }
        }

        val navigationBarTop =
            composeRule
                .onNodeWithTag("home-bottom-navigation")
                .fetchSemanticsNode()
                .boundsInRoot
                .top
        val chatsItemTop =
            composeRule
                .onNodeWithTag("home-nav-chats-item")
                .fetchSemanticsNode()
                .boundsInRoot
                .top

        composeRule.onNodeWithTag("home-bottom-navigation").assertHeightIsEqualTo(80.dp)
        assertTrue(
            chatsItemTop - navigationBarTop >= with(composeRule.density) { 8.dp.toPx() },
        )
    }

    @Test
    @Config(sdk = [29])
    fun navigationItemsKeepTheirDefaultPositionBeforeEdgeToEdgeEnforcement() {
        composeRule.setContent {
            ValenceTheme(darkTheme = false, dynamicColor = false) {
                HomeBottomNavigation(
                    selectedChats = true,
                    unreadCount = 0,
                    expanded = false,
                    onChats = {},
                    onContacts = {},
                    onToggleFab = {},
                    onScan = {},
                    onPaste = {},
                )
            }
        }

        val navigationBarTop =
            composeRule
                .onNodeWithTag("home-bottom-navigation")
                .fetchSemanticsNode()
                .boundsInRoot
                .top
        val chatsItemTop =
            composeRule
                .onNodeWithTag("home-nav-chats-item")
                .fetchSemanticsNode()
                .boundsInRoot
                .top

        assertTrue(
            chatsItemTop - navigationBarTop < with(composeRule.density) { 1.dp.toPx() },
        )
    }

    @Test
    fun tappingHomeFabExpandsOptions() {
        val expanded = mutableStateOf(false)
        composeRule.setContent {
            ValenceTheme(darkTheme = false, dynamicColor = false) {
                HomeBottomNavigation(
                    selectedChats = true,
                    unreadCount = 0,
                    expanded = expanded.value,
                    onChats = {},
                    onContacts = {},
                    onToggleFab = { expanded.value = !expanded.value },
                    onScan = {},
                    onPaste = {},
                )
            }
        }

        composeRule.onNodeWithTag("home-add-contact-fab").performClick()
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.onNodeWithText("Scan Invite QR").assertIsDisplayed()
        composeRule.onNodeWithText("Paste Invite Link").assertIsDisplayed()
    }

    @Test
    fun hidesAddContactFabWhenDetailsAreVisible() {
        composeRule.setContent {
            ValenceTheme(darkTheme = false, dynamicColor = false) {
                HomeBottomNavigation(
                    selectedChats = true,
                    unreadCount = 0,
                    expanded = false,
                    fabVisible = false,
                    onChats = {},
                    onContacts = {},
                    onToggleFab = {},
                    onScan = {},
                    onPaste = {},
                )
            }
        }

        composeRule.onAllNodesWithTag("home-add-contact-fab").assertCountEquals(0)
        composeRule.onNodeWithTag("home-bottom-navigation").assertIsDisplayed()
    }

    private fun captureNavigation(
        selectedChats: Boolean,
        darkTheme: Boolean,
        fileName: String,
    ) {
        composeRule.setContent {
            ValenceTheme(darkTheme = darkTheme, dynamicColor = false) {
                HomeBottomNavigation(
                    selectedChats = selectedChats,
                    unreadCount = 4,
                    expanded = false,
                    onChats = {},
                    onContacts = {},
                    onToggleFab = {},
                    onScan = {},
                    onPaste = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("src/test/snapshots/images/navigation/$fileName")
    }

    private fun conversationSummary(
        name: String,
        unreadCount: Int,
        isMuted: Boolean,
    ) = ConversationSummary(
        conversationId = ConversationId("conversation-$name"),
        contactId = ContactId("contact-$name"),
        contactDisplayName = name,
        contactTrustState = ContactTrustState.TOFU,
        lastMessageAtMillis = null,
        lastMessageKind = MessageKind.Text,
        lastMessagePreview = null,
        unreadCount = unreadCount,
        pinned = false,
        mutedUntilMillis = if (isMuted) 1L else null,
        hasStaleDeliveryKey = false,
        avatarStyleKey = name.hashCode(),
    )
}
