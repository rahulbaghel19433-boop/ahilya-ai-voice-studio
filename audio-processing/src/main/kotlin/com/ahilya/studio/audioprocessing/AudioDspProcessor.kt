package com.ahilya.studio.audioprocessing

import com.ahilya.studio.core.model.StudioMasteringPreset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Pure-Kotlin 24 kHz mono float32 DSP processor for real-time voice shaping,
 * pitch shifting, warmth EQ, broadcast compression, presence/de-essing,
 * multi-tap room reverb, loudness normalization, silence trimming,
 * fade envelopes, and background music ducked mixing.
 */
object AudioDspProcessor {

    fun processSegment(
        samples: FloatArray,
        sampleRateHz: Int,
        pitchSemitones: Float,
        warmthDb: Float,
        gainDb: Float,
        normalizeLoudness: Boolean,
        targetLufs: Float = -16.0f,
        masteringPreset: StudioMasteringPreset = StudioMasteringPreset.NATURAL,
    ): FloatArray {
        if (samples.isEmpty()) return samples
        var out = samples

        if (abs(pitchSemitones) > 0.08f) {
            out = shiftPitchPreserveDuration(out, sampleRateHz, pitchSemitones)
        }

        val totalWarmth = (warmthDb + masteringPreset.warmthDb).coerceIn(-6f, 6f)
        if (abs(totalWarmth) > 0.1f) {
            out = applyWarmthLowShelf(out, sampleRateHz, totalWarmth)
        }

        if (abs(masteringPreset.presenceDb) > 0.1f) {
            out = applyHighShelfPresence(out, sampleRateHz, masteringPreset.presenceDb)
        }

        if (masteringPreset.compressionStrength > 0.05f) {
            out = applyBroadcastCompressor(
                samples = out,
                sampleRateHz = sampleRateHz,
                strength = masteringPreset.compressionStrength,
            )
        }

        if (masteringPreset.reverbWetMix > 0.01f) {
            out = applyStudioReverb(
                samples = out,
                sampleRateHz = sampleRateHz,
                wetMix = masteringPreset.reverbWetMix,
            )
        }

        if (normalizeLoudness) {
            val effectiveTarget = if (masteringPreset != StudioMasteringPreset.NATURAL) {
                masteringPreset.targetLufs
            } else {
                targetLufs
            }
            out = normalizeToTargetLoudness(out, effectiveTarget)
        }

        if (abs(gainDb) > 0.05f) {
            val linear = 10f.pow(gainDb / 20f)
            val gained = FloatArray(out.size)
            for (i in out.indices) {
                gained[i] = softLimit(out[i] * linear)
            }
            out = gained
        }

        return out
    }

    /**
     * Shifts pitch by [semitones] without changing total audio duration:
     * 1) Normalized Cross-Correlation (NCC) WSOLA time-scale by factor = 2^(semitones/12)
     * 2) Cubic Catmull-Rom resample back to original length for cleaner voice formants.
     */
    fun shiftPitchPreserveDuration(
        samples: FloatArray,
        sampleRateHz: Int,
        semitones: Float,
    ): FloatArray {
        if (samples.size < 512 || abs(semitones) <= 0.05f) return samples
        val pitchRatio = 2.0f.pow(semitones.coerceIn(-6f, 6f) / 12.0f)
        val stretched = timeStretchWsola(samples, sampleRateHz, stretchFactor = pitchRatio)
        return resampleToExactLength(stretched, samples.size)
    }

