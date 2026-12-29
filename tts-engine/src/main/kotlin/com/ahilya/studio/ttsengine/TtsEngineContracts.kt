package com.ahilya.studio.ttsengine

import com.ahilya.studio.core.model.EngineBackendMode
import com.ahilya.studio.core.model.ScriptSegmentPlan
import com.ahilya.studio.core.model.VoiceControlSettings
import com.ahilya.studio.core.model.VoiceProfile
import com.ahilya.studio.core.model.WordAlignmentMark
import kotlinx.coroutines.flow.Flow

data class SynthesizedAudio(
    val samples: FloatArray,
    val sampleRateHz: Int,
    val backendUsed: EngineBackendMode,
    val latencyMs: Long,
    val wordTimestamps: List<WordAlignmentMark> = emptyList(),
)

data class SynthesizedStreamChunk(
    val samples: FloatArray,
    val sampleRateHz: Int,
    val chunkIndex: Int,
    val isFinal: Boolean,
    val wordTimestamps: List<WordAlignmentMark>,
)

data class RuntimeEngineStatus(
    val activeBackend: EngineBackendMode?,
    val loadedModelPath: String?,
    val loadedVoiceCount: Int,
    val gpuFallbackNotice: String? = null,
    val lastError: String? = null,
)

interface OfflineTtsEngine {
    suspend fun ensureInitialized(
        modelPath: String?,
        preferredBackend: EngineBackendMode,
        defaultVoiceId: String,
    ): Result<RuntimeEngineStatus>

    suspend fun synthesizeSegment(
        segment: ScriptSegmentPlan,
        voice: VoiceProfile,
        controls: VoiceControlSettings,
    ): Result<SynthesizedAudio>

    fun synthesizeSegmentStream(
        segment: ScriptSegmentPlan,
        voice: VoiceProfile,
        controls: VoiceControlSettings,
    ): Flow<SynthesizedStreamChunk>

    fun cancelActiveSynthesis()

    fun release()
}
