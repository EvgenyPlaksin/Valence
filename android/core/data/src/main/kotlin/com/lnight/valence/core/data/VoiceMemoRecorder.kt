package com.lnight.valence.core.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.model.VoiceMemoRecording
import com.lnight.valence.core.model.VoiceMemoRecordingState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject

class VoiceMemoRecorder
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val dispatchers: DispatcherProvider,
    ) {
        private val lock = Mutex()
        private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
        private val mutableState = MutableStateFlow<VoiceMemoRecordingState>(VoiceMemoRecordingState.Idle)
        private val waveform = WaveformAccumulator()
        private var recorder: MediaRecorder? = null
        private var outputFile: File? = null
        private var startedAtMillis = 0L

        @Volatile private var accumulatedPauseMillis = 0L

        @Volatile private var pausedAtMillis: Long? = null
        private var samplingJob: Job? = null
        private var samplingFailure: Throwable? = null
        private var completedRecording: VoiceMemoRecording? = null

        val state = mutableState.asStateFlow()

        suspend fun start(): Result<Unit> =
            withContext(dispatchers.io) {
                lock.withLock {
                    if (recorder != null) {
                        return@withContext Result.failure(IllegalStateException("A voice memo is already recording"))
                    }
                    if (completedRecording != null) {
                        return@withContext Result.failure(
                            IllegalStateException("The completed voice memo must be handled before recording again"),
                        )
                    }
                    if (!hasRecordingPermission()) {
                        return@withContext Result.failure(SecurityException("RECORD_AUDIO permission is not granted"))
                    }
                    val directory = File(context.noBackupFilesDir, STAGING_DIRECTORY)
                    if (!directory.mkdirs() && !directory.isDirectory) {
                        return@withContext Result.failure(IOException("Voice memo staging directory is unavailable"))
                    }
                    samplingFailure = null
                    val file = createRecordingFile(directory).getOrElse { return@withContext Result.failure(it) }
                    val activeRecorder =
                        configureAndStartRecorder(file).getOrElse { return@withContext Result.failure(it) }
                    recorder = activeRecorder
                    outputFile = file
                    startedAtMillis = SystemClock.elapsedRealtime()
                    accumulatedPauseMillis = 0L
                    pausedAtMillis = null
                    waveform.clear()
                    mutableState.value = VoiceMemoRecordingState.Recording(0, emptyList())
                    samplingJob = scope.launch { sample(activeRecorder) }
                    Result.success(Unit)
                }
            }

        suspend fun pause(): Result<Unit> =
            withContext(dispatchers.io) {
                lock.withLock {
                    val activeRecorder =
                        recorder ?: return@withContext Result.failure(
                            IllegalStateException("No voice memo is recording"),
                        )
                    if (pausedAtMillis != null) return@withContext Result.success(Unit)
                    if (!hasRecordingPermission()) {
                        outputFile?.let { cancelLocked(activeRecorder, it) }
                        return@withContext Result.failure(SecurityException("RECORD_AUDIO permission was revoked"))
                    }
                    return@withContext try {
                        activeRecorder.pause()
                        pausedAtMillis = SystemClock.elapsedRealtime()
                        (mutableState.value as? VoiceMemoRecordingState.Recording)?.let { recording ->
                            mutableState.value =
                                recording.copy(
                                    durationMs = elapsedDuration(),
                                    isPaused = true,
                                )
                        }
                        Result.success(Unit)
                    } catch (failure: IllegalStateException) {
                        Result.failure(failure)
                    }
                }
            }

        suspend fun resume(): Result<Unit> =
            withContext(dispatchers.io) {
                lock.withLock {
                    val activeRecorder =
                        recorder ?: return@withContext Result.failure(
                            IllegalStateException("No voice memo is recording"),
                        )
                    val pausedAt = pausedAtMillis ?: return@withContext Result.success(Unit)
                    if (!hasRecordingPermission()) {
                        outputFile?.let { cancelLocked(activeRecorder, it) }
                        return@withContext Result.failure(SecurityException("RECORD_AUDIO permission was revoked"))
                    }
                    return@withContext try {
                        activeRecorder.resume()
                        accumulatedPauseMillis +=
                            RecordingDuration.elapsed(pausedAt, SystemClock.elapsedRealtime())
                        pausedAtMillis = null
                        (mutableState.value as? VoiceMemoRecordingState.Recording)?.let { recording ->
                            mutableState.value =
                                recording.copy(
                                    durationMs = elapsedDuration(),
                                    isPaused = false,
                                )
                        }
                        Result.success(Unit)
                    } catch (failure: IllegalStateException) {
                        Result.failure(failure)
                    }
                }
            }

        @Suppress("TooGenericExceptionCaught")
        suspend fun stop(): Result<VoiceMemoRecording> =
            withContext(dispatchers.io) {
                lock.withLock {
                    samplingFailure?.let { failure ->
                        samplingFailure = null
                        return@withContext Result.failure(failure)
                    }
                    completedRecording?.let { recording ->
                        completedRecording = null
                        return@withContext Result.success(recording)
                    }
                    val activeRecorder =
                        recorder ?: return@withContext Result.failure(
                            IllegalStateException("No voice memo is recording"),
                        )
                    val file =
                        outputFile ?: return@withContext Result.failure(IOException("Voice memo file is missing"))
                    if (!hasRecordingPermission()) {
                        cancelLocked(activeRecorder, file)
                        return@withContext Result.failure(SecurityException("RECORD_AUDIO permission was revoked"))
                    }
                    samplingJob?.cancel()
                    samplingJob = null
                    val durationMillis = elapsedDuration()
                    return@withContext try {
                        if (pausedAtMillis != null) activeRecorder.resume()
                        activeRecorder.stop()
                        activeRecorder.release()
                        recorder = null
                        outputFile = null
                        clearPauseState()
                        mutableState.value = VoiceMemoRecordingState.Idle
                        if (!RecordingDuration.isLongEnough(durationMillis)) {
                            deleteRecordingFile(file)
                            Result.failure(VoiceMemoTooShortException())
                        } else {
                            Result.success(
                                VoiceMemoRecording(
                                    filePath = file.absolutePath,
                                    durationMs = durationMillis,
                                    waveform = waveform.snapshot(),
                                ),
                            )
                        }
                    } catch (failure: RuntimeException) {
                        try {
                            activeRecorder.release()
                        } finally {
                            recorder = null
                            outputFile = null
                            clearPauseState()
                            try {
                                deleteRecordingFile(file)
                            } finally {
                                mutableState.value = VoiceMemoRecordingState.Idle
                            }
                        }
                        Result.failure(failure)
                    }
                }
            }

        suspend fun cancel() {
            withContext(dispatchers.io) {
                lock.withLock {
                    samplingFailure = null
                    completedRecording?.let { recording ->
                        deleteRecordingFile(File(recording.filePath))
                        completedRecording = null
                    }
                    val activeRecorder = recorder
                    val file = outputFile
                    if (activeRecorder != null && file != null) cancelLocked(activeRecorder, file)
                }
            }
        }

        private suspend fun sample(activeRecorder: MediaRecorder) {
            while (sampleOnce(activeRecorder)) {
                currentCoroutineContext().ensureActive()
            }
        }

        @Suppress("ReturnCount", "TooGenericExceptionCaught")
        private suspend fun sampleOnce(activeRecorder: MediaRecorder): Boolean {
            delay(SAMPLE_INTERVAL_MILLIS)
            currentCoroutineContext().ensureActive()
            if (!hasRecordingPermission()) {
                failRecording(activeRecorder, SecurityException("RECORD_AUDIO permission was revoked"))
                return false
            }
            if (pausedAtMillis != null) {
                (mutableState.value as? VoiceMemoRecordingState.Recording)?.let { recording ->
                    mutableState.value = recording.copy(durationMs = elapsedDuration(), isPaused = true)
                }
                return true
            }
            val amplitude =
                try {
                    activeRecorder.maxAmplitude
                } catch (failure: RuntimeException) {
                    failRecording(activeRecorder, failure)
                    return false
                }
            currentCoroutineContext().ensureActive()
            waveform.add(amplitude)
            val duration = elapsedDuration()
            mutableState.value =
                VoiceMemoRecordingState.Recording(
                    durationMs = duration,
                    waveform = waveform.snapshot(),
                )
            if (duration >= MAX_DURATION_MILLIS) {
                finishAtMaximumDuration(activeRecorder)
                return false
            }
            return true
        }

        private fun createRecordingFile(directory: File): Result<File> =
            try {
                Result.success(File.createTempFile(VOICE_MEMO_PREFIX, VOICE_MEMO_SUFFIX, directory))
            } catch (failure: IOException) {
                Result.failure(failure)
            }

        @Suppress("TooGenericExceptionCaught")
        private fun configureAndStartRecorder(file: File): Result<MediaRecorder> {
            val activeRecorder =
                try {
                    newRecorder()
                } catch (failure: RuntimeException) {
                    deleteRecordingFile(file)
                    return Result.failure(failure)
                }
            return try {
                activeRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
                activeRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                activeRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                activeRecorder.setMaxDuration(MAX_DURATION_MILLIS)
                activeRecorder.setOutputFile(file.absolutePath)
                activeRecorder.setOnInfoListener { _, what, _ ->
                    if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                        scope.launch { finishAtMaximumDuration(activeRecorder) }
                    }
                }
                activeRecorder.prepare()
                activeRecorder.start()
                Result.success(activeRecorder)
            } catch (failure: IOException) {
                releaseAfterFailure(activeRecorder, file)
                Result.failure(failure)
            } catch (failure: RuntimeException) {
                releaseAfterFailure(activeRecorder, file)
                Result.failure(failure)
            }
        }

        private fun releaseAfterFailure(
            activeRecorder: MediaRecorder,
            file: File,
        ) {
            try {
                activeRecorder.release()
            } finally {
                deleteRecordingFile(file)
            }
        }

        private suspend fun failRecording(
            activeRecorder: MediaRecorder,
            failure: Throwable,
        ) {
            lock.withLock {
                if (recorder === activeRecorder) {
                    val file = outputFile
                    samplingFailure = failure
                    if (file != null) cancelLocked(activeRecorder, file)
                }
            }
        }

        @Suppress("TooGenericExceptionCaught")
        private suspend fun finishAtMaximumDuration(activeRecorder: MediaRecorder) {
            lock.withLock {
                if (recorder !== activeRecorder) return@withLock
                val file = outputFile ?: return@withLock
                samplingJob?.cancel()
                samplingJob = null
                val result =
                    try {
                        activeRecorder.stop()
                        activeRecorder.release()
                        Result.success(
                            VoiceMemoRecording(
                                filePath = file.absolutePath,
                                durationMs = elapsedDuration().coerceAtMost(MAX_DURATION_MILLIS.toLong()),
                                waveform = waveform.snapshot(),
                            ),
                        )
                    } catch (failure: RuntimeException) {
                        try {
                            activeRecorder.release()
                        } finally {
                            deleteRecordingFile(file)
                        }
                        Result.failure(failure)
                    } finally {
                        recorder = null
                        outputFile = null
                        clearPauseState()
                        mutableState.value = VoiceMemoRecordingState.Idle
                    }
                result.onSuccess { completedRecording = it }.onFailure { samplingFailure = it }
            }
        }

        private suspend fun cancelLocked(
            activeRecorder: MediaRecorder,
            file: File,
        ) {
            samplingJob?.cancel()
            samplingJob = null
            try {
                activeRecorder.reset()
            } finally {
                try {
                    activeRecorder.release()
                } finally {
                    try {
                        deleteRecordingFile(file)
                    } finally {
                        recorder = null
                        outputFile = null
                        clearPauseState()
                        mutableState.value = VoiceMemoRecordingState.Idle
                    }
                }
            }
        }

        private fun elapsedDuration(): Long =
            RecordingDuration.elapsed(
                startedAtMillis,
                SystemClock.elapsedRealtime(),
                accumulatedPauseMillis,
                pausedAtMillis,
            )

        private fun clearPauseState() {
            accumulatedPauseMillis = 0L
            pausedAtMillis = null
        }

        private fun hasRecordingPermission(): Boolean =
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

        private fun deleteRecordingFile(file: File) {
            check(!file.exists() || file.delete()) { "Temporary voice memo deletion failed" }
        }

        @Suppress("DEPRECATION")
        private fun newRecorder(): MediaRecorder =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()

        private companion object {
            const val STAGING_DIRECTORY = "staging"
            const val VOICE_MEMO_PREFIX = "voice-memo-"
            const val VOICE_MEMO_SUFFIX = ".m4a"
            const val SAMPLE_INTERVAL_MILLIS = 100L
            const val MAX_DURATION_MILLIS = 600_000
        }
    }

