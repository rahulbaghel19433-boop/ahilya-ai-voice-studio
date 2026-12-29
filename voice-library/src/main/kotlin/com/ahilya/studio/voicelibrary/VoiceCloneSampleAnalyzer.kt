package com.ahilya.studio.voicelibrary

import com.ahilya.studio.core.model.AudioQualityReport
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Analyzes user-provided WAV/PCM voice recordings for quality metrics (duration, RMS, peak,
 * clipping ratio, silence ratio, estimated SNR) before storing a local Voice Cloning profile.
 *
 * NOTE: Kokoro-82M `.litertlm` does NOT support zero-shot or on-device voice cloning.
 * This analyzer validates real audio metrics and stores consented local profiles cleanly
 * until a cloning-capable offline model is integrated.
 */
object VoiceCloneSampleAnalyzer {

    const val ENGINE_CLONING_STATUS =
        "Consent & sample verified locally. Active Kokoro-82M engine does not support neural voice cloning yet."

    fun analyzeWavFile(file: File): AudioQualityReport {
        if (!file.exists() || file.length() < 44L) {
            return AudioQualityReport(
                durationSeconds = 0f,
                sampleRateHz = 0,
                rmsDbfs = -96f,
                peakDbfs = -96f,
                clippingRatio = 0f,
                silenceRatio = 1f,
                estimatedSnrDb = 0f,
                passedMinimumQuality = false,
                summaryMessage = "File missing or invalid WAV header.",
            )
        }

        val bytes = file.readBytes()
        if (bytes.size < 44 || String(bytes, 0, 4) != "RIFF" || String(bytes, 8, 4) != "WAVE") {
            return AudioQualityReport(
                durationSeconds = 0f,
                sampleRateHz = 0,
                rmsDbfs = -96f,
                peakDbfs = -96f,
                clippingRatio = 0f,
                silenceRatio = 1f,
                estimatedSnrDb = 0f,
                passedMinimumQuality = false,
                summaryMessage = "Unsupported file format. Please upload a 16-bit PCM WAV sample.",
            )
        }

        val header = ByteBuffer.wrap(bytes, 0, 44).order(ByteOrder.LITTLE_ENDIAN)
        val channels = header.getShort(22).toInt().coerceAtLeast(1)
        val sampleRate = header.getInt(24).coerceAtLeast(8000)
        val bitsPerSample = header.getShort(34).toInt()
        if (bitsPerSample != 16) {
            return AudioQualityReport(
                durationSeconds = 0f,
                sampleRateHz = sampleRate,
                rmsDbfs = -96f,
                peakDbfs = -96f,
                clippingRatio = 0f,
                silenceRatio = 1f,
                estimatedSnrDb = 0f,
                passedMinimumQuality = false,
                summaryMessage = "Only 16-bit PCM WAV samples are supported for quality inspection.",
            )
        }

        // Locate data chunk
        var offset = 12
        var dataOffset = 44
        var dataSize = bytes.size - 44
        while (offset + 8 <= bytes.size) {
            val chunkId = String(bytes, offset, 4)
            val chunkLen = ByteBuffer.wrap(bytes, offset + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (chunkId == "data") {
                dataOffset = offset + 8
                dataSize = chunkLen.coerceAtMost(bytes.size - dataOffset).coerceAtLeast(0)
                break
            }
            offset += 8 + chunkLen.coerceAtLeast(0)
        }

        val frameCount = dataSize / (2 * channels)
        if (frameCount <= 0) {
            return AudioQualityReport(
                durationSeconds = 0f,
                sampleRateHz = sampleRate,
                rmsDbfs = -96f,
                peakDbfs = -96f,
                clippingRatio = 0f,
                silenceRatio = 1f,
                estimatedSnrDb = 0f,
                passedMinimumQuality = false,
                summaryMessage = "Audio file contains 0 PCM frames.",
            )
        }

        val pcmBuf = ByteBuffer.wrap(bytes, dataOffset, dataSize).order(ByteOrder.LITTLE_ENDIAN)
        var sumSq = 0.0
        var peak = 0f
        var clippedCount = 0
        var silentCount = 0

        val windowSize = (sampleRate / 50).coerceAtLeast(160) // 20 ms frames for noise floor vs speech
        val windowRmsList = ArrayList<Float>(frameCount / windowSize + 1)
        var winSumSq = 0.0
        var winCounter = 0

        for (i in 0 until frameCount) {
            var mono = 0f
            for (c in 0 until channels) {
                mono += pcmBuf.short / 32768f
            }
            mono /= channels
            val absVal = abs(mono)
            if (absVal > peak) peak = absVal
            if (absVal >= 0.99f) clippedCount++
            if (absVal < 0.008f) silentCount++

            val sq = (mono * mono).toDouble()
            sumSq += sq
            winSumSq += sq
            winCounter++
            if (winCounter >= windowSize) {
                windowRmsList.add(sqrt(winSumSq / winCounter).toFloat())
                winSumSq = 0.0
                winCounter = 0
            }
        }

        val durationSec = frameCount.toFloat() / sampleRate.toFloat()
        val rms = sqrt(sumSq / frameCount).toFloat().coerceAtLeast(1e-6f)
        val rmsDbfs = 20f * log10(rms)
        val peakDbfs = 20f * log10(peak.coerceAtLeast(1e-6f))
        val clippingRatio = clippedCount.toFloat() / frameCount.toFloat()
        val silenceRatio = silentCount.toFloat() / frameCount.toFloat()

        val sortedWindows = windowRmsList.sorted()
        val noiseFloor = if (sortedWindows.isNotEmpty()) {
            sortedWindows[(sortedWindows.size * 0.15).toInt()].coerceAtLeast(1e-5f)
        } else 1e-5f
        val speechLevel = if (sortedWindows.isNotEmpty()) {
            sortedWindows[(sortedWindows.size * 0.85).toInt()].coerceAtLeast(noiseFloor)
        } else rms
        val estimatedSnr = (20f * log10(speechLevel / noiseFloor)).coerceIn(0f, 60f)

        val issues = mutableListOf<String>()
        if (durationSec < 10f) issues.add("Record at least 10 seconds (recommended 20-60s)")
        if (clippingRatio > 0.01f) issues.add("High clipping detected (>1%), lower mic gain")
        if (silenceRatio > 0.65f) issues.add("Too much silence (>65%)")
        if (estimatedSnr < 12f) issues.add("High background noise (SNR < 12 dB)")
        if (rmsDbfs < -36f) issues.add("Audio level too quiet (< -36 dBFS)")

        val passed = issues.isEmpty()
        val summary = if (passed) {
            "Studio quality passed: ${String.format("%.1f", durationSec)}s, SNR ${String.format("%.1f", estimatedSnr)} dB, RMS ${String.format("%.1f", rmsDbfs)} dBFS."
        } else {
            issues.joinToString(" • ")
        }

        return AudioQualityReport(
            durationSeconds = durationSec,
            sampleRateHz = sampleRate,
            rmsDbfs = rmsDbfs,
            peakDbfs = peakDbfs,
            clippingRatio = clippingRatio,
            silenceRatio = silenceRatio,
            estimatedSnrDb = estimatedSnr,
            passedMinimumQuality = passed,
            summaryMessage = summary,
        )
    }

    /**
     * Estimates median fundamental frequency (F0 in Hz) across active voiced frames
     * using normalized autocorrelation (75 Hz .. 320 Hz).
     */
    fun estimateFundamentalPitchHz(file: File): Float {
        if (!file.exists() || file.length() < 44L) return 0f
        val bytes = file.readBytes()
        if (bytes.size < 44 || String(bytes, 0, 4) != "RIFF") return 0f
        val header = ByteBuffer.wrap(bytes, 0, 44).order(ByteOrder.LITTLE_ENDIAN)
        val channels = header.getShort(22).toInt().coerceAtLeast(1)
        val sampleRate = header.getInt(24).coerceAtLeast(8000)
        val bitsPerSample = header.getShort(34).toInt()
        if (bitsPerSample != 16) return 0f

        val dataOffset = 44
        val dataSize = (bytes.size - dataOffset).coerceAtLeast(0)
        val frames = dataSize / (2 * channels)
        if (frames < sampleRate / 10) return 0f

        val pcmBuf = ByteBuffer.wrap(bytes, dataOffset, dataSize).order(ByteOrder.LITTLE_ENDIAN)
        val mono = FloatArray(frames)
        for (i in 0 until frames) {
            var acc = 0f
            for (c in 0 until channels) acc += pcmBuf.short / 32768f
            mono[i] = acc / channels
        }

        val winSize = (sampleRate * 0.035f).toInt().coerceIn(256, 2048)
        val step = winSize
        val minLag = (sampleRate / 320).coerceAtLeast(16)
        val maxLag = (sampleRate / 75).coerceAtMost(winSize / 2)
        if (maxLag <= minLag) return 0f

        val f0List = ArrayList<Float>()
        var pos = 0
        while (pos + winSize < mono.size && f0List.size < 120) {
            var energy = 0.0
            for (k in 0 until winSize) {
                val v = mono[pos + k].toDouble()
                energy += v * v
            }
            val rms = sqrt(energy / winSize)
            if (rms > 0.025) {
                var bestLag = -1
                var bestCorr = 0.0
                for (lag in minLag..maxLag) {
                    var num = 0.0
                    var denA = 0.0
                    var denB = 0.0
                    val limit = winSize - lag
                    for (k in 0 until limit) {
                        val a = mono[pos + k].toDouble()
                        val b = mono[pos + k + lag].toDouble()
                        num += a * b
                        denA += a * a
                        denB += b * b
                    }
                    val corr = num / (sqrt(denA * denB) + 1e-9)
                    if (corr > bestCorr) {
                        bestCorr = corr
                        bestLag = lag
                    }
                }
                if (bestLag > 0 && bestCorr > 0.55) {
                    f0List.add(sampleRate.toFloat() / bestLag.toFloat())
                }
            }
            pos += step
        }

        if (f0List.isEmpty()) return 0f
        val sorted = f0List.sorted()
        return sorted[sorted.size / 2]
    }

    data class ToneMatchSuggestion(
        val recommendedVoiceId: String,
        val pitchOffsetSemitones: Float,
    )

    fun suggestToneMatch(estimatedPitchHz: Float): ToneMatchSuggestion {
        if (estimatedPitchHz <= 0f) {
            return ToneMatchSuggestion("hm_omega_deep", 0.0f)
        }
        return if (estimatedPitchHz < 160f) {
            // Typical adult male register (~115 Hz baseline for hm_omega)
            val ratio = (estimatedPitchHz / 120f).coerceIn(0.75f, 1.35f)
            val st = (12.0 * kotlin.math.ln(ratio.toDouble()) / kotlin.math.ln(2.0)).toFloat().coerceIn(-3.0f, 3.0f)
            ToneMatchSuggestion("hm_omega_deep", st)
        } else {
            // Typical female / higher register (~205 Hz baseline for hf_alpha)
            val ratio = (estimatedPitchHz / 205f).coerceIn(0.75f, 1.35f)
            val st = (12.0 * kotlin.math.ln(ratio.toDouble()) / kotlin.math.ln(2.0)).toFloat().coerceIn(-3.0f, 3.0f)
            ToneMatchSuggestion("hf_alpha_natural", st)
        }
    }
}
