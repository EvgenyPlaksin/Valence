package com.lnight.valence.server.store

import com.lnight.valence.server.crypto.SecureRandomBytes
import com.lnight.valence.server.domain.BlobDownload
import com.lnight.valence.server.domain.BlobIdFormat
import com.lnight.valence.server.domain.BlobStore
import com.lnight.valence.server.domain.BlobUploadResult
import com.lnight.valence.server.domain.MAX_BLOB_SIZE_BYTES
import com.lnight.valence.server.domain.RandomBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.Duration
import java.util.Base64

class FileBlobStore(
    storagePath: Path,
    private val records: BlobRecordStore,
    private val random: RandomBytes = SecureRandomBytes(),
) : BlobStore {
    private val root = storagePath.toAbsolutePath().normalize()
    private val staging = root.resolve(".staging")

    init {
        Files.createDirectories(staging)
    }

    override suspend fun upload(
        body: InputStream,
        contentLength: Long?,
        nowMillis: Long,
    ): BlobUploadResult {
        if (contentLength != null && contentLength !in MIN_BLOB_SIZE_BYTES..MAX_BLOB_SIZE_BYTES) {
            return BlobUploadResult.TooLarge
        }

        val stage = Files.createTempFile(staging, "upload-", ".part")
        try {
            val sizeBytes = streamToFile(body, stage)
            return if (sizeBytes == null) {
                BlobUploadResult.TooLarge
            } else {
                persist(stage, sizeBytes, nowMillis)
            }
        } finally {
            Files.deleteIfExists(stage)
        }
    }

    override suspend fun download(
        blobId: String,
        nowMillis: Long,
    ): BlobDownload? =
        if (!BlobIdFormat.isCanonical(blobId)) {
            null
        } else {
            records.findUnexpired(blobId, nowMillis)?.let { record ->
                val path = pathFor(blobId)
                if (Files.isRegularFile(path) && Files.size(path) == record.sizeBytes) {
                    BlobDownload(path, record.sizeBytes)
                } else {
                    null
                }
            }
        }

    override suspend fun purgeExpired(nowMillis: Long): Int {
        val expiredIds = records.purgeExpired(nowMillis)
        expiredIds.forEach { blobId ->
            if (BlobIdFormat.isCanonical(blobId)) Files.deleteIfExists(pathFor(blobId))
        }
        return expiredIds.size
    }

    private suspend fun streamToFile(
        body: InputStream,
        path: Path,
    ): Long? =
        withContext(Dispatchers.IO) {
            Files.newOutputStream(path).use { output ->
                val buffer = ByteArray(STREAM_BUFFER_SIZE)
                var total = 0L
                while (true) {
                    val remainingWithOverflowByte = MAX_BLOB_SIZE_BYTES - total + OVERFLOW_PROBE_BYTES
                    val read = body.read(buffer, 0, minOf(buffer.size.toLong(), remainingWithOverflowByte).toInt())
                    if (read < 0) return@use total
                    if (total + read > MAX_BLOB_SIZE_BYTES) return@use null
                    output.write(buffer, 0, read)
                    total += read
                }
                @Suppress("UNREACHABLE_CODE")
                null
            }
        }

    private suspend fun persist(
        stage: Path,
        sizeBytes: Long,
        nowMillis: Long,
    ): BlobUploadResult.Uploaded {
        while (true) {
            val blobId = generateBlobId()
            val record =
                BlobRecord(
                    blobId = blobId,
                    sizeBytes = sizeBytes,
                    createdAtMillis = nowMillis,
                    expiresAtMillis = nowMillis + BLOB_RETENTION_MILLIS,
                )
            if (records.insertIfAbsent(record)) {
                val target = pathFor(blobId)
                Files.createDirectories(target.parent)
                if (Files.exists(target)) {
                    records.delete(blobId)
                } else {
                    try {
                        Files.move(stage, target, StandardCopyOption.ATOMIC_MOVE)
                        return BlobUploadResult.Uploaded(blobId, sizeBytes)
                    } catch (failure: IOException) {
                        records.delete(blobId)
                        throw failure
                    }
                }
            }
        }
    }

    private fun generateBlobId(): String {
        val bytes = random.next(BLOB_ID_BYTES)
        check(bytes.size == BLOB_ID_BYTES)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun pathFor(blobId: String): Path {
        require(BlobIdFormat.isCanonical(blobId))
        return root
            .resolve(blobId.substring(0, FIRST_PATH_SEGMENT_LENGTH))
            .resolve(blobId.substring(FIRST_PATH_SEGMENT_LENGTH, SECOND_PATH_SEGMENT_END))
            .resolve(blobId)
    }

    companion object {
        private const val MIN_BLOB_SIZE_BYTES = 0L
        private val BLOB_RETENTION_MILLIS = Duration.ofDays(30).toMillis()
        private const val BLOB_ID_BYTES = 32
        private const val FIRST_PATH_SEGMENT_LENGTH = 2
        private const val SECOND_PATH_SEGMENT_END = 4
        private const val OVERFLOW_PROBE_BYTES = 1L
        private const val STREAM_BUFFER_SIZE = 8_192
    }
}
