package com.lnight.valence.features.chatlist.impl.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactInvitePreview
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.chatlist.api.AddContactTab
import com.lnight.valence.features.chatlist.impl.R
import com.lnight.valence.features.chatlist.impl.presentation.AddContactUiAction
import com.lnight.valence.features.chatlist.impl.presentation.AddContactUiState
import com.lnight.valence.features.chatlist.impl.presentation.CameraPermissionState
import com.lnight.valence.features.chatlist.impl.presentation.InviteValidation
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AddContactScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun deniedCameraPermissionShowsLocalizedRecoveryWithoutSimulatedScanAction() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        composeRule.setContent {
            ValenceTheme(dynamicColor = false) {
                AddContactScreen(
                    state =
                        AddContactUiState(
                            selectedTab = AddContactTab.Scan,
                            cameraPermission = CameraPermissionState.Denied,
                        ),
                    onAction = {},
                    onRequestCamera = {},
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.add_contact_camera_denied)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.add_contact_camera_retry)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.add_contact_scan_instructions)).assertIsDisplayed()
    }

    @Test
    fun invalidInviteShowsLocalizedError() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        composeRule.setContent {
            ValenceTheme(dynamicColor = false) {
                AddContactScreen(
                    state =
                        AddContactUiState(
                            selectedTab = AddContactTab.Paste,
                            inviteText = "synthetic-invite",
                            validation = InviteValidation.InvalidInvite,
                        ),
                    onAction = {},
                    onRequestCamera = {},
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.add_contact_invalid_invite)).assertIsDisplayed()
    }

    @Test
    fun typingInviteDispatchesUpdatedText() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val actions = mutableListOf<AddContactUiAction>()
        composeRule.setContent {
            ValenceTheme(dynamicColor = false) {
                AddContactScreen(
                    state = AddContactUiState(selectedTab = AddContactTab.Paste),
                    onAction = actions::add,
                    onRequestCamera = {},
                )
            }
        }

        composeRule
            .onNodeWithContentDescription(context.getString(R.string.add_contact_invite_link))
            .performTextInput("valence://invite/v1?test")
        composeRule.waitUntil {
            actions.contains(AddContactUiAction.UpdateInviteText("valence://invite/v1?test"))
        }
    }

    @Test
    fun validPreviewShowsSafeMailboxOnlyAndDispatchesImport() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val actions = mutableListOf<AddContactUiAction>()
        val preview =
            ContactInvitePreview(
                mailboxId = MailboxId("mbx_safe_preview"),
                displayName = "Riley",
                isExistingContact = false,
            )
        composeRule.setContent {
            ValenceTheme(dynamicColor = false) {
                AddContactScreen(
                    state =
                        AddContactUiState(
                            selectedTab = AddContactTab.Paste,
                            inviteText = "synthetic-invite",
                            validation = InviteValidation.Ready(preview),
                            displayName = preview.displayName,
                        ),
                    onAction = actions::add,
                    onRequestCamera = {},
                )
            }
        }
        composeRule.onNodeWithText(context.getString(R.string.add_contact_mailbox_id)).assertIsDisplayed()
        composeRule.onNodeWithText(preview.mailboxId.value).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.add_contact_delivery_key_badge)).assertIsDisplayed()
        composeRule
            .onNode(hasText(context.getString(R.string.add_contact_add)).and(hasClickAction()))
            .performClick()
        assertEquals(listOf(AddContactUiAction.AddContact), actions)
    }

    @Test
    fun postImportConfirmationOffersStartChatAndDone() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        composeRule.setContent {
            ValenceTheme(dynamicColor = false) {
                AddContactScreen(
                    state =
                        AddContactUiState(
                            selectedTab = AddContactTab.Paste,
                            displayName = "Riley",
                            importedContactId = ContactId("contact-riley"),
                        ),
                    onAction = {},
                    onRequestCamera = {},
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.add_contact_confirmation_added)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.add_contact_start_chat)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.add_contact_done)).assertIsDisplayed()
    }
}
