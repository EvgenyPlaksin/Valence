package com.lnight.valence.core.model

import kotlinx.coroutines.flow.Flow

interface AttachmentTransferRepository {
    fun observeConversation(conversationId: ConversationId): Flow<List<AttachmentPresentation>>

    suspend fun stageSource(uri: String): Result<StagedAttachment>

    suspend fun upload(
        sourcePath: String,
        fileName: String?,
        contentType: String,
        durationMs: Long? = null,
        waveform: List<Int>? = null,
        imageSendMode: ImageSendMode = ImageSendMode.Standard,
    ): Result<UploadedAttachment>

    suspend fun loadImageForViewer(localPath: String): Result<ByteArray>

    suspend fun downloadPending(): Result<Unit>

    suspend fun copyForExternalUse(localPath: String): Result<String>

    suspend fun deleteStagedFile(filePath: String)

    suspend fun deleteTemporarySource(filePath: String)

    suspend fun deleteCachedFile(filePath: String)
}

enum class ImageSendMode {
    Standard,
    HighDefinition,
}
