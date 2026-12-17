package com.lnight.valence.core.network.http

import com.lnight.valence.core.common.DispatcherProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext

class HttpCredentialSeparationTest {
    private val dispatchers =
        object : DispatcherProvider {
            override val main: CoroutineContext = Dispatchers.Unconfined
            override val io: CoroutineContext = Dispatchers.IO
            override val default: CoroutineContext = Dispatchers.Default
        }

    @Test
    fun `anonymous executor rejects authorization before sending`() =
        runBlocking {
            MockWebServer().use { server ->
                server.start()
                val executor = AnonymousRequestExecutor(clients(server), dispatchers)
                val result =
                    executor.execute(
                        Request
                            .Builder()
                            .url(server.url("/v1/auth/challenge"))
                            .header("Authorization", "Bearer must-not-leak")
                            .build(),
                    )

                assertEquals(RawHttpResult.RejectedAuthorization, result)
                assertEquals(0, server.requestCount)
            }

            @Test
            fun `blob upload and download use anonymous streaming requests and surface payload limits`() =
                runBlocking {
                    MockWebServer().use { server ->
                        server.start()
                        val blobId = "A".repeat(43)
                        server.enqueue(response(201, """{"v":2,"blobId":"$blobId"}"""))
                        server.enqueue(response(200, "encrypted blob"))
                        server.enqueue(response(413))
                        val clients = clients(server)
                        val api = BlobApiImpl(clients, AnonymousRequestExecutor(clients, dispatchers))
                        val uploadFile = Files.createTempFile("valence-blob-upload-", ".bin").toFile()
                        val rejectedFile = Files.createTempFile("valence-blob-rejected-", ".bin").toFile()
                        val outputDirectory = Files.createTempDirectory("valence-blob-download-").toFile()
                        val targetFile = outputDirectory.resolve("download.bin")
                        try {
                            uploadFile.writeText("encrypted blob")
                            val uploaded = api.uploadBlob(uploadFile)
                            val downloaded = api.downloadBlob(blobId, targetFile)
                            val oversized = api.uploadBlob(rejectedFile)

                            assertEquals(blobId, uploaded.getOrThrow())
                            downloaded.getOrThrow()
                            assertEquals("encrypted blob", targetFile.readText())
                            assertTrue(oversized.exceptionOrNull() is BlobApiException)
                            assertEquals(
                                BlobApiFailure.PayloadTooLarge,
                                (oversized.exceptionOrNull() as BlobApiException).failure,
                            )
                            assertEquals(
                                413,
                                (oversized.exceptionOrNull() as BlobApiException).statusCode,
                            )

                            val uploadRequest = server.takeRequest()
                            assertEquals("POST", uploadRequest.method)
                            assertEquals("application/octet-stream", uploadRequest.headers["Content-Type"])
                            assertEquals("encrypted blob", uploadRequest.body?.utf8())
                            assertNull(uploadRequest.headers["Authorization"])

                            val downloadRequest = server.takeRequest()
                            assertEquals("GET", downloadRequest.method)
                            assertEquals("/v1/blobs/$blobId", downloadRequest.url.encodedPath)
                            assertNull(downloadRequest.headers["Authorization"])

                            val rejectedRequest = server.takeRequest()
                            assertEquals("POST", rejectedRequest.method)
                            assertNull(rejectedRequest.headers["Authorization"])
                        } finally {
                            uploadFile.delete()
                            rejectedFile.delete()
                            targetFile.delete()
                            outputDirectory.delete()
                        }
                    }
                }
        }

    @Test
    fun `anonymous auth body read failure returns transport failure`() =
        runBlocking {
            MockWebServer().use { server ->
                server.start()
                server.enqueue(
                    MockResponse
                        .Builder()
                        .body("partial")
                        .setHeader("Content-Length", "100")
                        .onResponseBody(SocketEffect.CloseSocket())
                        .build(),
                )
                val clients = clients(server)
                val api =
                    AnonymousAuthApiImpl(
                        clients,
                        AnonymousRequestExecutor(clients, dispatchers),
                        ProtocolNetworkMapper(),
                    )

                assertEquals(NetworkResult.TransportFailure, api.challenge())
            }
        }

