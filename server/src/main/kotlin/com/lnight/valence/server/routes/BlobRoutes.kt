package com.lnight.valence.server.routes

import com.lnight.valence.protocol.ProtocolVersion
import com.lnight.valence.server.domain.BlobIdFormat
import com.lnight.valence.server.domain.BlobStore
import com.lnight.valence.server.domain.BlobUploadResult
import com.lnight.valence.server.domain.MAX_BLOB_SIZE_BYTES
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.contentType
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.jvm.javaio.toInputStream
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock

private const val BLOBS_PATH = "/v1/blobs"

fun Route.blobRoutes(
    blobs: BlobStore,
    clock: Clock,
) {
    route(BLOBS_PATH) {
        post {
            if (call.request.headers[HttpHeaders.Authorization] != null) {
                call.respond(HttpStatusCode.BadRequest)
                return@post
            }
            if (call.request.contentType().withoutParameters() != ContentType.Application.OctetStream) {
                call.respond(HttpStatusCode.UnsupportedMediaType)
                return@post
            }
            val contentLengthHeader = call.request.headers[HttpHeaders.ContentLength]
            val contentLength =
                contentLengthHeader?.toLongOrNull()
            if (contentLengthHeader != null && (contentLength == null || contentLength < 0L)) {
                call.respond(HttpStatusCode.BadRequest)
                return@post
            }
            if (contentLength != null && contentLength > MAX_BLOB_SIZE_BYTES) {
                call.respond(HttpStatusCode.PayloadTooLarge)
                return@post
            }
            when (val upload = blobs.upload(call.receiveChannel().toInputStream(), contentLength, clock.millis())) {
                BlobUploadResult.TooLarge -> {
                    call.respond(HttpStatusCode.PayloadTooLarge)
                }

                is BlobUploadResult.Uploaded -> {
                    call.respond(
                        HttpStatusCode.Created,
                        buildJsonObject {
                            put("v", ProtocolVersion.CURRENT)
                            put("blobId", upload.blobId)
                        },
                    )
                }
            }
        }

        get("/{blobId}") {
            if (call.request.headers[HttpHeaders.Authorization] != null) {
                call.respond(HttpStatusCode.BadRequest)
                return@get
            }
            val blobId = call.parameters["blobId"]
            if (blobId == null || !BlobIdFormat.isCanonical(blobId)) {
                call.respond(HttpStatusCode.BadRequest)
                return@get
            }
            val download = blobs.download(blobId, clock.millis())
            if (download == null) {
                call.respond(HttpStatusCode.NotFound)
                return@get
            }
            call.respondBlob(download.path, download.sizeBytes)
        }
    }
}

private suspend fun ApplicationCall.respondBlob(
    path: Path,
    sizeBytes: Long,
) {
    respond(
        object : OutgoingContent.WriteChannelContent() {
            override val contentType = ContentType.Application.OctetStream
            override val contentLength = sizeBytes
            override val status = HttpStatusCode.OK
            override val headers =
                Headers.build {
                    append(HttpHeaders.CacheControl, "no-store, private")
                }

            override suspend fun writeTo(channel: ByteWriteChannel) {
                withContext(Dispatchers.IO) {
                    Files.newInputStream(path).use { input ->
                        val buffer = ByteArray(STREAM_BUFFER_SIZE)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            channel.writeFully(buffer, 0, read)
                        }
                    }
                }
            }
        },
    )
}

private const val STREAM_BUFFER_SIZE = 8_192
