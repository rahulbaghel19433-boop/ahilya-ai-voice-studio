package com.ahilya.studio.viewmodel

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ahilya.studio.StudioContainer
import com.ahilya.studio.aiengine.DeviceHardwareCapability
import com.ahilya.studio.audioeditor.EditedAudioSnapshot
import com.ahilya.studio.audioeditor.LivePcmStreamPlayer
import com.ahilya.studio.audioeditor.PlaybackState
import com.ahilya.studio.audioprocessing.AudioDspProcessor
import com.ahilya.studio.audioprocessing.StreamingWavWriter
import com.ahilya.studio.audioprocessing.WavCodec
import com.ahilya.studio.core.model.AppResult
import com.ahilya.studio.core.model.AudioOutputFormat
import com.ahilya.studio.core.model.AudioQualityReport
import com.ahilya.studio.core.model.EmotionCategory
import com.ahilya.studio.core.model.EngineBackendMode
import com.ahilya.studio.core.model.KokoroModelVariant
import com.ahilya.studio.core.model.PronunciationRule
import com.ahilya.studio.core.model.StudioLanguage
import com.ahilya.studio.core.model.StudioMasteringPreset
import com.ahilya.studio.core.model.VoiceControlSettings
import com.ahilya.studio.core.model.VoiceProfile
import com.ahilya.studio.core.model.WordAlignmentMark
import com.ahilya.studio.core.util.DurationEstimator
import com.ahilya.studio.database.entity.GenerationJobEntity
import com.ahilya.studio.database.entity.InstalledModelEntity
import com.ahilya.studio.database.entity.PronunciationRuleEntity
import com.ahilya.studio.database.entity.RealVoiceRecordingEntity
import com.ahilya.studio.database.entity.VoiceCloneProfileEntity
import com.ahilya.studio.database.entity.VoiceProjectEntity
import com.ahilya.studio.database.preferences.StudioPreferences
import com.ahilya.studio.export.ExportedAudioResult
import com.ahilya.studio.script.ScriptAnalysisResult
import com.ahilya.studio.script.SubtitleFormatter
import com.ahilya.studio.storage.ModelDownloadState
import com.ahilya.studio.storage.StorageSummary
import com.ahilya.studio.storage.StudioStorageManager
import com.ahilya.studio.ttsengine.OfflineTtsEngine
import com.ahilya.studio.ttsengine.RuntimeEngineStatus
import com.ahilya.studio.voicelibrary.VoiceCatalog
import com.ahilya.studio.voicelibrary.VoiceCloneSampleAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.math.sqrt

data class StudioUiState(
    val currentProjectId: Long? = null,
    val projectTitle: String = "मेरी पहली कहानी",
    val scriptText: String = "नमस्ते! अहिल्या एआई वॉइस स्टूडियो में आपका स्वागत है। आज 28/12/2026 को हम एक नई कहानी शुरू कर रहे हैं।",
    val selectedLanguage: StudioLanguage = StudioLanguage.HINDI,
    val selectedVoice: VoiceProfile = VoiceCatalog.findById("hm_omega_deep"),
    val selectedEmotion: EmotionCategory = EmotionCategory.STORYTELLING,
    val voiceControls: VoiceControlSettings = VoiceControlSettings(),
    val speakerVoiceMap: Map<String, String> = emptyMap(),
    val scriptAnalysis: ScriptAnalysisResult? = null,
    val canUndoScript: Boolean = false,
    val canRedoScript: Boolean = false,
    val lastAutoSaveTimeMs: Long? = null,
    val createScreenMode: Int = 0, // 0 = AI Voiceover, 1 = Real Voice Mic Recorder

    // Generation state
    val isGenerating: Boolean = false,
    val isLiveStreaming: Boolean = false,
    val generationProgress: Float = 0f,
    val generationStatusLabel: String = "",
    val activeBackendUsed: EngineBackendMode? = null,
    val generatedWavPath: String? = null,
    val generatedWaveformPeaks: List<Float> = emptyList(),
    val generatedDurationMs: Long = 0L,
    val wordTimestamps: List<WordAlignmentMark> = emptyList(),
    val lastExportedResult: ExportedAudioResult? = null,
    val activeBackgroundJobId: String? = null,

    // Real Voice Mic Recorder state
    val isRecordingRealVoice: Boolean = false,
    val recordingElapsedMs: Long = 0L,
    val recordingLiveLevel: Float = 0f,
    val recordedRealVoicePath: String? = null,
    val recordedRealVoiceRawPath: String? = null,
    val recordedRealVoicePeaks: List<Float> = emptyList(),
    val recordedRealVoiceDurationMs: Long = 0L,
    val recordedRealVoiceEnhanced: Boolean = false,
    val recordedRealVoicePitchHz: Float = 0f,
    val recordedRealVoiceQuality: AudioQualityReport? = null,

    // Voice library preview
    val previewingVoiceId: String? = null,

    // Model & hardware status
    val downloadState: ModelDownloadState = ModelDownloadState.Idle,
    val engineStatus: RuntimeEngineStatus? = null,
    val hardwareCapability: DeviceHardwareCapability? = null,
    val storageSummary: StorageSummary? = null,

    // Audio Editor state
    val editorWavPath: String? = null,
    val editorWaveformPeaks: List<Float> = emptyList(),
    val editorDurationMs: Long = 0L,
    val editorCanUndo: Boolean = false,
    val editorBusy: Boolean = false,

    // Voice Cloning state
    val isRecordingCloneSample: Boolean = false,
    val recordedSamplePath: String? = null,
    val cloneQualityReport: AudioQualityReport? = null,
    val cloneSamplePitchHz: Float = 0f,
    val cloneConsentConfirmed: Boolean = false,
)

