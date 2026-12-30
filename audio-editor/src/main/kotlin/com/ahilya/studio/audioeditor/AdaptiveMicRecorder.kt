package com.ahilya.studio.audioeditor

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.ahilya.studio.audioprocessing.AudioDspProcessor
import com.ahilya.studio.audioprocessing.StreamingWavWriter
import com.ahilya.studio.audioprocessing.WavCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.sqrt

/**
 * Hardware-adaptive Android PCM microphone capturer that negotiates supported sample rates
 * (48000 -> 44100 -> 16000 -> 24000 Hz) and outputs a clean 24 kHz studio mono WAV file.
 */
object AdaptiveMicRecorder {

    data class MicSessionConfig(
        val recorder: AudioRecord,
        val sampleRateHz: Int,
        val bufferSizeBytes: Int,
    )

    @SuppressLint("MissingPermission")
    fun openSupportedRecorder(): MicSessionConfig? {
        val sources = intArrayOf(
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.DEFAULT,
        )
        val rates = intArrayOf(48_000, 44_100, 16_000, 24_000)

        for (src in sources) {
            for (rate in rates) {
                val minBuf = AudioRecord.getMinBufferSize(
                    rate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                )
                if (minBuf <= 0) continue
                val bufSize = (minBuf * 2).coerceAtLeast(8192)
                val rec = runCatching {
                    AudioRecord(
                        src,
                        rate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        bufSize,
                    )
                }.getOrNull() ?: continue

                if (rec.state == AudioRecord.STATE_INITIALIZED) {
                    return MicSessionConfig(rec, rate, bufSize)
                }
                runCatching { rec.release() }
            }
        }
        return null
    }

    suspend fun recordToStudioWav(
        targetWavFile: File,
        isStillRecording: () -> Boolean,
        onTelemetry: (elapsedMs: Long, level: Float) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        val session = openSupportedRecorder()
            ?: return@withContext Result.failure(
                IllegalStateException("Microphone hardware could not initialize at any supported sample rate.")
            )

        val tempCaptureFile = if (session.sampleRateHz == WavCodec.STUDIO_SAMPLE_RATE) {
            targetWavFile
        } else {
            File(targetWavFile.parentFile, "${targetWavFile.nameWithoutExtension}_cap.wav")
        }

        val recorder = session.recorder
        val startMs = System.currentTimeMillis()
        var lastTelemetryMs = 0L
        var totalSamplesWritten = 0L

        try {
            recorder.startRecording()
            val buf = ShortArray((session.bufferSizeBytes / 2).coerceAtLeast(1024))
            StreamingWavWriter(tempCaptureFile, session.sampleRateHz).use { writer ->
                while (isStillRecording()) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read > 0) {
                        var sumSq = 0.0
                        val floats = FloatArray(read) { i ->
                            val v = buf[i] / 32768f
                            sumSq += (v * v).toDouble()
                            v
                        }
                        writer.writeFloatSamples(floats)
                        totalSamplesWritten += read

                        val now = System.currentTimeMillis()
                        if (now - lastTelemetryMs >= 100L) {
                            lastTelemetryMs = now
                            val rms = sqrt(sumSq / read).toFloat()
                            val level = (rms * 5.0f).coerceIn(0f, 1f)
                            onTelemetry(now - startMs, level)
                        }
                    } else if (read < 0) {
                        break
                    }
                }
            }
        } catch (t: Throwable) {
            runCatching { tempCaptureFile.delete() }
            return@withContext Result.failure(t)
        } finally {
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
        }

        if (totalSamplesWritten < session.sampleRateHz / 4 || !tempCaptureFile.exists() || tempCaptureFile.length() <= 44L) {
            if (tempCaptureFile != targetWavFile) runCatching { tempCaptureFile.delete() }
            runCatching { targetWavFile.delete() }
            return@withContext Result.failure(
                IllegalStateException("Recording too short (< 0.25s) or microphone captured no audio.")
            )
        }

        if (session.sampleRateHz != WavCodec.STUDIO_SAMPLE_RATE) {
            try {
                val (captured, rate) = WavCodec.readWavMonoFloat(tempCaptureFile)
                val studio24k = AudioDspProcessor.resampleLinear(captured, rate, WavCodec.STUDIO_SAMPLE_RATE)
                WavCodec.writeWavMonoFloat(targetWavFile, studio24k, WavCodec.STUDIO_SAMPLE_RATE)
            } finally {
                runCatching { tempCaptureFile.delete() }
            }
        }

        Result.success(targetWavFile)
    }
}
