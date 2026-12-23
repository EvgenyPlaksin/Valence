package com.lnight.valence.notifications

import android.util.Log
import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.NotificationCandidate
import com.lnight.valence.core.model.NotificationContentMode
import com.lnight.valence.core.model.repository.NotificationRepository
import com.lnight.valence.core.model.repository.PreferencesRepository
import com.lnight.valence.features.auth.api.AuthSessionObserver
import com.lnight.valence.features.auth.api.AuthState
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalNotificationCoordinator
    @Inject
    constructor(
        private val authSessionObserver: AuthSessionObserver,
        private val notificationRepository: NotificationRepository,
        private val preferencesRepository: PreferencesRepository,
        private val poster: LocalNotificationPoster,
        private val clock: Clock,
        dispatchers: DispatcherProvider,
    ) {
        private val foreground = MutableStateFlow(false)
        private val activeContactId = MutableStateFlow<ContactId?>(null)
        private val homeSurfaceVisible = MutableStateFlow(false)
        private val drainMutex = Mutex()
        private val exceptionHandler =
            CoroutineExceptionHandler { _, failure ->
                Log.e(TAG, "Notification processing failed (${failure.javaClass.simpleName})")
            }
        private val rootJob = SupervisorJob()
        private val scope = CoroutineScope(rootJob + dispatchers.default + exceptionHandler)
        private var started = false

        fun start() {
            if (started) return
            started = true
            poster.createChannel()
            scope.launch {
                authSessionObserver.state.collectLatest { state ->
                    if (state !is AuthState.SignedIn) return@collectLatest
                    combine(
                        notificationRepository.observePending(),
                        preferencesRepository.observe(),
                        foreground,
                        activeContactId,
                        homeSurfaceVisible,
                    ) { candidates, preferences, isForeground, activeContact, isHomeSurfaceVisible ->
                        NotificationBatch(
                            candidates,
                            preferences.notificationContentMode,
                            isForeground,
                            activeContact,
                            isHomeSurfaceVisible,
                        )
                    }.catch { failure ->
                        Log.e(TAG, "Unable to observe notification outbox (${failure.javaClass.simpleName})")
                    }.collectLatest(::drain)
                }
            }
        }

        fun setForeground(isForeground: Boolean) {
            foreground.value = isForeground
            if (isForeground) cancelActiveConversationNotification()
        }

        fun stop() {
            rootJob.cancel()
        }

        suspend fun drainNow() {
            if (authSessionObserver.state.value !is AuthState.SignedIn) return
            while (true) {
                val candidates = notificationRepository.observePending().first()
                if (candidates.isEmpty()) return
                val preferences = preferencesRepository.observe().first()
                drain(
                    NotificationBatch(
                        candidates = candidates,
                        contentMode = preferences.notificationContentMode,
                        isForeground = foreground.value,
                        activeContactId = activeContactId.value,
                        homeSurfaceVisible = homeSurfaceVisible.value,
                    ),
                )
            }
        }

        fun setActiveContact(contactId: ContactId?) {
            activeContactId.value = contactId
            if (contactId != null && foreground.value) cancelContactNotification(contactId)
        }

        internal fun setHomeSurfaceVisible(isVisible: Boolean) {
            homeSurfaceVisible.value = isVisible
        }

        private fun cancelActiveConversationNotification() {
            activeContactId.value?.let(::cancelContactNotification)
        }

        private fun cancelContactNotification(contactId: ContactId) {
            poster.cancel(contactId)
            scope.launch { notificationRepository.clearContact(contactId) }
        }

        private suspend fun drain(batch: NotificationBatch) =
            drainMutex.withLock {
                val candidatesByContact = batch.candidates.groupBy(NotificationCandidate::contactId)
                candidatesByContact.forEach { (contactId, candidates) ->
                    if (
                        shouldSuppressNotification(
                            candidate = candidates.first(),
                            nowMillis = clock.nowMillis(),
                            isForeground = batch.isForeground,
                            activeContactId = batch.activeContactId,
                            homeSurfaceVisible = batch.homeSurfaceVisible,
                            notificationsEnabled = poster.areNotificationsEnabled(),
                        )
                    ) {
                        poster.cancel(contactId)
                        notificationRepository.acknowledge(candidates.map(NotificationCandidate::messageId))
                    } else {
                        try {
                            poster.post(candidates, batch.contentMode)
                            notificationRepository.acknowledge(candidates.map(NotificationCandidate::messageId))
                        } catch (failure: SecurityException) {
                            Log.w(TAG, "Notification permission changed while posting", failure)
                            notificationRepository.acknowledge(candidates.map(NotificationCandidate::messageId))
                        }
                    }
                }
            }

        private data class NotificationBatch(
            val candidates: List<NotificationCandidate>,
            val contentMode: NotificationContentMode,
            val isForeground: Boolean,
            val activeContactId: ContactId?,
            val homeSurfaceVisible: Boolean,
        )

        private companion object {
            const val TAG = "LocalNotifications"
        }
    }

internal fun shouldSuppressNotification(
    candidate: NotificationCandidate,
    nowMillis: Long,
    isForeground: Boolean,
    activeContactId: ContactId?,
    homeSurfaceVisible: Boolean,
    notificationsEnabled: Boolean,
): Boolean =
    candidate.mutedUntilMillis?.let { it > nowMillis } == true ||
        (isForeground && (activeContactId == candidate.contactId || homeSurfaceVisible)) ||
        !notificationsEnabled

interface LocalNotificationPoster {
    fun createChannel()

    fun areNotificationsEnabled(): Boolean

    fun post(
        candidates: List<NotificationCandidate>,
        contentMode: NotificationContentMode,
    )

    fun cancel(contactId: ContactId)
}
