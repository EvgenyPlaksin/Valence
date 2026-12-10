package com.lnight.valence.features.contacts.impl.ui

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoboVideoOptions
import com.github.takahirom.roborazzi.RoborazziRule
import com.github.takahirom.roborazzi.recordRoboVideo
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactDirectoryEntry
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.contacts.impl.R
import com.lnight.valence.features.contacts.impl.domain.ContactSection
import com.lnight.valence.features.contacts.impl.presentation.ContactsUiState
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
class ContactsMotionRecordingTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val roborazziRule = RoborazziRule()

    @Test
    fun recordsContactsFastScrollGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val context = ApplicationProvider.getApplicationContext<Context>()
        val gif = Paths.get("build/outputs/roborazzi/contacts_fast_scroll.gif")
        Files.createDirectories(gif.parent)
        Files.deleteIfExists(gif)
        val state = populatedState()
        composeRule.setContent {
            ContactsMotionTheme {
                ContactsScreen(
                    state = state,
                    onAction = {},
                    onAddContact = {},
                    onSettings = {},
                    onOpenContact = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()

        val rail =
            composeRule.onNodeWithContentDescription(
                context.getString(R.string.contacts_fast_scroll_description),
            )
        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = gif.toAbsolutePath().toString(),
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            rail.performTouchInput { down(Offset(center.x, 1f)) }
            delay(500L)
            repeat(8) {
                rail.performTouchInput { moveBy(Offset(0f, 18f)) }
                delay(70L)
            }
            delay(350L)
            rail.performTouchInput { up() }
            delay(600L)
        }
        assertTrue("Contacts fast-scroll GIF was not recorded at ${gif.toAbsolutePath()}", gif.toFile().isFile)
    }

    private fun populatedState(): ContactsUiState {
        val entries =
            listOf(
                entry("1", "Alice", favorite = true),
                entry("2", "Élodie", favorite = false),
                entry("3", "123 Studio", favorite = false),
            )
        return ContactsUiState(
            directory = entries,
            sections =
                listOf(
                    ContactSection('A', listOf(entries[0])),
                    ContactSection('E', listOf(entries[1])),
                    ContactSection('#', listOf(entries[2])),
                ),
            blockedContacts = listOf(entries[0].contact),
            isLoading = false,
        )
    }

    private fun entry(
        id: String,
        name: String,
        favorite: Boolean,
    ) = ContactDirectoryEntry(
        contact =
            Contact(
                id = ContactId(id),
                mailboxId = MailboxId("mbx_$id"),
                displayName = name,
                createdAtMillis = 1,
                trustState = ContactTrustState.VERIFIED,
            ),
        favorite = favorite,
        conversationId = null,
        mutedUntilMillis = null,
    )
}

@androidx.compose.runtime.Composable
private fun ContactsMotionTheme(content: @androidx.compose.runtime.Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
        ValenceTheme(darkTheme = false, dynamicColor = false, content = content)
    }
}
