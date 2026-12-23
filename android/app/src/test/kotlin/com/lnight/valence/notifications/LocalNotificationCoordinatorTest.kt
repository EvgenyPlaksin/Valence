package com.lnight.valence.notifications

import android.app.Application
import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.model.AppPreferences
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.NotificationCandidate
import com.lnight.valence.core.model.NotificationContentMode
import com.lnight.valence.core.model.PreferencesUpdateResult
import com.lnight.valence.core.model.repository.NotificationRepository
import com.lnight.valence.core.model.repository.PreferencesRepository
import com.lnight.valence.features.auth.api.AuthSessionObserver
import com.lnight.valence.features.auth.api.AuthState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class LocalNotificationCoordinatorTest {
    @Test
    fun muteExpiresAtNowAndActiveOrDisabledNotificationsSuppress() {
        val candidate = candidate(mutedUntilMillis = 500L)

        assertTrue(shouldSuppressNotification(candidate, 499L, false, null, false, true))
        assertFalse(shouldSuppressNotification(candidate, 500L, false, null, false, true))
        assertTrue(shouldSuppressNotification(candidate, 500L, true, candidate.contactId, false, true))
        assertTrue(shouldSuppressNotification(candidate, 500L, false, null, false, false))
        assertTrue(shouldSuppressNotification(candidate, 500L, true, null, true, true))
        assertFalse(shouldSuppressNotification(candidate, 500L, false, null, true, true))
    }

    @Test
    fun pendingMessagesAreCoalescedPerConversationAndAcknowledged() =
        runBlocking {
            val candidates = listOf(candidate("m1"), candidate("m2"))
            val repository = FakeNotificationRepository(candidates)
            val poster = FakePoster()
            val coordinator = coordinator(repository, poster, NotificationContentMode.FULL_CONTENT)
            try {
                coordinator.start()
                awaitCondition { poster.posts.size == 1 && repository.pending.value.isEmpty() }

                assertEquals(1, poster.posts.size)
                assertEquals(
                    setOf(MessageId("m1"), MessageId("m2")),
                    poster.posts
                        .single()
                        .map { it.messageId }
                        .toSet(),
                )
                assertTrue(repository.pending.value.isEmpty())
            } finally {
                coordinator.stop()
            }
        }

    @Test
    fun disabledNotificationsAcknowledgeWithoutPosting() =
        runBlocking {
            val repository = FakeNotificationRepository(listOf(candidate()))
            val poster = FakePoster(enabled = false)
            val coordinator = coordinator(repository, poster)
            try {
                coordinator.start()
                awaitCondition { repository.pending.value.isEmpty() }

                assertTrue(poster.posts.isEmpty())
                assertTrue(repository.pending.value.isEmpty())
            } finally {
                coordinator.stop()
            }
        }

    @Test
    fun drainNowWaitsUntilPendingNotificationRowsAreAcknowledged() =
        runBlocking {
            val repository = FakeNotificationRepository(listOf(candidate()))
            val poster = FakePoster()
            val coordinator = coordinator(repository, poster)

            coordinator.drainNow()

            assertEquals(1, poster.posts.size)
            assertTrue(repository.pending.value.isEmpty())
            coordinator.stop()
        }

    @Test
    fun activeConversationCancelsAndClearsPendingRows() =
        runBlocking {
            val contactId = ContactId("contact-1")
            val repository = FakeNotificationRepository(listOf(candidate()))
            val poster = FakePoster()
            val coordinator = coordinator(repository, poster)
            try {
                coordinator.setForeground(true)
                coordinator.setActiveContact(contactId)
                awaitCondition { repository.pending.value.isEmpty() }

                assertTrue(poster.posts.isEmpty())
                assertEquals(listOf(contactId), poster.cancellations)
                assertTrue(repository.pending.value.isEmpty())
            } finally {
                coordinator.stop()
            }
        }

    @Test
    fun homeMessageSurfaceSuppressesPendingNotificationsWhileForeground() =
        runBlocking {
            val repository = FakeNotificationRepository(listOf(candidate()))
            val poster = FakePoster()
            val coordinator = coordinator(repository, poster)
            try {
                coordinator.setForeground(true)
                coordinator.setHomeSurfaceVisible(true)
                coordinator.start()
                awaitCondition { repository.pending.value.isEmpty() }

                assertTrue(poster.posts.isEmpty())
            } finally {
                coordinator.stop()
            }
        }

    private fun coordinator(
        repository: FakeNotificationRepository,
        poster: FakePoster,
        contentMode: NotificationContentMode = NotificationContentMode.HIDDEN_CONTENT,
    ): LocalNotificationCoordinator =
        LocalNotificationCoordinator(
            authSessionObserver = FakeAuthSessionObserver(),
            notificationRepository = repository,
            preferencesRepository = FakePreferencesRepository(AppPreferences(notificationContentMode = contentMode)),
            poster = poster,
            clock =
                object : Clock {
                    override fun nowMillis(): Long = 500L
                },
            dispatchers =
                object : DispatcherProvider {
                    override val main = Dispatchers.Unconfined
                    override val io = Dispatchers.Unconfined
                    override val default = Dispatchers.Default
                },
        )

    private suspend fun awaitCondition(condition: () -> Boolean) {
        withTimeout(1_000L) {
            while (!condition()) delay(1L)
        }
    }

    private class FakeAuthSessionObserver : AuthSessionObserver {
        override val state =
            MutableStateFlow<AuthState>(
                AuthState.SignedIn(
                    com.lnight.valence.core.model
                        .MailboxId("mbx"),
                ),
            )
    }

    private class FakePreferencesRepository(
        initial: AppPreferences,
    ) : PreferencesRepository {
        private val preferences = MutableStateFlow(initial)

        override fun observe(): Flow<AppPreferences> = preferences

        override suspend fun update(transform: (AppPreferences) -> AppPreferences): PreferencesUpdateResult {
            preferences.value = transform(preferences.value)
            return PreferencesUpdateResult.Saved
        }
    }

    private class FakeNotificationRepository(
        candidates: List<NotificationCandidate>,
    ) : NotificationRepository {
        val pending = MutableStateFlow(candidates)

        override fun observePending(): Flow<List<NotificationCandidate>> = pending

        override suspend fun acknowledge(messageIds: List<MessageId>) {
            pending.value = pending.value.filterNot { it.messageId in messageIds }
        }

        override suspend fun clearConversation(conversationId: ConversationId) {
            pending.value = pending.value.filterNot { it.conversationId == conversationId }
        }

        override suspend fun clearContact(contactId: ContactId) {
            pending.value = pending.value.filterNot { it.contactId == contactId }
        }
    }

    private class FakePoster(
        private val enabled: Boolean = true,
    ) : LocalNotificationPoster {
        val posts = CopyOnWriteArrayList<List<NotificationCandidate>>()
        val cancellations = CopyOnWriteArrayList<ContactId>()

        override fun createChannel() = Unit

        override fun areNotificationsEnabled(): Boolean = enabled

        override fun post(
            candidates: List<NotificationCandidate>,
            contentMode: NotificationContentMode,
        ) {
            posts += candidates
        }

        override fun cancel(contactId: ContactId) {
            cancellations += contactId
        }
    }

    private companion object {
        fun candidate(
            messageId: String = "m1",
            mutedUntilMillis: Long? = null,
        ) = NotificationCandidate(
            messageId = MessageId(messageId),
            conversationId = ConversationId("conversation-1"),
            contactId = ContactId("contact-1"),
            senderName = "Maya",
            senderMailboxId = "mbx_maya",
            kind = MessageKind.Text,
            body = "Hello",
            sentAtMillis = 100L,
            unreadCount = 1,
            mutedUntilMillis = mutedUntilMillis,
        )
    }
}
