package com.lnight.valence.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceMemoRecorderTest {
    @Test
    fun waveformSamplesStayNormalizedAndCapped() {
        val waveform = WaveformAccumulator()
        repeat(5_000) { waveform.add(it * 97) }

        assertTrue(waveform.snapshot().size <= MAX_WAVEFORM_SAMPLES)
        assertTrue(waveform.snapshot().all { it in 0..MAX_WAVEFORM_AMPLITUDE })
    }

    @Test
    fun waveformClampsAmplitudeBounds() {
        val waveform = WaveformAccumulator()
        waveform.add(-1)
        waveform.add(Int.MAX_VALUE)

        assertEquals(listOf(0, MAX_WAVEFORM_AMPLITUDE), waveform.snapshot())
    }

    @Test
    fun recordingDurationUsesNonNegativeElapsedTime() {
        assertEquals(1_500L, RecordingDuration.elapsed(2_000L, 3_500L))
        assertEquals(0L, RecordingDuration.elapsed(3_500L, 2_000L))
    }

    @Test
    fun recordingDurationExcludesAccumulatedAndActivePauses() {
        assertEquals(1_300L, RecordingDuration.elapsed(1_000L, 3_000L, 500L, 2_800L))
    }

    @Test
    fun recordingDurationAllowsTheMinimumSendableVoiceMemoLength() {
        assertTrue(!RecordingDuration.isLongEnough(349L))
        assertTrue(RecordingDuration.isLongEnough(350L))
    }

    private companion object {
        const val MAX_WAVEFORM_SAMPLES = 100
        const val MAX_WAVEFORM_AMPLITUDE = 100
    }
}
