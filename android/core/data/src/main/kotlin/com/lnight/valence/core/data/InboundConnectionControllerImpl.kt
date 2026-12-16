package com.lnight.valence.core.data

import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.model.ConnectionState
import com.lnight.valence.core.model.auth.AccountRegistrationState
import com.lnight.valence.core.model.repository.AuthRepository
import com.lnight.valence.core.model.repository.BackgroundSyncResult
import com.lnight.valence.core.model.repository.InboundConnectionController
import com.lnight.valence.core.network.websocket.AuthenticatedSocket
import com.lnight.valence.core.network.websocket.AuthenticatedSocketApi
import com.lnight.valence.core.network.websocket.ServerSocketEvent
import com.lnight.valence.core.network.websocket.SocketConnectResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext
import kotlin.random.Random

@Singleton
internal class InboundConnectionControllerImpl
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val socketApi: AuthenticatedSocketApi,
        private val processor: InboundDeliveryPipeline,
        private val dispatchers: DispatcherProvider,
        private val clock: Clock,
    ) : InboundConnectionController {
        private val mutableState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
        private val scope = CoroutineScope(SupervisorJob() + dispatchers.default)
        private val leases = MutableStateFlow(ConnectionLeases())
        private val activeCatchUp = MutableStateFlow<CompletableDeferred<Unit>?>(null)
        private var controllerJob: Job? = null

        override val state: StateFlow<ConnectionState> = mutableState.asStateFlow()

        @Synchronized
        override fun start() {
            if (controllerJob?.isActive == true) return
            controllerJob =
                scope.launch {
                    authRepository.observeAccountState().collectLatest { account ->
                        if (
                            account.registrationState == AccountRegistrationState.Registered &&
                            account.mailboxId != null
                        ) {
                            runConnectionLoop()
                        } else {
                            mutableState.value = ConnectionState.Disconnected
                        }
                    }
                }
        }

        @Synchronized
        override fun stop() {
            controllerJob?.cancel()
            controllerJob = null
            leases.value = ConnectionLeases(networkAvailable = leases.value.networkAvailable)
            mutableState.value = ConnectionState.Disconnected
        }

        override fun setForegroundLease(active: Boolean) {
            leases.update { it.copy(foreground = active) }
        }

        override fun setPersistentLease(active: Boolean) {
            leases.update { it.copy(persistent = active) }
        }

        override fun setNetworkAvailable(available: Boolean) {
            leases.update { it.copy(networkAvailable = available) }
        }

        override suspend fun runBackgroundSync(drainAfterCatchUp: suspend () -> Unit): BackgroundSyncResult {
            leases.update { it.copy(backgroundSyncs = it.backgroundSyncs + 1) }
            return try {
                withTimeoutOrNull(BACKGROUND_SYNC_TIMEOUT_MILLIS) {
                    awaitCatchUp()
                    drainAfterCatchUp()
                    BackgroundSyncResult.Completed
                } ?: BackgroundSyncResult.TimedOut
            } finally {
                leases.update { it.copy(backgroundSyncs = (it.backgroundSyncs - 1).coerceAtLeast(0)) }
            }
        }

        private suspend fun awaitCatchUp() {
            while (coroutineContext.isActive) {
                val barrier = activeCatchUp.filterNotNull().first()
                try {
                    barrier.await()
                    return
                } catch (cancelled: CancellationException) {
                    if (!coroutineContext.isActive) throw cancelled
                }
            }
        }

        private suspend fun runConnectionLoop() =
            withContext(dispatchers.io) {
                var attempt = 0
                while (coroutineContext[Job]?.isActive == true) {
                    if (!leases.value.hasLease || !leases.value.networkAvailable) {
                        mutableState.value = ConnectionState.Disconnected
                    }
                    leases.first { it.hasLease && it.networkAvailable }
                    attempt = handleConnectionResult(attempt, connectAndConsume(attempt))
                }
                mutableState.value = ConnectionState.Disconnected
            }

        private suspend fun handleConnectionResult(
            attempt: Int,
            result: ConnectionAttemptResult,
        ): Int =
            when (result) {
                ConnectionAttemptResult.Stable -> {
                    if (leases.value.hasLease && leases.value.networkAvailable) waitBeforeRetry(0)
                    0
                }

                is ConnectionAttemptResult.RetryAfter -> {
                    delay(result.millis.coerceIn(MIN_BACKOFF_MILLIS, MAX_BACKOFF_MILLIS))
                    if (result.stable) 0 else (attempt + 1).coerceAtMost(MAX_BACKOFF_EXPONENT)
                }

                ConnectionAttemptResult.LeaseReleased -> {
                    attempt
                }

                ConnectionAttemptResult.RetryCurrent -> {
                    waitBeforeRetry(attempt)
                    (attempt + 1).coerceAtMost(MAX_BACKOFF_EXPONENT)
                }

                ConnectionAttemptResult.Retry -> {
                    val nextAttempt = (attempt + 1).coerceAtMost(MAX_BACKOFF_EXPONENT)
                    if (leases.value.hasLease && leases.value.networkAvailable) waitBeforeRetry(nextAttempt)
                    nextAttempt
                }
            }

        private suspend fun connectAndConsume(attempt: Int): ConnectionAttemptResult {
            mutableState.value = ConnectionState.Connecting(attempt)
            return when (val cursor = processor.confirmedCursor()) {
                null -> {
                    ConnectionAttemptResult.RetryCurrent
                }

                else -> {
                    when (val result = connectWhileLeased(cursor)) {
                        null -> ConnectionAttemptResult.LeaseReleased
                        is SocketConnectResult.Connected -> consumeConnectedSocket(result.socket, cursor)
                        else -> ConnectionAttemptResult.Retry
                    }
                }
            }
        }

        private suspend fun consumeConnectedSocket(
            socket: AuthenticatedSocket,
            cursor: Long,
        ): ConnectionAttemptResult {
            if (!leases.value.hasLease || !leases.value.networkAvailable) {
                socket.close()
                return ConnectionAttemptResult.LeaseReleased
            }
            val startedAt = clock.nowMillis()
            val caughtUp = CompletableDeferred<Unit>()
            activeCatchUp.value = caughtUp
            val retryAfterMillis =
                try {
                    consume(socket, cursor, caughtUp)
                } finally {
                    socket.close()
                    activeCatchUp.value = null
                    if (!caughtUp.isCompleted) caughtUp.cancel()
                }
            val stable = clock.nowMillis() - startedAt >= STABLE_CONNECTION_MILLIS
            return when {
                retryAfterMillis != null -> {
                    ConnectionAttemptResult.RetryAfter(
                        millis = retryAfterMillis,
                        stable = stable,
                    )
                }

                stable -> {
                    ConnectionAttemptResult.Stable
                }

                else -> {
                    ConnectionAttemptResult.Retry
                }
            }
        }

        private suspend fun connectWhileLeased(cursor: Long): SocketConnectResult? =
            coroutineScope {
                val connect = async { socketApi.connect(cursor) }
                val leaseMonitor =
                    launch {
                        leases.first { !it.hasLease || !it.networkAvailable }
                        connect.cancel()
                    }
                try {
                    connect.await()
                } catch (cancelled: CancellationException) {
                    if (!coroutineContext.isActive) throw cancelled
                    null
                } finally {
                    leaseMonitor.cancel()
                }
            }

        private suspend fun consume(
            socket: AuthenticatedSocket,
            initialCursor: Long,
            caughtUp: CompletableDeferred<Unit>,
        ): Long? {
            mutableState.value = ConnectionState.Connected
            val connectionScope = CoroutineScope(coroutineContext)
            val confirmations = ConfirmationBatcher(socket, initialCursor, connectionScope)
            val releaseJob =
                connectionScope.launch {
                    leases.first { !it.hasLease || !it.networkAvailable }
                    socket.close()
                }
            var retryAfter: Long? = null
            try {
                socket.events.collect { event ->
                    when (event) {
                        is ServerSocketEvent.Delivery -> {
                            val confirmed =
                                processor.process(event.serverSeq, event.serverTsMillis, event.envelope)
                            if (confirmed == null) {
                                socket.close()
                            } else {
                                confirmations.offer(confirmed)
                            }
                        }

                        ServerSocketEvent.SyncCaughtUp -> {
                            if (confirmations.flush()) {
                                caughtUp.complete(Unit)
                            } else {
                                socket.close()
                            }
                        }

                        is ServerSocketEvent.Error -> {
                            if (event.code == RATE_LIMITED_CODE) {
                                retryAfter = event.retryAfterMillis
                                socket.close()
                            } else if (event.code == INVALID_FRAME_CODE) {
                                socket.close()
                            }
                        }
                    }
                }
            } finally {
                releaseJob.cancel()
                confirmations.cancel()
            }
            return retryAfter
        }

        private suspend fun waitBeforeRetry(attempt: Int) {
            val ceiling =
                (MIN_BACKOFF_MILLIS shl attempt.coerceIn(0, MAX_BACKOFF_EXPONENT))
                    .coerceAtMost(MAX_BACKOFF_MILLIS)
            val waitMillis = Random.nextLong(ceiling + 1)
            mutableState.value = ConnectionState.Backoff(clock.nowMillis() + waitMillis)
            delay(waitMillis)
        }

        private data class ConnectionLeases(
            val foreground: Boolean = false,
            val persistent: Boolean = false,
            val backgroundSyncs: Int = 0,
            val networkAvailable: Boolean = true,
        ) {
            val hasLease: Boolean
                get() = foreground || persistent || backgroundSyncs > 0
        }

        private sealed interface ConnectionAttemptResult {
            data object Stable : ConnectionAttemptResult

            data object LeaseReleased : ConnectionAttemptResult

            data object RetryCurrent : ConnectionAttemptResult

            data object Retry : ConnectionAttemptResult

            data class RetryAfter(
                val millis: Long,
                val stable: Boolean,
            ) : ConnectionAttemptResult
        }

        private companion object {
            const val BACKGROUND_SYNC_TIMEOUT_MILLIS = 25_000L
            const val STABLE_CONNECTION_MILLIS = 30_000L
            const val MIN_BACKOFF_MILLIS = 1_000L
            const val MAX_BACKOFF_MILLIS = 60_000L
            const val MAX_BACKOFF_EXPONENT = 6
            const val RATE_LIMITED_CODE = "RATE_LIMITED"
            const val INVALID_FRAME_CODE = "INVALID_FRAME"
        }
    }

