package com.ahilya.studio.audioeditor

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.io.Closeable

/**
 * Real-time 24 kHz mono float32 AudioTrack player for clause-by-clause low-latency streaming.
 */
class LivePcmStreamPlayer(
    private val sampleRateHz: Int = 24_000,
) : Closeable {
    private val minBufBytes = AudioTrack.getMinBufferSize(
        sampleRateHz,
        AudioFormat.CHANNEL_OUT_MONO,
        AudioFormat.ENCODING_PCM_FLOAT,
    ).coerceAtLeast(16 * 1024)

    private val track: AudioTrack = AudioTrack.Builder()
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        .setAudioFormat(
            AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                .setSampleRate(sampleRateHz)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
        )
        .setBufferSizeInBytes(minBufBytes * 2)
        .setTransferMode(AudioTrack.MODE_STREAM)
        .build()

    @Volatile
    private var started = false

    fun writeChunk(samples: FloatArray) {
        if (samples.isEmpty()) return
        if (!started) {
            track.play()
            started = true
        }
        var offset = 0
        while (offset < samples.size) {
            val written = track.write(
                samples,
                offset,
                samples.size - offset,
                AudioTrack.WRITE_BLOCKING,
            )
            if (written <= 0) break
            offset += written
        }
    }

    fun writeSilenceMs(durationMs: Int) {
        if (durationMs <= 0) return
        val count = (sampleRateHz * durationMs) / 1000
        if (count > 0) writeChunk(FloatArray(count))
    }

    fun stopImmediate() {
        runCatching {
            track.pause()
            track.flush()
            track.stop()
        }
    }

    override fun close() {
        stopImmediate()
        runCatching { track.release() }
    }
}
