package com.lnight.valence.navigation

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.RoborazziRule
import com.lnight.valence.R
import com.lnight.valence.core.uitheme.ValenceTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35], qualifiers = "w412dp-h892dp-mdpi")
class HomeBottomNavigationMotionRecordingTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val roborazziRule = RoborazziRule()

    @Test
    fun capturesHomeFabMotionFramesWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val context = ApplicationProvider.getApplicationContext<Context>()
        val frameDirectory = Paths.get("build/outputs/roborazzi/home_fab_frames")
        Files.createDirectories(frameDirectory)
        Files.list(frameDirectory).use { files -> files.forEach(Files::deleteIfExists) }
        val expanded = mutableStateOf(false)
        composeRule.mainClock.autoAdvance = false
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
        composeRule.mainClock.advanceTimeBy(16L)
        val closedFrame = captureFrame(frameDirectory, 0)
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.app_nav_speed_dial_open))
            .performClick()
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(16L)
        composeRule.onNodeWithContentDescription(context.getString(R.string.app_nav_speed_dial_close)).assertExists()
        val openFrames =
            List(15) { index ->
                composeRule.mainClock.advanceTimeBy(50L, ignoreFrameDuration = true)
                captureFrame(frameDirectory, index + 1)
            }
        assertFalse("Home FAB did not animate", closedFrame.sameAs(openFrames.last()))
        assertTrue(Files.exists(frameDirectory.resolve("frame_015.png")))
    }

    private fun captureFrame(
        directory: Path,
        index: Int,
    ): Bitmap {
        val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
        val path = directory.resolve("frame_${index.toString().padStart(3, '0')}.png")
        Files.newOutputStream(path).use { output ->
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
        }
        return bitmap
    }
}
