package com.ahilya.studio.ttsengine

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.ahilya.studio.audioprocessing.AudioDspProcessor
import com.ahilya.studio.audioprocessing.WavCodec
import com.ahilya.studio.core.model.CloudVoiceOption
import com.ahilya.studio.core.model.EngineBackendMode
import com.ahilya.studio.core.model.ScriptSegmentPlan
import com.ahilya.studio.core.model.VoiceControlSettings
import com.ahilya.studio.core.model.WordAlignmentMark
import com.ahilya.studio.storage.StudioStorageManager
import com.google.mediapipe.tasks.audio.texttospeech.TextToSpeech as MediaPipeTts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteOrder
import java.util.UUID

/**
 * Optional BYOK (Bring-Your-Own-Key) ElevenLabs Cloud Client.
 *
 * Strictly opt-in: disabled by default, requires user-provided API key (never hardcoded in APK),
 * and discloses that Internet access and user's own ElevenLabs credits are used.
 * Supports:
 * - Listing user's ElevenLabs voices (including their own cloned voices & Multilingual v2 voices)
 * - Creating a real Instant Voice Clone from user's consented WAV mic recording (`/v1/voices/add`)
 * - Generating realistic TTS audio (`/v1/text-to-speech/{voice_id}?output_format=mp3_44100_128`)
 *   and hardware-decoding MP3 -> 24 kHz mono FloatArray for seamless studio editing & export.
 */
