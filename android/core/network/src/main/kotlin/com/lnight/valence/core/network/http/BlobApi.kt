package com.lnight.valence.core.network.http

import com.lnight.valence.protocol.Base64Url
import com.lnight.valence.protocol.ProtocolJson
import com.lnight.valence.protocol.ProtocolVersion
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import javax.inject.Inject
import javax.inject.Singleton

interface BlobApi {
    suspend fun uploadBlob(file: File): Result<String>

    suspend fun downloadBlob(
        blobId: String,
        targetFile: File,
    ): Result<Unit>
}

@Singleton
internal class BlobApiImpl
    @Inject
    constructor(
        private val clients: ValenceHttpClients,
        private val executor: AnonymousRequestExecutor,
    ) : BlobApi {
        @Suppress("ReturnCount")
        override suspend fun uploadBlob(file: File): Result<String> {
            if (!file.isFile) return Result.failure(BlobApiException(BlobApiFailure.InvalidFile))
            if (file.length() > MAX_BLOB_BYTES) {
                return Result.failure(BlobApiException(BlobApiFailure.PayloadTooLarge, HTTP_PAYLOAD_TOO_LARGE))
            }
            val result =
                executor.execute(
                    Request
                        .Builder()
                        .url(clients.url(BLOBS_PATH))
                        .post(file.asRequestBody())
                        .build(),
                )
            return when (result) {
                RawHttpResult.RejectedAuthorization -> {
                    Result.failure(BlobApiException(BlobApiFailure.AuthorizationRejected))
                }

                RawHttpResult.Unauthorized -> {
                    Result.failure(BlobApiException(BlobApiFailure.AuthorizationRejected))
                }

                RawHttpResult.TransportFailure -> {
                    Result.failure(BlobApiException(BlobApiFailure.TransportFailure))
                }

                is RawHttpResult.Response -> {
                    result.response.use { response ->
                        if (response.code != HTTP_CREATED) {
                            Result.failure(response.code.toBlobFailure())
                        } else {
                            decodeUploadResponse(response)
                        }
                    }
                }
            }
        }

        private fun decodeUploadResponse(response: okhttp3.Response): Result<String> =
            try {
                val json = ProtocolJson.json.parseToJsonElement(response.body.string()) as? JsonObject
                val version = json?.get(JSON_VERSION) as? JsonPrimitive
                val blobId = json?.get(JSON_BLOB_ID) as? JsonPrimitive
                val blobIdValue = blobId?.content?.takeIf { blobId.isString }
                if (version.isExpectedResponseVersion() && blobIdValue.isCanonicalBlobId()) {
                    Result.success(requireNotNull(blobIdValue))
                } else {
                    Result.failure(BlobApiException(BlobApiFailure.InvalidResponse))
                }
            } catch (failure: SerializationException) {
                Result.failure(BlobApiException(BlobApiFailure.InvalidResponse, cause = failure))
            } catch (failure: IOException) {
                Result.failure(BlobApiException(BlobApiFailure.TransportFailure, cause = failure))
            }

        private fun JsonPrimitive?.isExpectedResponseVersion(): Boolean =
            this != null && !isString && intOrNull == RESPONSE_VERSION

        @Suppress("ReturnCount")
        override suspend fun downloadBlob(
            blobId: String,
            targetFile: File,
        ): Result<Unit> {
            if (!blobId.isCanonicalBlobId()) return Result.failure(BlobApiException(BlobApiFailure.InvalidBlobId))
            val parentDirectory = requireNotNull(targetFile.absoluteFile.parentFile)
            if (!parentDirectory.mkdirs() && !parentDirectory.isDirectory) {
                return Result.failure(BlobApiException(BlobApiFailure.StorageFailure))
            }
            val result =
                executor.execute(
                    Request
                        .Builder()
                        .url(clients.url("$BLOBS_PATH/$blobId"))
                        .get()
                        .build(),
                )
            return when (result) {
                RawHttpResult.RejectedAuthorization -> {
                    Result.failure(BlobApiException(BlobApiFailure.AuthorizationRejected))
                }

                RawHttpResult.Unauthorized -> {
                    Result.failure(BlobApiException(BlobApiFailure.AuthorizationRejected))
                }

                RawHttpResult.TransportFailure -> {
                    Result.failure(BlobApiException(BlobApiFailure.TransportFailure))
                }

                is RawHttpResult.Response -> {
                    result.response.use { response ->
                        if (response.code != HTTP_OK) {
                            Result.failure(response.code.toBlobFailure())
                        } else {
                            downloadResponse(response, targetFile, parentDirectory)
                        }
                    }
                }
            }
        }

        @Suppress("NestedBlockDepth", "ReturnCount")
        private fun downloadResponse(
            response: okhttp3.Response,
            targetFile: File,
            parentDirectory: File,
        ): Result<Unit> {
            val body = response.body
            val contentLength = body.contentLength()
            if (contentLength > MAX_BLOB_BYTES) {
                return Result.failure(BlobApiException(BlobApiFailure.PayloadTooLarge, HTTP_PAYLOAD_TOO_LARGE))
            }
            val temporaryFile =
                try {
                    Files.createTempFile(parentDirectory.toPath(), "blob-download-", ".part").toFile()
                } catch (failure: IOException) {
                    return Result.failure(BlobApiException(BlobApiFailure.StorageFailure, cause = failure))
                }
            return try {
                var copiedBytes = 0L
                body.byteStream().use { input ->
                    temporaryFile.outputStream().use { output ->
                        val buffer = ByteArray(STREAM_BUFFER_BYTES)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            if (read > 0) {
                                copiedBytes += read
                                if (copiedBytes > MAX_BLOB_BYTES) {
                                    return Result.failure(
                                        BlobApiException(BlobApiFailure.PayloadTooLarge, HTTP_PAYLOAD_TOO_LARGE),
                                    )
                                }
                                output.write(buffer, 0, read)
                            }
                        }
                    }
                }
                if (contentLength >= 0 && copiedBytes != contentLength) {
                    return Result.failure(BlobApiException(BlobApiFailure.InvalidResponse))
                }
                Files.move(
                    temporaryFile.toPath(),
                    targetFile.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
                Result.success(Unit)
            } catch (failure: IOException) {
                Result.failure(BlobApiException(BlobApiFailure.StorageFailure, cause = failure))
            } finally {
                temporaryFile.delete()
            }
        }

        private fun File.asRequestBody(): RequestBody =
            object : RequestBody() {
                override fun contentType() = CONTENT_TYPE.toMediaType()

                override fun contentLength(): Long = length()

                override fun writeTo(sink: BufferedSink) {
                    inputStream().use { input ->
                        val buffer = ByteArray(STREAM_BUFFER_BYTES)
                        var copiedBytes = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            if (read > 0) {
                                copiedBytes += read
                                if (copiedBytes > MAX_BLOB_BYTES) {
                                    throw BlobApiException(BlobApiFailure.PayloadTooLarge, HTTP_PAYLOAD_TOO_LARGE)
                                }
                                sink.write(buffer, 0, read)
                            }
                        }
                    }
                }
            }

        @Suppress("ReturnCount", "SwallowedException")
        private fun String?.isCanonicalBlobId(): Boolean {
            if (this == null || length != BLOB_ID_LENGTH || contains('=')) return false
            val decoded =
                try {
                    Base64Url.decode(this)
                } catch (failure: IllegalArgumentException) {
                    return false
                }
            return decoded.size == BLOB_ID_BYTES && Base64Url.encode(decoded) == this
        }

        private fun Int.toBlobFailure(): BlobApiException =
            BlobApiException(
                failure =
                    if (this ==
                        HTTP_PAYLOAD_TOO_LARGE
                    ) {
                        BlobApiFailure.PayloadTooLarge
                    } else {
                        BlobApiFailure.HttpFailure
                    },
                statusCode = this,
            )

        private companion object {
            const val BLOBS_PATH = "v1/blobs"
            const val CONTENT_TYPE = "application/octet-stream"
            const val JSON_VERSION = "v"
            const val JSON_BLOB_ID = "blobId"
            const val RESPONSE_VERSION = ProtocolVersion.CURRENT
            const val HTTP_CREATED = 201
            const val HTTP_OK = 200
            const val HTTP_PAYLOAD_TOO_LARGE = 413
            const val MAX_BLOB_BYTES = 26_214_400L
            const val BLOB_ID_LENGTH = 43
            const val BLOB_ID_BYTES = 32
            const val STREAM_BUFFER_BYTES = 8_192
        }
    }

class BlobApiException(
    val failure: BlobApiFailure,
    val statusCode: Int? = null,
    cause: Throwable? = null,
) : IOException(failure.name, cause)

enum class BlobApiFailure {
    InvalidFile,
    InvalidBlobId,
    InvalidResponse,
    AuthorizationRejected,
    TransportFailure,
    HttpFailure,
    PayloadTooLarge,
    StorageFailure,
}
