package com.lnight.valence.core.data

import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.model.ConnectionState
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.auth.AccountRegistrationState
import com.lnight.valence.core.model.auth.AuthAccountState
import com.lnight.valence.core.model.auth.AuthOperationResult
import com.lnight.valence.core.model.repository.AuthRepository
import com.lnight.valence.core.model.repository.BackgroundSyncResult
import com.lnight.valence.core.model.repository.InboundConnectionController
import com.lnight.valence.core.network.websocket.AuthenticatedSocket
import com.lnight.valence.core.network.websocket.AuthenticatedSocketApi
import com.lnight.valence.core.network.websocket.ServerSocketEvent
import com.lnight.valence.core.network.websocket.SocketConnectResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext

class InboundConnectionControllerImplTest {
    @Test
    fun `background pull promotes to foreground lease without opening a second socket`() =
        runBlocking {
            val sockets = FakeSocketApi()
            val controller = controller(sockets)
            controller.start()
            try {
                var drainRanAfterConfirm = false
                val sync =
                    async {
                        controller.runBackgroundSync {
                            assertEquals(listOf(7L), sockets.sockets.single().confirmations)
                            drainRanAfterConfirm = true
                        }
                    }
                val socket = awaitSocket(sockets)
                controller.setForegroundLease(true)
                socket.emit(ServerSocketEvent.Delivery(7L, 10L, byteArrayOf(1)))
                socket.emit(ServerSocketEvent.SyncCaughtUp)

                assertEquals(BackgroundSyncResult.Completed, sync.await())
                assertTrue(drainRanAfterConfirm)
                assertEquals(1, sockets.connectCount.get())
                assertEquals(0, socket.closeCount.get())

                controller.setPersistentLease(true)
                controller.setForegroundLease(false)
                delay(10L)
                assertEquals(0, socket.closeCount.get())
                controller.setPersistentLease(false)
                awaitCondition { socket.closeCount.get() > 0 }
                assertEquals(listOf("confirm:7", "close"), socket.actions)
                awaitCondition { controller.state.value == ConnectionState.Disconnected }
            } finally {
                controller.stop()
            }
        }

    private fun controller(socketApi: FakeSocketApi): InboundConnectionController =
        InboundConnectionControllerImpl(
            authRepository = FakeAuthRepository(),
            socketApi = socketApi,
            processor = FakePipeline(),
            dispatchers =
                object : DispatcherProvider {
                    override val main: CoroutineContext = Dispatchers.Unconfined
                    override val io: CoroutineContext = Dispatchers.IO
                    override val default: CoroutineContext = Dispatchers.Default
                },
            clock =
                object : Clock {
                    override fun nowMillis(): Long = System.currentTimeMillis()
                },
        )

    private suspend fun awaitSocket(api: FakeSocketApi): FakeSocket {
        awaitCondition { api.sockets.isNotEmpty() }
        return api.sockets.first()
    }

    private suspend fun awaitCondition(condition: () -> Boolean) {
        withTimeout(2_000L) {
            while (!condition()) delay(1L)
        }
    }

    private class FakeAuthRepository : AuthRepository {
        override fun observeAccountState(): Flow<AuthAccountState> =
            MutableStateFlow(
                AuthAccountState(
                    mailboxId = MailboxId("mbx"),
                    registrationState = AccountRegistrationState.Registered,
                ),
            )

        override suspend fun register() = AuthOperationResult.Completed

        override suspend fun login() = AuthOperationResult.Completed

        override suspend fun refreshSenderCertificate() = AuthOperationResult.Completed

        override suspend fun maintainPreKeys() = AuthOperationResult.Completed

        override suspend fun rotateDeliveryKey() = AuthOperationResult.Completed
    }

    private class FakePipeline : InboundDeliveryPipeline {
        override suspend fun process(
            serverSeq: Long,
            serverTsMillis: Long,
            envelope: ByteArray,
        ) = serverSeq

        override suspend fun confirmedCursor() = 0L
    }

    private class FakeSocketApi : AuthenticatedSocketApi {
        val sockets = CopyOnWriteArrayList<FakeSocket>()
        val connectCount = AtomicInteger()

        override suspend fun connect(afterServerSeq: Long): SocketConnectResult {
            connectCount.incrementAndGet()
            val socket = FakeSocket()
            sockets += socket
            return SocketConnectResult.Connected(socket)
        }
    }

    private class FakeSocket : AuthenticatedSocket {
        private val incoming = Channel<ServerSocketEvent>(Channel.UNLIMITED)
        override val events = incoming.receiveAsFlow()
        val confirmations = CopyOnWriteArrayList<Long>()
        val actions = CopyOnWriteArrayList<String>()
        val closeCount = AtomicInteger()

        override fun confirm(upToServerSeq: Long): Boolean {
            confirmations += upToServerSeq
            actions += "confirm:$upToServerSeq"
            return true
        }

        override fun close() {
            if (closeCount.incrementAndGet() == 1) {
                actions += "close"
                incoming.close()
            }
        }

        suspend fun emit(event: ServerSocketEvent) {
            incoming.send(event)
        }
    }
}