    fun timeStretchWsola(
        samples: FloatArray,
        sampleRateHz: Int,
        stretchFactor: Float,
    ): FloatArray {
        if (samples.size < 1024 || abs(stretchFactor - 1.0f) < 0.02f) return samples
        val winSize = (sampleRateHz * 0.040f).toInt().coerceIn(512, 1200)
        val hopOut = winSize / 2
        val hopIn = max(16, (hopOut / stretchFactor).toInt())
        val searchRadius = winSize / 3

        val estOutSize = max(winSize, (samples.size * stretchFactor).toInt() + winSize)
        val output = FloatArray(estOutSize)
        val norm = FloatArray(estOutSize)

        val window = FloatArray(winSize) { i ->
            0.5f * (1f - cos(2.0 * PI * i / (winSize - 1)).toFloat())
        }

        var inPos = 0
        var outPos = 0

        while (inPos + winSize < samples.size && outPos + winSize < output.size) {
            var bestOffset = 0
            if (outPos > 0) {
                var bestNcc = Float.NEGATIVE_INFINITY
                val minOff = max(-searchRadius, -inPos)
                val maxOff = min(searchRadius, samples.size - winSize - inPos)
                var energyOut = 1e-9
                for (j in 0 until hopOut step 2) {
                    val v = output[outPos + j].toDouble()
                    energyOut += v * v
                }
                for (off in minOff..maxOff step 2) {
                    var dot = 0.0
                    var energyCand = 1e-9
                    val candidateStart = inPos + off
                    for (j in 0 until hopOut step 2) {
                        val a = output[outPos + j].toDouble()
                        val b = samples[candidateStart + j].toDouble()
                        dot += a * b
                        energyCand += b * b
                    }
                    val ncc = (dot / sqrt(energyOut * energyCand)).toFloat()
                    if (ncc > bestNcc) {
                        bestNcc = ncc
                        bestOffset = off
                    }
                }
            }

            val srcStart = (inPos + bestOffset).coerceIn(0, samples.size - winSize)
            for (j in 0 until winSize) {
                val w = window[j]
                output[outPos + j] += samples[srcStart + j] * w
                norm[outPos + j] += w
            }

            inPos += hopIn
            outPos += hopOut
        }

        val finalLen = min(output.size, outPos + hopOut)
        val result = FloatArray(finalLen)
        for (i in 0 until finalLen) {
            result[i] = if (norm[i] > 1e-4f) (output[i] / norm[i]).coerceIn(-1f, 1f) else output[i]
        }
        return result
    }

    fun resampleLinear(samples: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
        if (srcRate == dstRate || samples.isEmpty()) return samples
        val ratio = dstRate.toDouble() / srcRate.toDouble()
        val targetLen = max(1, (samples.size * ratio).toInt())
        return resampleToExactLength(samples, targetLen)
    }

    /**
     * 4-point Catmull-Rom cubic interpolation for artifact-free voice resampling.
     */
    fun resampleToExactLength(samples: FloatArray, targetLen: Int): FloatArray {
        if (samples.isEmpty() || targetLen <= 0) return FloatArray(0)
        if (samples.size == targetLen) return samples
        if (samples.size < 4) {
            val out = FloatArray(targetLen)
            val scale = (samples.size - 1).toDouble() / max(1, targetLen - 1).toDouble()
            for (i in 0 until targetLen) {
                val pos = i * scale
                val idx = pos.toInt()
                val frac = (pos - idx).toFloat()
                val s0 = samples[idx]
                val s1 = samples[min(idx + 1, samples.lastIndex)]
                out[i] = s0 + (s1 - s0) * frac
            }
            return out
        }

        val out = FloatArray(targetLen)
        val scale = (samples.size - 1).toDouble() / max(1, targetLen - 1).toDouble()
        val lastIdx = samples.lastIndex
        for (i in 0 until targetLen) {
            val pos = i * scale
            val idx = pos.toInt().coerceIn(0, lastIdx)
            val t = (pos - idx).toFloat()
            val y0 = samples[(idx - 1).coerceAtLeast(0)]
            val y1 = samples[idx]
            val y2 = samples[(idx + 1).coerceAtMost(lastIdx)]
            val y3 = samples[(idx + 2).coerceAtMost(lastIdx)]

            val t2 = t * t
            val t3 = t2 * t
            val v = 0.5f * (
                (2f * y1) +
                    (-y0 + y2) * t +
                    (2f * y0 - 5f * y1 + 4f * y2 - y3) * t2 +
                    (-y0 + 3f * y1 - 3f * y2 + y3) * t3
                )
            out[i] = v.coerceIn(-1f, 1f)
        }
        return out
    }

