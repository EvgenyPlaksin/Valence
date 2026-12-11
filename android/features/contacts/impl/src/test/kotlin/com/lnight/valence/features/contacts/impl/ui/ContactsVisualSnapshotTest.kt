package com.lnight.valence.features.contacts.impl.ui

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.RoborazziRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactDirectoryEntry
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.contacts.impl.R
import com.lnight.valence.features.contacts.impl.domain.ContactSection
import com.lnight.valence.features.contacts.impl.presentation.ContactsUiState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-mdpi")
class ContactsVisualSnapshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val roborazziRule = RoborazziRule()

    @Test
    fun contactsEmptyRendersInLightTheme() =
        captureContacts(ContactsUiState(isLoading = false), false, "contacts/empty_light.png", animationTimeMillis = 0L)

    @Test
    fun contactsEmptyRendersInDarkTheme() =
        captureContacts(ContactsUiState(isLoading = false), true, "contacts/empty_dark.png", animationTimeMillis = 0L)

    @Test
    fun contactsEmptyWithBlockedContactRendersInDarkTheme() =
        captureContacts(
            ContactsUiState(blockedContacts = listOf(blockedContact()), isLoading = false),
            true,
            "contacts/empty_blocked_dark.png",
            animationTimeMillis = 0L,
        )

    @Test
    fun blockedContactsSheetRendersBlockedContactInDarkTheme() {
        captureContacts(
            ContactsUiState(
                blockedContacts = listOf(blockedContact()),
                blockedSheetVisible = true,
                isLoading = false,
            ),
            true,
            "contacts/blocked_sheet_dark.png",
            animationTimeMillis = 900L,
        )
        composeRule.onNodeWithText("Kai Turner").assertIsDisplayed()
        composeRule.onNodeWithText("Unblock").assertIsDisplayed()
    }

    @Test
    fun contactsPopulatedRendersInLightTheme() =
        captureContacts(populatedState(), false, "contacts/populated_light.png")

    @Test
    fun contactsPopulatedRendersInDarkTheme() = captureContacts(populatedState(), true, "contacts/populated_dark.png")

    @Test
    fun contactsActionsRendersInLightTheme() =
        captureContacts(
            populatedState().copy(
                selectedContact = populatedState().directory.first(),
                actionsVisible = true,
            ),
            false,
            "contacts/actions_light.png",
        )

    @Test
    fun contactsActionsSheetKeepsItsDragHandleBelowTheTopEdge() {
        val state =
            populatedState().copy(
                selectedContact = populatedState().directory.first(),
                actionsVisible = true,
            )
        composeRule.setContent {
            ValenceTheme(darkTheme = false, dynamicColor = false) {
                ContactsScreen(
                    state = state,
                    onAction = {},
                    onAddContact = {},
                    onSettings = {},
                    onOpenContact = {},
                )
            }
        }
        composeRule.waitForIdle()

        val containerTop =
            composeRule
                .onNodeWithTag("contacts-sheet-drag-handle-container", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
                .top
        val handleTop =
            composeRule
                .onNodeWithTag("contacts-sheet-drag-handle", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
                .top
        val minimumTopPadding = 16.dp
        assertTrue(handleTop - containerTop >= minimumTopPadding)
        composeRule.onNodeWithTag("contacts-action-sheet-header").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w892dp-h412dp-land-mdpi")
    fun contactsActionsCanScrollToDeleteInLandscape() {
        val state =
            populatedState().copy(
                selectedContact = populatedState().directory.first(),
                actionsVisible = true,
            )
        composeRule.setContent {
            ValenceTheme(darkTheme = false, dynamicColor = false) {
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

        composeRule
            .onNodeWithTag("contacts-action-sheet-content")
            .performTouchInput { swipeUp() }
        composeRule.onNodeWithText("Delete contact").assertIsDisplayed()
        composeRule.onRoot().captureRoboImage(snapshotPath("contacts/actions_landscape.png"))
    }

    @Test
    fun contactsFastScrollShowsActiveLetter() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        composeRule.setContent {
            ValenceTheme(darkTheme = false, dynamicColor = false) {
                ContactsScreen(
                    state = populatedState(),
                    onAction = {},
                    onAddContact = {},
                    onSettings = {},
                    onOpenContact = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        val rail =
            composeRule.onNodeWithContentDescription(
                context.getString(R.string.contacts_fast_scroll_description),
            )
        rail.performTouchInput {
            down(Offset(center.x, 1f))
            moveBy(Offset(0f, 20f), delayMillis = 50)
        }
        composeRule.mainClock.advanceTimeBy(300)
        composeRule.onNodeWithTag("contacts-fast-scroll-active-letter").assertExists()
        composeRule.onRoot().captureRoboImage(snapshotPath("contacts/fast-scroll-active_light.png"))
        rail.performTouchInput { up() }
    }

    @Test
    fun activeContactsTabRequestScrollsToTop() {
        val entries = ('A'..'Z').mapIndexed { index, letter -> entry("scroll-$index", "Contact $letter", false) }
        val state =
            ContactsUiState(
                directory = entries,
                sections =
                    entries.mapIndexed { index, contact ->
                        ContactSection(('A'..'Z').elementAt(index), listOf(contact))
                    },
                isLoading = false,
            )
        val scrollRequest = mutableIntStateOf(0)
        composeRule.setContent {
            ValenceTheme(darkTheme = false, dynamicColor = false) {
                ContactsScreen(
                    state = state,
                    onAction = {},
                    onAddContact = {},
                    onSettings = {},
                    onOpenContact = {},
                    scrollToTopRequest = scrollRequest.intValue,
                )
            }
        }

        composeRule.onNodeWithTag("contacts-directory-list").performScrollToIndex(20)
        composeRule.runOnIdle { scrollRequest.intValue += 1 }
        composeRule.onNodeWithTag("contacts-section-header-A").assertIsDisplayed()
    }

    private fun populatedState(): ContactsUiState {
        val entries =
            listOf(
                entry("1", "Alice", favorite = true),
                entry("2", "Élodie", favorite = false),
                entry("3", "123 Studio", favorite = false),
            )
        val sections =
            listOf(
                ContactSection('A', listOf(entries[0])),
                ContactSection('E', listOf(entries[1])),
                ContactSection('#', listOf(entries[2])),
            )
        return ContactsUiState(
            directory = entries,
            sections = sections,
            blockedContacts = listOf(entries[0].contact),
            isLoading = false,
        )
    }

    private fun blockedContact() =
        Contact(
            id = ContactId("blocked-1"),
            mailboxId = MailboxId("mbx_blocked_1"),
            displayName = "Kai Turner",
            createdAtMillis = 1,
            trustState = ContactTrustState.VERIFIED,
            blocked = true,
        )

    private fun entry(
        id: String,
        name: String,
        favorite: Boolean,
    ): ContactDirectoryEntry =
        ContactDirectoryEntry(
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

    private fun captureContacts(
        state: ContactsUiState,
        darkTheme: Boolean,
        fileName: String,
        animationTimeMillis: Long? = null,
    ) {
        if (animationTimeMillis != null) {
            composeRule.mainClock.autoAdvance = false
        }
        composeRule.setContent {
            ValenceTheme(darkTheme = darkTheme, dynamicColor = false) {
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
        animationTimeMillis?.let(composeRule.mainClock::advanceTimeBy)
        composeRule.onRoot().captureRoboImage(snapshotPath(fileName))
    }

    private fun snapshotPath(fileName: String) = "src/test/snapshots/images/$fileName"
}