class ElevenLabsCloudClient(
    private val storageManager: StudioStorageManager,
) {
    suspend fun fetchVoices(apiKey: String): Result<List<CloudVoiceOption>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            require(cleanKey.isNotEmpty()) { "Please enter your ElevenLabs API key in Settings first." }
            val conn = (URL("https://api.elevenlabs.io/v1/voices").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 25_000
                setRequestProperty("xi-api-key", cleanKey)
                setRequestProperty("Accept", "application/json")
            }
            try {
                val code = conn.responseCode
                val body = readResponseBody(conn)
                if (code !in 200..299) {
                    throw IllegalStateException(parseApiError(body, code))
                }
                val root = JSONObject(body)
                val arr = root.optJSONArray("voices") ?: JSONArray()
                val out = ArrayList<CloudVoiceOption>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val labelsObj = obj.optJSONObject("labels")
                    val accent = labelsObj?.optString("accent").orEmpty()
                    val desc = obj.optString("description").ifBlank { accent }
                    out.add(
                        CloudVoiceOption(
                            voiceId = obj.getString("voice_id"),
                            name = obj.getString("name"),
                            category = obj.optString("category", "premade"),
                            description = desc,
                        )
                    )
                }
                out.sortedWith(compareBy<CloudVoiceOption> { it.category != "cloned" }.thenBy { it.name })
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun cloneVoiceFromWav(
        apiKey: String,
        voiceName: String,
        wavFile: File,
    ): Result<CloudVoiceOption> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            require(cleanKey.isNotEmpty()) { "Enter your ElevenLabs API key in Settings to create a cloned voice." }
            require(wavFile.exists() && wavFile.length() > 8000L) { "Recorded WAV sample is missing or too short." }

            val boundary = "----AhilyaBoundary${UUID.randomUUID().toString().replace("-", "")}"
            val conn = (URL("https://api.elevenlabs.io/v1/voices/add").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 20_000
                readTimeout = 60_000
                setRequestProperty("xi-api-key", cleanKey)
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                setRequestProperty("Accept", "application/json")
            }

            try {
                DataOutputStream(conn.outputStream).use { dos ->
                    writeFormField(dos, boundary, "name", voiceName.trim().ifBlank { "My Ahilya Voice" })
                    writeFormField(dos, boundary, "description", "Recorded and consented by voice owner in Ahilya AI Voice Studio")
                    writeFormField(dos, boundary, "remove_background_noise", "true")

                    dos.writeBytes("--$boundary\r\n")
                    dos.writeBytes("Content-Disposition: form-data; name=\"files\"; filename=\"${wavFile.name}\"\r\n")
                    dos.writeBytes("Content-Type: audio/wav\r\n\r\n")
                    FileInputStream(wavFile).use { fis ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val r = fis.read(buf)
                            if (r <= 0) break
                            dos.write(buf, 0, r)
                        }
                    }
                    dos.writeBytes("\r\n--$boundary--\r\n")
                    dos.flush()
                }

                val code = conn.responseCode
                val body = readResponseBody(conn)
                if (code !in 200..299) {
                    throw IllegalStateException(parseApiError(body, code))
                }
                val json = JSONObject(body)
                val newId = json.getString("voice_id")
                CloudVoiceOption(
                    voiceId = newId,
                    name = voiceName.trim().ifBlank { "My Ahilya Voice" },
                    category = "cloned",
                    description = "Cloned from your own voice recording",
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun synthesizeSegment(
        apiKey: String,
        voiceId: String,
        modelId: String,
        segment: ScriptSegmentPlan,
        controls: VoiceControlSettings,
    ): Result<SynthesizedAudio> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            require(cleanKey.isNotEmpty()) { "Missing ElevenLabs API key." }
            require(voiceId.isNotBlank()) { "Select an ElevenLabs voice (or clone your voice) first." }

            val startNs = System.nanoTime()
            val payload = JSONObject().apply {
                put("text", segment.normalizedText)
                put("model_id", modelId.ifBlank { "eleven_multilingual_v2" })
                put(
                    "voice_settings",
                    JSONObject().apply {
                        put("stability", 0.45)
                        put("similarity_boost", 0.80)
                        put("style", 0.25)
                        put("use_speaker_boost", true)
                        put("speed", segment.effectiveSpeed.coerceIn(0.7f, 1.2f).toDouble())
                    }
                )
            }

            val url = "https://api.elevenlabs.io/v1/text-to-speech/$voiceId?output_format=mp3_44100_128"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 20_000
                readTimeout = 60_000
                setRequestProperty("xi-api-key", cleanKey)
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "audio/mpeg")
            }

            val tempMp3 = File.createTempFile("el_seg_", ".mp3", storageManager.modelCacheDir.parentFile)
            try {
                conn.outputStream.use { os ->
                    os.write(payload.toString().toByteArray(Charsets.UTF_8))
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    val errBody = readResponseBody(conn)
                    throw IllegalStateException(parseApiError(errBody, code))
                }
                conn.inputStream.use { input ->
                    tempMp3.outputStream().use { out -> input.copyTo(out) }
                }

                val (decoded, srcRate) = decodeAudioFileToMonoFloat(tempMp3)
                val resampled = AudioDspProcessor.resampleLinear(decoded, srcRate, WavCodec.STUDIO_SAMPLE_RATE)
                val shaped = AudioDspProcessor.processSegment(
                    samples = resampled,
                    sampleRateHz = WavCodec.STUDIO_SAMPLE_RATE,
                    pitchSemitones = controls.pitchSemitones,
                    warmthDb = 0f,
                    gainDb = controls.volumeGainDb,
                    normalizeLoudness = controls.normalizeLoudness,
                    targetLufs = controls.targetLufs,
                    masteringPreset = controls.masteringPreset,
                )

                val marks = runCatching {
                    MediaPipeTts.computeWordTimestamps(
                        segment.normalizedText,
                        shaped,
                        WavCodec.STUDIO_SAMPLE_RATE,
                        0f,
                    ).map { wt ->
                        WordAlignmentMark(
                            word = wt.word,
                            startChar = wt.startChar,
                            endChar = wt.endChar,
                            startSec = wt.startSec,
                            endSec = wt.endSec,
                            segmentIndex = segment.index,
                        )
                    }
                }.getOrDefault(emptyList())

                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                SynthesizedAudio(
                    samples = shaped,
                    sampleRateHz = WavCodec.STUDIO_SAMPLE_RATE,
                    backendUsed = EngineBackendMode.CLOUD_ELEVENLABS_BYOK,
                    latencyMs = elapsedMs,
                    wordTimestamps = marks,
                )
            } finally {
                conn.disconnect()
                runCatching { tempMp3.delete() }
            }
        }
    }

    private fun decodeAudioFileToMonoFloat(file: File): Pair<FloatArray, Int> {
        val extractor = MediaExtractor()
        extractor.setDataSource(file.absolutePath)
        var trackIdx = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val f = extractor.getTrackFormat(i)
            val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) {
                trackIdx = i
                format = f
                break
            }
        }
        require(trackIdx >= 0 && format != null) { "Cloud audio contains no audio track." }
        extractor.selectTrack(trackIdx)

        val mime = format.getString(MediaFormat.KEY_MIME)!!
        var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val codec = MediaCodec.createDecoderByType(mime)
        codec.configure(format, null, null, 0)
        codec.start()

        val pcmOut = ArrayList<Float>(sampleRate * 8)
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        try {
            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val buf = codec.getInputBuffer(inIdx)!!
                        val sz = extractor.readSampleData(buf, 0)
                        if (sz < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sz, extractor.sampleTime, 0)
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
                    val frames = shortBuf.remaining() / channels.coerceAtLeast(1)
                    for (f in 0 until frames) {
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

    private fun writeFormField(dos: DataOutputStream, boundary: String, name: String, value: String) {
        dos.writeBytes("--$boundary\r\n")
        dos.writeBytes("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
        dos.write(value.toByteArray(Charsets.UTF_8))
        dos.writeBytes("\r\n")
    }

    private fun readResponseBody(conn: HttpURLConnection): String {
        val stream = runCatching { conn.inputStream }.getOrNull() ?: conn.errorStream ?: return ""
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
    }

    private fun parseApiError(body: String, httpCode: Int): String {
        val msg = runCatching {
            val root = JSONObject(body)
            val detail = root.opt("detail")
            when (detail) {
                is JSONObject -> detail.optString("message").ifBlank { detail.toString() }
                is String -> detail
                else -> root.optString("message")
            }
        }.getOrNull().orEmpty()
        return if (msg.isNotBlank()) "ElevenLabs HTTP $httpCode: $msg" else "ElevenLabs API error (HTTP $httpCode)"
    }
}
