package com.ahilya.studio.ttsengine

import com.ahilya.studio.audioprocessing.AudioDspProcessor
import com.ahilya.studio.core.model.EngineBackendMode
import com.ahilya.studio.core.model.ScriptSegmentPlan
import com.ahilya.studio.core.model.VoiceControlSettings
import com.ahilya.studio.core.model.VoiceProfile
import com.ahilya.studio.core.model.WordAlignmentMark
import com.ahilya.studio.storage.StudioStorageManager
import com.google.mediapipe.tasks.audio.texttospeech.SynthesisOptions
import com.google.mediapipe.tasks.audio.texttospeech.TextToSpeech
import com.google.mediapipe.tasks.audio.texttospeech.TextToSpeechOptions
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/**
 * Real on-device Kokoro-82M TTS implementation backed by MediaPipe TextToSpeech Task
 * (`com.google.mediapipe:tasks-audio:1.5.0`) and LiteRT-LM `.litertlm` bundles.
 */
class MediaPipeKokoroTtsEngine(
    private val storageManager: StudioStorageManager,
) : OfflineTtsEngine {

    private val initMutex = Mutex()
    private val synthMutex = Mutex()

    @Volatile
    private var tts: TextToSpeech? = null

    @Volatile
    private var currentModelPath: String? = null

    @Volatile
    private var currentDelegate: Delegate? = null

    @Volatile
    private var currentSpeakingRate: Float = 1.0f

    @Volatile
    private var voiceLocaleMap: Map<String, String> = emptyMap()

    @Volatile
    private var lastStatus: RuntimeEngineStatus = RuntimeEngineStatus(
        activeBackend = null,
        loadedModelPath = null,
        loadedVoiceCount = 0,
    )

    override suspend fun ensureInitialized(
        modelPath: String?,
        preferredBackend: EngineBackendMode,
        defaultVoiceId: String,
    ): Result<RuntimeEngineStatus> = initMutex.withLock {
        withContext(Dispatchers.IO) {
            if (modelPath.isNullOrBlank() || !File(modelPath).exists()) {
                return@withContext Result.failure(
                    IllegalStateException("Kokoro-82M model file not found. Download kokoro_int8_gpu_fp16.litertlm or kokoro_int8_fp16.litertlm first.")
                )
            }

            val requestedDelegate = when (preferredBackend) {
                EngineBackendMode.KOKORO_GPU -> Delegate.GPU
                EngineBackendMode.KOKORO_CPU,
                EngineBackendMode.POCKET_HINDI_CLONING,
                EngineBackendMode.SYSTEM_TTS_FALLBACK,
                EngineBackendMode.CLOUD_ELEVENLABS_BYOK -> Delegate.CPU
            }

            if (tts != null && currentModelPath == modelPath && currentDelegate == requestedDelegate) {
                return@withContext Result.success(lastStatus)
            }

            closeInternal()

            val gpuAttempt = if (requestedDelegate == Delegate.GPU) {
                runCatching { createInstance(modelPath, Delegate.GPU, defaultVoiceId, 1.0f) }
            } else null

            if (gpuAttempt != null && gpuAttempt.isSuccess) {
                val instance = gpuAttempt.getOrThrow()
                tts = instance
                currentModelPath = modelPath
                currentDelegate = Delegate.GPU
                currentSpeakingRate = 1.0f
                val voices = runCatching { instance.listVoices() }.getOrDefault(emptyList())
                voiceLocaleMap = voices.associate { it.voiceId to it.locale }
                lastStatus = RuntimeEngineStatus(
                    activeBackend = EngineBackendMode.KOKORO_GPU,
                    loadedModelPath = modelPath,
                    loadedVoiceCount = if (voices.isNotEmpty()) voices.size else 54,
                )
                return@withContext Result.success(lastStatus)
            }

            val gpuErrorMsg = gpuAttempt?.exceptionOrNull()?.message
            val cpuAttempt = runCatching { createInstance(modelPath, Delegate.CPU, defaultVoiceId, 1.0f) }
            if (cpuAttempt.isSuccess) {
                val instance = cpuAttempt.getOrThrow()
                tts = instance
                currentModelPath = modelPath
                currentDelegate = Delegate.CPU
                currentSpeakingRate = 1.0f
                val voices = runCatching { instance.listVoices() }.getOrDefault(emptyList())
                voiceLocaleMap = voices.associate { it.voiceId to it.locale }
                val fallbackNotice = if (gpuErrorMsg != null) {
                    "GPU delegate unavailable ($gpuErrorMsg). Running safely on CPU (XNNPACK)."
                } else null
                lastStatus = RuntimeEngineStatus(
                    activeBackend = EngineBackendMode.KOKORO_CPU,
                    loadedModelPath = modelPath,
                    loadedVoiceCount = if (voices.isNotEmpty()) voices.size else 54,
                    gpuFallbackNotice = fallbackNotice,
                )
                return@withContext Result.success(lastStatus)
            }

            val cpuErr = cpuAttempt.exceptionOrNull()
            lastStatus = RuntimeEngineStatus(
                activeBackend = null,
                loadedModelPath = null,
                loadedVoiceCount = 0,
                lastError = cpuErr?.message ?: "Failed to initialize Kokoro-82M MediaPipe engine.",
            )
            Result.failure(cpuErr ?: IllegalStateException("Failed to initialize MediaPipe TextToSpeech"))
        }
    }

    override suspend fun synthesizeSegment(
        segment: ScriptSegmentPlan,
        voice: VoiceProfile,
        controls: VoiceControlSettings,
    ): Result<SynthesizedAudio> = synthMutex.withLock {
        withContext(Dispatchers.IO) {
            val activeTts = prepareInstanceForSegment(segment, voice)
                ?: return@withContext Result.failure(IllegalStateException("Kokoro-82M engine is not initialized."))

            val startNs = System.nanoTime()
            return@withContext runCatching {
                val resolvedLocale = voiceLocaleMap[voice.kokoroVoiceId]
                val result = activeTts.synthesizeAsync(
                    segment.normalizedText,
                    SynthesisOptions(voice.kokoroVoiceId, resolvedLocale),
                )
                val speed = segment.effectiveSpeed.coerceIn(0.5f, 2.0f)
                val timeScaled = if (abs(speed - 1.0f) > 0.03f) {
                    AudioDspProcessor.timeStretchWsola(
                        samples = result.samples,
                        sampleRateHz = result.sampleRateHz,
                        stretchFactor = 1.0f / speed,
                    )
                } else {
                    result.samples
                }
                val shaped = AudioDspProcessor.processSegment(
                    samples = timeScaled,
                    sampleRateHz = result.sampleRateHz,
                    pitchSemitones = segment.effectivePitchSemitones,
                    warmthDb = segment.warmthDb,
                    gainDb = segment.energyGainDb,
                    normalizeLoudness = controls.normalizeLoudness,
                    targetLufs = controls.targetLufs,
                    masteringPreset = controls.masteringPreset,
                )
                val timeScale = if (result.samples.isNotEmpty()) {
                    shaped.size.toFloat() / result.samples.size.toFloat()
                } else 1.0f
                val marks = result.wordTimestamps.map { wt ->
                    WordAlignmentMark(
                        word = wt.word,
                        startChar = wt.startChar,
                        endChar = wt.endChar,
                        startSec = wt.startSec * timeScale,
                        endSec = wt.endSec * timeScale,
                        segmentIndex = segment.index,
                    )
                }
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                SynthesizedAudio(
                    samples = shaped,
                    sampleRateHz = result.sampleRateHz,
                    backendUsed = if (currentDelegate == Delegate.GPU) {
                        EngineBackendMode.KOKORO_GPU
                    } else {
                        EngineBackendMode.KOKORO_CPU
                    },
                    latencyMs = elapsedMs,
                    wordTimestamps = marks,
                )
            }
        }
    }

    override fun synthesizeSegmentStream(
        segment: ScriptSegmentPlan,
        voice: VoiceProfile,
        controls: VoiceControlSettings,
    ): Flow<SynthesizedStreamChunk> = flow {
        synthMutex.withLock {
            val activeTts = prepareInstanceForSegment(segment, voice)
                ?: throw IllegalStateException("Kokoro-82M engine is not initialized.")

            val resolvedLocale = voiceLocaleMap[voice.kokoroVoiceId]
            val speed = segment.effectiveSpeed.coerceIn(0.5f, 2.0f)
            activeTts.synthesizeStream(
                segment.normalizedText,
                SynthesisOptions(voice.kokoroVoiceId, resolvedLocale),
            ).collect { chunk ->
                val timeScaled = if (abs(speed - 1.0f) > 0.03f) {
                    AudioDspProcessor.timeStretchWsola(
                        samples = chunk.samples,
                        sampleRateHz = chunk.sampleRateHz,
                        stretchFactor = 1.0f / speed,
                    )
                } else {
                    chunk.samples
                }
                val shaped = AudioDspProcessor.processSegment(
                    samples = timeScaled,
                    sampleRateHz = chunk.sampleRateHz,
                    pitchSemitones = segment.effectivePitchSemitones,
                    warmthDb = segment.warmthDb,
                    gainDb = segment.energyGainDb,
                    normalizeLoudness = controls.normalizeLoudness,
                    targetLufs = controls.targetLufs,
                    masteringPreset = controls.masteringPreset,
                )
                val timeScale = if (chunk.samples.isNotEmpty()) {
                    shaped.size.toFloat() / chunk.samples.size.toFloat()
                } else 1.0f
                val marks = chunk.wordTimestamps.map { wt ->
                    WordAlignmentMark(
                        word = wt.word,
                        startChar = wt.startChar,
                        endChar = wt.endChar,
                        startSec = wt.startSec * timeScale,
                        endSec = wt.endSec * timeScale,
                        segmentIndex = segment.index,
                    )
                }
                emit(
                    SynthesizedStreamChunk(
                        samples = shaped,
                        sampleRateHz = chunk.sampleRateHz,
                        chunkIndex = chunk.chunkIndex,
                        isFinal = chunk.isFinal,
                        wordTimestamps = marks,
                    )
                )
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun prepareInstanceForSegment(
        segment: ScriptSegmentPlan,
        voice: VoiceProfile,
    ): TextToSpeech? = tts

    override fun cancelActiveSynthesis() {
        runCatching { tts?.cancel() }
    }

    override fun release() {
        closeInternal()
    }

    private fun createInstance(
        modelPath: String,
        delegate: Delegate,
        defaultVoiceId: String,
        speakingRate: Float,
    ): TextToSpeech {
        val cacheDir = storageManager.modelCacheDir.apply { mkdirs() }
        val options = TextToSpeechOptions(
            baseOptions = BaseOptions.builder()
                .setModelAssetPath(modelPath)
                .setDelegate(delegate)
                .build(),
            defaultVoiceId = defaultVoiceId,
            speakingRate = speakingRate.coerceIn(0.5f, 2.0f),
            cacheDir = cacheDir.absolutePath,
        )
        return TextToSpeech.create(options)
    }

    private fun closeInternal() {
        runCatching { tts?.close() }
        tts = null
        currentModelPath = null
        currentDelegate = null
    }
}