    /**
     * Cleans and studio-masters a real microphone recording:
     * 1) 85 Hz rumble / wind high-pass filter
     * 2) Soft noise-floor gate
     * 3) Gentle broadcast warmth & vocal presence + compressor + -16 LUFS normalization.
     */
    fun enhanceRecordedVoice(
        samples: FloatArray,
        sampleRateHz: Int,
        targetLufs: Float = -16.0f,
    ): FloatArray {
        if (samples.isEmpty()) return samples
        // 1) High-pass filter around 85 Hz to remove mic handling rumble & DC offset
        val rc = 1.0 / (2.0 * PI * 85.0)
        val dt = 1.0 / sampleRateHz.toDouble()
        val hpAlpha = (rc / (rc + dt)).toFloat()
        val highPassed = FloatArray(samples.size)
        var prevX = 0f
        var prevY = 0f
        for (i in samples.indices) {
            val x = samples[i]
            val y = hpAlpha * (prevY + x - prevX)
            highPassed[i] = y
            prevX = x
            prevY = y
        }

        // 2) Adaptive noise floor gate
        val frameSize = max(120, sampleRateHz / 50)
        val frameRms = ArrayList<Float>(highPassed.size / frameSize + 1)
        for (start in highPassed.indices step frameSize) {
            val end = min(highPassed.size, start + frameSize)
            var sumSq = 0.0
            for (k in start until end) {
                val s = highPassed[k]
                sumSq += (s * s).toDouble()
            }
            frameRms.add(sqrt(sumSq / max(1, end - start)).toFloat())
        }
        val sortedRms = frameRms.sorted()
        val noiseFloor = if (sortedRms.isNotEmpty()) {
            sortedRms[(sortedRms.size * 0.12).toInt()].coerceIn(0.001f, 0.03f)
        } else 0.004f
        val gateThreshold = noiseFloor * 1.85f
        val gated = FloatArray(highPassed.size)
        var env = 0f
        var gain = 1f
        val envAttack = exp(-1.0 / (0.005 * sampleRateHz)).toFloat()
        val envRelease = exp(-1.0 / (0.080 * sampleRateHz)).toFloat()
        for (i in highPassed.indices) {
            val x = highPassed[i]
            val ax = abs(x)
            env = if (ax > env) envAttack * env + (1f - envAttack) * ax else envRelease * env + (1f - envRelease) * ax
            val desiredGain = if (env < gateThreshold) 0.18f else 1.0f
            gain = 0.995f * gain + 0.005f * desiredGain
            gated[i] = x * gain
        }

        // 3) Studio warmth + vocal presence + compressor + normalization
        val warm = applyWarmthLowShelf(gated, sampleRateHz, 1.8f)
        val clear = applyHighShelfPresence(warm, sampleRateHz, 1.4f)
        val compressed = applyBroadcastCompressor(clear, sampleRateHz, strength = 0.45f)
        return normalizeToTargetLoudness(compressed, targetLufs)
    }

    fun applyWarmthLowShelf(
        samples: FloatArray,
        sampleRateHz: Int,
        shelfGainDb: Float,
    ): FloatArray {
        if (samples.isEmpty() || abs(shelfGainDb) < 0.1f) return samples
        val clampedDb = shelfGainDb.coerceIn(-6f, 6f)
        val fc = 220.0
        val alpha = exp(-2.0 * PI * fc / sampleRateHz).toFloat()
        val g = 10f.pow(clampedDb / 20f) - 1.0f

        val out = FloatArray(samples.size)
        var lp = 0f
        for (i in samples.indices) {
            val x = samples[i]
            lp = alpha * lp + (1f - alpha) * x
            out[i] = softLimit(x + g * lp)
        }
        return out
    }

    /**
     * High-shelf clarity / de-esser filter around 3.2 kHz.
     * Positive dB adds broadcast vocal presence; negative dB tames harsh sibilance.
     */
    fun applyHighShelfPresence(
        samples: FloatArray,
        sampleRateHz: Int,
        shelfGainDb: Float,
    ): FloatArray {
        if (samples.isEmpty() || abs(shelfGainDb) < 0.1f) return samples
        val clampedDb = shelfGainDb.coerceIn(-6f, 6f)
        val fc = 3200.0
        val alpha = exp(-2.0 * PI * fc / sampleRateHz).toFloat()
        val g = 10f.pow(clampedDb / 20f) - 1.0f

        val out = FloatArray(samples.size)
        var lp = 0f
        for (i in samples.indices) {
            val x = samples[i]
            lp = alpha * lp + (1f - alpha) * x
            val hp = x - lp
            out[i] = softLimit(x + g * hp)
        }
        return out
    }

