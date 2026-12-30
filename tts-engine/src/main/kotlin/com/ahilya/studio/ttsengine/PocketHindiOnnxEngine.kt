package com.ahilya.studio.ttsengine

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.ahilya.studio.audioprocessing.AudioDspProcessor
import com.ahilya.studio.audioprocessing.WavCodec
import com.ahilya.studio.core.model.EngineBackendMode
import com.ahilya.studio.core.model.ScriptSegmentPlan
import com.ahilya.studio.core.model.VoiceControlSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

@Serializable
private data class PocketBundleManifest(
    @SerialName("sample_rate") val sampleRate: Int = 24000,
    @SerialName("samples_per_frame") val samplesPerFrame: Int = 1920,
    @SerialName("latent_dim") val latentDim: Int = 32,
    @SerialName("conditioning_dim") val conditioningDim: Int = 1024,
    @SerialName("insert_bos_before_voice") val insertBosBeforeVoice: Boolean = true,
    @SerialName("bos_before_voice_file") val bosBeforeVoiceFile: String = "bos_before_voice.npy",
    @SerialName("tokenizer_file") val tokenizerFile: String = "tokenizer.model",
    @SerialName("flow_lm_state_manifest") val flowLmStateManifest: List<PocketStateEntry> = emptyList(),
    @SerialName("mimi_state_manifest") val mimiStateManifest: List<PocketStateEntry> = emptyList(),
)

@Serializable
private data class PocketStateEntry(
    val dtype: String,
    val fill: String,
    val index: Int,
    @SerialName("input_name") val inputName: String,
    @SerialName("output_name") val outputName: String,
    val shape: List<Long>,
)

/**
 * 100% Free, Offline Zero-Shot Hindi Voice Cloning & TTS Engine powered by
 * Microsoft ONNX Runtime (`prasadvittaldev/pocket-tts-hindi-onnx-int4`, 106 MB).
 *
 * Encodes any clean 4-12s voice recording via `mimi_encoder_int8.onnx` into a reusable
 * speaker conditioning embedding `[1, T, 1024]`, then runs autoregressive flow matching
 * (`flow_lm_main_int4.onnx` + `flow_lm_flow_int8.onnx`) and `mimi_decoder_int8.onnx` at 24 kHz.
 */
