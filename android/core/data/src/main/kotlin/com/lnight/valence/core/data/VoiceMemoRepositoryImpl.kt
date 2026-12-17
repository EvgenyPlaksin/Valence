package com.lnight.valence.core.data

import com.lnight.valence.core.model.VoiceMemoPlayerState
import com.lnight.valence.core.model.VoiceMemoRecording
import com.lnight.valence.core.model.VoiceMemoRecordingState
import com.lnight.valence.core.model.VoiceMemoRepository
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class VoiceMemoRepositoryImpl
    @Inject
    constructor(
        private val recorder: VoiceMemoRecorder,
        private val player: VoiceMemoPlayer,
    ) : VoiceMemoRepository {
        override val recordingState: StateFlow<VoiceMemoRecordingState> = recorder.state

        override val playerState: StateFlow<VoiceMemoPlayerState> = player.state

        override suspend fun startRecording(): Result<Unit> = recorder.start()

        override suspend fun pauseRecording(): Result<Unit> = recorder.pause()

        override suspend fun resumeRecording(): Result<Unit> = recorder.resume()

        override suspend fun stopRecording(): Result<VoiceMemoRecording> = recorder.stop()

        override suspend fun cancelRecording() = recorder.cancel()

        override suspend fun play(filePath: String): Result<Unit> = player.play(filePath)

        override suspend fun pause() = player.pause()

        override suspend fun seekTo(positionMs: Int) = player.seekTo(positionMs)

        override suspend fun cycleSpeed(): Result<Float> = player.cycleSpeed()

        override suspend fun releasePlayer() = player.release()
    }
