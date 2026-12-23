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
                    play(action)
                }

                VoiceMemoPlaybackAction.Pause -> {
                    voiceMemoRepository.pause()
                    Result.success(voiceMemoRepository.playerState.value)
                }

                is VoiceMemoPlaybackAction.Seek -> {
                    voiceMemoRepository.seekTo(action.positionMs)
                    Result.success(voiceMemoRepository.playerState.value)
                }

                is VoiceMemoPlaybackAction.SetSpeed -> {
                    setPlaybackSpeed(action.playbackSpeed).map { voiceMemoRepository.playerState.value }
                }

                VoiceMemoPlaybackAction.Release -> {
                    voiceMemoRepository.releasePlayer()
                    Result.success(voiceMemoRepository.playerState.value)
                }
            }

        private suspend fun play(action: VoiceMemoPlaybackAction.Play): Result<VoiceMemoPlayerState> =
            setPlaybackSpeed(action.playbackSpeed).fold(
                onSuccess = {
                    voiceMemoRepository.play(action.filePath).fold(
                        onSuccess = {
                            if (action.startPositionMs > 0) voiceMemoRepository.seekTo(action.startPositionMs)
                            Result.success(voiceMemoRepository.playerState.value)
                        },
                        onFailure = Result.Companion::failure,
                    )
                },
                onFailure = Result.Companion::failure,
            )

        private suspend fun setPlaybackSpeed(playbackSpeed: Float): Result<Unit> {
            if (playbackSpeed !in PLAYBACK_SPEEDS) {
                return Result.failure(IllegalArgumentException("Unsupported voice memo playback speed"))
            }
            var currentSpeed = voiceMemoRepository.playerState.value.playbackSpeed
            var attempts = 0
            var failure: Throwable? = null
            while (currentSpeed != playbackSpeed && attempts < PLAYBACK_SPEEDS.size) {
                val result = voiceMemoRepository.cycleSpeed()
                if (result.isFailure) {
                    failure = result.exceptionOrNull()
                    break
                }
                currentSpeed = result.getOrThrow()
                attempts++
            }
            return failure?.let(Result.Companion::failure)
                ?: if (currentSpeed == playbackSpeed) {
                    Result.success(Unit)
                } else {
                    Result.failure(IllegalStateException("Voice memo playback speed could not be selected"))
                }
        }

        private companion object {
            val PLAYBACK_SPEEDS = listOf(1.0f, 1.5f, 2.0f)
        }
    }

sealed interface VoiceMemoPlaybackAction {
    data class Play(
        val filePath: String,
        val playbackSpeed: Float = 1.0f,
        val startPositionMs: Int = 0,
    ) : VoiceMemoPlaybackAction

    data object Pause : VoiceMemoPlaybackAction

    data class Seek(
        val positionMs: Int,
    ) : VoiceMemoPlaybackAction

    data class SetSpeed(
        val playbackSpeed: Float,
    ) : VoiceMemoPlaybackAction

    data object Release : VoiceMemoPlaybackAction
}