class VoiceMemoTooShortException : IOException("Voice memo is too short")

internal class WaveformAccumulator {
    private val samples = ArrayList<Int>(MAX_WAVEFORM_SAMPLES)

    fun add(amplitude: Int) {
        if (samples.size == MAX_WAVEFORM_SAMPLES) downsample()
        samples += normalize(amplitude)
    }

    fun snapshot(): List<Int> = samples.toList()

    fun clear() {
        samples.clear()
    }

    private fun normalize(amplitude: Int): Int =
        ((amplitude.coerceIn(0, MAX_AMPLITUDE).toDouble() / MAX_AMPLITUDE) * WAVEFORM_SCALE).toInt()

    private fun downsample() {
        val reduced =
            samples
                .chunked(2)
                .map { pair -> pair.average().toInt() }
        samples.clear()
        samples.addAll(reduced)
    }

    private companion object {
        const val MAX_WAVEFORM_SAMPLES = 100
        const val MAX_AMPLITUDE = 32_767
        const val WAVEFORM_SCALE = 100
    }
}

internal object RecordingDuration {
    fun isLongEnough(durationMillis: Long): Boolean = durationMillis >= MIN_DURATION_MILLIS

    fun elapsed(
        startedAtMillis: Long,
        nowMillis: Long,
        accumulatedPauseMillis: Long = 0L,
        pausedAtMillis: Long? = null,
    ): Long {
        val currentPauseMillis =
            pausedAtMillis?.let { (nowMillis - it).coerceAtLeast(0L) } ?: 0L
        return (
            (nowMillis - startedAtMillis).coerceAtLeast(0L) -
                accumulatedPauseMillis.coerceAtLeast(0L) -
                currentPauseMillis
        ).coerceAtLeast(0L)
    }

    private const val MIN_DURATION_MILLIS = 350L
}
