package com.lnight.valence.core.data

import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.model.ConnectionState
import com.lnight.valence.core.model.auth.AccountRegistrationState
import com.lnight.valence.core.model.repository.AuthRepository
import com.lnight.valence.core.model.repository.InboundConnectionController
import com.lnight.valence.core.network.websocket.AuthenticatedSocket
import com.lnight.valence.core.network.websocket.AuthenticatedSocketApi
import com.lnight.valence.core.network.websocket.ServerSocketEvent
import com.lnight.valence.core.network.websocket.SocketConnectResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
        private val processor: InboundFrameProcessor,
        private val dispatchers: DispatcherProvider,
        private val clock: Clock,
    ) : InboundConnectionController {
        private val mutableState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
        private val scope = CoroutineScope(SupervisorJob() + dispatchers.default)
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
            mutableState.value = ConnectionState.Disconnected
        }

        private suspend fun runConnectionLoop() =
            withContext(dispatchers.io) {
                var attempt = 0
                while (coroutineContext[Job]?.isActive == true) {
                    mutableState.value = ConnectionState.Connecting(attempt)
                    val cursor = processor.confirmedCursor()
                    if (cursor == null) {
                        waitBeforeRetry(attempt++)
                        continue
                    }
                    when (val result = socketApi.connect(cursor)) {
                        is SocketConnectResult.Connected -> {
                            val startedAt = clock.nowMillis()
                            val retryAfterMillis =
                                consume(result.socket, cursor)
                            result.socket.close()
                            if (clock.nowMillis() - startedAt >= STABLE_CONNECTION_MILLIS) {
                                attempt = 0
                            } else {
                                attempt = (attempt + 1).coerceAtMost(MAX_BACKOFF_EXPONENT)
                            }
                            if (retryAfterMillis != null) {
                                delay(retryAfterMillis.coerceIn(MIN_BACKOFF_MILLIS, MAX_BACKOFF_MILLIS))
                            } else {
                                waitBeforeRetry(attempt)
                            }
                        }

                        SocketConnectResult.Unauthorized,
                        SocketConnectResult.Failed,
                        -> {
                            attempt = (attempt + 1).coerceAtMost(MAX_BACKOFF_EXPONENT)
                            waitBeforeRetry(attempt)
                        }
                    }
                }
                mutableState.value = ConnectionState.Disconnected
            }

        private suspend fun consume(
            socket: AuthenticatedSocket,
            initialCursor: Long,
        ): Long? {
            mutableState.value = ConnectionState.Connected
            var pendingConfirmation = initialCursor
            var confirmationJob: Job? = null
            val connectionScope = CoroutineScope(coroutineContext)
            var retryAfter: Long? = null
            try {
                socket.events.collect { event ->
                    when (event) {
                        is ServerSocketEvent.Delivery -> {
                            val confirmed = processor.process(event.serverSeq, event.serverTsMillis, event.envelope)
                            if (confirmed == null) {
                                socket.close()
                            } else if (confirmed > pendingConfirmation) {
                                pendingConfirmation = confirmed
                                if (confirmationJob?.isActive != true) {
                                    confirmationJob =
                                        connectionScope.launch {
                                            delay(CONFIRMATION_BATCH_MILLIS)
                                            socket.confirm(pendingConfirmation)
                                            confirmationJob = null
                                        }
                                }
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
                confirmationJob?.cancel()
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

        private companion object {
            const val CONFIRMATION_BATCH_MILLIS = 250L
            const val STABLE_CONNECTION_MILLIS = 30_000L
            const val MIN_BACKOFF_MILLIS = 1_000L
            const val MAX_BACKOFF_MILLIS = 60_000L
            const val MAX_BACKOFF_EXPONENT = 6
            const val RATE_LIMITED_CODE = "RATE_LIMITED"
            const val INVALID_FRAME_CODE = "INVALID_FRAME"
        }
    }
