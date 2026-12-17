package com.lnight.valence.server.store

data class BlobRecord(
    val blobId: String,
    val sizeBytes: Long,
    val createdAtMillis: Long,
    val expiresAtMillis: Long,
)

interface BlobRecordStore {
    suspend fun insertIfAbsent(record: BlobRecord): Boolean

    suspend fun findUnexpired(
        blobId: String,
        nowMillis: Long,
    ): BlobRecord?

    suspend fun delete(blobId: String)

    suspend fun purgeExpired(nowMillis: Long): List<String>
}