    @Test
    fun `anonymous auth send and prekey requests never carry bearer credentials`() =
        runBlocking {
            MockWebServer().use { server ->
                server.start()
                server.enqueue(response(body = fixture("auth-challenge-response.json")))
                server.enqueue(response(201, fixture("access-token-response.json")))
                server.enqueue(response(201, fixture("send-message-response.json")))
                server.enqueue(response(body = fixture("prekey-bundle.json")))

                val clients = clients(server)
                val executor = AnonymousRequestExecutor(clients, dispatchers)
                val mapper = ProtocolNetworkMapper()
                val auth = AnonymousAuthApiImpl(clients, executor, mapper)
                val preKeys = PreKeyApiImpl(clients, executor, mapper)
                assertTrue(auth.challenge() is NetworkResult.Success)
                assertTrue(
                    auth.register(
                        RegistrationPayload(
                            challenge = "challenge",
                            mailboxId = "mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa",
                            identityKey = byteArrayOf(1),
                            signedPreKey = NetworkPreKey(1, byteArrayOf(2), byteArrayOf(3)),
                            kyberPreKey = NetworkPreKey(2, byteArrayOf(4), byteArrayOf(5)),
                            oneTimePreKeys = emptyList(),
                            oneTimeKyberPreKeys = emptyList(),
                            deliveryKeyHash = ByteArray(32),
                            proof = byteArrayOf(6),
                        ),
                    ) is NetworkResult.Success,
                )
                val delivery = AnonymousDeliveryApiImpl(clients, executor, mapper)
                assertTrue(
                    delivery.send("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa", byteArrayOf(7), byteArrayOf(8))
                        is AnonymousSendResult.Accepted,
                )
                assertTrue(
                    preKeys.fetchPreKeyBundle("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa", byteArrayOf(7))
                        is PreKeyApiResult.Success,
                )
                repeat(4) {
                    assertNull(server.takeRequest().headers["Authorization"])
                }
            }
        }

    @Test
    fun `prekey api returns opaque unauthorized and numeric retry after only`() =
        runBlocking {
            MockWebServer().use { server ->
                server.start()
                server.enqueue(response(401))
                server.enqueue(
                    MockResponse
                        .Builder()
                        .code(429)
                        .setHeader("Retry-After", "17")
                        .build(),
                )
                server.enqueue(
                    MockResponse
                        .Builder()
                        .code(429)
                        .setHeader("Retry-After", "later")
                        .build(),
                )
                val clients = clients(server)
                val api =
                    PreKeyApiImpl(clients, AnonymousRequestExecutor(clients, dispatchers), ProtocolNetworkMapper())

                assertEquals(
                    PreKeyApiResult.Unauthorized,
                    api.fetchPreKeyBundle("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa", byteArrayOf(3)),
                )
                assertEquals(
                    PreKeyApiResult.RateLimited(17),
                    api.fetchPreKeyBundle("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa", byteArrayOf(3)),
                )
                assertEquals(
                    PreKeyApiResult.RateLimited(null),
                    api.fetchPreKeyBundle("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa", byteArrayOf(3)),
                )
                repeat(3) {
                    val request = server.takeRequest()
                    assertEquals("/v1/prekeys/mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa", request.url.encodedPath)
                    assertEquals(null, request.headers["Authorization"])
                    assertEquals("Aw", request.headers["X-Delivery-Key"])
                }
            }
        }

    @Test
    @Suppress("LongMethod")
    fun `anonymous send maps status outcomes enforces envelope limit and sends fixed ttl`() =
        runBlocking {
            MockWebServer().use { server ->
                server.start()
                server.enqueue(response(201, fixture("send-message-response.json")))
                server.enqueue(response(401))
                server.enqueue(
                    MockResponse
                        .Builder()
                        .code(429)
                        .setHeader("Retry-After", "9")
                        .build(),
                )
                server.enqueue(response(400))
                server.enqueue(response(413))
                server.enqueue(response(503))
                server.enqueue(response(201, """{"v":3,"serverTs":100}"""))
                val clients = clients(server)
                val api =
                    AnonymousDeliveryApiImpl(
                        clients,
                        AnonymousRequestExecutor(clients, dispatchers),
                        ProtocolNetworkMapper(),
                    )

                assertEquals(
                    AnonymousSendResult.Accepted(1_760_000_000_123L),
                    api.send("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa", byteArrayOf(1), byteArrayOf(2)),
                )
                assertEquals(
                    AnonymousSendResult.Unauthorized,
                    api.send("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa", byteArrayOf(1), byteArrayOf(2)),
                )
                assertEquals(
                    AnonymousSendResult.RateLimited(9),
                    api.send("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa", byteArrayOf(1), byteArrayOf(2)),
                )
                assertEquals(
                    AnonymousSendResult.PermanentFailure(400),
                    api.send("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa", byteArrayOf(1), byteArrayOf(2)),
                )
                assertEquals(
                    AnonymousSendResult.PermanentFailure(413),
                    api.send("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa", byteArrayOf(1), byteArrayOf(2)),
                )
                assertEquals(
                    AnonymousSendResult.TransientFailure(503),
                    api.send("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa", byteArrayOf(1), byteArrayOf(2)),
                )
                assertEquals(
                    AnonymousSendResult.InvalidResponse,
                    api.send("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa", byteArrayOf(1), byteArrayOf(2)),
                )
                assertEquals(
                    AnonymousSendResult.PermanentFailure(413),
                    api.send("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa", byteArrayOf(1), ByteArray(65_537)),
                )
                assertEquals(7, server.requestCount)
                repeat(7) {
                    val request = server.takeRequest()
                    assertEquals(null, request.headers["Authorization"])
                    assertEquals("AQ", request.headers["X-Delivery-Key"])
                }
            }
        }

