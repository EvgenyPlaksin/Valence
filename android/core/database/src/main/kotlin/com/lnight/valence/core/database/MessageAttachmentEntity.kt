package com.lnight.valence.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "message_attachment",
    indices = [
        Index(value = ["message_id"]),
        Index(value = ["blob_id"]),
    ],
    foreignKeys = [
        ForeignKey(
            entity = MessageEntity::class,
            parentColumns = ["message_id"],
            childColumns = ["message_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class MessageAttachmentEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "message_id") val messageId: String,
    @ColumnInfo(name = "blob_id") val blobId: String,
    @ColumnInfo(name = "encryption_key") val encryptionKey: ByteArray,
    val digest: String,
    @ColumnInfo(name = "content_type") val contentType: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "file_name") val fileName: String?,
    @ColumnInfo(name = "duration_ms") val durationMs: Long?,
    val waveform: ByteArray?,
    @ColumnInfo(name = "local_path") val localPath: String?,
    @ColumnInfo(name = "transfer_state") val transferState: Int,
)
