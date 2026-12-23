package com.lnight.valence.features.chatlist.impl.ui

import android.content.Context
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasNoClickAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.lnight.valence.core.model.ConnectionState
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactInvitePreview
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.ConversationSummary
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.MessageRequestPreview
import com.lnight.valence.core.model.MessageRequestSummary
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.chatlist.api.AddContactTab
import com.lnight.valence.features.chatlist.impl.presentation.AddContactUiState
import com.lnight.valence.features.chatlist.impl.presentation.CameraPermissionState
import com.lnight.valence.features.chatlist.impl.presentation.ChatListUiAction
import com.lnight.valence.features.chatlist.impl.presentation.ChatListUiState
import com.lnight.valence.features.chatlist.impl.presentation.InviteValidation
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-mdpi")
@Suppress("LargeClass")
class ChatListVisualSnapshotTest {
    private lateinit var initialTimeZone: TimeZone

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val roborazziRule = RoborazziRule()

    @Before
    fun useUtcForSnapshots() {
        initialTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    @After
    fun restoreTimeZone() {
        TimeZone.setDefault(initialTimeZone)
    }

    @Test
    fun chatListEmptyStateRendersInLightTheme() {
        captureChatList(ChatListUiState(isLoading = false), false, "chat-list/empty_light.png")
    }

    @Test
    fun chatListEmptyStateRendersInDarkTheme() {
        captureChatList(ChatListUiState(isLoading = false), true, "chat-list/empty_dark.png")
    }

    @Test
    fun messageRequestListRendersInLightTheme() {
        captureMessageRequests(false, "message-requests/list_light.png")
        composeRule.onNodeWithText("Riley").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("2 messages").assertIsDisplayed()
        composeRule.onNodeWithText("2 messages").assertDoesNotExist()
        composeRule.onNodeWithText("Contains a link").assertIsDisplayed()
    }

    @Test
    fun messageRequestListRendersInDarkTheme() {
        captureMessageRequests(true, "message-requests/list_dark.png")
        composeRule.onNodeWithText("Riley").assertIsDisplayed()
    }

    @Test
    fun messageRequestDetailRendersInLightTheme() {
        captureMessageRequestDetail(false, "message-requests/detail_light.png")
        composeRule.onNodeWithText("Accept").assertIsDisplayed()
        composeRule.onNodeWithText("Read receipts off").assertIsDisplayed()
        composeRule.onNodeWithText("Encrypted", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Today", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("2 messages").assertDoesNotExist()
    }

    @Test
    fun messageRequestDetailRendersInDarkTheme() {
        captureMessageRequestDetail(true, "message-requests/detail_dark.png")
    }

    @Test
    fun unnamedRequestDetailRendersInLightTheme() {
        captureMessageRequestDetail(
            false,
            "message-requests/detail-unnamed_light.png",
            messageRequestSummary().copy(displayName = null),
        )
        composeRule.onNodeWithText("No nickname shared").assertIsDisplayed()
        composeRule.onNodeWithText("?").assertIsDisplayed()
    }

    @Test
    fun unnamedRequestDetailRendersInDarkTheme() {
        captureMessageRequestDetail(
            true,
            "message-requests/detail-unnamed_dark.png",
            messageRequestSummary().copy(displayName = null),
        )
    }

    @Test
    fun noLinkRequestDetailRendersInLightTheme() {
        captureMessageRequestDetail(
            false,
            "message-requests/detail-no-link_light.png",
            messageRequestSummary(),
        )
        composeRule.onNodeWithText("Unverified").assertIsDisplayed()
    }

    @Test
    fun noLinkRequestDetailRendersInDarkTheme() {
        captureMessageRequestDetail(
            true,
            "message-requests/detail-no-link_dark.png",
            messageRequestSummary(),
        )
    }

    @Test
    fun middleLinkRequestDetailRendersInLightTheme() {
        val request = middleLinkRequest()
        captureMessageRequestDetail(false, "message-requests/detail-middle-link_light.png", request)
        composeRule.onNodeWithText("Links disabled").assertIsDisplayed()
        composeRule.onNodeWithText("https://example.com").assertIsDisplayed()
    }

    @Test
    fun middleLinkRequestDetailRendersInDarkTheme() {
        captureMessageRequestDetail(
            true,
            "message-requests/detail-middle-link_dark.png",
            middleLinkRequest(),
        )
    }

    @Test
    fun messageRequestDetailBottomRendersInLightTheme() {
        captureMessageRequestDetailBottom(false, "message-requests/detail-bottom_light.png")
    }

    @Test
    fun messageRequestDetailBottomRendersInDarkTheme() {
        captureMessageRequestDetailBottom(true, "message-requests/detail-bottom_dark.png")
    }

    @Test
    fun unnamedRequestNameDialogRendersInLightTheme() {
        captureMessageRequestDialog(false, messageRequestSummary().copy(displayName = null), "name")
    }

    @Test
    fun unnamedRequestNameDialogRendersInDarkTheme() {
        captureMessageRequestDialog(true, messageRequestSummary().copy(displayName = null), "name")
    }

    @Test
    fun blockConfirmationDialogRendersInLightTheme() {
        captureMessageRequestDialog(false, messageRequestSummary(), "block")
        composeRule.onNodeWithText("Block this sender?").assertIsDisplayed()
    }

    @Test
    fun blockConfirmationDialogRendersInDarkTheme() {
        captureMessageRequestDialog(true, messageRequestSummary(), "block")
    }

    @Test
    fun chatListRequestBannerRendersInLightTheme() {
        captureChatList(
            ChatListUiState(
                isLoading = false,
                unknownSenderRequestCount = 3,
                messageRequests = requestSummaries(),
            ),
            false,
            "chat-list/message-requests_light.png",
        )
    }

    @Test
    fun chatListRequestBannerRendersInDarkTheme() {
        captureChatList(
            ChatListUiState(
                isLoading = false,
                unknownSenderRequestCount = 3,
                messageRequests = requestSummaries(),
            ),
            true,
            "chat-list/message-requests_dark.png",
        )
    }

    @Test
    fun acceptingWithoutNicknameDoesNotAcceptBeforeNameEntry() {
        var action: ChatListUiAction? = null
        val request = messageRequestSummary().copy(displayName = null)
        composeRule.setContent {
            SnapshotTheme(false) {
                MessageRequestsScreen(
                    ChatListUiState(
                        messageRequests = listOf(request),
                        selectedMessageRequest = request,
                    ),
                    onAction = { action = it },
                )
            }
        }

        composeRule.onAllNodesWithText("Accept")[0].performClick()

        assertEquals(null, action)
    }

    @Test
    fun previewLinksAreVisibleButNotClickable() {
        val request =
            messageRequestSummary().copy(
                messages =
                    listOf(
                        MessageRequestPreview(
                            messageId = "link-message",
                            body = "Here is a link https://example.com",
                            kind = MessageKind.Text,
                            sentAtMillis = 1_760_000_000_000L,
                            receivedAtMillis = 1_760_000_000_000L,
                        ),
                    ),
            )
        composeRule.setContent {
            SnapshotTheme(false) {
                MessageRequestsScreen(
                    ChatListUiState(
                        messageRequests = listOf(request),
                        selectedMessageRequest = request,
                    ),
                    onAction = {},
                )
            }
        }

        composeRule
            .onNodeWithText("https://example.com")
            .assertIsDisplayed()
            .assert(hasNoClickAction())
    }

    @Test
    fun requestAttachmentPreviewShowsLockedUnavailableAttachment() {
        val request =
            messageRequestSummary().copy(
                messages =
                    listOf(
                        MessageRequestPreview(
                            messageId = "attachment-message",
                            body = null,
                            kind = MessageKind.Attachment,
                            sentAtMillis = 1_760_000_000_000L,
                            receivedAtMillis = 1_760_000_000_000L,
                        ),
                    ),
            )
        composeRule.setContent {
            SnapshotTheme(false) {
                MessageRequestsScreen(
                    ChatListUiState(
                        messageRequests = listOf(request),
                        selectedMessageRequest = request,
                    ),
                    onAction = {},
                )
            }
        }

        composeRule.onNodeWithTag("message-request-locked-attachment").assertIsDisplayed()
        composeRule.onNodeWithText("Encrypted attachment").assertIsDisplayed()
        composeRule.onNodeWithText("Accept this request to access it").assertIsDisplayed()
    }

    @Test
    fun requestPreviewDisplaysMessagesInSentTimeOrder() {
        val newer =
            MessageRequestPreview(
                messageId = "newer",
                body = "Later message",
                kind = MessageKind.Text,
                sentAtMillis = 2_000L,
                receivedAtMillis = 2_000L,
            )
        val older =
            MessageRequestPreview(
                messageId = "older",
                body = "Earlier message",
                kind = MessageKind.Text,
                sentAtMillis = 1_000L,
                receivedAtMillis = 3_000L,
            )
        composeRule.setContent {
            SnapshotTheme(false) {
                MessageRequestsScreen(
                    ChatListUiState(
                        messageRequests = listOf(messageRequestSummary()),
                        selectedMessageRequest = messageRequestSummary().copy(messages = listOf(newer, older)),
                    ),
                    onAction = {},
                )
            }
        }

        val earlierTop =
            composeRule
                .onNodeWithText("Earlier message")
                .fetchSemanticsNode()
                .boundsInRoot.top
        val laterTop =
            composeRule
                .onNodeWithText("Later message")
                .fetchSemanticsNode()
                .boundsInRoot.top
        assertTrue(earlierTop < laterTop)
    }

    @Test
    fun messageRequestListScrollsToLaterRequests() {
        val requests =
            (1..30).map { index ->
                messageRequestSummary().copy(
                    senderMailboxId = MailboxId("mbx_sender_$index"),
                    displayName = "Sender $index",
                    receivedAtMillis = index.toLong(),
                )
            }
        composeRule.setContent {
            SnapshotTheme(false) {
                MessageRequestsScreen(
                    ChatListUiState(messageRequests = requests),
                    onAction = {},
                )
            }
        }

        composeRule.onNodeWithText("Sender 30").assertDoesNotExist()
        composeRule.onNodeWithTag("message-request-list-scroll").performTouchInput {
            repeat(3) { swipeUp() }
        }
        composeRule.onNodeWithText("Sender 30").assertIsDisplayed()
    }

    @Test
    fun blockAndDeclineRequireConfirmation() {
        val request = messageRequestSummary()
        composeRule.setContent {
            SnapshotTheme(false) {
                MessageRequestsScreen(
                    ChatListUiState(
                        messageRequests = listOf(request),
                        selectedMessageRequest = request,
                    ),
                    onAction = {},
                )
            }
        }

        composeRule.onNodeWithText("Block").performClick()
        composeRule.onNodeWithText("Block this sender?").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithText("Decline").performClick()
        composeRule.onNodeWithText("Decline this request?").assertIsDisplayed()
    }

    @Test
    fun decliningAllRequiresConfirmation() {
        composeRule.setContent {
            SnapshotTheme(false) {
                MessageRequestsScreen(
                    ChatListUiState(messageRequests = listOf(messageRequestSummary())),
                    onAction = {},
                )
            }
        }

        composeRule.onNodeWithText("Decline all").performClick()
        composeRule.onNodeWithText("Decline all requests?").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w600dp-h300dp-land-mdpi")
    fun chatListEmptyStateScrollsInCompactLandscape() {
        composeRule.setContent {
            ValenceTheme(darkTheme = false, dynamicColor = false) {
                ChatListScreen(
                    state = ChatListUiState(isLoading = false),
                    onAction = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        composeRule.onNodeWithTag("chat-list-empty-state").performTouchInput { swipeUp() }
        composeRule.onNodeWithText("Add Contact").assertIsDisplayed()
    }

    @Test
    fun chatListLoadingIndicatorRendersInLightTheme() {
        captureChatList(ChatListUiState(isLoading = true), false, "chat-list/loading_light.png")
    }

    @Test
    fun chatListPopulatedStateRendersInLightTheme() {
        captureChatList(populatedChatList(), false, "chat-list/populated_light.png")
    }

    @Test
    fun chatListPopulatedStateRendersInDarkTheme() {
        captureChatList(populatedChatList(), true, "chat-list/populated_dark.png")
    }

    @Test
    fun chatListMutedUnreadRowsRenderInLightTheme() {
        captureChatList(mutedUnreadChatList(), false, "chat-list/muted-unread_light.png")
    }

    @Test
    fun chatListMutedUnreadRowsRenderInDarkTheme() {
        captureChatList(mutedUnreadChatList(), true, "chat-list/muted-unread_dark.png")
    }

    @Test
    fun mutedUnreadConversationShowsMutedIndicatorAndUnreadCount() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val state =
            ChatListUiState(
                recentConversations =
                    listOf(conversation("Jordan Lee", ContactTrustState.TOFU, muted = true, unread = 4)),
                isLoading = false,
            )
        composeRule.setContent {
            SnapshotTheme(false) {
                ChatListScreen(state, onAction = {}, modifier = Modifier.fillMaxSize())
            }
        }

        composeRule
            .onNodeWithContentDescription(
                context.getString(com.lnight.valence.features.chatlist.impl.R.string.chat_list_muted_indicator),
                useUnmergedTree = true,
            ).assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription(
                context.getString(com.lnight.valence.features.chatlist.impl.R.string.chat_list_unread_count, 4),
                useUnmergedTree = true,
            ).assertIsDisplayed()
    }

    @Test
    fun chatListWithoutPinnedConversationsOmitsPinnedHeaderInLightTheme() {
        captureChatList(
            populatedChatList().copy(pinnedConversations = emptyList()),
            false,
            "chat-list/no-pinned_light.png",
        )
    }

    @Test
    fun chatListWithoutPinnedConversationsOmitsPinnedHeaderInDarkTheme() {
        captureChatList(
            populatedChatList().copy(pinnedConversations = emptyList()),
            true,
            "chat-list/no-pinned_dark.png",
        )
    }

    @Test
    fun chatListLongPressActionsRenderInLightTheme() {
        val selected = conversation("Maya Chen", ContactTrustState.VERIFIED, pinned = true, unread = 2)
        captureChatList(
            populatedChatList().copy(
                selectedConversation = selected,
                isConversationActionsVisible = true,
            ),
            false,
            "chat-list/actions_light.png",
        )
    }

    @Test
    fun chatListBlockConfirmationRendersInLightTheme() {
        val selected = conversation("Maya Chen", ContactTrustState.VERIFIED)
        captureChatList(
            populatedChatList().copy(
                selectedConversation = selected,
                isBlockConfirmationVisible = true,
            ),
            false,
            "chat-list/block-confirmation_light.png",
        )
    }

    @Test
    fun chatListDeleteConfirmationWithContactCheckboxRendersInLightTheme() {
        val selected = conversation("Maya Chen", ContactTrustState.VERIFIED)
        captureChatList(
            populatedChatList().copy(
                selectedConversation = selected,
                isDeleteConfirmationVisible = true,
            ),
            false,
            "chat-list/delete-confirmation_light.png",
        )
    }

    @Test
    fun chatListBlockedContactIndicatorRendersInLightTheme() {
        captureChatList(
            ChatListUiState(
                recentConversations =
                    listOf(
                        conversation("Maya Chen", ContactTrustState.VERIFIED, blocked = true),
                    ),
                isLoading = false,
            ),
            false,
            "chat-list/blocked-contact_light.png",
        )
    }

    @Test
    fun reconnectingTooltipRendersAsCompactPill() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        composeRule.setContent {
            SnapshotTheme(false) {
                ChatListScreen(populatedChatList(), onAction = {}, modifier = Modifier.fillMaxSize())
            }
        }

        composeRule
            .onNodeWithContentDescription(
                context.getString(
                    com.lnight.valence.features.chatlist.impl.R.string.chat_list_connection_status,
                    context.getString(com.lnight.valence.features.chatlist.impl.R.string.chat_list_connection_backoff),
                ),
            ).performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(snapshotPath("chat-list/connection-tooltip_light.png"))
    }

    @Test
    fun chatListSearchRendersInLightTheme() {
        captureChatList(searchState(), false, "chat-list/search_light.png")
    }

    @Test
    fun chatListSearchRendersInDarkTheme() {
        captureChatList(searchState(), true, "chat-list/search_dark.png")
    }

    @Test
    fun chatListSearchHintRendersInLightTheme() {
        captureChatList(searchHintState(), false, "chat-list/search-hint_light.png")
    }

    @Test
    fun chatListSearchHintRendersInDarkTheme() {
        captureChatList(searchHintState(), true, "chat-list/search-hint_dark.png")
    }

    @Test
    fun chatListSearchNoResultsRendersInLightTheme() {
        captureChatList(noResultsState(), false, "chat-list/search-no-results_light.png")
    }

    @Test
    fun chatListSearchNoResultsRendersInDarkTheme() {
        captureChatList(noResultsState(), true, "chat-list/search-no-results_dark.png")
    }

    @Test
    fun emptyChatListAddContactOpensScanTab() {
        val actions = mutableListOf<ChatListUiAction>()
        val context = ApplicationProvider.getApplicationContext<Context>()
        composeRule.setContent {
            SnapshotTheme(false) {
                ChatListScreen(ChatListUiState(isLoading = false), actions::add, Modifier.fillMaxSize())
            }
        }

        composeRule
            .onNodeWithText(context.getString(com.lnight.valence.features.chatlist.impl.R.string.add_contact_title))
            .performClick()

        assertEquals(listOf(ChatListUiAction.AddContact(AddContactTab.Scan)), actions)
    }

    @Test
    fun chatListExpandedFabRendersInLightTheme() {
        captureChatList(populatedChatList().copy(isFabExpanded = true), false, "chat-list/fab-expanded_light.png")
    }

    @Test
    fun chatListExpandedFabRendersInDarkTheme() {
        captureChatList(populatedChatList().copy(isFabExpanded = true), true, "chat-list/fab-expanded_dark.png")
    }

    @Test
    fun chatListFabShapeMorphRendersInLightTheme() {
        composeRule.mainClock.autoAdvance = false
        val expanded = mutableStateOf(false)
        composeRule.setContent {
            SnapshotTheme(false) {
                ChatListScreen(
                    populatedChatList().copy(isFabExpanded = expanded.value),
                    onAction = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(16L)
        expanded.value = true
        composeRule.mainClock.advanceTimeBy(120L)
        composeRule.onRoot().captureRoboImage(snapshotPath("chat-list/fab-morph_light.png"))
    }

    @Test
    fun chatListFabKeyframesRenderInLightTheme() {
        captureFabKeyframes(false, "light")
    }

    @Test
    fun chatListFabKeyframesRenderInDarkTheme() {
        captureFabKeyframes(true, "dark")
    }

    @Test
    fun addContactScanPermissionRendersInLightTheme() {
        captureAddContact(scanPermissionState(), false, "add-contact/scan-permission_light.png")
    }

    @Test
    fun addContactScanPermissionRendersInDarkTheme() {
        captureAddContact(scanPermissionState(), true, "add-contact/scan-permission_dark.png")
    }

    @Test
    fun addContactScannerViewfinderRendersInLightTheme() {
        captureScannerViewfinder(false, "add-contact/scan-viewfinder_light.png")
    }

    @Test
    fun addContactScannerViewfinderRendersInDarkTheme() {
        captureScannerViewfinder(true, "add-contact/scan-viewfinder_dark.png")
    }

    @Test
    fun addContactInvalidInviteRendersInLightTheme() {
        captureAddContact(invalidInviteState(), false, "add-contact/paste-invalid_light.png")
    }

    @Test
    fun addContactInvalidInviteRendersInDarkTheme() {
        captureAddContact(invalidInviteState(), true, "add-contact/paste-invalid_dark.png")
    }

    @Test
    fun addContactPreviewRendersInLightTheme() {
        captureAddContact(previewState(), false, "add-contact/paste-preview_light.png")
    }

    @Test
    fun addContactPreviewRendersInDarkTheme() {
        captureAddContact(previewState(), true, "add-contact/paste-preview_dark.png")
    }

    @Test
    fun addContactConfirmationRendersInLightTheme() {
        captureAddContact(confirmationState(), false, "add-contact/confirmation_light.png")
    }

    @Test
    fun addContactConfirmationRendersInDarkTheme() {
        captureAddContact(confirmationState(), true, "add-contact/confirmation_dark.png")
    }

    @Test
    @Config(sdk = [35], qualifiers = "w892dp-h412dp-land-mdpi")
    fun addContactConfirmationScrollsInLandscape() {
        captureAddContact(confirmationState(), false, "add-contact/confirmation_landscape.png")
        composeRule.onRoot().performTouchInput { swipeUp() }
        composeRule.onNodeWithText("Done").assertIsDisplayed()
    }

    private fun captureChatList(
        state: ChatListUiState,
        darkTheme: Boolean,
        path: String,
    ) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            SnapshotTheme(darkTheme) {
                ChatListScreen(state, onAction = {}, modifier = Modifier.fillMaxSize())
            }
        }
        composeRule.mainClock.advanceTimeBy(900L)
        composeRule.onRoot().captureRoboImage(snapshotPath(path))
    }

    private fun captureMessageRequests(
        darkTheme: Boolean,
        path: String,
    ) {
        composeRule.setContent {
            SnapshotTheme(darkTheme) {
                MessageRequestsScreen(
                    ChatListUiState(messageRequests = visualRequestSummaries()),
                    onAction = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage(snapshotPath(path))
    }

    private fun captureMessageRequestDetail(
        darkTheme: Boolean,
        path: String,
        request: MessageRequestSummary = messageRequestSummary(),
    ) {
        composeRule.setContent {
            SnapshotTheme(darkTheme) {
                MessageRequestsScreen(
                    ChatListUiState(
                        messageRequests = listOf(request),
                        selectedMessageRequest = request,
                    ),
                    onAction = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage(snapshotPath(path))
    }

    private fun captureMessageRequestDetailBottom(
        darkTheme: Boolean,
        path: String,
    ) {
        val request =
            messageRequestSummary().copy(
                messageCount = 8,
                messages =
                    (1..8).map { index ->
                        val timestamp = todayAt(8, 53 + index)
                        MessageRequestPreview(
                            messageId = "bottom-message-$index",
                            body =
                                "Request message $index. This longer staged preview shows the lower part " +
                                    "of the request screen.",
                            kind = MessageKind.Text,
                            sentAtMillis = timestamp,
                            receivedAtMillis = timestamp,
                        )
                    },
            )
        composeRule.setContent {
            SnapshotTheme(darkTheme) {
                MessageRequestsScreen(
                    ChatListUiState(
                        messageRequests = listOf(request),
                        selectedMessageRequest = request,
                    ),
                    onAction = {},
                )
            }
        }
        val firstMessage =
            "Request message 1. This longer staged preview shows the lower part of the request screen."
        val lastMessage =
            "Request message 8. This longer staged preview shows the lower part of the request screen."
        composeRule.onNodeWithText(lastMessage).assertIsNotDisplayed()
        composeRule.onNodeWithText("Accept").assertIsDisplayed()
        composeRule.onNodeWithTag("message-request-detail-scroll").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(lastMessage).assertIsDisplayed()
        composeRule.onNodeWithText("Accept").assertIsDisplayed()
        composeRule.onNodeWithTag("message-request-detail-scroll").performTouchInput { swipeDown() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(firstMessage).assertIsDisplayed()
        composeRule.onRoot().captureRoboImage(snapshotPath(path))
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun captureMessageRequestDialog(
        darkTheme: Boolean,
        request: MessageRequestSummary,
        dialog: String,
    ) {
        composeRule.setContent {
            SnapshotTheme(darkTheme) {
                MessageRequestsScreen(
                    ChatListUiState(
                        messageRequests = listOf(request),
                        selectedMessageRequest = request,
                    ),
                    onAction = {},
                )
            }
        }
        if (dialog == "name") {
            composeRule.activity.window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        }
        composeRule.onNodeWithText(if (dialog == "name") "Accept" else "Block").performClick()
        composeRule.mainClock.autoAdvance = false
        composeRule.mainClock.advanceTimeBy(100L)
        val snapshotPath =
            snapshotPath("message-requests/dialog-$dialog-${if (darkTheme) "dark" else "light"}.png")
        if (dialog == "name") {
            captureScreenRoboImage(snapshotPath)
        } else {
            composeRule.onRoot().captureRoboImage(snapshotPath)
        }
    }

    private fun messageRequestSummary(): MessageRequestSummary {
        val firstMessageAt = todayAt(8, 52)
        val secondMessageAt = todayAt(8, 53)
        return MessageRequestSummary(
            senderMailboxId = MailboxId("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa"),
            displayName = "Riley",
            preview = "Would you like to chat?",
            receivedAtMillis = secondMessageAt,
            messageCount = 2,
            requiresInvite = false,
            messages =
                listOf(
                    MessageRequestPreview(
                        messageId = "message-1",
                        body = "Hi, I saw your profile and wanted to say hello.",
                        kind = MessageKind.Text,
                        sentAtMillis = firstMessageAt,
                        receivedAtMillis = firstMessageAt,
                    ),
                    MessageRequestPreview(
                        messageId = "message-2",
                        body = "Would you like to chat?",
                        kind = MessageKind.Text,
                        sentAtMillis = secondMessageAt,
                        receivedAtMillis = secondMessageAt,
                    ),
                ),
        )
    }

    private fun middleLinkRequest(): MessageRequestSummary {
        val timestamp = todayAt(8, 53)
        val body = "I found this useful resource https://example.com during my research."
        return messageRequestSummary().copy(
            preview = body,
            messageCount = 1,
            messages =
                listOf(
                    MessageRequestPreview(
                        messageId = "middle-link-message",
                        body = body,
                        kind = MessageKind.Text,
                        sentAtMillis = timestamp,
                        receivedAtMillis = timestamp,
                    ),
                ),
        )
    }

    private fun requestSummaries(): List<MessageRequestSummary> {
        val first = messageRequestSummary()
        return listOf(
            first,
            first.copy(
                senderMailboxId = MailboxId("mbx_bbbbbbbbbbbbbbbbbbbbbbbbbb"),
                displayName = "Taylor",
            ),
            first.copy(
                senderMailboxId = MailboxId("mbx_cccccccccccccccccccccccc"),
                displayName = null,
            ),
        )
    }

    private fun visualRequestSummaries(): List<MessageRequestSummary> {
        val first = messageRequestSummary()
        return listOf(
            first,
            first.copy(
                senderMailboxId = MailboxId("mbx_bbbbbbbbbbbbbbbbbbbbbbbbbb"),
                displayName = "Taylor",
                preview = "Priya passed along your invite.",
                receivedAtMillis = todayAt(18, 14, -1),
                messageCount = 1,
                messages =
                    listOf(
                        MessageRequestPreview(
                            messageId = "taylor-message",
                            body = "Priya passed along your invite.",
                            kind = MessageKind.Text,
                            sentAtMillis = todayAt(18, 14, -1),
                            receivedAtMillis = todayAt(18, 14, -1),
                        ),
                    ),
            ),
            first.copy(
                senderMailboxId = MailboxId("mbx_cccccccccccccccccccccccc"),
                displayName = null,
                preview = "Hello, would you like to chat?",
                receivedAtMillis = fixedAt(12, 11, 2),
                messageCount = 1,
                messages =
                    listOf(
                        MessageRequestPreview(
                            messageId = "unknown-message",
                            body = "Hello, would you like to chat?",
                            kind = MessageKind.Text,
                            sentAtMillis = fixedAt(12, 11, 2),
                            receivedAtMillis = fixedAt(12, 11, 2),
                        ),
                    ),
            ),
            middleLinkRequest().copy(
                senderMailboxId = MailboxId("mbx_eeeeeeeeeeeeeeeeeeeeeeeeee"),
                displayName = "Morgan",
                receivedAtMillis = fixedAt(11, 9, 17),
            ),
        )
    }

    private fun todayAt(
        hour: Int,
        minute: Int,
        dayOffset: Int = 0,
    ): Long =
        Calendar
            .getInstance()
            .apply {
                add(Calendar.DAY_OF_YEAR, dayOffset)
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

    private fun fixedAt(
        day: Int,
        hour: Int,
        minute: Int,
    ): Long =
        Calendar
            .getInstance()
            .apply {
                set(2020, Calendar.DECEMBER, day, hour, minute, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

    private fun captureFabKeyframes(
        darkTheme: Boolean,
        themeName: String,
    ) {
        composeRule.mainClock.autoAdvance = false
        val state =
            mutableStateOf(
                populatedChatList().copy(
                    connectionState = ConnectionState.Connected,
                    isFabExpanded = false,
                ),
            )
        composeRule.setContent {
            SnapshotTheme(darkTheme) {
                ChatListScreen(
                    state.value,
                    onAction = { action ->
                        if (action == ChatListUiAction.ToggleFab) {
                            state.value = state.value.copy(isFabExpanded = !state.value.isFabExpanded)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule
            .onRoot()
            .captureRoboImage(snapshotPath("chat-list/fab-animation-000ms_$themeName.png"))

        state.value = state.value.copy(isFabExpanded = true)
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(200L, ignoreFrameDuration = true)
        composeRule
            .onRoot()
            .captureRoboImage(snapshotPath("chat-list/fab-animation-200ms_$themeName.png"))

        composeRule.mainClock.advanceTimeBy(500L, ignoreFrameDuration = true)
        composeRule
            .onRoot()
            .captureRoboImage(snapshotPath("chat-list/fab-animation-700ms_$themeName.png"))
    }

    private fun captureScannerViewfinder(
        darkTheme: Boolean,
        path: String,
    ) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            SnapshotTheme(darkTheme) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(440.dp)
                            .clip(RoundedCornerShape(28.dp)),
                ) {
                    CameraPreviewBackground(Modifier.fillMaxSize())
                    CameraViewfinderOverlay(
                        torchAvailable = true,
                        torchEnabled = false,
                        onTorchClick = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(900L)
        composeRule.onRoot().captureRoboImage(snapshotPath(path))
    }

    private fun captureAddContact(
        state: AddContactUiState,
        darkTheme: Boolean,
        path: String,
    ) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            SnapshotTheme(darkTheme) {
                AddContactScreen(
                    state = state,
                    onAction = {},
                    onRequestCamera = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(900L)
        composeRule.onRoot().captureRoboImage(snapshotPath(path))
    }

    private fun searchState() =
        populatedChatList().copy(
            pinnedConversations = listOf(populatedChatList().pinnedConversations.first()),
            recentConversations = emptyList(),
            searchExpanded = true,
            searchQuery = "Maya",
        )

    private fun searchHintState() =
        populatedChatList().copy(
            searchExpanded = true,
            searchQuery = "",
        )

    private fun noResultsState() =
        ChatListUiState(
            connectionState = ConnectionState.Connected,
            isLoading = false,
            searchExpanded = true,
            searchQuery = "Nobody",
        )

    private fun scanPermissionState() =
        AddContactUiState(
            selectedTab = AddContactTab.Scan,
            cameraPermission = CameraPermissionState.Unknown,
        )

    private fun invalidInviteState() =
        AddContactUiState(
            selectedTab = AddContactTab.Paste,
            inviteText = "synthetic-invite",
            validation = InviteValidation.InvalidInvite,
        )

    private fun previewState() =
        AddContactUiState(
            selectedTab = AddContactTab.Paste,
            inviteText = "synthetic-invite",
            validation =
                InviteValidation.Ready(
                    ContactInvitePreview(
                        mailboxId = MailboxId("mbx_snapshot_contact"),
                        displayName = "Riley",
                        isExistingContact = false,
                    ),
                ),
            displayName = "Riley",
        )

    private fun confirmationState() =
        AddContactUiState(
            selectedTab = AddContactTab.Paste,
            displayName = "Riley",
            wasUpdated = true,
            importedContactId = ContactId("snapshot-contact"),
        )

    private fun populatedChatList() =
        ChatListUiState(
            pinnedConversations =
                listOf(
                    conversation("Maya Chen", ContactTrustState.VERIFIED, pinned = true, unread = 2),
                ),
            recentConversations =
                listOf(
                    conversation("Riley Park", ContactTrustState.CHANGED, stale = true, preview = "Recent message"),
                    conversation("Sam Rivera", ContactTrustState.TOFU, stale = true),
                    conversation("Noor Ali", ContactTrustState.TOFU, muted = true, unread = 1),
                ),
            connectionState = ConnectionState.Backoff(10_000L),
            isLoading = false,
        )

    private fun mutedUnreadChatList() =
        ChatListUiState(
            recentConversations =
                listOf(
                    conversation("Avery Stone", ContactTrustState.TOFU, unread = 3),
                    conversation("Jordan Lee", ContactTrustState.TOFU, muted = true, unread = 4),
                    conversation("Casey Morgan", ContactTrustState.TOFU, muted = true),
                ),
            isLoading = false,
        )

    private fun conversation(
        name: String,
        trust: ContactTrustState,
        pinned: Boolean = false,
        stale: Boolean = false,
        muted: Boolean = false,
        unread: Int = 0,
        preview: String? = null,
        blocked: Boolean = false,
    ) = ConversationSummary(
        conversationId = ConversationId("conversation-${name.hashCode()}"),
        contactId = ContactId("contact-${name.hashCode()}"),
        contactDisplayName = name,
        contactTrustState = trust,
        lastMessageAtMillis = 10_000L,
        lastMessageKind = MessageKind.Text,
        lastMessagePreview = preview ?: "Encrypted conversation preview",
        unreadCount = unread,
        pinned = pinned,
        mutedUntilMillis = if (muted) 20_000L else null,
        hasStaleDeliveryKey = stale,
        avatarStyleKey = name.hashCode(),
        isBlocked = blocked,
    )

    private fun snapshotPath(fileName: String) = "src/test/snapshots/images/$fileName"
}

@androidx.compose.runtime.Composable
private fun SnapshotTheme(
    darkTheme: Boolean,
    content: @androidx.compose.runtime.Composable () -> Unit,
) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
        ValenceTheme(darkTheme = darkTheme, dynamicColor = false, content = content)
    }
}
