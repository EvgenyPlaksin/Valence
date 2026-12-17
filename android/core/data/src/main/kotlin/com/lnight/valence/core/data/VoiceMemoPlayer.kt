package com.lnight.valence.core.data

import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.model.VoiceMemoPlayerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject

class VoiceMemoPlayer
    @Inject
    constructor(
        private val dispatchers: DispatcherProvider,
    ) {
        private val lock = Mutex()
        private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
        private val mutableState = MutableStateFlow(VoiceMemoPlayerState())
        private var player: MediaPlayer? = null
        private var currentFilePath: String? = null
        private var progressJob: Job? = null
        private var speedIndex = 0

        val state = mutableState.asStateFlow()

        suspend fun play(filePath: String): Result<Unit> =
            withContext(dispatchers.io) {
                lock.withLock {
                    if (player != null && currentFilePath == filePath) {
                        return@withContext resumeCurrentPlayer()
                    }
                    releaseLocked()
                    val file = File(filePath)
                    if (!file.isFile) return@withContext Result.failure(IOException("Voice memo file is unavailable"))
                    val createdPlayer = MediaPlayer()
                    try {
                        createdPlayer.setDataSource(file.absolutePath)
                        createdPlayer.prepare()
                        createdPlayer.setOnCompletionListener { completedPlayer ->
                            scope.launch {
                                lock.withLock {
                                    if (player === completedPlayer) {
                                        val completedPath = currentFilePath
                                        val completedDuration = completedPlayer.duration.coerceAtLeast(0)
                                        releaseLocked()
                                        if (completedPath != null) {
                                            mutableState.value =
                                                VoiceMemoPlayerState(
                                                    currentPositionMs = completedDuration,
                                                    durationMs = completedDuration,
                                                    filePath = completedPath,
                                                )
                                        }
                                    }
                                }
                            }
                        }
                        createdPlayer.setOnErrorListener { _, _, _ ->
                            scope.launch {
                                lock.withLock { releaseLocked() }
                            }
                            true
                        }
                        createdPlayer.start()
                        player = createdPlayer
                        currentFilePath = file.absolutePath
                        speedIndex = 0
                        mutableState.value =
                            VoiceMemoPlayerState(
                                isPlaying = true,
                                currentPositionMs = 0,
                                durationMs = createdPlayer.duration.coerceAtLeast(0),
                                playbackSpeed = SPEEDS[speedIndex],
                                filePath = file.absolutePath,
                            )
                        progressJob = scope.launch { updateProgress(createdPlayer) }
                        Result.success(Unit)
                    } catch (failure: IOException) {
                        createdPlayer.release()
                        Result.failure(failure)
                    } catch (failure: IllegalStateException) {
                        createdPlayer.release()
                        Result.failure(failure)
                    }
                }
            }

        suspend fun pause() {
            withContext(dispatchers.io) {
                lock.withLock {
                    player?.let { activePlayer ->
                        activePlayer.pause()
                        mutableState.value =
                            mutableState.value.copy(
                                isPlaying = false,
                                currentPositionMs = activePlayer.currentPosition.coerceAtLeast(0),
                            )
                    }
                }
            }
        }

        suspend fun seekTo(positionMs: Int) {
            withContext(dispatchers.io) {
                lock.withLock {
                    player?.let { activePlayer ->
                        val position =
                            positionMs.coerceIn(
                                0,
                                activePlayer.duration.coerceAtLeast(0),
                            )
                        activePlayer.seekTo(position)
                        mutableState.value = mutableState.value.copy(currentPositionMs = position)
                    }
                }
            }
        }

        suspend fun cycleSpeed(): Result<Float> =
            withContext(dispatchers.io) {
                lock.withLock {
                    val activePlayer =
                        player ?: return@withContext Result.failure(IllegalStateException("No voice memo is loaded"))
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
                        return@withContext Result.failure(
                            UnsupportedOperationException("Playback speed controls require API 23 or newer"),
                        )
                    }
                    speedIndex = (speedIndex + 1) % SPEEDS.size
                    val speed = SPEEDS[speedIndex]
                    try {
                        activePlayer.playbackParams = PlaybackParams().setSpeed(speed)
                    } catch (failure: IllegalArgumentException) {
                        return@withContext Result.failure(failure)
                    } catch (failure: IllegalStateException) {
                        return@withContext Result.failure(failure)
                    }
                    mutableState.value = mutableState.value.copy(playbackSpeed = speed)
                    Result.success(speed)
                }
            }

        suspend fun release() {
            withContext(dispatchers.io) {
                lock.withLock { releaseLocked() }
            }
        }

        private suspend fun resumeCurrentPlayer(): Result<Unit> {
            val activePlayer = player ?: return Result.failure(IllegalStateException("No voice memo is loaded"))
            return try {
                activePlayer.start()
                mutableState.value = mutableState.value.copy(isPlaying = true)
                Result.success(Unit)
            } catch (failure: IllegalStateException) {
                Result.failure(failure)
            }
        }

        @Suppress("SwallowedException")
        private suspend fun updateProgress(activePlayer: MediaPlayer) {
            while (currentCoroutineContext().isActive) {
                delay(PROGRESS_INTERVAL_MILLIS)
                if (player !== activePlayer) return
                try {
                    mutableState.value =
                        mutableState.value.copy(
                            currentPositionMs = activePlayer.currentPosition.coerceAtLeast(0),
                        )
                } catch (failure: IllegalStateException) {
                    scope.launch {
                        lock.withLock { releaseLocked() }
                    }
                    return
                }
            }
        }

        private suspend fun releaseLocked() {
            progressJob?.cancelAndJoin()
            progressJob = null
            player?.release()
            player = null
            currentFilePath = null
            speedIndex = 0
            mutableState.value = VoiceMemoPlayerState()
        }

        private companion object {
            const val PROGRESS_INTERVAL_MILLIS = 100L
            val SPEEDS = listOf(1.0f, 1.5f, 2.0f)
        }
    }
