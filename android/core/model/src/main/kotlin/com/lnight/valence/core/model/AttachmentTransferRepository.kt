package com.lnight.valence.core.model

interface AttachmentTransferRepository {
    suspend fun upload(
        sourcePath: String,
        fileName: String?,
        contentType: String,
        durationMs: Long? = null,
        waveform: List<Int>? = null,
    ): Result<AttachmentReference>

    suspend fun downloadPending(): Result<Unit>
}
