package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.common.AppResult
import com.lnight.valence.core.model.AttachmentTransferRepository
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.VoiceMemoRecording
import javax.inject.Inject

class SendVoiceMemoUseCase
    @Inject
    constructor(
        private val sendAttachmentUseCase: SendAttachmentUseCase,
        private val attachmentTransferRepository: AttachmentTransferRepository,
    ) {
        suspend operator fun invoke(
            contactId: ContactId,
            recording: VoiceMemoRecording,
        ): AppResult<Message> =
            try {
                sendAttachmentUseCase(
                    contactId = contactId,
                    sourcePath = recording.filePath,
                    fileName = VOICE_MEMO_FILE_NAME,
                    contentType = VOICE_MEMO_CONTENT_TYPE,
                    durationMs = recording.durationMs,
                    waveform = recording.waveform,
                )
            } finally {
                attachmentTransferRepository.deleteStagedFile(recording.filePath)
            }

        private companion object {
            const val VOICE_MEMO_FILE_NAME = "voice-memo.m4a"
            const val VOICE_MEMO_CONTENT_TYPE = "audio/mp4"
        }
    }
