package com.lnight.valence.core.uitheme.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.lnight.valence.core.uitheme.ValenceTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [35], qualifiers = "w412dp-h892dp-mdpi")
class ValenceAvatarMailboxStyleSnapshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val roborazziRule = RoborazziRule()

    @Test
    fun syntheticMailboxIdsRenderEveryEmblemStyle() {
        val styles = TEST_MAILBOX_IDS.map { valenceAvatarStyle(it) }

        assertEquals(ValenceAvatarShape.entries.toSet(), styles.map { it.shape }.toSet())
        assertEquals(ValencePastel.entries.toSet(), styles.map { it.pastel }.toSet())

        composeRule.setContent {
            ValenceTheme(darkTheme = false, dynamicColor = false) {
                MailboxStyleSnapshot()
            }
        }
        composeRule.waitForIdle()

        composeRule.onRoot().captureRoboImage("src/test/snapshots/images/avatar/mailbox_id_styles.png")
    }

    @Composable
    private fun MailboxStyleSnapshot() {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TEST_MAILBOX_IDS.forEach { mailboxId ->
                val style = valenceAvatarStyle(mailboxId)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ValenceContactEmblem(
                        displayName = "Test Contact",
                        avatarStyle = style,
                        size = 72.dp,
                    )
                    Column {
                        Text(mailboxId, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${style.shape} / ${style.pastel}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }

    private companion object {
        val TEST_MAILBOX_IDS =
            listOf(
                "mbx_test_style_1",
                "mbx_test_style_2",
                "mbx_test_style_3",
                "mbx_test_style_4",
                "mbx_test_style_0",
            )
    }
}
