package com.lnight.valence.core.model

data class VoiceMemoRecording(
    val filePath: String,
    val durationMs: Long,
    val waveform: List<Int>,
)

sealed interface VoiceMemoRecordingState {
    data object Idle : VoiceMemoRecordingState

    data class Recording(
        val durationMs: Long,
        val waveform: List<Int>,
        val isPaused: Boolean = false,
    ) : VoiceMemoRecordingState
}

data class VoiceMemoPlayerState(
    val isPlaying: Boolean = false,
    val currentPositionMs: Int = 0,
    val durationMs: Int = 0,
    val playbackSpeed: Float = 1.0f,
    val filePath: String? = null,
)

interface VoiceMemoRepository {
    val recordingState: kotlinx.coroutines.flow.StateFlow<VoiceMemoRecordingState>

    val playerState: kotlinx.coroutines.flow.StateFlow<VoiceMemoPlayerState>

    suspend fun startRecording(): Result<Unit>

    suspend fun pauseRecording(): Result<Unit>

    suspend fun resumeRecording(): Result<Unit>

    suspend fun stopRecording(): Result<VoiceMemoRecording>

    suspend fun cancelRecording()

    suspend fun play(filePath: String): Result<Unit>

    suspend fun pause()

    suspend fun seekTo(positionMs: Int)

    suspend fun cycleSpeed(): Result<Float>

    suspend fun releasePlayer()
}