    /**
     * Smooth RMS broadcast vocal compressor with automatic makeup gain.
     */
    fun applyBroadcastCompressor(
        samples: FloatArray,
        sampleRateHz: Int,
        strength: Float = 0.55f,
    ): FloatArray {
        if (samples.isEmpty() || strength <= 0.01f) return samples
        val s = strength.coerceIn(0f, 1f)
        val thresholdDb = -20f + (1f - s) * 6f
        val ratio = 1.5f + s * 2.5f
        val attackCoeff = exp(-1.0 / (0.008 * sampleRateHz)).toFloat()
        val releaseCoeff = exp(-1.0 / (0.140 * sampleRateHz)).toFloat()
        val makeupDb = s * 2.8f

        val out = FloatArray(samples.size)
        var env = 0f
        for (i in samples.indices) {
            val x = samples[i]
            val ax = abs(x)
            env = if (ax > env) {
                attackCoeff * env + (1f - attackCoeff) * ax
            } else {
                releaseCoeff * env + (1f - releaseCoeff) * ax
            }
            val envDb = 20f * log10(env.coerceAtLeast(1e-5f))
            val gainReductionDb = if (envDb > thresholdDb) {
                (thresholdDb - envDb) * (1f - 1f / ratio)
            } else 0f
            val totalGain = 10f.pow((gainReductionDb + makeupDb) / 20f)
            out[i] = softLimit(x * totalGain)
        }
        return out
    }

    /**
     * Smooth damped Schroeder-style room ambience with all-pass diffusion (avoids metallic comb ringing).
     */
    fun applyStudioReverb(
        samples: FloatArray,
        sampleRateHz: Int,
        wetMix: Float = 0.08f,
    ): FloatArray {
        if (samples.isEmpty() || wetMix <= 0.005f) return samples
        val wet = wetMix.coerceIn(0f, 0.25f)
        val dry = 1f - wet * 0.25f

        val delayMs = intArrayOf(31, 47, 61, 79)
        val feedback = floatArrayOf(0.28f, 0.25f, 0.22f, 0.19f)
        val buffers = Array(4) { idx ->
            FloatArray(max(64, (sampleRateHz * delayMs[idx]) / 1000))
        }
        val indices = IntArray(4)

        val apLen = max(32, (sampleRateHz * 11) / 1000)
        val apBuf = FloatArray(apLen)
        var apIdx = 0
        var dampLp = 0f

        val out = FloatArray(samples.size)
        for (i in samples.indices) {
            val x = samples[i]
            var wetSum = 0f
            for (t in 0 until 4) {
                val buf = buffers[t]
                val pos = indices[t]
                val delayed = buf[pos]
                buf[pos] = x + delayed * feedback[t]
                indices[t] = (pos + 1) % buf.size
                wetSum += delayed
            }
            val combMix = wetSum * 0.25f
            dampLp = 0.72f * dampLp + 0.28f * combMix
            val apDelayed = apBuf[apIdx]
            val apOut = -0.5f * dampLp + apDelayed
            apBuf[apIdx] = dampLp + 0.5f * apOut
            apIdx = (apIdx + 1) % apLen
            out[i] = softLimit(x * dry + apOut * wet)
        }
        return out
    }

    fun normalizeToTargetLoudness(
        samples: FloatArray,
        targetLufs: Float = -16.0f,
    ): FloatArray {
        if (samples.isEmpty()) return samples
        var sumSq = 0.0
        var activeCount = 0
        for (s in samples) {
            val a = abs(s)
            if (a > 0.005f) {
                sumSq += (s * s).toDouble()
                activeCount++
            }
        }
        if (activeCount < 64) return samples
        val rms = sqrt(sumSq / activeCount).toFloat().coerceAtLeast(1e-5f)
        val currentDbfs = 20f * log10(rms)
        val gainDb = (targetLufs - currentDbfs).coerceIn(-12f, 18f)
        val gain = 10f.pow(gainDb / 20f)

        val out = FloatArray(samples.size)
        for (i in samples.indices) {
            out[i] = softLimit(samples[i] * gain)
        }
        return out
    }

