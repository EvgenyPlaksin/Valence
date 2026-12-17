package com.lnight.valence.core.database

import com.lnight.valence.core.model.AttachmentLocalState
import com.lnight.valence.core.model.AttachmentReference
import com.lnight.valence.core.model.AttachmentState
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.MessageId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.Base64
import java.util.UUID

internal class AttachmentStoreImpl(
    private val dao: AttachmentDao,
    private val attachmentsDirectory: File,
) : LocalAttachmentStore {
    override suspend fun insertForMessage(
        messageId: MessageId,
        references: List<AttachmentReference>,
        transferState: AttachmentTransferState,
        localStates: List<AttachmentLocalState>,
    ) {
        if (references.isNotEmpty()) {
            val entities =
                references.map { reference ->
                    val localState = localStates.firstOrNull { it.blobId == reference.blobId }
                    toEntity(messageId.value, reference, transferState).copy(
                        localPath = localState?.localPath,
                        transferState = localState?.state?.toDatabaseState()?.ordinal ?: transferState.ordinal,
                    )
                }
            try {
                dao.insertAttachments(entities)
            } finally {
                entities.forEach { it.encryptionKey.fill(0) }
            }
        }
    }

    override suspend fun getForMessage(messageId: MessageId): List<StoredAttachment> =
        dao.getForMessage(messageId.value).map(::toStoredAttachment)

    override fun observeForConversation(conversationId: ConversationId): Flow<List<StoredAttachment>> =
        dao.observeForConversation(conversationId.value).map { entities ->
            entities.map(::toStoredAttachment)
        }

    override suspend fun getPendingDownloads(limit: Int): List<StoredAttachment> {
        require(limit > 0)
        return dao
            .getByTransferState(AttachmentTransferState.PENDING_DOWNLOAD.ordinal, limit)
            .map(::toStoredAttachment)
    }

    override suspend fun updateTransfer(
        id: String,
        transferState: AttachmentTransferState,
        localPath: String?,
    ) {
        check(dao.updateTransfer(id, transferState.ordinal, localPath) == 1) {
            "Attachment transfer state update failed"
        }
    }

    internal fun toEntity(
        messageId: String,
        reference: AttachmentReference,
        transferState: AttachmentTransferState,
    ): MessageAttachmentEntity {
        val durationMillis = reference.durationMs
        val waveformSamples = reference.waveform
        require(reference.sizeBytes >= 0)
        require(durationMillis == null || durationMillis >= 0)
        require(waveformSamples == null || waveformSamples.size <= MAX_WAVEFORM_SAMPLES)
        require(waveformSamples?.all { it in 0..MAX_WAVEFORM_AMPLITUDE } != false)
        return MessageAttachmentEntity(
            id = UUID.randomUUID().toString(),
            messageId = messageId,
            blobId = reference.blobId,
            encryptionKey = decodeKeyMaterial(reference.key),
            digest = reference.digest.orEmpty(),
            contentType = reference.contentType,
            sizeBytes = reference.sizeBytes,
            fileName = reference.fileName,
            durationMs = durationMillis,
            waveform = waveformSamples?.let { samples -> ByteArray(samples.size) { samples[it].toByte() } },
            localPath = null,
            transferState = transferState.ordinal,
        )
    }

    internal fun toReference(entity: MessageAttachmentEntity): AttachmentReference =
        AttachmentReference(
            blobId = entity.blobId,
            key = encodeKeyMaterial(entity.encryptionKey),
            contentType = entity.contentType,
            sizeBytes = entity.sizeBytes,
            fileName = entity.fileName,
            digest = entity.digest.takeIf(String::isNotEmpty),
            durationMs = entity.durationMs,
            waveform = entity.waveform?.map { it.toInt() and UNSIGNED_BYTE_MASK },
        ).also {
            entity.encryptionKey.fill(0)
            entity.waveform?.fill(0)
        }

    internal fun deleteCachedFiles(paths: List<String>) {
        val root = attachmentsDirectory.canonicalFile
        val rootPath = root.path + File.separator
        paths.forEach { path ->
            val file = File(path).canonicalFile
            check(file.path.startsWith(rootPath)) { "Attachment cache path is outside the private directory" }
            if (file.exists()) {
                check(file.isFile && file.delete()) { "Attachment cache file deletion failed" }
            }
        }
    }

    internal fun toStoredAttachment(entity: MessageAttachmentEntity): StoredAttachment =
        StoredAttachment(
            id = entity.id,
            messageId = MessageId(entity.messageId),
            reference = toReference(entity),
            transferState = AttachmentTransferState.entries[entity.transferState],
            localPath = entity.localPath,
        )

    internal fun toLocalState(attachment: StoredAttachment): AttachmentLocalState =
        AttachmentLocalState(
            blobId = attachment.reference.blobId,
            state = attachment.transferState.toModelState(),
            localPath = attachment.localPath,
        )

    private fun AttachmentState.toDatabaseState(): AttachmentTransferState =
        when (this) {
            AttachmentState.PENDING_UPLOAD -> AttachmentTransferState.PENDING_UPLOAD
            AttachmentState.UPLOADED -> AttachmentTransferState.UPLOADED
            AttachmentState.PENDING_DOWNLOAD -> AttachmentTransferState.PENDING_DOWNLOAD
            AttachmentState.DOWNLOADED -> AttachmentTransferState.DOWNLOADED
            AttachmentState.FAILED -> AttachmentTransferState.FAILED
        }

    private fun AttachmentTransferState.toModelState(): AttachmentState =
        when (this) {
            AttachmentTransferState.PENDING_UPLOAD -> AttachmentState.PENDING_UPLOAD
            AttachmentTransferState.UPLOADED -> AttachmentState.UPLOADED
            AttachmentTransferState.PENDING_DOWNLOAD -> AttachmentState.PENDING_DOWNLOAD
            AttachmentTransferState.DOWNLOADED -> AttachmentState.DOWNLOADED
            AttachmentTransferState.FAILED -> AttachmentState.FAILED
        }

    private fun decodeKeyMaterial(key: String): ByteArray {
        require(!key.contains('='))
        val decoded =
            try {
                Base64.getUrlDecoder().decode(key)
            } catch (failure: IllegalArgumentException) {
                throw IllegalArgumentException("Invalid attachment key material", failure)
            }
        require(decoded.size == KEY_MATERIAL_BYTES)
        require(Base64.getUrlEncoder().withoutPadding().encodeToString(decoded) == key)
        return decoded
    }

    private fun encodeKeyMaterial(key: ByteArray): String {
        require(key.size == KEY_MATERIAL_BYTES)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(key)
    }

    private companion object {
        const val KEY_MATERIAL_BYTES = 44
        const val MAX_WAVEFORM_SAMPLES = 100
        const val MAX_WAVEFORM_AMPLITUDE = 100
        const val UNSIGNED_BYTE_MASK = 0xff
    }
}