class StudioViewModel(
    private val appContext: Context,
    private val container: StudioContainer,
) : ViewModel() {

    private val json = Json { ignoreUnknownKeys = true }

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    val preferences: StateFlow<StudioPreferences> = container.preferencesRepository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, StudioPreferences())

    val installedModels: StateFlow<List<InstalledModelEntity>> =
        container.aiModelRepository.observeInstalledModels()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeModel: StateFlow<InstalledModelEntity?> =
        container.aiModelRepository.observeActiveModel()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val projects: StateFlow<List<VoiceProjectEntity>> =
        container.database.voiceProjectDao().observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val generationJobs: StateFlow<List<GenerationJobEntity>> =
        container.database.generationJobDao().observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pronunciationRules: StateFlow<List<PronunciationRuleEntity>> =
        container.database.pronunciationRuleDao().observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val voiceCloneProfiles: StateFlow<List<VoiceCloneProfileEntity>> =
        container.database.voiceCloneProfileDao().observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val realVoiceRecordings: StateFlow<List<RealVoiceRecordingEntity>> =
        container.database.realVoiceRecordingDao().observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playbackState: StateFlow<PlaybackState> = container.audioPlayer.state

    private val undoStack = ArrayDeque<String>()
    private val redoStack = ArrayDeque<String>()
    private val editorUndoStack = ArrayDeque<EditedAudioSnapshot>()

    private var autoSaveJob: Job? = null
    private var downloadJob: Job? = null
    private var foregroundGenJob: Job? = null
    private var liveStreamJob: Job? = null
    private var liveStreamPlayer: LivePcmStreamPlayer? = null
    private var recordingJob: Job? = null
    private var realVoiceRecordingJob: Job? = null

    init {
        refreshDiagnostics()
        viewModelScope.launch {
            val prefs = container.preferencesRepository.preferencesFlow.first()
            _uiState.update {
                it.copy(
                    selectedVoice = VoiceCatalog.findById(prefs.defaultVoiceId),
                    voiceControls = prefs.voiceControls,
                )
            }
            reanalyzeScript()
        }
        viewModelScope.launch {
            combine(
                _uiState,
                container.database.generationJobDao().observeAll(),
            ) { state, jobs ->
                state.activeBackgroundJobId to jobs
            }.collect { (jobId, jobs) ->
                if (jobId != null) {
                    val job = jobs.firstOrNull { it.jobId == jobId }
                    if (job != null && job.status == "COMPLETED") {
                        val path = job.finalWavPath
                        if (!path.isNullOrBlank() && _uiState.value.generatedWavPath != path) {
                            loadGeneratedWav(path, job.projectId)
                            _toastEvents.tryEmit("Long audio completed and ready to play!")
                        }
                    }
                }
            }
        }
    }

    fun refreshDiagnostics() {
        viewModelScope.launch(Dispatchers.IO) {
            val hw = container.aiModelRepository.probeDeviceHardware()
            val storage = container.storageManager.inspectStorage()
            _uiState.update {
                it.copy(hardwareCapability = hw, storageSummary = storage)
            }
        }
    }

    fun clearCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val freed = container.storageManager.clearTemporaryCache()
            refreshDiagnostics()
            _toastEvents.tryEmit("Cleared ${StudioStorageManager.formatBytes(freed)} cache")
        }
    }

    // --- MODEL MANAGEMENT ---
    fun downloadModel(variant: KokoroModelVariant) {
        if (downloadJob?.isActive == true) {
            _toastEvents.tryEmit("Another model download is already in progress.")
            return
        }
        downloadJob = viewModelScope.launch {
            container.aiModelRepository.downloadAndRegisterModel(variant).collect { state ->
                _uiState.update { it.copy(downloadState = state) }
                if (state is ModelDownloadState.Completed) {
                    refreshDiagnostics()
                    _toastEvents.tryEmit("Downloaded & verified ${variant.displayName}")
                } else if (state is ModelDownloadState.Failed) {
                    _toastEvents.tryEmit(state.errorMessage)
                }
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _uiState.update { it.copy(downloadState = ModelDownloadState.Idle) }
    }

    fun activateModel(variantId: String) {
        viewModelScope.launch {
            val ok = container.aiModelRepository.activateModel(variantId)
            if (ok) {
                container.kokoroTtsEngine.release()
                _toastEvents.tryEmit("Activated model $variantId")
            }
        }
    }

    fun deleteModel(variantId: String) {
        viewModelScope.launch {
            container.kokoroTtsEngine.release()
            container.aiModelRepository.deleteModel(variantId)
            refreshDiagnostics()
            _toastEvents.tryEmit("Removed model from device storage")
        }
    }

    // --- SCRIPT EDITOR & MULTI-SPEAKER CAST ---
    fun updateProjectTitle(title: String) {
        _uiState.update { it.copy(projectTitle = title) }
        scheduleAutoSave()
    }

    fun updateScriptText(newText: String, pushUndo: Boolean = true) {
        val current = _uiState.value.scriptText
        if (newText == current) return
        if (pushUndo) {
            if (undoStack.size >= 60) undoStack.removeFirst()
            undoStack.addLast(current)
            redoStack.clear()
        }
        _uiState.update {
            it.copy(
                scriptText = newText,
                canUndoScript = undoStack.isNotEmpty(),
                canRedoScript = redoStack.isNotEmpty(),
            )
        }
        reanalyzeScript()
        scheduleAutoSave()
    }

    fun appendSnippetToScript(snippet: String) {
        val cur = _uiState.value.scriptText
        val joined = if (cur.isBlank()) snippet else "$cur\n$snippet"
        updateScriptText(joined, pushUndo = true)
    }

    fun insertDialogueCastTemplate() {
        val template = """
            [Narrator]: रात के दो बजे थे, और पुराने स्टेशन पर सन्नाटा पसरा हुआ था। [pause 1.0s]
            [Aarav]: क्या किसी ने दरवाज़ा खटखटाया? [emotion:suspense]
            [Ahilya]: धीरे बोलो आरव, मुझे भी बाहर से पैरों की आहट सुनाई दी है!
        """.trimIndent()
        updateScriptText(template, pushUndo = true)
    }

    fun assignSpeakerVoice(speakerTag: String, voiceProfileId: String) {
        val updated = _uiState.value.speakerVoiceMap.toMutableMap()
        updated[speakerTag] = voiceProfileId
        _uiState.update { it.copy(speakerVoiceMap = updated) }
        reanalyzeScript()
    }

    fun undoScript() {
        if (undoStack.isEmpty()) return
        val prev = undoStack.removeLast()
        redoStack.addLast(_uiState.value.scriptText)
        _uiState.update {
            it.copy(
                scriptText = prev,
                canUndoScript = undoStack.isNotEmpty(),
                canRedoScript = redoStack.isNotEmpty(),
            )
        }
        reanalyzeScript()
    }

    fun redoScript() {
        if (redoStack.isEmpty()) return
        val next = redoStack.removeLast()
        undoStack.addLast(_uiState.value.scriptText)
        _uiState.update {
            it.copy(
                scriptText = next,
                canUndoScript = undoStack.isNotEmpty(),
                canRedoScript = redoStack.isNotEmpty(),
            )
        }
        reanalyzeScript()
    }

    fun findAndReplace(findQuery: String, replaceWith: String, replaceAll: Boolean): Int {
        if (findQuery.isEmpty()) return 0
        val current = _uiState.value.scriptText
        if (!current.contains(findQuery)) return 0
        val count: Int
        val updated = if (replaceAll) {
            count = Regex(Regex.escape(findQuery)).findAll(current).count()
            current.replace(findQuery, replaceWith)
        } else {
            count = 1
            current.replaceFirst(findQuery, replaceWith)
        }
        updateScriptText(updated, pushUndo = true)
        return count
    }

    fun selectLanguage(language: StudioLanguage) {
        val currentVoice = _uiState.value.selectedVoice
        val nextVoice = if (language == StudioLanguage.ENGLISH && currentVoice.language != StudioLanguage.ENGLISH) {
            VoiceCatalog.findById("af_heart")
        } else if (language != StudioLanguage.ENGLISH && currentVoice.language == StudioLanguage.ENGLISH) {
            VoiceCatalog.findById("hf_alpha_natural")
        } else currentVoice
        _uiState.update { it.copy(selectedLanguage = language, selectedVoice = nextVoice) }
        reanalyzeScript()
    }

    fun selectVoice(voice: VoiceProfile) {
        _uiState.update { it.copy(selectedVoice = voice) }
        viewModelScope.launch { container.preferencesRepository.setDefaultVoiceId(voice.id) }
        reanalyzeScript()
    }

    fun selectEmotion(emotion: EmotionCategory) {
        _uiState.update { it.copy(selectedEmotion = emotion) }
        reanalyzeScript()
    }

    fun updateVoiceControls(controls: VoiceControlSettings) {
        val safe = controls.clamped()
        _uiState.update { it.copy(voiceControls = safe) }
        viewModelScope.launch { container.preferencesRepository.updateVoiceControls(safe) }
        reanalyzeScript()
    }

    fun reanalyzeScript() {
        viewModelScope.launch(Dispatchers.Default) {
            val state = _uiState.value
            val prefs = preferences.value
            val userRules = pronunciationRules.value.map {
                PronunciationRule(
                    id = it.id,
                    sourceWord = it.sourceWord,
                    phoneticReplacement = it.phoneticReplacement,
                    languageCode = it.languageCode,
                    isBuiltIn = it.isBuiltIn,
                )
            }
            val result = container.scriptEngine.analyzeScript(
                rawScript = state.scriptText,
                primaryLanguage = state.selectedLanguage,
                selectedVoice = state.selectedVoice,
                defaultEmotion = state.selectedEmotion,
                voiceControls = state.voiceControls,
                userPronunciationRules = userRules,
                autoDetectEmotionPerSegment = prefs.autoDetectEmotionPerSegment,
                speakerVoiceMap = state.speakerVoiceMap,
            )
            _uiState.update { it.copy(scriptAnalysis = result) }
        }
    }

    private fun scheduleAutoSave() {
        if (!preferences.value.autoSaveScript) return
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(1200L)
            saveCurrentProjectInternal(silent = true)
        }
    }

    fun saveProjectNow() {
        viewModelScope.launch {
            saveCurrentProjectInternal(silent = false)
        }
    }

    private suspend fun saveCurrentProjectInternal(silent: Boolean): Long {
        val state = _uiState.value
        val now = System.currentTimeMillis()
        val existing = state.currentProjectId?.let { container.database.voiceProjectDao().getById(it) }
        val entity = VoiceProjectEntity(
            id = existing?.id ?: 0L,
            title = state.projectTitle.ifBlank { "Untitled Voice Project" },
            scriptText = state.scriptText,
            languageCode = state.selectedLanguage.code,
            voiceProfileId = state.selectedVoice.id,
            emotionName = state.selectedEmotion.name,
            voiceSettingsJson = json.encodeToString(state.voiceControls),
            outputWavPath = state.generatedWavPath ?: existing?.outputWavPath,
            exportedFilePath = existing?.exportedFilePath,
            durationMillis = state.generatedDurationMs.takeIf { it > 0L } ?: (existing?.durationMillis ?: 0L),
            wordCount = DurationEstimator.countWords(state.scriptText),
            createdAtEpochMs = existing?.createdAtEpochMs ?: now,
            updatedAtEpochMs = now,
        )
        val savedId = container.database.voiceProjectDao().upsert(entity)
        _uiState.update { it.copy(currentProjectId = savedId, lastAutoSaveTimeMs = now) }
        if (!silent) _toastEvents.tryEmit("Project saved")
        return savedId
    }

    fun openProject(project: VoiceProjectEntity) {
        val controls = runCatching {
            json.decodeFromString<VoiceControlSettings>(project.voiceSettingsJson)
        }.getOrDefault(VoiceControlSettings())
        val lang = StudioLanguage.entries.firstOrNull { it.code == project.languageCode } ?: StudioLanguage.HINDI
        val emotion = runCatching { EmotionCategory.valueOf(project.emotionName) }.getOrDefault(EmotionCategory.STORYTELLING)
        val voice = VoiceCatalog.findById(project.voiceProfileId)

        undoStack.clear()
        redoStack.clear()
        _uiState.update {
            it.copy(
                currentProjectId = project.id,
                projectTitle = project.title,
                scriptText = project.scriptText,
                selectedLanguage = lang,
                selectedVoice = voice,
                selectedEmotion = emotion,
                voiceControls = controls,
                canUndoScript = false,
                canRedoScript = false,
            )
        }
        reanalyzeScript()
        if (!project.outputWavPath.isNullOrBlank() && File(project.outputWavPath!!).exists()) {
            loadGeneratedWav(project.outputWavPath!!, project.id)
        }
    }

    fun createNewProject() {
        undoStack.clear()
        redoStack.clear()
        _uiState.update {
            it.copy(
                currentProjectId = null,
                projectTitle = "नया प्रोजेक्ट",
                scriptText = "",
                speakerVoiceMap = emptyMap(),
                generatedWavPath = null,
                generatedWaveformPeaks = emptyList(),
                generatedDurationMs = 0L,
                wordTimestamps = emptyList(),
                lastExportedResult = null,
                canUndoScript = false,
                canRedoScript = false,
            )
        }
        reanalyzeScript()
    }

    fun deleteProject(project: VoiceProjectEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            container.storageManager.deleteFileQuietly(project.outputWavPath)
            container.storageManager.deleteFileQuietly(project.exportedFilePath)
            container.database.voiceProjectDao().deleteById(project.id)
            refreshDiagnostics()
            _toastEvents.tryEmit("Project deleted")
        }
    }

    // --- PRONUNCIATION DICTIONARY ---
    fun addPronunciationRule(sourceWord: String, replacement: String, languageCode: String) {
        if (sourceWord.isBlank() || replacement.isBlank()) return
        viewModelScope.launch {
            container.database.pronunciationRuleDao().upsert(
                PronunciationRuleEntity(
                    sourceWord = sourceWord.trim(),
                    phoneticReplacement = replacement.trim(),
                    languageCode = languageCode,
                    isBuiltIn = false,
                )
            )
            reanalyzeScript()
            _toastEvents.tryEmit("Pronunciation rule added")
        }
    }

    fun deletePronunciationRule(id: Long) {
        viewModelScope.launch {
            container.database.pronunciationRuleDao().deleteUserRule(id)
            reanalyzeScript()
        }
    }

    // --- SYNTHESIS, LIVE STREAMING & PREVIEW ---
    fun previewVoice(voice: VoiceProfile) {
        if (_uiState.value.previewingVoiceId != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(previewingVoiceId = voice.id) }
            try {
                val analysis = container.scriptEngine.analyzeScript(
                    rawScript = voice.samplePreviewPhrase,
                    primaryLanguage = voice.language,
                    selectedVoice = voice,
                    defaultEmotion = EmotionCategory.STORYTELLING,
                    voiceControls = VoiceControlSettings(),
                    userPronunciationRules = emptyList(),
                    autoDetectEmotionPerSegment = false,
                )
                val seg = analysis.segments.firstOrNull() ?: return@launch
                val engine = resolveInitializedEngine(voice.kokoroVoiceId) ?: return@launch
                val res = engine.synthesizeSegment(seg, voice, VoiceControlSettings())
                res.onSuccess { audio ->
                    val tempWav = container.storageManager.createTempWavFile("preview_")
                    withContext(Dispatchers.IO) {
                        WavCodec.writeWavMonoFloat(tempWav, audio.samples, audio.sampleRateHz)
                    }
                    container.audioPlayer.loadAndPlay(tempWav.absolutePath)
                }.onFailure { err ->
                    _toastEvents.tryEmit(err.message ?: "Preview failed")
                }
            } finally {
                _uiState.update { it.copy(previewingVoiceId = null) }
            }
        }
    }

    fun startLiveStreamPreview() {
        val state = _uiState.value
        if (state.scriptText.isBlank()) {
            _toastEvents.tryEmit("Please enter a script first.")
            return
        }
        stopLiveStreamPreview()
        liveStreamJob = viewModelScope.launch {
            val prefs = preferences.value
            val userRules = pronunciationRules.value.map {
                PronunciationRule(it.id, it.sourceWord, it.phoneticReplacement, it.languageCode, it.isBuiltIn)
            }
            val analysis = container.scriptEngine.analyzeScript(
                rawScript = state.scriptText,
                primaryLanguage = state.selectedLanguage,
                selectedVoice = state.selectedVoice,
                defaultEmotion = state.selectedEmotion,
                voiceControls = state.voiceControls,
                userPronunciationRules = userRules,
                autoDetectEmotionPerSegment = prefs.autoDetectEmotionPerSegment,
                speakerVoiceMap = state.speakerVoiceMap,
            )
            _uiState.update {
                it.copy(
                    isLiveStreaming = true,
                    generationStatusLabel = "Starting low-latency live audio stream...",
                    wordTimestamps = emptyList(),
                )
            }

            val engine = resolveInitializedEngine(state.selectedVoice.kokoroVoiceId)
            if (engine == null) {
                _uiState.update { it.copy(isLiveStreaming = false, generationStatusLabel = "Model not ready") }
                return@launch
            }

            val projectId = saveCurrentProjectInternal(silent = true)
            val projectDir = container.storageManager.getProjectDir(projectId)
            val outWav = File(projectDir, "master_${projectId}.wav")
            val allWords = mutableListOf<WordAlignmentMark>()
            val player = LivePcmStreamPlayer(WavCodec.STUDIO_SAMPLE_RATE)
            liveStreamPlayer = player

            try {
                withContext(Dispatchers.IO) {
                    var timelineSec = 0f
                    StreamingWavWriter(outWav, WavCodec.STUDIO_SAMPLE_RATE).use { writer ->
                        for ((idx, seg) in analysis.segments.withIndex()) {
                            if (!isActive) break
                            val segVoice = seg.assignedVoiceProfileId?.let { VoiceCatalog.findById(it) } ?: state.selectedVoice
                            _uiState.update {
                                it.copy(
                                    generationProgress = (idx.toFloat() / analysis.segments.size.coerceAtLeast(1).toFloat()),
                                    generationStatusLabel = "Streaming segment ${idx + 1}/${analysis.segments.size}...",
                                )
                            }
                            var chunkSamplesTotal = 0
                            engine.synthesizeSegmentStream(seg, segVoice, state.voiceControls).collect { chunk ->
                                if (!isActive) return@collect
                                writer.writeFloatSamples(chunk.samples)
                                player.writeChunk(chunk.samples)
                                chunkSamplesTotal += chunk.samples.size

                                if (chunk.wordTimestamps.isNotEmpty()) {
                                    chunk.wordTimestamps.forEach { wt ->
                                        allWords.add(
                                            wt.copy(
                                                startSec = wt.startSec + timelineSec,
                                                endSec = wt.endSec + timelineSec,
                                            )
                                        )
                                    }
                                    _uiState.update { it.copy(wordTimestamps = allWords.toList()) }
                                }
                            }
                            writer.writeSilenceMs(seg.postPauseMs)
                            player.writeSilenceMs(seg.postPauseMs)
                            timelineSec += (chunkSamplesTotal.toFloat() / WavCodec.STUDIO_SAMPLE_RATE) + (seg.postPauseMs / 1000f)
                        }
                    }
                    if (allWords.isNotEmpty()) {
                        File(projectDir, "timestamps_${projectId}.json").writeText(json.encodeToString(allWords))
                    }
                }
                loadGeneratedWav(outWav.absolutePath, projectId)
                saveCurrentProjectInternal(silent = true)
                _uiState.update {
                    it.copy(
                        isLiveStreaming = false,
                        generationProgress = 1f,
                        generationStatusLabel = "Live stream completed & saved",
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(isLiveStreaming = false, generationStatusLabel = "Stream stopped: ${t.message}")
                }
            } finally {
                player.close()
                liveStreamPlayer = null
            }
        }
    }

    fun stopLiveStreamPreview() {
        liveStreamJob?.cancel()
        liveStreamJob = null
        liveStreamPlayer?.stopImmediate()
        container.kokoroTtsEngine.cancelActiveSynthesis()
        container.systemTtsFallback.cancelActiveSynthesis()
        _uiState.update { it.copy(isLiveStreaming = false, generationStatusLabel = "Stream stopped") }
    }

    fun generateVoice(forceBackgroundWorker: Boolean = false) {
        val state = _uiState.value
        if (state.scriptText.isBlank()) {
            _toastEvents.tryEmit("Please enter a Hindi or English script first.")
            return
        }

        foregroundGenJob?.cancel()
        foregroundGenJob = viewModelScope.launch {
            val prefs = preferences.value
            val userRules = pronunciationRules.value.map {
                PronunciationRule(it.id, it.sourceWord, it.phoneticReplacement, it.languageCode, it.isBuiltIn)
            }
            val analysis = container.scriptEngine.analyzeScript(
                rawScript = state.scriptText,
                primaryLanguage = state.selectedLanguage,
                selectedVoice = state.selectedVoice,
                defaultEmotion = state.selectedEmotion,
                voiceControls = state.voiceControls,
                userPronunciationRules = userRules,
                autoDetectEmotionPerSegment = prefs.autoDetectEmotionPerSegment,
                speakerVoiceMap = state.speakerVoiceMap,
            )
            _uiState.update { it.copy(scriptAnalysis = analysis) }

            val projectId = saveCurrentProjectInternal(silent = true)

            if (forceBackgroundWorker || analysis.segments.size > 5) {
                val activeModel = container.aiModelRepository.getActiveReadyModel()
                if (activeModel == null && !prefs.allowSystemTtsFallback) {
                    _toastEvents.tryEmit("Download Kokoro-82M model on Home screen or enable System Fallback in Settings.")
                    return@launch
                }
                val jobId = container.longAudioOrchestrator.enqueueLongGeneration(projectId, analysis.segments)
                _uiState.update {
                    it.copy(
                        activeBackgroundJobId = jobId,
                        generationStatusLabel = "Queued background generation (${analysis.segments.size} segments)...",
                    )
                }
                _toastEvents.tryEmit("Started background studio job (${analysis.segments.size} segments). Check Projects for Pause/Resume.")
                return@launch
            }

            _uiState.update {
                it.copy(
                    isGenerating = true,
                    generationProgress = 0.05f,
                    generationStatusLabel = "Loading offline voice engine...",
                    lastExportedResult = null,
                    wordTimestamps = emptyList(),
                )
            }

            val engine = resolveInitializedEngine(state.selectedVoice.kokoroVoiceId)
            if (engine == null) {
                _uiState.update { it.copy(isGenerating = false, generationStatusLabel = "Model not ready") }
                return@launch
            }

            try {
                val projectDir = container.storageManager.getProjectDir(projectId)
                val outWav = File(projectDir, "master_${projectId}.wav")
                var usedBackend: EngineBackendMode? = null
                val allWords = mutableListOf<WordAlignmentMark>()

                withContext(Dispatchers.IO) {
                    var timelineSec = 0f
                    StreamingWavWriter(outWav, WavCodec.STUDIO_SAMPLE_RATE).use { writer ->
                        val total = analysis.segments.size
                        for ((idx, seg) in analysis.segments.withIndex()) {
                            if (!isActive) break
                            val segVoice = seg.assignedVoiceProfileId?.let { VoiceCatalog.findById(it) } ?: state.selectedVoice
                            val spkBadge = seg.speakerTag?.let { "[$it] " }.orEmpty()
                            _uiState.update {
                                it.copy(
                                    generationProgress = (idx.toFloat() / total.coerceAtLeast(1).toFloat()).coerceIn(0.05f, 0.95f),
                                    generationStatusLabel = "Synthesizing $spkBadge${idx + 1}/$total (${seg.emotion.displayName})...",
                                )
                            }
                            val res = engine.synthesizeSegment(seg, segVoice, state.voiceControls)
                            if (res.isFailure) {
                                throw res.exceptionOrNull() ?: IllegalStateException("Synthesis failed at segment $idx")
                            }
                            val audio = res.getOrThrow()
                            usedBackend = audio.backendUsed
                            writer.writeFloatSamples(audio.samples)
                            writer.writeSilenceMs(seg.postPauseMs)

                            audio.wordTimestamps.forEach { wt ->
                                allWords.add(
                                    wt.copy(
                                        startSec = wt.startSec + timelineSec,
                                        endSec = wt.endSec + timelineSec,
                                    )
                                )
                            }
                            timelineSec += (audio.samples.size.toFloat() / audio.sampleRateHz.toFloat()) + (seg.postPauseMs / 1000f)
                        }
                    }
                    if (allWords.isNotEmpty()) {
                        File(projectDir, "timestamps_${projectId}.json").writeText(json.encodeToString(allWords))
                    }
                }

                loadGeneratedWav(outWav.absolutePath, projectId)
                saveCurrentProjectInternal(silent = true)
                refreshDiagnostics()
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        generationProgress = 1f,
                        activeBackendUsed = usedBackend,
                        wordTimestamps = allWords,
                        generationStatusLabel = "Completed (${usedBackend?.name ?: "OFFLINE"}) • ${allWords.size} timed words",
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        generationProgress = 0f,
                        generationStatusLabel = "Error: ${t.message}",
                    )
                }
                _toastEvents.tryEmit(t.message ?: "Voice generation failed")
            }
        }
    }

    fun cancelForegroundGeneration() {
        foregroundGenJob?.cancel()
        container.kokoroTtsEngine.cancelActiveSynthesis()
        container.systemTtsFallback.cancelActiveSynthesis()
        _uiState.update { it.copy(isGenerating = false, generationStatusLabel = "Cancelled") }
    }

    private suspend fun resolveInitializedEngine(defaultVoiceId: String): OfflineTtsEngine? {
        val prefs = preferences.value
        val activeModel = container.aiModelRepository.getActiveReadyModel()
        if (activeModel != null) {
            val res = container.kokoroTtsEngine.ensureInitialized(
                modelPath = activeModel.localFilePath,
                preferredBackend = prefs.preferredBackend,
                defaultVoiceId = defaultVoiceId,
            )
            res.onSuccess { status ->
                _uiState.update { it.copy(engineStatus = status, activeBackendUsed = status.activeBackend) }
                status.gpuFallbackNotice?.let { _toastEvents.tryEmit(it) }
                return container.kokoroTtsEngine
            }.onFailure { err ->
                _uiState.update {
                    it.copy(engineStatus = RuntimeEngineStatus(null, activeModel.localFilePath, 0, lastError = err.message))
                }
                _toastEvents.tryEmit("Kokoro load error: ${err.message}")
                if (!prefs.allowSystemTtsFallback) return null
            }
        }

        if (prefs.allowSystemTtsFallback) {
            val sysRes = container.systemTtsFallback.ensureInitialized(
                modelPath = null,
                preferredBackend = EngineBackendMode.SYSTEM_TTS_FALLBACK,
                defaultVoiceId = defaultVoiceId,
            )
            sysRes.onSuccess { status ->
                _uiState.update { it.copy(engineStatus = status, activeBackendUsed = EngineBackendMode.SYSTEM_TTS_FALLBACK) }
                return container.systemTtsFallback
            }.onFailure { err ->
                _toastEvents.tryEmit(err.message ?: "No offline TTS engine available.")
            }
        } else {
            _toastEvents.tryEmit("Download Kokoro-82M from Home screen to synthesize offline neural speech.")
        }
        return null
    }

    private fun loadGeneratedWav(path: String, projectId: Long? = _uiState.value.currentProjectId) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = File(path)
            if (!file.exists() || file.length() < 44L) return@launch
            val meta = WavCodec.inspectWav(file)
            val peaks = WavCodec.extractWaveformPeaks(file, 96)
            val words = if (projectId != null) {
                val tsFile = File(container.storageManager.getProjectDir(projectId), "timestamps_${projectId}.json")
                if (tsFile.exists()) {
                    runCatching { json.decodeFromString<List<WordAlignmentMark>>(tsFile.readText()) }.getOrDefault(emptyList())
                } else emptyList()
            } else emptyList()

            _uiState.update {
                it.copy(
                    generatedWavPath = path,
                    generatedWaveformPeaks = peaks,
                    generatedDurationMs = meta.durationMillis,
                    wordTimestamps = words.ifEmpty { it.wordTimestamps },
                )
            }
        }
    }

    // --- PLAYBACK & EXPORT ---
    fun playFile(path: String, startMs: Long = 0L, endMs: Long? = null) {
        container.audioPlayer.loadAndPlay(path, startMs, endMs)
    }

    fun togglePlayPause() {
        container.audioPlayer.togglePlayPause()
    }

    fun seekTo(ms: Long) {
        container.audioPlayer.seekTo(ms)
    }

    fun exportAudio(sourceWavPath: String, format: AudioOutputFormat) {
        viewModelScope.launch {
            _uiState.update { it.copy(generationStatusLabel = "Exporting ${format.extension.uppercase()}...") }
            when (val res = container.audioExporter.exportAudio(sourceWavPath, _uiState.value.projectTitle, format, true)) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            lastExportedResult = res.data,
                            generationStatusLabel = "Exported ${format.extension.uppercase()} to Music/AhilyaVoiceStudio",
                        )
                    }
                    refreshDiagnostics()
                    _toastEvents.tryEmit("Saved ${format.extension.uppercase()} (${StudioStorageManager.formatBytes(res.data.fileSizeBytes)}) to Music/AhilyaVoiceStudio")
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(generationStatusLabel = res.message) }
                    _toastEvents.tryEmit(res.message)
                }
            }
        }
    }

    fun exportSubtitles(extension: String = "srt") {
        val words = _uiState.value.wordTimestamps
        if (words.isEmpty()) {
            _toastEvents.tryEmit("Generate audio first to create timed subtitles.")
            return
        }
        viewModelScope.launch {
            val content = if (extension == "vtt") SubtitleFormatter.toVtt(words) else SubtitleFormatter.toSrt(words)
            when (val res = container.audioExporter.exportSubtitleText(content, _uiState.value.projectTitle, extension)) {
                is AppResult.Success -> {
                    _toastEvents.tryEmit("Saved ${res.data.name} to Downloads/AhilyaVoiceStudio")
                }
                is AppResult.Error -> {
                    _toastEvents.tryEmit(res.message)
                }
            }
        }
    }

    fun buildShareIntent(localFilePath: String, mimeType: String): Intent? {
        val file = File(localFilePath)
        if (!file.exists()) return null
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            file,
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    // --- BACKGROUND JOB CONTROLS ---
    fun pauseJob(jobId: String) {
        viewModelScope.launch { container.longAudioOrchestrator.pauseJob(jobId) }
    }

    fun resumeJob(jobId: String) {
        viewModelScope.launch { container.longAudioOrchestrator.resumeJob(jobId) }
    }

    fun cancelJob(jobId: String) {
        viewModelScope.launch { container.longAudioOrchestrator.cancelJob(jobId) }
    }

    // --- AUDIO EDITOR ---
    fun openInAudioEditor(wavPath: String) {
        viewModelScope.launch {
            editorUndoStack.clear()
            val snap = container.audioEditorProcessor.inspect(wavPath, 100)
            _uiState.update {
                it.copy(
                    editorWavPath = snap.wavFilePath,
                    editorWaveformPeaks = snap.waveformPeaks,
                    editorDurationMs = snap.durationMillis,
                    editorCanUndo = false,
                )
            }
        }
    }

    fun editorTrim(startMs: Long, endMs: Long) = runEditorOp { path ->
        container.audioEditorProcessor.trim(path, startMs, endMs)
    }

    fun editorRemoveSilence() = runEditorOp { path ->
        container.audioEditorProcessor.removeSilence(path)
    }

    fun editorApplyFade(fadeInMs: Int, fadeOutMs: Int) = runEditorOp { path ->
        container.audioEditorProcessor.applyFade(path, fadeInMs, fadeOutMs)
    }

    fun editorAdjustVolume(gainDb: Float, normalize: Boolean) = runEditorOp { path ->
        container.audioEditorProcessor.adjustVolume(path, gainDb, normalize)
    }

    fun editorApplyMastering(preset: StudioMasteringPreset) = runEditorOp { path ->
        container.audioEditorProcessor.applyMasteringPreset(path, preset)
    }

    fun editorMergeWith(otherWavPath: String) = runEditorOp { path ->
        container.audioEditorProcessor.mergeFiles(listOf(path, otherWavPath))
    }

    fun editorMixBgm(bgmUri: Uri, bgmDb: Float, autoDucking: Boolean) = runEditorOp { path ->
        container.audioEditorProcessor.mixBackgroundMusic(path, bgmUri, bgmDb, autoDucking)
    }

    fun editorUndo() {
        if (editorUndoStack.isEmpty()) return
        val prev = editorUndoStack.removeLast()
        _uiState.update {
            it.copy(
                editorWavPath = prev.wavFilePath,
                editorWaveformPeaks = prev.waveformPeaks,
                editorDurationMs = prev.durationMillis,
                editorCanUndo = editorUndoStack.isNotEmpty(),
            )
        }
    }

    private fun runEditorOp(block: suspend (String) -> EditedAudioSnapshot) {
        val currentPath = _uiState.value.editorWavPath ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(editorBusy = true) }
            try {
                val prev = EditedAudioSnapshot(
                    wavFilePath = currentPath,
                    durationMillis = _uiState.value.editorDurationMs,
                    waveformPeaks = _uiState.value.editorWaveformPeaks,
                )
                val updated = block(currentPath)
                editorUndoStack.addLast(prev)
                _uiState.update {
                    it.copy(
                        editorWavPath = updated.wavFilePath,
                        editorWaveformPeaks = updated.waveformPeaks,
                        editorDurationMs = updated.durationMillis,
                        editorCanUndo = true,
                        editorBusy = false,
                    )
                }
            } catch (t: Throwable) {
                _uiState.update { it.copy(editorBusy = false) }
                _toastEvents.tryEmit(t.message ?: "Audio edit failed")
            }
        }
    }

    // --- REAL VOICE RECORDER & SAVED REAL VOICES ---
    fun setCreateScreenMode(mode: Int) {
        _uiState.update { it.copy(createScreenMode = mode.coerceIn(0, 1)) }
    }

    @SuppressLint("MissingPermission")
    fun startRecordingRealVoice() {
        if (realVoiceRecordingJob?.isActive == true) return
        container.audioPlayer.stop()
        val rawFile = File(container.storageManager.realVoicesDir, "real_raw_${System.currentTimeMillis()}.wav")
        _uiState.update {
            it.copy(
                isRecordingRealVoice = true,
                recordingElapsedMs = 0L,
                recordingLiveLevel = 0f,
                recordedRealVoicePath = null,
                recordedRealVoiceRawPath = null,
                recordedRealVoicePeaks = emptyList(),
                recordedRealVoiceDurationMs = 0L,
                recordedRealVoiceEnhanced = false,
                recordedRealVoicePitchHz = 0f,
                recordedRealVoiceQuality = null,
            )
        }

        realVoiceRecordingJob = viewModelScope.launch(Dispatchers.IO) {
            val sampleRate = WavCodec.STUDIO_SAMPLE_RATE
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(4096)

            var recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf,
                )
            }.getOrNull()

            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { recorder?.release() }
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf,
                )
            }

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                _uiState.update { it.copy(isRecordingRealVoice = false) }
                _toastEvents.tryEmit("Microphone initialization failed.")
                return@launch
            }

            val startMs = System.currentTimeMillis()
            try {
                recorder.startRecording()
                val buf = ShortArray(minBuf / 2)
                StreamingWavWriter(rawFile, sampleRate).use { writer ->
                    while (isActive && _uiState.value.isRecordingRealVoice) {
                        val read = recorder.read(buf, 0, buf.size)
                        if (read > 0) {
                            var sumSq = 0.0
                            val floats = FloatArray(read) { i ->
                                val v = buf[i] / 32768f
                                sumSq += (v * v).toDouble()
                                v
                            }
                            writer.writeFloatSamples(floats)
                            val rms = sqrt(sumSq / read).toFloat()
                            val level = (rms * 5.0f).coerceIn(0f, 1f)
                            _uiState.update {
                                it.copy(
                                    recordingElapsedMs = System.currentTimeMillis() - startMs,
                                    recordingLiveLevel = level,
                                )
                            }
                        }
                    }
                }
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
            }

            if (!rawFile.exists() || rawFile.length() <= 44L) {
                _uiState.update { it.copy(isRecordingRealVoice = false, recordingLiveLevel = 0f) }
                _toastEvents.tryEmit("Recording was empty.")
                return@launch
            }

            val meta = WavCodec.inspectWav(rawFile)
            val peaks = WavCodec.extractWaveformPeaks(rawFile, 96)
            val report = VoiceCloneSampleAnalyzer.analyzeWavFile(rawFile)
            val pitchHz = VoiceCloneSampleAnalyzer.estimateFundamentalPitchHz(rawFile)

            _uiState.update {
                it.copy(
                    isRecordingRealVoice = false,
                    recordingLiveLevel = 0f,
                    recordedRealVoiceRawPath = rawFile.absolutePath,
                    recordedRealVoicePath = rawFile.absolutePath,
                    recordedRealVoicePeaks = peaks,
                    recordedRealVoiceDurationMs = meta.durationMillis,
                    recordedRealVoiceEnhanced = false,
                    recordedRealVoicePitchHz = pitchHz,
                    recordedRealVoiceQuality = report,
                )
            }
        }
    }

    fun stopRecordingRealVoice() {
        _uiState.update { it.copy(isRecordingRealVoice = false, recordingLiveLevel = 0f) }
    }

    fun toggleEnhanceRecordedVoice(enable: Boolean) {
        val state = _uiState.value
        val rawPath = state.recordedRealVoiceRawPath ?: return
        val rawFile = File(rawPath)
        if (!rawFile.exists()) return

        if (!enable) {
            viewModelScope.launch(Dispatchers.IO) {
                val meta = WavCodec.inspectWav(rawFile)
                val peaks = WavCodec.extractWaveformPeaks(rawFile, 96)
                _uiState.update {
                    it.copy(
                        recordedRealVoicePath = rawFile.absolutePath,
                        recordedRealVoicePeaks = peaks,
                        recordedRealVoiceDurationMs = meta.durationMillis,
                        recordedRealVoiceEnhanced = false,
                    )
                }
            }
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val (samples, sr) = WavCodec.readWavMonoFloat(rawFile)
                val enhanced = AudioDspProcessor.enhanceRecordedVoice(samples, sr)
                val enhFile = File(
                    rawFile.parentFile,
                    rawFile.nameWithoutExtension.replace("real_raw_", "real_studio_") + ".wav",
                )
                WavCodec.writeWavMonoFloat(enhFile, enhanced, sr)
                val meta = WavCodec.inspectWav(enhFile)
                val peaks = WavCodec.extractWaveformPeaks(enhFile, 96)
                _uiState.update {
                    it.copy(
                        recordedRealVoicePath = enhFile.absolutePath,
                        recordedRealVoicePeaks = peaks,
                        recordedRealVoiceDurationMs = meta.durationMillis,
                        recordedRealVoiceEnhanced = true,
                    )
                }
                _toastEvents.tryEmit("Studio Mic Enhancement applied!")
            } catch (t: Throwable) {
                _toastEvents.tryEmit("Enhance failed: ${t.message}")
            }
        }
    }

    fun saveRecordedRealVoice(customTitle: String) {
        val state = _uiState.value
        val activePath = state.recordedRealVoicePath ?: return
        val file = File(activePath)
        if (!file.exists()) return

        viewModelScope.launch(Dispatchers.IO) {
            val report = VoiceCloneSampleAnalyzer.analyzeWavFile(file)
            val pitch = if (state.recordedRealVoicePitchHz > 0f) {
                state.recordedRealVoicePitchHz
            } else {
                VoiceCloneSampleAnalyzer.estimateFundamentalPitchHz(file)
            }
            val meta = WavCodec.inspectWav(file)
            val cleanTitle = customTitle.trim().ifBlank { "मेरी असली आवाज़ (${meta.durationMillis / 1000}s)" }
            val permanentFile = File(
                container.storageManager.realVoicesDir,
                "saved_${System.currentTimeMillis()}.wav",
            )
            file.copyTo(permanentFile, overwrite = true)

            container.database.realVoiceRecordingDao().upsert(
                RealVoiceRecordingEntity(
                    title = cleanTitle,
                    filePath = permanentFile.absolutePath,
                    durationMillis = meta.durationMillis,
                    sampleRateHz = meta.sampleRateHz,
                    estimatedPitchHz = pitch,
                    rmsDbfs = report.rmsDbfs,
                    snrDb = report.estimatedSnrDb,
                    isEnhanced = state.recordedRealVoiceEnhanced,
                    createdAtEpochMs = System.currentTimeMillis(),
                )
            )
            refreshDiagnostics()
            _toastEvents.tryEmit("रियल आवाज़ \"$cleanTitle\" सेव हो गई!")
        }
    }

    fun deleteRealVoiceRecording(recording: RealVoiceRecordingEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            if (playbackState.value.loadedFilePath == recording.filePath) {
                container.audioPlayer.stop()
            }
            container.storageManager.deleteFileQuietly(recording.filePath)
            container.database.realVoiceRecordingDao().deleteById(recording.id)
            refreshDiagnostics()
            _toastEvents.tryEmit("Recording deleted")
        }
    }

    fun applyToneMatchFromPitch(pitchHz: Float) {
        val suggestion = VoiceCloneSampleAnalyzer.suggestToneMatch(pitchHz)
        val matchedVoice = VoiceCatalog.findById(suggestion.recommendedVoiceId)
        val updatedControls = _uiState.value.voiceControls.copy(pitchSemitones = suggestion.pitchOffsetSemitones).clamped()
        _uiState.update {
            it.copy(
                selectedVoice = matchedVoice,
                voiceControls = updatedControls,
                createScreenMode = 0,
            )
        }
        viewModelScope.launch {
            container.preferencesRepository.setDefaultVoiceId(matchedVoice.id)
            container.preferencesRepository.updateVoiceControls(updatedControls)
        }
        reanalyzeScript()
        _toastEvents.tryEmit("Matched AI base voice (${matchedVoice.displayName.substringBefore(" (")}) at ${String.format("%+.1f st", suggestion.pitchOffsetSemitones)}")
    }

    // --- VOICE CLONING MODULE ---
    fun setCloneConsent(confirmed: Boolean) {
        _uiState.update { it.copy(cloneConsentConfirmed = confirmed) }
    }

    @SuppressLint("MissingPermission")
    fun startRecordingCloneSample() {
        if (recordingJob?.isActive == true) return
        val outFile = File(container.storageManager.voiceSamplesDir, "sample_${System.currentTimeMillis()}.wav")
        _uiState.update {
            it.copy(
                isRecordingCloneSample = true,
                recordedSamplePath = null,
                cloneQualityReport = null,
                cloneSamplePitchHz = 0f,
            )
        }

        recordingJob = viewModelScope.launch(Dispatchers.IO) {
            val sampleRate = WavCodec.STUDIO_SAMPLE_RATE
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(4096)

            val recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf,
            )

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                _uiState.update { it.copy(isRecordingCloneSample = false) }
                _toastEvents.tryEmit("Microphone initialization failed.")
                return@launch
            }

            try {
                recorder.startRecording()
                val buf = ShortArray(minBuf / 2)
                StreamingWavWriter(outFile, sampleRate).use { writer ->
                    while (isActive && _uiState.value.isRecordingCloneSample) {
                        val read = recorder.read(buf, 0, buf.size)
                        if (read > 0) {
                            val floats = FloatArray(read) { i -> buf[i] / 32768f }
                            writer.writeFloatSamples(floats)
                        }
                    }
                }
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
            }

            val report = VoiceCloneSampleAnalyzer.analyzeWavFile(outFile)
            val pitchHz = VoiceCloneSampleAnalyzer.estimateFundamentalPitchHz(outFile)
            _uiState.update {
                it.copy(
                    isRecordingCloneSample = false,
                    recordedSamplePath = outFile.absolutePath,
                    cloneQualityReport = report,
                    cloneSamplePitchHz = pitchHz,
                )
            }
        }
    }

    fun stopRecordingCloneSample() {
        _uiState.update { it.copy(isRecordingCloneSample = false) }
    }

    fun importCloneWavUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val outFile = File(container.storageManager.voiceSamplesDir, "imported_${System.currentTimeMillis()}.wav")
            try {
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    outFile.outputStream().use { output -> input.copyTo(output) }
                }
                val report = VoiceCloneSampleAnalyzer.analyzeWavFile(outFile)
                val pitchHz = VoiceCloneSampleAnalyzer.estimateFundamentalPitchHz(outFile)
                _uiState.update {
                    it.copy(
                        recordedSamplePath = outFile.absolutePath,
                        cloneQualityReport = report,
                        cloneSamplePitchHz = pitchHz,
                    )
                }
            } catch (t: Throwable) {
                _toastEvents.tryEmit("Could not read WAV file: ${t.message}")
            }
        }
    }

    fun saveCloneProfile(profileName: String) {
        val state = _uiState.value
        val samplePath = state.recordedSamplePath ?: return
        val report = state.cloneQualityReport ?: return
        if (!state.cloneConsentConfirmed) {
            _toastEvents.tryEmit("Explicit voice-owner consent is required.")
            return
        }
        viewModelScope.launch {
            container.database.voiceCloneProfileDao().insert(
                VoiceCloneProfileEntity(
                    profileName = profileName.trim().ifBlank { "My Voice Sample" },
                    sampleFilePath = samplePath,
                    durationSeconds = report.durationSeconds,
                    rmsDbfs = report.rmsDbfs,
                    snrDb = report.estimatedSnrDb,
                    qualityPassed = report.passedMinimumQuality,
                    consentConfirmedAtEpochMs = System.currentTimeMillis(),
                    engineCapabilityStatus = VoiceCloneSampleAnalyzer.ENGINE_CLONING_STATUS,
                    createdAtEpochMs = System.currentTimeMillis(),
                )
            )
            _toastEvents.tryEmit("Consented voice profile saved locally.")
        }
    }

    fun deleteCloneProfile(profile: VoiceCloneProfileEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            container.storageManager.deleteFileQuietly(profile.sampleFilePath)
            container.database.voiceCloneProfileDao().deleteById(profile.id)
        }
    }

    // --- SETTINGS ---
    fun setBackendMode(mode: EngineBackendMode) {
        viewModelScope.launch {
            container.preferencesRepository.setPreferredBackend(mode)
            container.kokoroTtsEngine.release()
        }
    }

    fun setAllowSystemFallback(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setAllowSystemFallback(enabled) }
    }

    fun setAutoEmotion(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setAutoEmotionDetection(enabled)
            reanalyzeScript()
        }
    }

    fun setAutoSave(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setAutoSave(enabled) }
    }

    override fun onCleared() {
        super.onCleared()
        stopLiveStreamPreview()
        stopRecordingRealVoice()
        container.audioPlayer.stop()
        container.kokoroTtsEngine.release()
        container.systemTtsFallback.release()
    }

    class Factory(
        private val context: Context,
        private val container: StudioContainer,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return StudioViewModel(context.applicationContext, container) as T
        }
    }
}