    fun removeSilence(
        samples: FloatArray,
        sampleRateHz: Int,
        thresholdDb: Float = -40f,
        minSilenceMs: Int = 260,
        keepPaddingMs: Int = 70,
    ): FloatArray {
        if (samples.isEmpty()) return samples
        val thresholdLin = 10f.pow(thresholdDb / 20f)
        val frameSize = max(120, sampleRateHz / 100)
        val totalFrames = samples.size / frameSize
        if (totalFrames == 0) return samples

        val isVoiceFrame = BooleanArray(totalFrames)
        for (f in 0 until totalFrames) {
            var peak = 0f
            val base = f * frameSize
            for (k in 0 until frameSize) {
                val a = abs(samples[base + k])
                if (a > peak) peak = a
            }
            isVoiceFrame[f] = peak >= thresholdLin
        }

        val minSilentFrames = max(1, minSilenceMs / 10)
        val padFrames = max(1, keepPaddingMs / 10)
        val keepFrame = BooleanArray(totalFrames) { true }

        var runStart = -1
        for (f in 0..totalFrames) {
            val silent = f < totalFrames && !isVoiceFrame[f]
            if (silent && runStart == -1) {
                runStart = f
            } else if (!silent && runStart != -1) {
                val runLen = f - runStart
                if (runLen > minSilentFrames + padFrames * 2) {
                    val cutStart = runStart + padFrames
                    val cutEnd = f - padFrames
                    for (k in cutStart until cutEnd) {
                        keepFrame[k] = false
                    }
                }
                runStart = -1
            }
        }

        val outList = ArrayList<Float>(samples.size)
        for (f in 0 until totalFrames) {
            if (keepFrame[f]) {
                val base = f * frameSize
                for (k in 0 until frameSize) {
                    outList.add(samples[base + k])
                }
            }
        }
        return outList.toFloatArray()
    }

    fun trimSamples(
        samples: FloatArray,
        sampleRateHz: Int,
        startMs: Long,
        endMs: Long,
    ): FloatArray {
        if (samples.isEmpty()) return samples
        val startIdx = ((startMs.coerceAtLeast(0L) * sampleRateHz) / 1000L).toInt().coerceIn(0, samples.size)
        val endIdx = ((endMs.coerceAtLeast(startMs) * sampleRateHz) / 1000L).toInt().coerceIn(startIdx, samples.size)
        return samples.copyOfRange(startIdx, endIdx)
    }

    fun applyFadeInOut(
        samples: FloatArray,
        sampleRateHz: Int,
        fadeInMs: Int,
        fadeOutMs: Int,
    ): FloatArray {
        if (samples.isEmpty()) return samples
        val out = samples.copyOf()
        val fadeInSamples = ((fadeInMs.coerceAtLeast(0) * sampleRateHz) / 1000).coerceAtMost(out.size)
        val fadeOutSamples = ((fadeOutMs.coerceAtLeast(0) * sampleRateHz) / 1000).coerceAtMost(out.size)

        for (i in 0 until fadeInSamples) {
            val t = i.toFloat() / max(1, fadeInSamples).toFloat()
            out[i] *= 0.5f * (1f - cos(PI * t).toFloat())
        }
        for (i in 0 until fadeOutSamples) {
            val t = i.toFloat() / max(1, fadeOutSamples).toFloat()
            val idx = out.lastIndex - i
            out[idx] *= 0.5f * (1f - cos(PI * t).toFloat())
        }
        return out
    }

    fun mixBackgroundMusic(
        voiceSamples: FloatArray,
        bgmSamples: FloatArray,
        sampleRateHz: Int,
        bgmLevelDb: Float = -18f,
        autoDucking: Boolean = true,
    ): FloatArray {
        if (voiceSamples.isEmpty() || bgmSamples.isEmpty()) return voiceSamples
        val baseBgmGain = 10f.pow(bgmLevelDb.coerceIn(-36f, 0f) / 20f)
        val out = FloatArray(voiceSamples.size)

        var envelope = 0f
        val attackCoeff = exp(-1.0 / (0.02 * sampleRateHz)).toFloat()
        val releaseCoeff = exp(-1.0 / (0.25 * sampleRateHz)).toFloat()

        for (i in voiceSamples.indices) {
            val v = voiceSamples[i]
            val av = abs(v)
            envelope = if (av > envelope) {
                attackCoeff * envelope + (1f - attackCoeff) * av
            } else {
                releaseCoeff * envelope + (1f - releaseCoeff) * av
            }
            val duckFactor = if (autoDucking) {
                (1f - (envelope * 4.5f).coerceIn(0f, 0.60f))
            } else 1f
            val bgm = bgmSamples[i % bgmSamples.size] * baseBgmGain * duckFactor
            out[i] = softLimit(v + bgm)
        }
        return out
    }

    private fun softLimit(x: Float): Float {
        val ax = abs(x)
        if (ax <= 0.90f) return x
        val sign = if (x >= 0f) 1f else -1f
        val excess = ax - 0.90f
        return sign * (0.90f + 0.095f * tanh(excess / 0.10f))
    }
}