    @Test
    fun `send request includes configured delivery ttl`() =
        runBlocking {
            MockWebServer().use { server ->
                server.start()
                server.enqueue(response(201, fixture("send-message-response.json")))
                val clients = clients(server)
                val api =
                    AnonymousDeliveryApiImpl(
                        clients,
                        AnonymousRequestExecutor(clients, dispatchers),
                        ProtocolNetworkMapper(),
                    )

                api.send("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa", byteArrayOf(1), byteArrayOf(2, 3))

                val request = server.takeRequest()
                assertTrue(requireNotNull(request.body).utf8().contains("\"ttlSeconds\":2592000"))
            }
        }

    @Test
    fun `authenticated 401 refreshes once and retries without following redirects`() =
        runBlocking {
            MockWebServer().use { server ->
                server.start()
                server.enqueue(response(401))
                server.enqueue(response(204))
                val tokenProvider = SingleFlightTokenProvider()
                val clients = clients(server)
                val api =
                    KeyManagementApiImpl(
                        clients,
                        AuthenticatedRequestExecutor(clients, tokenProvider, dispatchers),
                        ProtocolNetworkMapper(),
                    )

                assertTrue(api.updateDeliveryKey(ByteArray(32)) is NetworkResult.Success)
                assertEquals(1, tokenProvider.refreshCount.get())
                assertEquals("Bearer initial", server.takeRequest().headers["Authorization"])
                assertEquals("Bearer refreshed", server.takeRequest().headers["Authorization"])

                server.enqueue(
                    MockResponse
                        .Builder()
                        .code(302)
                        .setHeader("Location", server.url("/redirect-target"))
                        .build(),
                )
                val result = api.status()
                assertTrue(result is NetworkResult.HttpFailure)
                assertEquals(3, server.requestCount)
            }
        }

    @Test
    fun `concurrent unauthorized requests share token refresh`() =
        runBlocking {
            MockWebServer().use { server ->
                server.start()
                val initialRequests = CountDownLatch(2)
                val requests = AtomicInteger()
                server.dispatcher =
                    object : Dispatcher() {
                        override fun dispatch(request: RecordedRequest): MockResponse =
                            if (requests.incrementAndGet() <= 2) {
                                initialRequests.countDown()
                                check(initialRequests.await(5, TimeUnit.SECONDS))
                                response(401)
                            } else {
                                response(body = fixture("key-status-response.json"))
                            }
                    }
                val provider = SingleFlightTokenProvider()
                val clients = clients(server)
                val api =
                    KeyManagementApiImpl(
                        clients,
                        AuthenticatedRequestExecutor(clients, provider, dispatchers),
                        ProtocolNetworkMapper(),
                    )
                val first = async { api.status() }
                val second = async { api.status() }

                assertTrue(first.await() is NetworkResult.Success)
                assertTrue(second.await() is NetworkResult.Success)
                assertEquals(1, provider.refreshCount.get())
                assertEquals(4, server.requestCount)
            }
        }

    private fun clients(server: MockWebServer): ValenceHttpClients =
        ValenceHttpClients(NetworkConfiguration(server.url("/").toString(), emptyMap()))

    private fun response(
        code: Int = 200,
        body: String = "",
    ): MockResponse =
        MockResponse
            .Builder()
            .code(code)
            .body(body)
            .build()

    private fun fixture(name: String): String =
        requireNotNull(javaClass.getResourceAsStream("/fixtures/$name"))
            .bufferedReader()
            .use { it.readText() }

    private class SingleFlightTokenProvider : AuthenticatedTokenProvider {
        private val mutex = Mutex()
        private var value = "initial"
        val refreshCount = AtomicInteger()

        override suspend fun token(): String = mutex.withLock { value }

        override suspend fun refreshAfterUnauthorized(rejectedToken: String): String =
            mutex.withLock {
                if (rejectedToken != value) return@withLock value
                refreshCount.incrementAndGet()
                value = "refreshed"
                value
            }
    }
}
