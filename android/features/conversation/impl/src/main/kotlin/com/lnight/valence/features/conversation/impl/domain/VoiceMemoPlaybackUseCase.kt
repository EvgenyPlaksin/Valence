package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.model.VoiceMemoPlayerState
import com.lnight.valence.core.model.VoiceMemoRepository
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

class VoiceMemoPlaybackUseCase
    @Inject
    constructor(
        private val voiceMemoRepository: VoiceMemoRepository,
    ) {
        val state: StateFlow<VoiceMemoPlayerState> = voiceMemoRepository.playerState

        suspend operator fun invoke(action: VoiceMemoPlaybackAction): Result<VoiceMemoPlayerState> =
            when (action) {
                is VoiceMemoPlaybackAction.Play -> {
                    voiceMemoRepository.play(action.filePath).map { voiceMemoRepository.playerState.value }
                }

                VoiceMemoPlaybackAction.Pause -> {
                    voiceMemoRepository.pause()
                    Result.success(voiceMemoRepository.playerState.value)
                }

                is VoiceMemoPlaybackAction.Seek -> {
                    voiceMemoRepository.seekTo(action.positionMs)
                    Result.success(voiceMemoRepository.playerState.value)
                }

                VoiceMemoPlaybackAction.CycleSpeed -> {
                    voiceMemoRepository.cycleSpeed().map { voiceMemoRepository.playerState.value }
                }

                VoiceMemoPlaybackAction.Release -> {
                    voiceMemoRepository.releasePlayer()
                    Result.success(voiceMemoRepository.playerState.value)
                }
            }
    }

sealed interface VoiceMemoPlaybackAction {
    data class Play(
        val filePath: String,
    ) : VoiceMemoPlaybackAction

    data object Pause : VoiceMemoPlaybackAction

    data class Seek(
        val positionMs: Int,
    ) : VoiceMemoPlaybackAction

    data object CycleSpeed : VoiceMemoPlaybackAction

    data object Release : VoiceMemoPlaybackAction
}
