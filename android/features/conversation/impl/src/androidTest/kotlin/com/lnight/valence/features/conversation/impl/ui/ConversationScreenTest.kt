package com.lnight.valence.features.conversation.impl.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.conversation.impl.R
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiAction
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiState
import com.lnight.valence.features.conversation.impl.presentation.SafetyNumberCameraPermission
import com.lnight.valence.features.conversation.impl.presentation.SafetyNumberScanState
import com.lnight.valence.features.conversation.impl.presentation.SafetyNumberTab
import com.lnight.valence.features.conversation.impl.presentation.SafetyNumberUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConversationScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun staleDeliveryKeyBannerShowsUpdateInviteAction() {
        val state =
            ConversationUiState(
                contactId = ContactId("maya"),
                contact =
                    Contact(
                        id = ContactId("maya"),
                        mailboxId = MailboxId("mbx_maya"),
                        displayName = "Maya Chen",
                        createdAtMillis = 1L,
                        trustState = ContactTrustState.VERIFIED,
                    ),
                hasStaleDeliveryKey = true,
            )
        var selectedAction: ConversationUiAction? = null

        composeRule.setContent {
            ValenceTheme {
                ConversationScreen(
                    state = state,
                    onAction = { selectedAction = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        val updateInvite =
            androidx.test.platform.app.InstrumentationRegistry
                .getInstrumentation()
                .targetContext
                .getString(R.string.conversation_update_invite)
        composeRule.onNodeWithText(updateInvite).performClick()
        assert(selectedAction == ConversationUiAction.OpenAddContact)
    }

    @Test
    fun identityChangedBannerShowsSafetyNumberAction() {
        val state =
            ConversationUiState(
                contactId = ContactId("maya"),
                contact =
                    Contact(
                        id = ContactId("maya"),
                        mailboxId = MailboxId("mbx_maya"),
                        displayName = "Maya Chen",
                        createdAtMillis = 1L,
                        trustState = ContactTrustState.CHANGED,
                    ),
            )

        composeRule.setContent {
            ValenceTheme {
                ConversationScreen(
                    state = state,
                    onAction = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        val verifySafetyNumber =
            androidx.test.platform.app.InstrumentationRegistry
                .getInstrumentation()
                .targetContext
                .getString(R.string.conversation_verify_safety_number)
        composeRule.onNodeWithText(verifySafetyNumber).assertExists()
    }

    @Test
    fun safetyNumberTabsSwitchScannerMode() {
        val state =
            ConversationUiState(
                contactId = ContactId("maya"),
                contact =
                    Contact(
                        id = ContactId("maya"),
                        mailboxId = MailboxId("mbx_maya"),
                        displayName = "Maya Chen",
                        createdAtMillis = 1L,
                        trustState = ContactTrustState.TOFU,
                    ),
                isSafetyNumberVisible = true,
                safetyNumber =
                    SafetyNumberUiState(
                        digits = List(12) { "12345" },
                        qrPayloadBase64 = "AQID",
                        trustState = ContactTrustState.TOFU,
                        selectedTab = SafetyNumberTab.ShowCode,
                    ),
            )
        var selectedAction: ConversationUiAction? = null
        composeRule.setContent {
            ValenceTheme {
                ConversationScreen(
                    state = state,
                    onAction = { selectedAction = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        val scanCode =
            androidx.test.platform.app.InstrumentationRegistry
                .getInstrumentation()
                .targetContext
                .getString(R.string.conversation_safety_scan_code)
        composeRule.onNodeWithText(scanCode).performClick()
        assert(selectedAction is ConversationUiAction.SelectSafetyNumberTab)
    }

    @Test
    fun safetyNumberPermissionCardHasFallback() {
        val state =
            ConversationUiState(
                contactId = ContactId("maya"),
                contact =
                    Contact(
                        id = ContactId("maya"),
                        mailboxId = MailboxId("mbx_maya"),
                        displayName = "Maya Chen",
                        createdAtMillis = 1L,
                        trustState = ContactTrustState.TOFU,
                    ),
                isSafetyNumberVisible = true,
                safetyNumber =
                    SafetyNumberUiState(
                        trustState = ContactTrustState.TOFU,
                        selectedTab = SafetyNumberTab.ScanCode,
                        cameraPermission = SafetyNumberCameraPermission.Denied,
                    ),
            )
        composeRule.setContent {
            ValenceTheme {
                ConversationScreen(
                    state = state,
                    onAction = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        val context =
            androidx.test.platform.app.InstrumentationRegistry
                .getInstrumentation()
                .targetContext
        composeRule
            .onNodeWithText(context.getString(R.string.conversation_safety_camera_permission_title))
            .assertExists()
        composeRule
            .onNodeWithText(context.getString(R.string.conversation_safety_show_code_instead))
            .assertExists()
    }

    @Test
    fun safetyNumberMismatchCardHasScanAgain() {
        val state =
            ConversationUiState(
                contactId = ContactId("maya"),
                contact =
                    Contact(
                        id = ContactId("maya"),
                        mailboxId = MailboxId("mbx_maya"),
                        displayName = "Maya Chen",
                        createdAtMillis = 1L,
                        trustState = ContactTrustState.TOFU,
                    ),
                isSafetyNumberVisible = true,
                safetyNumber =
                    SafetyNumberUiState(
                        trustState = ContactTrustState.TOFU,
                        selectedTab = SafetyNumberTab.ScanCode,
                        cameraPermission = SafetyNumberCameraPermission.Granted,
                        scanState = SafetyNumberScanState.Mismatch,
                    ),
            )
        composeRule.setContent {
            ValenceTheme {
                ConversationScreen(
                    state = state,
                    onAction = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        val context =
            androidx.test.platform.app.InstrumentationRegistry
                .getInstrumentation()
                .targetContext
        composeRule
            .onNodeWithText(context.getString(R.string.conversation_safety_mismatch_title))
            .assertExists()
        composeRule
            .onNodeWithText(context.getString(R.string.conversation_safety_scan_again))
            .assertExists()
    }
}
