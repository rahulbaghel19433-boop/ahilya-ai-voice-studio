package com.ahilya.studio.export

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import com.ahilya.studio.audioprocessing.WavCodec
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer

/**
 * Streaming Android hardware/native AAC-in-M4A encoder using MediaCodec + MediaMuxer.
 * Works natively on Android 10+ (API 29+) without external native binaries.
 */
object M4aHardwareEncoder {

    fun encodeWavToM4a(inputWav: File, outputM4a: File, bitrateBps: Int = 192_000) {
        val meta = WavCodec.inspectWav(inputWav)
        val sampleRate = meta.sampleRateHz
        val channels = meta.channels

        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        encoder.start()

        val muxer = MediaMuxer(outputM4a.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerTrackIdx = -1
        var muxerStarted = false

        val bytesPerFrame = channels * (meta.bitsPerSample / 8)
        val chunkBytes = 4096 * bytesPerFrame
        val pcmChunk = ByteArray(chunkBytes)
        val info = MediaCodec.BufferInfo()

        var totalFramesRead = 0L
        var inputDone = false
        var outputDone = false

        try {
            BufferedInputStream(FileInputStream(inputWav), 64 * 1024).use { bis ->
                var skipped = 0L
                while (skipped < meta.dataOffsetBytes) {
                    val s = bis.skip(meta.dataOffsetBytes - skipped)
                    if (s <= 0) break
                    skipped += s
                }

                while (!outputDone) {
                    if (!inputDone) {
                        val inIdx = encoder.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val inBuf: ByteBuffer = encoder.getInputBuffer(inIdx)!!
                            inBuf.clear()
                            val toRead = minOf(pcmChunk.size, inBuf.remaining())
                            val read = bis.read(pcmChunk, 0, toRead)
                            if (read <= 0) {
                                val ptsUs = (totalFramesRead * 1_000_000L) / sampleRate
                                encoder.queueInputBuffer(
                                    inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                inBuf.put(pcmChunk, 0, read)
                                val ptsUs = (totalFramesRead * 1_000_000L) / sampleRate
                                totalFramesRead += (read / bytesPerFrame)
                                encoder.queueInputBuffer(inIdx, 0, read, ptsUs, 0)
                            }
                        }
                    }

                    val outIdx = encoder.dequeueOutputBuffer(info, 10_000)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            muxerTrackIdx = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                        outIdx >= 0 -> {
                            val outBuf = encoder.getOutputBuffer(outIdx)!!
                            if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                info.size = 0
                            }
                            if (info.size > 0 && muxerStarted) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                muxer.writeSampleData(muxerTrackIdx, outBuf, info)
                            }
                            encoder.releaseOutputBuffer(outIdx, false)
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                    }
                }
            }
        } finally {
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }
}
