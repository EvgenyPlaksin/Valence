package com.lnight.valence.server.store

import com.lnight.valence.server.domain.BlobIdFormat
import com.lnight.valence.server.domain.BlobUploadResult
import com.lnight.valence.server.domain.MAX_BLOB_SIZE_BYTES
import com.lnight.valence.server.domain.RandomBytes
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FileBlobStoreTest {
    @TempDir
    lateinit var temporaryDirectory: Path

    @Test
    fun `uploads use canonical 256-bit capability paths and download exact bytes`() =
        runBlocking {
            val records = InMemoryBlobRecordStore()
            val store = store(records)
            val bytes = byteArrayOf(0, 1, 2, 3, 0xff.toByte())

            val uploaded = store.upload(ByteArrayInputStream(bytes), bytes.size.toLong(), EPOCH_MILLIS)

            assertTrue(uploaded is BlobUploadResult.Uploaded)
            assertEquals(43, uploaded.blobId.length)
            assertTrue(BlobIdFormat.isCanonical(uploaded.blobId))
            assertEquals(bytes.size.toLong(), uploaded.sizeBytes)
            val download = assertNotNull(store.download(uploaded.blobId, EPOCH_MILLIS))
            assertEquals(bytes.toList(), Files.readAllBytes(download.path).toList())
            assertTrue(download.path.startsWith(temporaryDirectory.resolve(uploaded.blobId.substring(0, 2))))
            assertTrue(Files.isRegularFile(download.path))
        }

    @Test
    fun `declared and streamed size limits reject oversized uploads and remove staging files`() =
        runBlocking {
            val records = InMemoryBlobRecordStore()
            val store = store(records)
            val tooLarge = ByteArray((MAX_BLOB_SIZE_BYTES + 1).toInt())

            assertEquals(
                BlobUploadResult.TooLarge,
                store.upload(
                    ByteArrayInputStream(byteArrayOf()),
                    MAX_BLOB_SIZE_BYTES + 1,
                    EPOCH_MILLIS,
                ),
            )
            assertEquals(
                BlobUploadResult.TooLarge,
                store.upload(ByteArrayInputStream(tooLarge), null, EPOCH_MILLIS),
            )
            assertEquals(0, records.size)
            assertEquals(0L, Files.list(temporaryDirectory.resolve(".staging")).use { it.count() })
        }

    @Test
    fun `malformed and traversing capabilities never resolve to paths`() =
        runBlocking {
            val store = store(InMemoryBlobRecordStore())

            listOf("../secret", "a/b", "A".repeat(42)).forEach { blobId ->
                assertFalse(BlobIdFormat.isCanonical(blobId))
                assertNull(store.download(blobId, EPOCH_MILLIS))
            }
            assertFalse(Files.exists(temporaryDirectory.resolveSibling("secret")))
        }

    @Test
    fun `expired records are purged and their files removed`() =
        runBlocking {
            val records = InMemoryBlobRecordStore()
            val store = store(records)
            val uploaded = store.upload(ByteArrayInputStream(byteArrayOf(1, 2)), 2, EPOCH_MILLIS)
            assertTrue(uploaded is BlobUploadResult.Uploaded)
            val download = assertNotNull(store.download(uploaded.blobId, EPOCH_MILLIS))

            assertEquals(1, store.purgeExpired(EPOCH_MILLIS + THIRTY_ONE_DAYS_MILLIS))
            assertFalse(Files.exists(download.path))
            assertNull(store.download(uploaded.blobId, EPOCH_MILLIS + THIRTY_ONE_DAYS_MILLIS))
        }

    @Test
    fun `aborted upload removes partial staging file`() =
        runBlocking {
            val store = store(InMemoryBlobRecordStore())
            val input =
                object : InputStream() {
                    override fun read(): Int = throw IOException("aborted")
                }

            assertFailsWith<IOException> {
                store.upload(input, null, EPOCH_MILLIS)
            }
            assertEquals(0L, Files.list(temporaryDirectory.resolve(".staging")).use { it.count() })
        }

    private fun store(records: InMemoryBlobRecordStore) =
        FileBlobStore(
            temporaryDirectory,
            records,
            RandomBytes { size -> ByteArray(size) { 17 } },
        )

    private companion object {
        const val EPOCH_MILLIS = 1_000L
        const val THIRTY_ONE_DAYS_MILLIS = 31L * 24L * 60L * 60L * 1_000L
    }
}

internal class InMemoryBlobRecordStore : BlobRecordStore {
    private val records = linkedMapOf<String, BlobRecord>()
    val size: Int get() = records.size

    override suspend fun insertIfAbsent(record: BlobRecord): Boolean =
        if (records.putIfAbsent(record.blobId, record) == null) true else false

    override suspend fun findUnexpired(
        blobId: String,
        nowMillis: Long,
    ): BlobRecord? = records[blobId]?.takeIf { it.expiresAtMillis > nowMillis }

    override suspend fun delete(blobId: String) {
        records.remove(blobId)
    }

    override suspend fun purgeExpired(nowMillis: Long): List<String> {
        val expired = records.values.filter { it.expiresAtMillis <= nowMillis }.map { it.blobId }
        expired.forEach(records::remove)
        return expired
    }
}
