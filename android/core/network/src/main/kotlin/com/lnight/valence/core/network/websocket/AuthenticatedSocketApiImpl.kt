package com.lnight.valence.core.network.websocket

import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.network.http.AuthenticatedTokenProvider
import com.lnight.valence.core.network.http.ValenceHttpClients
import com.lnight.valence.protocol.ProtocolJson
import com.lnight.valence.protocol.frame.SyncResumeFrame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.withContext
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class AuthenticatedSocketApiImpl
    @Inject
    constructor(
        private val clients: ValenceHttpClients,
        private val tokenProvider: AuthenticatedTokenProvider,
        private val dispatchers: DispatcherProvider,
    ) : AuthenticatedSocketApi {
        override suspend fun connect(afterServerSeq: Long): SocketConnectResult =
            withContext(dispatchers.io) {
                val initialToken = tokenProvider.token() ?: return@withContext SocketConnectResult.Unauthorized
                val first = open(initialToken, afterServerSeq)
                when (first) {
                    is OpenResult.Opened -> {
                        SocketConnectResult.Connected(first.socket)
                    }

                    OpenResult.Unauthorized -> {
                        val refreshed =
                            tokenProvider.refreshAfterUnauthorized(initialToken)
                                ?: return@withContext SocketConnectResult.Unauthorized
                        when (val retried = open(refreshed, afterServerSeq)) {
                            is OpenResult.Opened -> SocketConnectResult.Connected(retried.socket)
                            OpenResult.Unauthorized -> SocketConnectResult.Unauthorized
                            OpenResult.Failed -> SocketConnectResult.Failed
                        }
                    }

                    OpenResult.Failed -> {
                        SocketConnectResult.Failed
                    }
                }
            }

        private suspend fun open(
            token: String,
            afterServerSeq: Long,
        ): OpenResult {
            val socket = SocketConnection(afterServerSeq)
            val request =
                Request
                    .Builder()
                    .url(clients.url("/v1/socket"))
                    .header("Authorization", "Bearer $token")
                    .build()
            val webSocketClient =
                clients.authenticated
                    .newBuilder()
                    .callTimeout(0, TimeUnit.MILLISECONDS)
                    .pingInterval(PING_INTERVAL_SECONDS, TimeUnit.SECONDS)
                    .build()
            val webSocket =
                webSocketClient.newWebSocket(
                    request,
                    socket.listener,
                )
            socket.attach(webSocket)
            return try {
                when (val result = socket.opened.await()) {
                    OpenResult.Unauthorized,
                    OpenResult.Failed,
                    -> {
                        webSocket.cancel()
                        socket.finish()
                        result
                    }

                    is OpenResult.Opened -> {
                        result
                    }
                }
            } catch (cancelled: CancellationException) {
                webSocket.cancel()
                socket.finish()
                throw cancelled
            }
        }

        private inner class SocketConnection(
            private val afterServerSeq: Long,
        ) : AuthenticatedSocket {
            private val channel = Channel<ServerSocketEvent>(capacity = FRAME_BUFFER_CAPACITY)
            val opened = CompletableDeferred<OpenResult>()
            private val decoder = ServerSocketFrameDecoder()
            private var webSocket: WebSocket? = null
            private var closed = false

            override val events: Flow<ServerSocketEvent> = channel.receiveAsFlow()

            val listener =
                object : WebSocketListener() {
                    override fun onOpen(
                        webSocket: WebSocket,
                        response: Response,
                    ) {
                        val resume = ProtocolJson.encodeClientFrame(SyncResumeFrame(afterServerSeq = afterServerSeq))
                        if (!webSocket.send(resume)) {
                            opened.complete(OpenResult.Failed)
                            webSocket.close(PROTOCOL_ERROR, "resume rejected")
                        } else {
                            opened.complete(OpenResult.Opened(this@SocketConnection))
                        }
                    }

                    override fun onMessage(
                        webSocket: WebSocket,
                        text: String,
                    ) {
                        when (val decoded = decoder.decode(text)) {
                            is FrameDecodeResult.Decoded -> {
                                decoded.event?.let { event ->
                                    if (channel.trySend(event).isFailure) {
                                        webSocket.close(PROTOCOL_ERROR, "inbound buffer full")
                                        finish()
                                    }
                                }
                            }

                            FrameDecodeResult.Invalid -> {
                                webSocket.close(PROTOCOL_ERROR, "invalid server frame")
                                finish()
                            }
                        }
                    }

                    override fun onMessage(
                        webSocket: WebSocket,
                        bytes: ByteString,
                    ) {
                        webSocket.close(PROTOCOL_ERROR, "binary server frame")
                        finish()
                    }

                    override fun onClosing(
                        webSocket: WebSocket,
                        code: Int,
                        reason: String,
                    ) {
                        webSocket.close(code, reason)
                    }

                    override fun onClosed(
                        webSocket: WebSocket,
                        code: Int,
                        reason: String,
                    ) {
                        opened.complete(OpenResult.Failed)
                        finish()
                    }

                    override fun onFailure(
                        webSocket: WebSocket,
                        t: Throwable,
                        response: Response?,
                    ) {
                        opened.complete(
                            if (response?.code == HTTP_UNAUTHORIZED) {
                                OpenResult.Unauthorized
                            } else {
                                OpenResult.Failed
                            },
                        )
                        finish()
                    }
                }

            fun attach(value: WebSocket) {
                webSocket = value
            }

            override fun confirm(upToServerSeq: Long): Boolean {
                if (upToServerSeq < 1 || closed) return false
                val frame =
                    ProtocolJson.encodeClientFrame(
                        com.lnight.valence.protocol.frame
                            .DeliveryConfirmFrame(upToServerSeq = upToServerSeq),
                    )
                return webSocket?.send(frame) == true
            }

            override fun close() {
                if (!closed) {
                    webSocket?.close(NORMAL_CLOSURE, "client stop")
                    finish()
                }
            }

            fun finish() {
                if (!closed) {
                    closed = true
                    channel.close()
                }
            }
        }

        private sealed interface OpenResult {
            data class Opened(
                val socket: AuthenticatedSocket,
            ) : OpenResult

            data object Unauthorized : OpenResult

            data object Failed : OpenResult
        }

        private companion object {
            const val HTTP_UNAUTHORIZED = 401
            const val NORMAL_CLOSURE = 1000
            const val PROTOCOL_ERROR = 1002
            const val PING_INTERVAL_SECONDS = 20L
            const val FRAME_BUFFER_CAPACITY = 512
        }
    }
