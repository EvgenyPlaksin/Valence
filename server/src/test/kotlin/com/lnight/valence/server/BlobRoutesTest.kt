package com.lnight.valence.server

import com.lnight.valence.protocol.Base64Url
import com.lnight.valence.protocol.ProtocolJson
import com.lnight.valence.server.domain.BlobIdFormat
import com.lnight.valence.server.domain.RandomBytes
import com.lnight.valence.server.domain.RateLimitPolicies
import com.lnight.valence.server.domain.RateLimitPolicy
import com.lnight.valence.server.routes.ServerMetrics
import com.lnight.valence.server.store.FileBlobStore
import com.lnight.valence.server.store.InMemoryBlobRecordStore
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BlobRoutesTest {
    @TempDir
    lateinit var temporaryDirectory: Path

    @Test
    fun `anonymous upload returns capability and download is private and uncached`() =
        testApplication {
            val metrics = ServerMetrics()
            val blobs =
                FileBlobStore(
                    temporaryDirectory,
                    InMemoryBlobRecordStore(),
                    testBlobRandom(),
                )
            start(blobs, metrics)
            val bytes = byteArrayOf(0, 1, 2, 3, 0xff.toByte())

            val uploaded =
                client.post("/v1/blobs") {
                    contentType(ContentType.Application.OctetStream)
                    setBody(bytes)
                }

            assertEquals(HttpStatusCode.Created, uploaded.status)
            val json = ProtocolJson.json.parseToJsonElement(uploaded.bodyAsText()).jsonObject
            assertEquals("2", json.getValue("v").jsonPrimitive.content)
            val blobId = json.getValue("blobId").jsonPrimitive.content
            assertTrue(BlobIdFormat.isCanonical(blobId))

            val downloaded = client.get("/v1/blobs/$blobId")
            assertEquals(HttpStatusCode.OK, downloaded.status)
            assertContentEquals(bytes, downloaded.bodyAsBytes())
            assertEquals(ContentType.Application.OctetStream.toString(), downloaded.headers[HttpHeaders.ContentType])
            assertEquals("no-store, private", downloaded.headers[HttpHeaders.CacheControl])

            val metricsResponse =
                client.get("/metrics") {
                    bearerAuth("blob-metrics-token-0001")
                }
            val metricsText = metricsResponse.bodyAsText()
            assertTrue(metricsText.contains("scope=\"blobs\""))
            assertFalse(metricsText.contains(blobId))
        }

    @Test
    fun `authorization headers are rejected and missing or malformed capabilities are not served`() =
        testApplication {
            val blobs =
                FileBlobStore(
                    temporaryDirectory,
                    InMemoryBlobRecordStore(),
                    testBlobRandom(),
                )
            start(blobs)

            val unauthorized =
                client.post("/v1/blobs") {
                    header(HttpHeaders.Authorization, "Bearer account-token")
                    contentType(ContentType.Application.OctetStream)
                    setBody(byteArrayOf(1))
                }
            assertEquals(HttpStatusCode.BadRequest, unauthorized.status)

            val missingId = Base64Url.encode(ByteArray(32) { 3 })
            assertEquals(HttpStatusCode.NotFound, client.get("/v1/blobs/$missingId").status)
            assertEquals(HttpStatusCode.BadRequest, client.get("/v1/blobs/not-a-capability").status)
            assertEquals(
                HttpStatusCode.BadRequest,
                client
                    .get("/v1/blobs/$missingId") {
                        header(HttpHeaders.Authorization, "Bearer account-token")
                    }.status,
            )
        }

    @Test
    fun `blob requests share an address token bucket`() =
        testApplication {
            val blobs =
                FileBlobStore(
                    temporaryDirectory,
                    InMemoryBlobRecordStore(),
                    testBlobRandom(),
                )
            start(
                blobs,
                policies = RateLimitPolicies(blobsPerAddress = RateLimitPolicy(burst = 1, refillPerSecond = 1.0)),
            )

            val first =
                client.post("/v1/blobs") {
                    contentType(ContentType.Application.OctetStream)
                    setBody(byteArrayOf(1))
                }
            val second = client.get("/v1/blobs/${Base64Url.encode(ByteArray(32) { 5 })}")

            assertEquals(HttpStatusCode.Created, first.status)
            assertEquals(HttpStatusCode.TooManyRequests, second.status)
            assertEquals("1", second.headers[HttpHeaders.RetryAfter])
        }

    private fun ApplicationTestBuilder.start(
        blobs: FileBlobStore,
        metrics: ServerMetrics = ServerMetrics(),
        policies: RateLimitPolicies = RateLimitPolicies(),
    ) {
        application {
            module(
                TestServices.create(
                    blobs = blobs,
                    metrics = metrics,
                    metricsToken = "blob-metrics-token-0001",
                    policies = policies,
                ),
            )
        }
    }

    private fun testBlobRandom() = RandomBytes { size -> ByteArray(size) { 7 } }
}
