package com.ahilya.studio.audioprocessing

import com.ahilya.studio.core.model.StudioMasteringPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class AudioDspAndWavTest {

    @Test
    fun `wav streaming writer and streaming concatenation preserve duration and waveform peaks`() {
        val dir = Files.createTempDirectory("ahilya_wav_test").toFile()
        try {
            val sr = 24_000
            val tone = FloatArray(sr) { i ->
                (0.4f * sin(2.0 * PI * 440.0 * i / sr)).toFloat()
            }
            val seg1 = File(dir, "seg1.wav")
            val seg2 = File(dir, "seg2.wav")
            StreamingWavWriter(seg1, sr).use {
                it.writeFloatSamples(tone)
                it.writeSilenceMs(200)
            }
            StreamingWavWriter(seg2, sr).use {
                it.writeFloatSamples(tone)
            }

            val merged = File(dir, "merged.wav")
            WavCodec.concatenateWavFiles(listOf(seg1, seg2), merged, targetSampleRateHz = sr, crossfadeMs = 16)
            val meta = WavCodec.inspectWav(merged)
            assertTrue(meta.durationMillis in 2100L..2250L)

            val peaks = WavCodec.extractWaveformPeaks(merged, barCount = 40)
            assertEquals(40, peaks.size)
            assertTrue(peaks.maxOrNull()!! > 0.3f)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `pitch shift preserves sample count and mastering presets produce bounded non-clipping audio`() {
        val sr = 24_000
        val speech = FloatArray(sr / 2) { i -> (0.35f * sin(2.0 * PI * 300.0 * i / sr)).toFloat() }
        val silence = FloatArray(sr)
        val combined = speech + silence + speech

        val pitched = AudioDspProcessor.shiftPitchPreserveDuration(speech, sr, semitones = -2.0f)
        assertEquals(speech.size, pitched.size)

        val trimmed = AudioDspProcessor.removeSilence(combined, sr, thresholdDb = -35f, minSilenceMs = 200)
        assertTrue(trimmed.size < combined.size)

        StudioMasteringPreset.entries.forEach { preset ->
            val mastered = AudioDspProcessor.processSegment(
                samples = speech,
                sampleRateHz = sr,
                pitchSemitones = 0f,
                warmthDb = 0f,
                gainDb = 0f,
                normalizeLoudness = true,
                masteringPreset = preset,
            )
            assertEquals(speech.size, mastered.size)
            assertTrue(mastered.maxOf { abs(it) } <= 1.0f)
        }

        val enhancedMic = AudioDspProcessor.enhanceRecordedVoice(speech, sr)
        assertEquals(speech.size, enhancedMic.size)
        assertTrue(enhancedMic.maxOf { abs(it) } <= 1.0f)
    }
}
