package com.ahilya.studio.ttsengine

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.ahilya.studio.audioprocessing.AudioDspProcessor
import com.ahilya.studio.audioprocessing.WavCodec
import com.ahilya.studio.core.model.EngineBackendMode
import com.ahilya.studio.core.model.ScriptSegmentPlan
import com.ahilya.studio.core.model.VoiceControlSettings
import com.ahilya.studio.core.model.VoiceGender
import com.ahilya.studio.core.model.VoiceProfile
import com.ahilya.studio.core.model.WordAlignmentMark
import com.ahilya.studio.storage.StudioStorageManager
import com.google.mediapipe.tasks.audio.texttospeech.TextToSpeech as MediaPipeTts
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * Offline Android System TextToSpeech fallback using real `synthesizeToFile` WAV output.
 */
class AndroidSystemTtsFallback(
    private val context: Context,
    private val storageManager: StudioStorageManager,
) : OfflineTtsEngine {

    @Volatile
    private var androidTts: TextToSpeech? = null

    @Volatile
    private var isReady: Boolean = false

    private val pendingUtterances = ConcurrentHashMap<String, CancellableContinuation<Boolean>>()

    override suspend fun ensureInitialized(
        modelPath: String?,
        preferredBackend: EngineBackendMode,
        defaultVoiceId: String,
    ): Result<RuntimeEngineStatus> = withContext(Dispatchers.Main) {
        if (isReady && androidTts != null) {
            return@withContext Result.success(
                RuntimeEngineStatus(
                    activeBackend = EngineBackendMode.SYSTEM_TTS_FALLBACK,
                    loadedModelPath = "Android System TTS",
                    loadedVoiceCount = androidTts?.voices?.size ?: 1,
                )
            )
        }

        suspendCancellableCoroutine { cont ->
            var created: TextToSpeech? = null
            created = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    androidTts = created
                    isReady = true
                    created?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}
                        override fun onDone(utteranceId: String?) {
                            utteranceId?.let { pendingUtterances.remove(it)?.resume(true) }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            utteranceId?.let { pendingUtterances.remove(it)?.resume(false) }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            utteranceId?.let { pendingUtterances.remove(it)?.resume(false) }
                        }
                    })
                    if (cont.isActive) {
                        cont.resume(
                            Result.success(
                                RuntimeEngineStatus(
                                    activeBackend = EngineBackendMode.SYSTEM_TTS_FALLBACK,
                                    loadedModelPath = "Android System TTS",
                                    loadedVoiceCount = created?.voices?.size ?: 1,
                                )
                            )
                        )
                    }
                } else {
                    if (cont.isActive) {
                        cont.resume(Result.failure(IllegalStateException("Android System TTS initialization failed (status=$status)")))
                    }
                }
            }
        }
    }

    override suspend fun synthesizeSegment(
        segment: ScriptSegmentPlan,
        voice: VoiceProfile,
        controls: VoiceControlSettings,
    ): Result<SynthesizedAudio> = withContext(Dispatchers.IO) {
        val engine = androidTts ?: return@withContext Result.failure(
            IllegalStateException("System TTS not initialized")
        )
        val startNs = System.nanoTime()
        val tempWav = storageManager.createTempWavFile("sys_tts_")
        try {
            val locale = Locale.forLanguageTag(voice.bcp47Locale)
            engine.language = locale
            val matchedVoice = selectSystemVoice(engine, locale, voice.gender)
            if (matchedVoice != null) {
                engine.voice = matchedVoice
            }
            engine.setSpeechRate(segment.effectiveSpeed.coerceIn(0.5f, 2.0f))

            val basePitch = if (voice.gender == VoiceGender.MALE && matchedVoice == null) 0.84f else 1.0f
            val pitchRatio = (basePitch * Math.pow(2.0, (segment.effectivePitchSemitones / 12.0))).toFloat()
            engine.setPitch(pitchRatio.coerceIn(0.5f, 2.0f))

            val utteranceId = UUID.randomUUID().toString()
            val ok = suspendCancellableCoroutine { cont ->
                pendingUtterances[utteranceId] = cont
                cont.invokeOnCancellation {
                    pendingUtterances.remove(utteranceId)
                    engine.stop()
                }
                val params = Bundle()
                val res = engine.synthesizeToFile(segment.normalizedText, params, tempWav, utteranceId)
                if (res != TextToSpeech.SUCCESS) {
                    pendingUtterances.remove(utteranceId)
                    if (cont.isActive) cont.resume(false)
                }
            }

            if (!ok || !tempWav.exists() || tempWav.length() < 44L) {
                return@withContext Result.failure(
                    IllegalStateException("System TTS failed to synthesize Hindi/English offline audio on this device.")
                )
            }

            val (rawSamples, srcRate) = WavCodec.readWavMonoFloat(tempWav)
            val resampled = AudioDspProcessor.resampleLinear(rawSamples, srcRate, WavCodec.STUDIO_SAMPLE_RATE)
            val processed = AudioDspProcessor.processSegment(
                samples = resampled,
                sampleRateHz = WavCodec.STUDIO_SAMPLE_RATE,
                pitchSemitones = 0f,
                warmthDb = segment.warmthDb,
                gainDb = segment.energyGainDb,
                normalizeLoudness = controls.normalizeLoudness,
                targetLufs = controls.targetLufs,
                masteringPreset = controls.masteringPreset,
            )

            val marks = runCatching {
                MediaPipeTts.computeWordTimestamps(
                    segment.normalizedText,
                    processed,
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
            Result.success(
                SynthesizedAudio(
                    samples = processed,
                    sampleRateHz = WavCodec.STUDIO_SAMPLE_RATE,
                    backendUsed = EngineBackendMode.SYSTEM_TTS_FALLBACK,
                    latencyMs = elapsedMs,
                    wordTimestamps = marks,
                )
            )
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            runCatching { File(tempWav.absolutePath).delete() }
        }
    }

    override fun synthesizeSegmentStream(
        segment: ScriptSegmentPlan,
        voice: VoiceProfile,
        controls: VoiceControlSettings,
    ): Flow<SynthesizedStreamChunk> = flow {
        val result = synthesizeSegment(segment, voice, controls).getOrThrow()
        emit(
            SynthesizedStreamChunk(
                samples = result.samples,
                sampleRateHz = result.sampleRateHz,
                chunkIndex = 0,
                isFinal = true,
                wordTimestamps = result.wordTimestamps,
            )
        )
    }.flowOn(Dispatchers.IO)

    override fun cancelActiveSynthesis() {
        runCatching { androidTts?.stop() }
        pendingUtterances.values.forEach { if (it.isActive) it.resume(false) }
        pendingUtterances.clear()
    }

    override fun release() {
        cancelActiveSynthesis()
        runCatching { androidTts?.shutdown() }
        androidTts = null
        isReady = false
    }

    private fun selectSystemVoice(
        engine: TextToSpeech,
        locale: Locale,
        gender: VoiceGender,
    ): android.speech.tts.Voice? {
        val allVoices = runCatching { engine.voices }.getOrNull() ?: return null
        val targetLang = locale.language.lowercase()
        val matching = allVoices
            .filter { it.locale?.language?.lowercase() == targetLang }
            .sortedBy { it.name }
        if (matching.isEmpty()) return null

        val offlineFirst = matching.filter { !it.isNetworkConnectionRequired }.ifEmpty { matching }
        val maleMarkers = listOf("male", "-hid-", "-hic-", "-iol-", "-iom-", "-gbd-", "-tpd-", "#male", "_m_")
        val femaleMarkers = listOf("female", "-hie-", "-hia-", "-sfg-", "-tpf-", "-gba-", "#female", "_f_")

        val wantedMarkers = if (gender == VoiceGender.MALE) maleMarkers else femaleMarkers
        val directMatch = offlineFirst.firstOrNull { voice ->
            val lower = voice.name.lowercase()
            wantedMarkers.any { lower.contains(it) } ||
                voice.features?.any { f -> f.lowercase().contains(if (gender == VoiceGender.MALE) "male" else "female") && (gender == VoiceGender.MALE || !f.lowercase().contains("male") || f.lowercase().contains("female")) } == true
        }
        if (directMatch != null) return directMatch

        // Fallback when OS voices lack explicit gender tags: pick distinct local voice by index if available
        return if (gender == VoiceGender.MALE && offlineFirst.size >= 2) {
            offlineFirst[1]
        } else {
            offlineFirst.firstOrNull()
        }
    }
}
