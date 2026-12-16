package com.lnight.valence

import androidx.work.ListenableWorker
import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.model.AppPreferences
import com.lnight.valence.core.model.ConnectionState
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.NotificationCandidate
import com.lnight.valence.core.model.PreferencesUpdateResult
import com.lnight.valence.core.model.repository.BackgroundSyncResult
import com.lnight.valence.core.model.repository.InboundConnectionController
import com.lnight.valence.core.model.repository.NotificationRepository
import com.lnight.valence.core.model.repository.OutboundDrainCoordinator
import com.lnight.valence.core.model.repository.PreferencesRepository
import com.lnight.valence.features.auth.api.AuthSessionObserver
import com.lnight.valence.features.auth.api.AuthState
import com.lnight.valence.notifications.LocalNotificationCoordinator
import com.lnight.valence.notifications.LocalNotificationPoster
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.CoroutineContext

class BackgroundSyncExecutionTest {
    @Test
    fun timeoutSchedulesWorkerRetryWithoutRunningPostCatchUpDrains() =
        runBlocking {
            val outbound = FakeOutboundDrainCoordinator()
            val inbound = FakeInboundConnectionController()
            val execution =
                BackgroundSyncExecution(
                    authSessionObserver = FakeAuthSessionObserver(AuthState.SignedIn(MailboxId("mbx"))),
                    inboundConnectionController = inbound,
                    outboundDrainCoordinator = outbound,
                    localNotificationCoordinator = notificationCoordinator(),
                )

            val result = execution.run()

            assertTrue(result is ListenableWorker.Result.Retry)
            assertEquals(0, outbound.drainCount)
            assertEquals(1, inbound.syncCount)
        }

    @Test
    fun loadingAuthenticationStateRetriesWithoutAcquiringSocketLease() =
        runBlocking {
            val inbound = FakeInboundConnectionController()
            val execution =
                BackgroundSyncExecution(
                    authSessionObserver = FakeAuthSessionObserver(AuthState.Loading),
                    inboundConnectionController = inbound,
                    outboundDrainCoordinator = FakeOutboundDrainCoordinator(),
                    localNotificationCoordinator = notificationCoordinator(),
                )

            val result = execution.run()

            assertTrue(result is ListenableWorker.Result.Retry)
            assertEquals(0, inbound.syncCount)
        }

    private fun notificationCoordinator() =
        LocalNotificationCoordinator(
            authSessionObserver = FakeAuthSessionObserver(AuthState.SignedIn(MailboxId("mbx"))),
            notificationRepository = FakeNotificationRepository(),
            preferencesRepository = FakePreferencesRepository(),
            poster = FakeNotificationPoster(),
            clock =
                object : Clock {
                    override fun nowMillis() = 0L
                },
            dispatchers =
                object : DispatcherProvider {
                    override val main: CoroutineContext = Dispatchers.Unconfined
                    override val io: CoroutineContext = Dispatchers.Unconfined
                    override val default: CoroutineContext = Dispatchers.Default
                },
        )

    private class FakeAuthSessionObserver(
        initial: AuthState,
    ) : AuthSessionObserver {
        override val state = MutableStateFlow(initial)
    }

    private class FakeInboundConnectionController : InboundConnectionController {
        override val state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
        var syncCount = 0

        override fun start() = Unit

        override fun stop() = Unit

        override fun setForegroundLease(active: Boolean) = Unit

        override fun setPersistentLease(active: Boolean) = Unit

        override fun setNetworkAvailable(available: Boolean) = Unit

        override suspend fun runBackgroundSync(drainAfterCatchUp: suspend () -> Unit): BackgroundSyncResult {
            syncCount += 1
            return BackgroundSyncResult.TimedOut
        }
    }

    private class FakeOutboundDrainCoordinator : OutboundDrainCoordinator {
        var drainCount = 0

        override suspend fun drainDue(): Long? {
            drainCount += 1
            return null
        }
    }

    private class FakeNotificationRepository : NotificationRepository {
        override fun observePending(): Flow<List<NotificationCandidate>> = MutableStateFlow(emptyList())

        override suspend fun acknowledge(messageIds: List<MessageId>) = Unit

        override suspend fun clearConversation(conversationId: ConversationId) = Unit

        override suspend fun clearContact(contactId: ContactId) = Unit
    }

    private class FakePreferencesRepository : PreferencesRepository {
        override fun observe(): Flow<AppPreferences> = MutableStateFlow(AppPreferences())

        override suspend fun update(transform: (AppPreferences) -> AppPreferences) = PreferencesUpdateResult.Saved
    }

    private class FakeNotificationPoster : LocalNotificationPoster {
        override fun createChannel() = Unit

        override fun areNotificationsEnabled() = true

        override fun post(
            candidates: List<NotificationCandidate>,
            contentMode: com.lnight.valence.core.model.NotificationContentMode,
        ) = Unit

        override fun cancel(contactId: ContactId) = Unit
    }
}
