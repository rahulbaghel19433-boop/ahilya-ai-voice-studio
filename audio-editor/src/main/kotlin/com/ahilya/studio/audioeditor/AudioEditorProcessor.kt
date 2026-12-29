package com.ahilya.studio.audioeditor

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.ahilya.studio.audioprocessing.AudioDspProcessor
import com.ahilya.studio.audioprocessing.WavCodec
import com.ahilya.studio.core.model.StudioMasteringPreset
import com.ahilya.studio.storage.StudioStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder
import kotlin.math.pow

data class EditedAudioSnapshot(
    val wavFilePath: String,
    val durationMillis: Long,
    val waveformPeaks: List<Float>,
)

class AudioEditorProcessor(
    private val context: Context,
    private val storageManager: StudioStorageManager,
) {
    suspend fun inspect(wavPath: String, bars: Int = 100): EditedAudioSnapshot = withContext(Dispatchers.IO) {
        val file = File(wavPath)
        val meta = WavCodec.inspectWav(file)
        val peaks = WavCodec.extractWaveformPeaks(file, bars)
        EditedAudioSnapshot(
            wavFilePath = file.absolutePath,
            durationMillis = meta.durationMillis,
            waveformPeaks = peaks,
        )
    }

    suspend fun trim(wavPath: String, startMs: Long, endMs: Long): EditedAudioSnapshot =
        transform(wavPath, "trim_") { samples, rate ->
            AudioDspProcessor.trimSamples(samples, rate, startMs, endMs)
        }

    suspend fun removeSilence(wavPath: String, thresholdDb: Float = -40f): EditedAudioSnapshot =
        transform(wavPath, "nosil_") { samples, rate ->
            AudioDspProcessor.removeSilence(samples, rate, thresholdDb = thresholdDb)
        }

    suspend fun applyFade(wavPath: String, fadeInMs: Int, fadeOutMs: Int): EditedAudioSnapshot =
        transform(wavPath, "fade_") { samples, rate ->
            AudioDspProcessor.applyFadeInOut(samples, rate, fadeInMs, fadeOutMs)
        }

    suspend fun adjustVolume(wavPath: String, gainDb: Float, normalize: Boolean): EditedAudioSnapshot =
        transform(wavPath, "vol_") { samples, rate ->
            var out = samples
            if (normalize) {
                out = AudioDspProcessor.normalizeToTargetLoudness(out, -16.0f)
            }
            val linear = 10f.pow(gainDb / 20f)
            FloatArray(out.size) { i -> (out[i] * linear).coerceIn(-0.99f, 0.99f) }
        }

    suspend fun applyMasteringPreset(wavPath: String, preset: StudioMasteringPreset): EditedAudioSnapshot =
        transform(wavPath, "master_") { samples, rate ->
            AudioDspProcessor.processSegment(
                samples = samples,
                sampleRateHz = rate,
                pitchSemitones = 0f,
                warmthDb = 0f,
                gainDb = 0f,
                normalizeLoudness = true,
                targetLufs = preset.targetLufs,
                masteringPreset = preset,
            )
        }

    suspend fun mergeFiles(wavPaths: List<String>): EditedAudioSnapshot = withContext(Dispatchers.IO) {
        val outFile = storageManager.createTempWavFile("merged_")
        WavCodec.concatenateWavFiles(
            segmentFiles = wavPaths.map { File(it) },
            outputWav = outFile,
            targetSampleRateHz = WavCodec.STUDIO_SAMPLE_RATE,
            crossfadeMs = 20,
        )
        inspect(outFile.absolutePath)
    }

    suspend fun mixBackgroundMusic(
        voiceWavPath: String,
        bgmUri: Uri,
        bgmLevelDb: Float,
        autoDucking: Boolean,
    ): EditedAudioSnapshot = withContext(Dispatchers.IO) {
        val (voiceSamples, voiceRate) = WavCodec.readWavMonoFloat(File(voiceWavPath))
        val (bgmSamples, bgmRate) = decodeUriToMonoFloat(bgmUri)
        val resampledBgm = AudioDspProcessor.resampleLinear(bgmSamples, bgmRate, voiceRate)
        val mixed = AudioDspProcessor.mixBackgroundMusic(
            voiceSamples = voiceSamples,
            bgmSamples = resampledBgm,
            sampleRateHz = voiceRate,
            bgmLevelDb = bgmLevelDb,
            autoDucking = autoDucking,
        )
        val outFile = storageManager.createTempWavFile("bgm_")
        WavCodec.writeWavMonoFloat(outFile, mixed, voiceRate)
        inspect(outFile.absolutePath)
    }

    private suspend fun transform(
        wavPath: String,
        prefix: String,
        op: (FloatArray, Int) -> FloatArray,
    ): EditedAudioSnapshot = withContext(Dispatchers.IO) {
        val (samples, rate) = WavCodec.readWavMonoFloat(File(wavPath))
        val edited = op(samples, rate)
        val outFile = storageManager.createTempWavFile(prefix)
        WavCodec.writeWavMonoFloat(outFile, edited, rate)
        inspect(outFile.absolutePath)
    }

    private fun decodeUriToMonoFloat(uri: Uri): Pair<FloatArray, Int> {
        val extractor = MediaExtractor()
        extractor.setDataSource(context.applicationContext, uri, null)
        var audioTrackIdx = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val f = extractor.getTrackFormat(i)
            val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) {
                audioTrackIdx = i
                format = f
                break
            }
        }
        require(audioTrackIdx >= 0 && format != null) { "Selected file contains no audio track." }
        extractor.selectTrack(audioTrackIdx)

        val mime = format.getString(MediaFormat.KEY_MIME)!!
        var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val codec = MediaCodec.createDecoderByType(mime)
        codec.configure(format, null, null, 0)
        codec.start()

        val pcmOut = ArrayList<Float>(sampleRate * 10)
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        val maxSamples = sampleRate * 90

        try {
            while (!outputDone && pcmOut.size < maxSamples) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val buf = codec.getInputBuffer(inIdx)!!
                        val size = extractor.readSampleData(buf, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val outFmt = codec.outputFormat
                    sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)!!
                    outBuf.position(info.offset)
                    outBuf.limit(info.offset + info.size)
                    val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val frameCount = shortBuf.remaining() / channels.coerceAtLeast(1)
                    for (f in 0 until frameCount) {
                        var sum = 0f
                        for (c in 0 until channels.coerceAtLeast(1)) {
                            sum += shortBuf.get() / 32768f
                        }
                        pcmOut.add(sum / channels.coerceAtLeast(1))
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { extractor.release() }
        }
        return pcmOut.toFloatArray() to sampleRate
    }
}
