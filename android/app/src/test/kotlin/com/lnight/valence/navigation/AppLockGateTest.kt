package com.lnight.valence.navigation

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.fragment.app.FragmentActivity
import com.lnight.valence.core.model.AppPreferences
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.settings.api.AppLockCapability
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class AppLockGateTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `locked overlay hides retained content from accessibility`() {
        val activity = Robolectric.buildActivity(FragmentActivity::class.java).setup().get()
        val preferences = AppPreferences(appLockEnabled = true)
        val controller = AppLockController(ElapsedRealtimeClock { 0L })

        composeRule.setContent {
            ValenceTheme(darkTheme = false, dynamicColor = false) {
                AppLockGate(
                    activity = activity,
                    preferences = preferences,
                    capability = AppLockCapability { true },
                    controller = controller,
                ) {
                    Text("Notification conversation")
                }
            }
        }

        composeRule.onNodeWithText("Valence is locked").assertExists()
        composeRule.onNodeWithText("Notification conversation").assertDoesNotExist()
        activity.finish()
    }
}
