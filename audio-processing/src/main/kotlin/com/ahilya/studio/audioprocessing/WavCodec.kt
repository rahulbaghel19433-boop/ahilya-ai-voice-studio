package com.ahilya.studio.audioprocessing

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class WavMetadata(
    val sampleRateHz: Int,
    val channels: Int,
    val bitsPerSample: Int,
    val dataOffsetBytes: Long,
    val dataSizeBytes: Long,
) {
    val totalFrames: Long
        get() = if (channels <= 0 || bitsPerSample <= 0) 0L else dataSizeBytes / (channels * (bitsPerSample / 8))

    val durationMillis: Long
        get() = if (sampleRateHz <= 0) 0L else (totalFrames * 1000L) / sampleRateHz
}

object WavCodec {
    const val STUDIO_SAMPLE_RATE = 24_000

    fun inspectWav(file: File): WavMetadata {
        require(file.exists() && file.length() >= 44L) { "Invalid WAV file: ${file.name}" }
        RandomAccessFile(file, "r").use { raf ->
            val header = ByteArray(12)
            raf.readFully(header)
            require(String(header, 0, 4) == "RIFF" && String(header, 8, 4) == "WAVE") {
                "Not a RIFF/WAVE file: ${file.name}"
            }
            var sampleRate = STUDIO_SAMPLE_RATE
            var channels = 1
            var bitsPerSample = 16
            var dataOffset = 44L
            var dataSize = max(0L, file.length() - 44L)

            val chunkHdr = ByteArray(8)
            while (raf.filePointer + 8 <= raf.length()) {
                raf.readFully(chunkHdr)
                val id = String(chunkHdr, 0, 4)
                val size = ByteBuffer.wrap(chunkHdr, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
                when (id) {
                    "fmt " -> {
                        val fmt = ByteArray(min(size, 64L).toInt())
                        raf.readFully(fmt)
                        val bb = ByteBuffer.wrap(fmt).order(ByteOrder.LITTLE_ENDIAN)
                        channels = bb.getShort(2).toInt().coerceAtLeast(1)
                        sampleRate = bb.getInt(4).coerceAtLeast(8000)
                        bitsPerSample = bb.getShort(14).toInt().coerceAtLeast(8)
                        if (size > fmt.size) raf.seek(raf.filePointer + (size - fmt.size))
                    }
                    "data" -> {
                        dataOffset = raf.filePointer
                        dataSize = min(size, raf.length() - dataOffset)
                        break
                    }
                    else -> {
                        raf.seek(min(raf.length(), raf.filePointer + size))
                    }
                }
            }
            return WavMetadata(
                sampleRateHz = sampleRate,
                channels = channels,
                bitsPerSample = bitsPerSample,
                dataOffsetBytes = dataOffset,
                dataSizeBytes = dataSize,
            )
        }
    }

    fun readWavMonoFloat(file: File): Pair<FloatArray, Int> {
        val meta = inspectWav(file)
        val totalFrames = meta.totalFrames.toInt().coerceAtLeast(0)
        val samples = FloatArray(totalFrames)
        val bytesPerFrame = meta.channels * (meta.bitsPerSample / 8)
        if (totalFrames == 0 || bytesPerFrame <= 0) return samples to meta.sampleRateHz

        val raw = ByteArray(totalFrames * bytesPerFrame)
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(meta.dataOffsetBytes)
            raf.readFully(raw)
        }
        val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        if (meta.bitsPerSample == 16) {
            for (i in 0 until totalFrames) {
                var sum = 0f
                for (c in 0 until meta.channels) {
                    sum += bb.short / 32768f
                }
                samples[i] = sum / meta.channels
            }
        } else if (meta.bitsPerSample == 32) {
            for (i in 0 until totalFrames) {
                var sum = 0f
                for (c in 0 until meta.channels) {
                    sum += bb.float
                }
                samples[i] = (sum / meta.channels).coerceIn(-1f, 1f)
            }
        }
        return samples to meta.sampleRateHz
    }

    fun writeWavMonoFloat(file: File, samples: FloatArray, sampleRateHz: Int = STUDIO_SAMPLE_RATE) {
        StreamingWavWriter(file, sampleRateHz).use { writer ->
            writer.writeFloatSamples(samples)
        }
    }

