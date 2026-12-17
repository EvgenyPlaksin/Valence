package com.lnight.valence.server.domain

import java.io.InputStream
import java.nio.file.Path
import java.util.Base64

interface BlobStore {
    suspend fun upload(
        body: InputStream,
        contentLength: Long?,
        nowMillis: Long,
    ): BlobUploadResult

    suspend fun download(
        blobId: String,
        nowMillis: Long,
    ): BlobDownload?

    suspend fun purgeExpired(nowMillis: Long): Int
}

data class BlobDownload(
    val path: Path,
    val sizeBytes: Long,
)

sealed interface BlobUploadResult {
    data class Uploaded(
        val blobId: String,
        val sizeBytes: Long,
    ) : BlobUploadResult

    data object TooLarge : BlobUploadResult
}

const val MAX_BLOB_SIZE_BYTES = 26_214_400L

object BlobIdFormat {
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder = Base64.getUrlDecoder()

    fun isCanonical(blobId: String): Boolean {
        if (blobId.length != CANONICAL_BLOB_ID_LENGTH || blobId.any { it !in BASE64_URL_CHARACTERS }) return false
        val decoded =
            try {
                decoder.decode(blobId)
            } catch (_: IllegalArgumentException) {
                null
            }
        return decoded != null && decoded.size == BLOB_ID_BYTES && encoder.encodeToString(decoded) == blobId
    }

    private const val CANONICAL_BLOB_ID_LENGTH = 43
    private const val BLOB_ID_BYTES = 32
    private const val BASE64_URL_CHARACTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789_-"
}
