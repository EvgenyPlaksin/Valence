package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.model.VoiceMemoRecording
import com.lnight.valence.core.model.VoiceMemoRecordingState
import com.lnight.valence.core.model.VoiceMemoRepository
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

class VoiceMemoRecordingUseCase
    @Inject
    constructor(
        private val voiceMemoRepository: VoiceMemoRepository,
    ) {
        val state: StateFlow<VoiceMemoRecordingState> = voiceMemoRepository.recordingState

        suspend operator fun invoke(action: VoiceMemoRecordingAction): Result<VoiceMemoRecording?> =
            when (action) {
                VoiceMemoRecordingAction.Start -> {
                    voiceMemoRepository.startRecording().map { null }
                }

                VoiceMemoRecordingAction.Stop -> {
                    voiceMemoRepository.stopRecording().map { it }
                }

                VoiceMemoRecordingAction.Cancel -> {
                    voiceMemoRepository.cancelRecording()
                    Result.success(null)
                }
            }
    }

sealed interface VoiceMemoRecordingAction {
    data object Start : VoiceMemoRecordingAction

    data object Stop : VoiceMemoRecordingAction

    data object Cancel : VoiceMemoRecordingAction
}
