package com.ahilya.studio.core.model

import kotlinx.serialization.Serializable

@Serializable
data class VoiceProfile(
    val id: String,
    val kokoroVoiceId: String,
    val displayName: String,
    val studioCategory: String,
    val gender: VoiceGender,
    val language: StudioLanguage,
    val bcp47Locale: String,
    val styleDescription: String,
    val samplePreviewPhrase: String,
    val defaultPitchOffsetSemitones: Float = 0.0f,
    val defaultSpeedOffset: Float = 1.0f,
    val defaultWarmthDb: Float = 0.0f,
    val isDerivedDspPreset: Boolean = false,
    val isClonedVoice: Boolean = false,
    val referenceAudioPath: String? = null,
)

@Serializable
data class KokoroModelVariant(
    val id: String,
    val fileName: String,
    val displayName: String,
    val description: String,
    val downloadUrl: String,
    val expectedSizeBytes: Long,
    val version: String,
    val recommendedForGpu: Boolean,
)

@Serializable
enum class EngineBackendMode {
    KOKORO_GPU,
    KOKORO_CPU,
    POCKET_HINDI_CLONING,
    SYSTEM_TTS_FALLBACK,
    CLOUD_ELEVENLABS_BYOK,
}

@Serializable
data class CloudVoiceOption(
    val voiceId: String,
    val name: String,
    val category: String,
    val description: String = "",
)

@Serializable
enum class GenerationJobStatus {
    QUEUED,
    RUNNING,
    PAUSED,
    COMPLETED,
    CANCELLED,
    FAILED,
}

@Serializable
data class WordAlignmentMark(
    val word: String,
    val startChar: Int,
    val endChar: Int,
    val startSec: Float,
    val endSec: Float,
    val segmentIndex: Int = 0,
)

@Serializable
data class ScriptSegmentPlan(
    val index: Int,
    val paragraphIndex: Int,
    val rawText: String,
    val normalizedText: String,
    val detectedLanguage: StudioLanguage,
    val emotion: EmotionCategory,
    val effectiveSpeed: Float,
    val effectivePitchSemitones: Float,
    val postPauseMs: Int,
    val warmthDb: Float,
    val energyGainDb: Float,
    val previousContextTail: String,
    val nextContextHead: String,
    val speakerTag: String? = null,
    val assignedVoiceProfileId: String? = null,
)

@Serializable
data class PronunciationRule(
    val id: Long = 0,
    val sourceWord: String,
    val phoneticReplacement: String,
    val languageCode: String = "hi",
    val isBuiltIn: Boolean = false,
)

@Serializable
data class AudioQualityReport(
    val durationSeconds: Float,
    val sampleRateHz: Int,
    val rmsDbfs: Float,
    val peakDbfs: Float,
    val clippingRatio: Float,
    val silenceRatio: Float,
    val estimatedSnrDb: Float,
    val passedMinimumQuality: Boolean,
    val summaryMessage: String,
)

sealed interface AppResult<out T> {
    data class Success<T>(val data: T) : AppResult<T>
    data class Error(
        val message: String,
        val cause: Throwable? = null,
        val isRecoverable: Boolean = true,
    ) : AppResult<Nothing>
}