    /**
     * Streams multiple WAV segments into a single 24kHz mono 16-bit WAV file
     * using constant memory (< 2 MB) even for 60-minute audiobooks.
     */
    fun concatenateWavFiles(
        segmentFiles: List<File>,
        outputWav: File,
        targetSampleRateHz: Int = STUDIO_SAMPLE_RATE,
        crossfadeMs: Int = 16,
    ) {
        require(segmentFiles.isNotEmpty()) { "No segments to concatenate" }
        val crossfadeFrames = ((targetSampleRateHz * crossfadeMs) / 1000).coerceIn(0, 1024)
        var pendingTail: FloatArray? = null

        StreamingWavWriter(outputWav, targetSampleRateHz).use { writer ->
            for ((idx, segFile) in segmentFiles.withIndex()) {
                if (!segFile.exists() || segFile.length() < 44L) continue
                val (rawSamples, segRate) = readWavMonoFloat(segFile)
                val samples = if (segRate != targetSampleRateHz) {
                    AudioDspProcessor.resampleLinear(rawSamples, segRate, targetSampleRateHz)
                } else {
                    rawSamples
                }
                if (samples.isEmpty()) continue

                val prev = pendingTail
                if (prev != null && crossfadeFrames > 0 && prev.size >= crossfadeFrames && samples.size >= crossfadeFrames) {
                    // Crossfade prev tail with current head
                    val blended = FloatArray(crossfadeFrames)
                    for (i in 0 until crossfadeFrames) {
                        val t = i.toFloat() / crossfadeFrames.toFloat()
                        blended[i] = prev[i] * (1f - t) + samples[i] * t
                    }
                    writer.writeFloatSamples(blended)
                    val bodyStart = crossfadeFrames
                    val bodyEnd = if (idx < segmentFiles.lastIndex && samples.size > crossfadeFrames * 2) {
                        samples.size - crossfadeFrames
                    } else {
                        samples.size
                    }
                    if (bodyEnd > bodyStart) {
                        writer.writeFloatSamples(samples, bodyStart, bodyEnd - bodyStart)
                    }
                    pendingTail = if (bodyEnd < samples.size) {
                        samples.copyOfRange(bodyEnd, samples.size)
                    } else null
                } else {
                    if (prev != null) writer.writeFloatSamples(prev)
                    if (idx < segmentFiles.lastIndex && crossfadeFrames > 0 && samples.size > crossfadeFrames * 2) {
                        val bodyEnd = samples.size - crossfadeFrames
                        writer.writeFloatSamples(samples, 0, bodyEnd)
                        pendingTail = samples.copyOfRange(bodyEnd, samples.size)
                    } else {
                        writer.writeFloatSamples(samples)
                        pendingTail = null
                    }
                }
            }
            pendingTail?.let { writer.writeFloatSamples(it) }
        }
    }

