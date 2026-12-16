package com.lnight.valence.core.network.websocket

import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.network.http.AuthenticatedTokenProvider
import com.lnight.valence.core.network.http.NetworkConfiguration
import com.lnight.valence.core.network.http.ValenceHttpClients
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.CoroutineContext

class AuthenticatedSocketApiImplTest {
    private val dispatchers =
        object : DispatcherProvider {
            override val main: CoroutineContext = Dispatchers.Unconfined
            override val io: CoroutineContext = Dispatchers.IO
            override val default: CoroutineContext = Dispatchers.Default
        }

    @Test
    fun `upgrade retries once sends resume and exposes caught up barrier`() =
        runBlocking {
            MockWebServer().use { server ->
                server.start()
                server.enqueue(MockResponse.Builder().code(401).build())
                val receivedResume = CountDownLatch(1)
                val serverSocketClosed = CountDownLatch(1)
                val resumeFrames = AtomicInteger()
                val resumeText = AtomicReference<String>()
                server.enqueue(
                    MockResponse
                        .Builder()
                        .webSocketUpgrade(
                            object : WebSocketListener() {
                                override fun onMessage(
                                    webSocket: WebSocket,
                                    text: String,
                                ) {
                                    if (text.contains(""""type":"sync.resume"""")) {
                                        resumeFrames.incrementAndGet()
                                        resumeText.set(text)
                                        receivedResume.countDown()
                                        webSocket.send("""{"type":"sync.caught_up","v":2}""")
                                        webSocket.close(1000, "test complete")
                                    }
                                }

                                override fun onClosed(
                                    webSocket: WebSocket,
                                    code: Int,
                                    reason: String,
                                ) {
                                    serverSocketClosed.countDown()
                                }
                            },
                        ).build(),
                )
                val tokenProvider = TestTokenProvider()
                val api =
                    AuthenticatedSocketApiImpl(
                        clients = ValenceHttpClients(NetworkConfiguration(server.url("/").toString(), emptyMap())),
                        tokenProvider = tokenProvider,
                        dispatchers = dispatchers,
                    )

                val result = api.connect(afterServerSeq = 17)

                assertTrue(result is SocketConnectResult.Connected)
                val connected = result as SocketConnectResult.Connected
                assertTrue(receivedResume.await(5, TimeUnit.SECONDS))
                assertEquals(
                    ServerSocketEvent.SyncCaughtUp,
                    withTimeout(5_000L) { connected.socket.events.first() },
                )
                val first = server.takeRequest(5, TimeUnit.SECONDS)
                val second = server.takeRequest(5, TimeUnit.SECONDS)
                assertEquals("Bearer initial", first?.headers?.get("Authorization"))
                assertEquals("Bearer refreshed", second?.headers?.get("Authorization"))
                assertEquals(1, tokenProvider.refreshCount.get())
                assertEquals(1, resumeFrames.get())
                assertTrue(requireNotNull(resumeText.get()).contains("\"afterServerSeq\":17"))
                assertTrue(serverSocketClosed.await(5, TimeUnit.SECONDS))
            }
        }

    private class TestTokenProvider : AuthenticatedTokenProvider {
        private var value = "initial"
        val refreshCount = AtomicInteger()

        override suspend fun token(): String = value

        override suspend fun refreshAfterUnauthorized(rejectedToken: String): String {
            assertEquals("initial", rejectedToken)
            refreshCount.incrementAndGet()
            value = "refreshed"
            return value
        }
    }
}