private class ConfirmationBatcher(
    private val socket: AuthenticatedSocket,
    initialCursor: Long,
    private val scope: CoroutineScope,
) {
    private val mutex = kotlinx.coroutines.sync.Mutex()
    private var confirmedSequence = initialCursor
    private var pendingSequence: Long? = null
    private var timer: Job? = null

    suspend fun offer(sequence: Long) {
        mutex.lock()
        try {
            if (sequence <= confirmedSequence) return
            pendingSequence = maxOf(pendingSequence ?: confirmedSequence, sequence)
            if (timer?.isActive != true) {
                timer =
                    scope.launch {
                        delay(CONFIRMATION_BATCH_MILLIS)
                        flush(cancelScheduledTimer = false)
                    }
            }
        } finally {
            mutex.unlock()
        }
    }

    suspend fun flush(cancelScheduledTimer: Boolean = true): Boolean =
        mutex.withLock {
            if (cancelScheduledTimer) timer?.cancel()
            timer = null
            val sequence = pendingSequence ?: return@withLock true
            pendingSequence = null
            val sent = socket.confirm(sequence)
            if (sent) {
                confirmedSequence = maxOf(confirmedSequence, sequence)
            } else {
                pendingSequence = maxOf(pendingSequence ?: confirmedSequence, sequence)
                socket.close()
            }
            sent
        }

    suspend fun cancel() {
        mutex.withLock {
            timer?.cancel()
            timer = null
            pendingSequence = null
        }
    }

    private companion object {
        const val CONFIRMATION_BATCH_MILLIS = 250L
    }
}
