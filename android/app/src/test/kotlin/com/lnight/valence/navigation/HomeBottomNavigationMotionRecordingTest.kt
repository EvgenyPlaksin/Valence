package com.lnight.valence.navigation

import android.app.Application
import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoboVideoOptions
import com.github.takahirom.roborazzi.RoborazziRule
import com.github.takahirom.roborazzi.recordRoboVideo
import com.lnight.valence.R
import com.lnight.valence.core.uitheme.ValenceTheme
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
@Config(application = Application::class, sdk = [35], qualifiers = "w412dp-h892dp-mdpi")
class HomeBottomNavigationMotionRecordingTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val roborazziRule = RoborazziRule()

    @Test
    fun recordsHomeFabSpeedDialGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val context = ApplicationProvider.getApplicationContext<Context>()
        val gif = Paths.get("build/outputs/roborazzi/home_fab_speed_dial.gif")
        Files.createDirectories(gif.parent)
        Files.deleteIfExists(gif)
        val expanded = mutableStateOf(false)
        composeRule.setContent {
            ValenceTheme(darkTheme = false, dynamicColor = false) {
                HomeBottomNavigation(
                    selectedChats = true,
                    unreadCount = 4,
                    expanded = expanded.value,
                    onChats = {},
                    onContacts = {},
                    onToggleFab = { expanded.value = !expanded.value },
                    onScan = {},
                    onPaste = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = gif.toAbsolutePath().toString(),
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            composeRule
                .onNodeWithContentDescription(
                    context.getString(R.string.app_nav_speed_dial_open),
                ).performClick()
            delay(700L)
        }
        assertTrue("Home FAB speed-dial GIF was not recorded at ${gif.toAbsolutePath()}", gif.toFile().isFile)
    }
}