class PocketHindiOnnxEngine(
    private val voiceCacheDir: File,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val engineMutex = Mutex()
    @Volatile
    private var cancelled = false

    private var loadedBundlePath: String? = null
    private var manifest: PocketBundleManifest? = null
    private var tokenizer: SentencePieceBpeTokenizer? = null
    private var bosBeforeVoice: NpyFloatTensor? = null

    private var ortEnv: OrtEnvironment? = null
    private var textCondSession: OrtSession? = null
    private var mimiEncSession: OrtSession? = null
    private var flowMainSession: OrtSession? = null
    private var flowHeadSession: OrtSession? = null
    private var mimiDecSession: OrtSession? = null

    suspend fun ensureLoaded(bundleDir: File): Result<Unit> = withContext(Dispatchers.IO) {
        engineMutex.withLock {
            runCatching {
                val bundleFile = File(bundleDir, "bundle.json")
                require(bundleFile.exists()) { "Pocket TTS Hindi bundle.json missing in ${bundleDir.absolutePath}" }
                if (loadedBundlePath == bundleDir.absolutePath && flowMainSession != null) {
                    return@runCatching
                }

                releaseLocked()
                val parsedManifest = json.decodeFromString(
                    PocketBundleManifest.serializer(),
                    bundleFile.readText(),
                )
                val tokFile = File(bundleDir, parsedManifest.tokenizerFile)
                val bosFile = File(bundleDir, parsedManifest.bosBeforeVoiceFile)
                require(tokFile.exists() && bosFile.exists()) { "Tokenizer or BOS file missing in bundle." }

                val env = OrtEnvironment.getEnvironment()
                val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
                fun createSession(fileName: String): OrtSession {
                    val f = File(bundleDir, fileName)
                    require(f.exists()) { "Missing ONNX model: $fileName" }
                    val opts = OrtSession.SessionOptions().apply {
                        setIntraOpNumThreads(threads)
                        setInterOpNumThreads(1)
                        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                    }
                    return env.createSession(f.absolutePath, opts)
                }

                ortEnv = env
                manifest = parsedManifest
                tokenizer = SentencePieceBpeTokenizer.fromFile(tokFile)
                bosBeforeVoice = NpyFloatReader.readFloat32Npy(bosFile)

                textCondSession = createSession("text_conditioner.onnx")
                mimiEncSession = createSession("mimi_encoder_int8.onnx")
                flowMainSession = createSession("flow_lm_main_int4.onnx")
                flowHeadSession = createSession("flow_lm_flow_int8.onnx")
                mimiDecSession = createSession("mimi_decoder_int8.onnx")
                loadedBundlePath = bundleDir.absolutePath
            }
        }
    }

    suspend fun prepareAndCacheSpeakerEmbedding(
        bundleDir: File,
        referenceWavFile: File,
    ): Result<NpyFloatTensor> = withContext(Dispatchers.IO) {
        val loadRes = ensureLoaded(bundleDir)
        if (loadRes.isFailure) return@withContext Result.failure(loadRes.exceptionOrNull()!!)

        engineMutex.withLock {
            runCatching {
                encodeOrLoadVoiceLocked(referenceWavFile)
            }
        }
    }

    suspend fun synthesizeSegment(
        bundleDir: File,
        referenceWavFile: File,
        segment: ScriptSegmentPlan,
        controls: VoiceControlSettings,
        lsdSteps: Int = 5,
    ): Result<SynthesizedAudio> = withContext(Dispatchers.IO) {
        val loadRes = ensureLoaded(bundleDir)
        if (loadRes.isFailure) return@withContext Result.failure(loadRes.exceptionOrNull()!!)

        cancelled = false
        val t0 = System.currentTimeMillis()
        engineMutex.withLock {
            runCatching {
                val m = requireNotNull(manifest)
                val tok = requireNotNull(tokenizer)
                val env = requireNotNull(ortEnv)
                val textCond = requireNotNull(textCondSession)
                val flowMain = requireNotNull(flowMainSession)
                val flowHead = requireNotNull(flowHeadSession)
                val mimiDec = requireNotNull(mimiDecSession)
                val bos = requireNotNull(bosBeforeVoice)

                val voiceEmb = encodeOrLoadVoiceLocked(referenceWavFile)
                val clauses = PocketHindiTextPreparer.splitToClauses(
                    text = segment.normalizedText,
                    sentenceGapMs = segment.postPauseMs,
                )
                require(clauses.isNotEmpty()) { "Script contains no speakable Hindi/Devanagari words." }

                val audioChunks = ArrayList<FloatArray>()
                val speed = segment.effectiveSpeed.coerceIn(0.5f, 2.0f)

                for ((clauseIdx, clause) in clauses.withIndex()) {
                    currentCoroutineContext().ensureActive()
                    if (cancelled) throw IllegalStateException("Cancelled")

                    val tokenIds = tok.encode(clause.devanagariText)
                    if (tokenIds.isEmpty()) continue

                    val textEmbData: NpyFloatTensor = OnnxTensor.createTensor(
                        env,
                        LongBuffer.wrap(tokenIds),
                        longArrayOf(1L, tokenIds.size.toLong()),
                    ).use { tokTensor ->
                        textCond.run(mapOf("token_ids" to tokTensor)).use { res ->
                            tensorToFloatHolder(res.get(0) as OnnxTensor)
                        }
                    }

                    // Initialize Flow LM state cache
                    val flowStates = initStates(m.flowLmStateManifest)

                    // 1) Conditioning with BOS + speaker embedding
                    val voiceCondTensorData = if (m.insertBosBeforeVoice) {
                        concatDim1(bos, voiceEmb, m.conditioningDim)
                    } else {
                        voiceEmb
                    }
                    runFlowMainStep(
                        env = env,
                        session = flowMain,
                        manifest = m.flowLmStateManifest,
                        states = flowStates,
                        sequenceShape = longArrayOf(1L, 0L, m.latentDim.toLong()),
                        sequenceData = FloatArray(0),
                        textShape = voiceCondTensorData.shape,
                        textData = voiceCondTensorData.data,
                    )

                    // 2) Conditioning with Hindi text embeddings
                    runFlowMainStep(
                        env = env,
                        session = flowMain,
                        manifest = m.flowLmStateManifest,
                        states = flowStates,
                        sequenceShape = longArrayOf(1L, 0L, m.latentDim.toLong()),
                        sequenceData = FloatArray(0),
                        textShape = textEmbData.shape,
                        textData = textEmbData.data,
                    )

                    // 3) Autoregressive flow-matching latent generation
                    val maxGenSteps = maxOf(24, tokenIds.size * 6 + 32)
                    val emptyTextData = FloatArray(0)
                    val emptyTextShape = longArrayOf(1L, 0L, m.conditioningDim.toLong())
                    val currentLatent = FloatArray(m.latentDim) { Float.NaN }
                    val latentSeqShape = longArrayOf(1L, 1L, m.latentDim.toLong())

                    val rng = Random(42 + clauseIdx)
                    val noiseStd = sqrt(0.68)
                    var eosStep: Int? = null
                    val collectedLatents = ArrayList<FloatArray>()
                    val dt = 1.0f / lsdSteps.coerceIn(3, 10)
                    val sArr = FloatArray(1)
                    val tArr = FloatArray(1)
                    val sShape = longArrayOf(1L, 1L)

                    for (step in 0 until maxGenSteps) {
                        if (cancelled) throw IllegalStateException("Cancelled")
                        currentCoroutineContext().ensureActive()

                        val (condVec, eosLogit) = runFlowMainStep(
                            env = env,
                            session = flowMain,
                            manifest = m.flowLmStateManifest,
                            states = flowStates,
                            sequenceShape = latentSeqShape,
                            sequenceData = currentLatent,
                            textShape = emptyTextShape,
                            textData = emptyTextData,
                        )

                        if (eosLogit > -4.0f && eosStep == null) {
                            eosStep = step
                        }
                        if (eosStep != null && step >= eosStep + 2) {
                            break
                        }

                        // Euler LSD ODE integration
                        val x = FloatArray(m.latentDim) { (nextGaussian(rng) * noiseStd).toFloat() }
                        for (j in 0 until lsdSteps) {
                            sArr[0] = j * dt
                            tArr[0] = (j + 1) * dt
                            val flowDir = OnnxTensor.createTensor(env, FloatBuffer.wrap(condVec), longArrayOf(1L, m.conditioningDim.toLong())).use { cT ->
                                OnnxTensor.createTensor(env, FloatBuffer.wrap(sArr), sShape).use { sT ->
                                    OnnxTensor.createTensor(env, FloatBuffer.wrap(tArr), sShape).use { tT ->
                                        OnnxTensor.createTensor(env, FloatBuffer.wrap(x), longArrayOf(1L, m.latentDim.toLong())).use { xT ->
                                            flowHead.run(mapOf("c" to cT, "s" to sT, "t" to tT, "x" to xT)).use { r ->
                                                extractFloats(r.get(0) as OnnxTensor)
                                            }
                                        }
                                    }
                                }
                            }
                            for (k in x.indices) {
                                x[k] += flowDir[k] * dt
                            }
                        }

                        System.arraycopy(x, 0, currentLatent, 0, m.latentDim)
                        collectedLatents.add(x)
                    }

                    if (collectedLatents.isNotEmpty()) {
                        val allLatents = FloatArray(collectedLatents.size * m.latentDim)
                        for (fIdx in collectedLatents.indices) {
                            System.arraycopy(collectedLatents[fIdx], 0, allLatents, fIdx * m.latentDim, m.latentDim)
                        }
                        val mimiStates = initStates(m.mimiStateManifest)
                        val mimiInputs = HashMap<String, OnnxTensor>(m.mimiStateManifest.size + 1)
                        try {
                            mimiInputs["latent"] = OnnxTensor.createTensor(
                                env,
                                FloatBuffer.wrap(allLatents),
                                longArrayOf(1L, collectedLatents.size.toLong(), m.latentDim.toLong()),
                            )
                            for (entry in m.mimiStateManifest) {
                                mimiInputs[entry.inputName] = createTensorForState(env, states = mimiStates[entry.inputName]!!)
                            }
                            mimiDec.run(mimiInputs).use { decRes ->
                                val rawAudio = extractFloats(decRes.get(0) as OnnxTensor)
                                audioChunks.add(AudioDspProcessor.applyFadeInOut(rawAudio, m.sampleRate, 12, 18))
                            }
                        } finally {
                            mimiInputs.values.forEach { runCatching { it.close() } }
                        }
                    }

                    if (clauseIdx < clauses.lastIndex && clause.postPauseMs > 0) {
                        val pauseSamples = ((clause.postPauseMs / 1000f) * m.sampleRate).toInt().coerceAtLeast(0)
                        if (pauseSamples > 0) {
                            audioChunks.add(FloatArray(pauseSamples))
                        }
                    }
                }

                val totalLen = audioChunks.sumOf { it.size }
                val rawJoined = FloatArray(totalLen)
                var pos = 0
                for (chunk in audioChunks) {
                    System.arraycopy(chunk, 0, rawJoined, pos, chunk.size)
                    pos += chunk.size
                }

                val speedAdjusted = if (abs(speed - 1.0f) > 0.03f && rawJoined.isNotEmpty()) {
                    AudioDspProcessor.timeStretchWsola(
                        samples = rawJoined,
                        sampleRateHz = m.sampleRate,
                        stretchFactor = 1.0f / speed,
                    )
                } else {
                    rawJoined
                }

                val processed = if (speedAdjusted.isNotEmpty()) {
                    AudioDspProcessor.processSegment(
                        samples = speedAdjusted,
                        sampleRateHz = m.sampleRate,
                        pitchSemitones = segment.effectivePitchSemitones,
                        warmthDb = segment.warmthDb,
                        gainDb = segment.energyGainDb,
                        normalizeLoudness = controls.normalizeLoudness,
                        targetLufs = controls.targetLufs,
                        masteringPreset = controls.masteringPreset,
                    )
                } else {
                    speedAdjusted
                }

                SynthesizedAudio(
                    samples = processed,
                    sampleRateHz = m.sampleRate,
                    backendUsed = EngineBackendMode.POCKET_HINDI_CLONING,
                    latencyMs = System.currentTimeMillis() - t0,
                )
            }
        }
    }

    fun cancel() {
        cancelled = true
    }

    fun release() {
        engineMutex.tryLock()
        try {
            releaseLocked()
        } finally {
            if (engineMutex.isLocked) {
                runCatching { engineMutex.unlock() }
            }
        }
    }

    private fun releaseLocked() {
        runCatching { textCondSession?.close() }
        runCatching { mimiEncSession?.close() }
        runCatching { flowMainSession?.close() }
        runCatching { flowHeadSession?.close() }
        runCatching { mimiDecSession?.close() }
        textCondSession = null
        mimiEncSession = null
        flowMainSession = null
        flowHeadSession = null
        mimiDecSession = null
        loadedBundlePath = null
        manifest = null
        tokenizer = null
        bosBeforeVoice = null
    }

    private fun encodeOrLoadVoiceLocked(referenceWavFile: File): NpyFloatTensor {
        require(referenceWavFile.exists()) { "Voice sample WAV not found: ${referenceWavFile.name}" }
        val key = sha1Hex("${referenceWavFile.absolutePath}:${referenceWavFile.length()}:${referenceWavFile.lastModified()}")
        val cacheFile = File(voiceCacheDir, "$key.ahvc")
        NpyFloatReader.readVoiceCache(cacheFile)?.let { return it }

        val m = requireNotNull(manifest)
        val env = requireNotNull(ortEnv)
        val encoder = requireNotNull(mimiEncSession)

        val (rawSamples, srcRate) = WavCodec.readWavMonoFloat(referenceWavFile)
        val resampled = if (srcRate != m.sampleRate) {
            AudioDspProcessor.resampleLinear(rawSamples, srcRate, m.sampleRate)
        } else {
            rawSamples
        }
        val trimmed = trimSilenceBounds(resampled, m.sampleRate)
        // Optimal 1.5s .. 10.0s window for fast low-RAM voice encoding
        val maxSamples = m.sampleRate * 10
        val clipped = if (trimmed.size > maxSamples) trimmed.copyOf(maxSamples) else trimmed
        require(clipped.size >= m.sampleRate / 2) {
            "Reference audio is too quiet or shorter than 0.5s. Please record 4-10 seconds clearly."
        }

        val emb = OnnxTensor.createTensor(
            env,
            FloatBuffer.wrap(clipped),
            longArrayOf(1L, 1L, clipped.size.toLong()),
        ).use { audioT ->
            encoder.run(mapOf("audio" to audioT)).use { res ->
                tensorToFloatHolder(res.get(0) as OnnxTensor)
            }
        }
        NpyFloatReader.writeVoiceCache(cacheFile, emb.shape, emb.data)
        return emb
    }

    private class StateSlot(
        val dtype: String,
        var shape: LongArray,
        var floats: FloatArray? = null,
        var longs: LongArray? = null,
        var bools: BooleanArray? = null,
    )

    private fun initStates(entries: List<PocketStateEntry>): MutableMap<String, StateSlot> {
        val map = LinkedHashMap<String, StateSlot>(entries.size)
        for (entry in entries) {
            val shape = entry.shape.toLongArray()
            val numel = shapeProduct(shape)
            val slot = when (entry.dtype) {
                "float32" -> StateSlot(
                    dtype = "float32",
                    shape = shape,
                    floats = when (entry.fill) {
                        "nan" -> FloatArray(numel) { Float.NaN }
                        "ones" -> FloatArray(numel) { 1f }
                        else -> FloatArray(numel)
                    },
                )
                "int64" -> StateSlot(
                    dtype = "int64",
                    shape = shape,
                    longs = if (entry.fill == "ones") LongArray(numel) { 1L } else LongArray(numel),
                )
                else -> StateSlot(
                    dtype = "bool",
                    shape = shape,
                    bools = if (entry.fill == "ones") BooleanArray(numel) { true } else BooleanArray(numel),
                )
            }
            map[entry.inputName] = slot
        }
        return map
    }

    private fun createTensorForState(env: OrtEnvironment, states: StateSlot): OnnxTensor {
        return when (states.dtype) {
            "float32" -> OnnxTensor.createTensor(
                env,
                FloatBuffer.wrap(states.floats ?: FloatArray(0)),
                states.shape,
            )
            "int64" -> OnnxTensor.createTensor(
                env,
                LongBuffer.wrap(states.longs ?: LongArray(0)),
                states.shape,
            )
            else -> {
                val arr = states.bools ?: booleanArrayOf(false)
                OnnxTensor.createTensor(env, arr)
            }
        }
    }

    private fun runFlowMainStep(
        env: OrtEnvironment,
        session: OrtSession,
        manifest: List<PocketStateEntry>,
        states: MutableMap<String, StateSlot>,
        sequenceShape: LongArray,
        sequenceData: FloatArray,
        textShape: LongArray,
        textData: FloatArray,
    ): Pair<FloatArray, Float> {
        val inputs = HashMap<String, OnnxTensor>(manifest.size + 2)
        return try {
            inputs["sequence"] = OnnxTensor.createTensor(env, FloatBuffer.wrap(sequenceData), sequenceShape)
            inputs["text_embeddings"] = OnnxTensor.createTensor(env, FloatBuffer.wrap(textData), textShape)
            for (entry in manifest) {
                inputs[entry.inputName] = createTensorForState(env, states[entry.inputName]!!)
            }

            session.run(inputs).use { res ->
                val cond = extractFloats(res.get(0) as OnnxTensor)
                val eosArr = extractFloats(res.get(1) as OnnxTensor)
                for (i in manifest.indices) {
                    val entry = manifest[i]
                    val outTensor = res.get(2 + i) as OnnxTensor
                    val outShape = outTensor.info.shape
                    val slot = states[entry.inputName]!!
                    slot.shape = outShape
                    when (entry.dtype) {
                        "float32" -> slot.floats = extractFloats(outTensor)
                        "int64" -> slot.longs = extractLongs(outTensor)
                        else -> slot.bools = extractBools(outTensor)
                    }
                }
                cond to (eosArr.firstOrNull() ?: -10f)
            }
        } finally {
            inputs.values.forEach { runCatching { it.close() } }
        }
    }

    private fun extractFloats(tensor: OnnxTensor): FloatArray {
        val buf = tensor.floatBuffer ?: return FloatArray(0)
        buf.rewind()
        return FloatArray(buf.remaining()).also { buf.get(it) }
    }

    private fun extractLongs(tensor: OnnxTensor): LongArray {
        val buf = tensor.longBuffer ?: return LongArray(0)
        buf.rewind()
        return LongArray(buf.remaining()).also { buf.get(it) }
    }

    private fun extractBools(tensor: OnnxTensor): BooleanArray {
        val v = tensor.value
        return when (v) {
            is BooleanArray -> v.copyOf()
            is Boolean -> booleanArrayOf(v)
            else -> booleanArrayOf(false)
        }
    }

    private fun tensorToFloatHolder(tensor: OnnxTensor): NpyFloatTensor =
        NpyFloatTensor(shape = tensor.info.shape, data = extractFloats(tensor))

    private fun concatDim1(a: NpyFloatTensor, b: NpyFloatTensor, dim: Int): NpyFloatTensor {
        val outData = FloatArray(a.data.size + b.data.size)
        System.arraycopy(a.data, 0, outData, 0, a.data.size)
        System.arraycopy(b.data, 0, outData, a.data.size, b.data.size)
        val seqLen = (a.data.size + b.data.size) / dim
        return NpyFloatTensor(longArrayOf(1L, seqLen.toLong(), dim.toLong()), outData)
    }

    private fun trimSilenceBounds(samples: FloatArray, sampleRate: Int): FloatArray {
        if (samples.isEmpty()) return samples
        val thresh = 0.015f
        val pad = (0.12f * sampleRate).toInt()
        var start = 0
        while (start < samples.size && abs(samples[start]) < thresh) start++
        var end = samples.size - 1
        while (end > start && abs(samples[end]) < thresh) end--
        if (start >= end) return samples
        val s = (start - pad).coerceAtLeast(0)
        val e = (end + pad + 1).coerceAtMost(samples.size)
        return samples.copyOfRange(s, e)
    }

    private fun shapeProduct(shape: LongArray): Int {
        if (shape.isEmpty()) return 0
        var prod = 1L
        for (d in shape) {
            if (d == 0L) return 0
            prod *= d
        }
        return prod.toInt()
    }

    private fun nextGaussian(rng: Random): Double {
        var u1 = rng.nextDouble()
        while (u1 <= 1e-7) u1 = rng.nextDouble()
        val u2 = rng.nextDouble()
        return sqrt(-2.0 * kotlin.math.ln(u1)) * kotlin.math.cos(2.0 * kotlin.math.PI * u2)
    }

    private fun sha1Hex(text: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(text.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(16)
    }
}