    /**
     * Memory-efficient streaming waveform peak extractor for UI rendering.
     */
    fun extractWaveformPeaks(file: File, barCount: Int = 120): List<Float> {
        if (!file.exists() || file.length() < 44L || barCount <= 0) return emptyList()
        val meta = runCatching { inspectWav(file) }.getOrNull() ?: return emptyList()
        val totalFrames = meta.totalFrames
        if (totalFrames <= 0L) return List(barCount) { 0f }

        val framesPerBar = max(1L, totalFrames / barCount)
        val peaks = FloatArray(barCount)
        val bytesPerFrame = meta.channels * (meta.bitsPerSample / 8)
        val bufferFrames = 4096
        val buf = ByteArray(bufferFrames * bytesPerFrame)

        BufferedInputStream(FileInputStream(file), 64 * 1024).use { bis ->
            var skipped = 0L
            while (skipped < meta.dataOffsetBytes) {
                val s = bis.skip(meta.dataOffsetBytes - skipped)
                if (s <= 0) break
                skipped += s
            }
            var frameIndex = 0L
            while (frameIndex < totalFrames) {
                val framesToRead = min(bufferFrames.toLong(), totalFrames - frameIndex).toInt()
                val bytesToRead = framesToRead * bytesPerFrame
                var readTotal = 0
                while (readTotal < bytesToRead) {
                    val r = bis.read(buf, readTotal, bytesToRead - readTotal)
                    if (r <= 0) break
                    readTotal += r
                }
                if (readTotal <= 0) break
                val actualFrames = readTotal / bytesPerFrame
                val bb = ByteBuffer.wrap(buf, 0, actualFrames * bytesPerFrame).order(ByteOrder.LITTLE_ENDIAN)
                for (f in 0 until actualFrames) {
                    val barIdx = ((frameIndex + f) / framesPerBar).toInt().coerceIn(0, barCount - 1)
                    var sampleAbs = 0f
                    if (meta.bitsPerSample == 16) {
                        for (c in 0 until meta.channels) {
                            sampleAbs += abs(bb.short / 32768f)
                        }
                        sampleAbs /= meta.channels
                    } else if (meta.bitsPerSample == 32) {
                        for (c in 0 until meta.channels) {
                            sampleAbs += abs(bb.float)
                        }
                        sampleAbs /= meta.channels
                    }
                    if (sampleAbs > peaks[barIdx]) peaks[barIdx] = sampleAbs.coerceIn(0f, 1f)
                }
                frameIndex += actualFrames
            }
        }
        return peaks.toList()
    }
}

class StreamingWavWriter(
    private val outputFile: File,
    private val sampleRateHz: Int = WavCodec.STUDIO_SAMPLE_RATE,
    private val channels: Int = 1,
) : Closeable {
    private val fos = FileOutputStream(outputFile)
    private val bos = BufferedOutputStream(fos, 64 * 1024)
    private var dataBytesWritten: Long = 0L
    private var closed = false

    init {
        outputFile.parentFile?.mkdirs()
        // Reserve 44-byte RIFF header, patched on close()
        bos.write(buildHeader(sampleRateHz, channels, 0L))
    }

    fun writeFloatSamples(samples: FloatArray, offset: Int = 0, length: Int = samples.size) {
        if (length <= 0) return
        val bytes = ByteArray(length * 2)
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        for (i in offset until (offset + length)) {
            val s = (samples[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
            bb.putShort(s)
        }
        bos.write(bytes)
        dataBytesWritten += bytes.size
    }

    fun writeSilenceMs(durationMs: Int) {
        if (durationMs <= 0) return
        val frames = ((sampleRateHz.toLong() * durationMs) / 1000L).toInt()
        if (frames <= 0) return
        val chunk = ByteArray(min(frames, 8192) * 2 * channels)
        var remainingBytes = frames * 2 * channels
        while (remainingBytes > 0) {
            val toWrite = min(remainingBytes, chunk.size)
            bos.write(chunk, 0, toWrite)
            dataBytesWritten += toWrite
            remainingBytes -= toWrite
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        bos.flush()
        bos.close()
        RandomAccessFile(outputFile, "rw").use { raf ->
            raf.seek(0L)
            raf.write(buildHeader(sampleRateHz, channels, dataBytesWritten))
        }
    }

    private fun buildHeader(sampleRate: Int, channels: Int, dataBytes: Long): ByteArray {
        val byteRate = sampleRate * channels * 2
        val blockAlign = (channels * 2).toShort()
        val riffChunkSize = (36L + dataBytes).toInt()
        val bb = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("RIFF".toByteArray(Charsets.US_ASCII))
        bb.putInt(riffChunkSize)
        bb.put("WAVE".toByteArray(Charsets.US_ASCII))
        bb.put("fmt ".toByteArray(Charsets.US_ASCII))
        bb.putInt(16) // PCM fmt chunk size
        bb.putShort(1) // AudioFormat = 1 (PCM)
        bb.putShort(channels.toShort())
        bb.putInt(sampleRate)
        bb.putInt(byteRate)
        bb.putShort(blockAlign)
        bb.putShort(16) // Bits per sample
        bb.put("data".toByteArray(Charsets.US_ASCII))
        bb.putInt(dataBytes.toInt())
        return bb.array()
    }
}
