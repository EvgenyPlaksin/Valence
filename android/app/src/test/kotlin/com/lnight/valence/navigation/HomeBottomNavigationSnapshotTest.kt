package com.lnight.valence.navigation

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RoborazziRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.lnight.valence.core.uitheme.ValenceTheme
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
}
