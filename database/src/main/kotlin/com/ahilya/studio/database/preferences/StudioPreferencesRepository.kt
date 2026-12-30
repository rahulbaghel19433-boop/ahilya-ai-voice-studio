package com.ahilya.studio.database.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ahilya.studio.core.model.AudioOutputFormat
import com.ahilya.studio.core.model.EngineBackendMode
import com.ahilya.studio.core.model.StudioMasteringPreset
import com.ahilya.studio.core.model.VoiceControlSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ahilya_studio_settings"
)

data class StudioPreferences(
    val preferredBackend: EngineBackendMode = EngineBackendMode.KOKORO_CPU,
    val allowSystemTtsFallback: Boolean = true,
    val defaultVoiceId: String = "hm_omega_deep",
    val voiceControls: VoiceControlSettings = VoiceControlSettings(),
    val autoSaveScript: Boolean = true,
    val autoDetectEmotionPerSegment: Boolean = true,
    val studioUiLanguage: String = "hi",
    val useElevenLabsCloud: Boolean = false,
    val elevenLabsApiKey: String = "",
    val elevenLabsModelId: String = "eleven_multilingual_v2",
    val selectedElevenLabsVoiceId: String = "",
)

class StudioPreferencesRepository(context: Context) {
    private val dataStore = context.applicationContext.studioDataStore

    private object Keys {
        val BACKEND = stringPreferencesKey("preferred_backend")
        val ALLOW_FALLBACK = booleanPreferencesKey("allow_system_tts_fallback")
        val DEFAULT_VOICE = stringPreferencesKey("default_voice_id")
        val SPEED = floatPreferencesKey("ctrl_speed")
        val PITCH = floatPreferencesKey("ctrl_pitch")
        val PAUSE_MS = intPreferencesKey("ctrl_pause_ms")
        val SENTENCE_GAP_MS = intPreferencesKey("ctrl_sentence_gap_ms")
        val PARAGRAPH_GAP_MS = intPreferencesKey("ctrl_paragraph_gap_ms")
        val VOLUME_DB = floatPreferencesKey("ctrl_volume_db")
        val NORMALIZE = booleanPreferencesKey("ctrl_normalize")
        val TARGET_LUFS = floatPreferencesKey("ctrl_target_lufs")
        val MASTERING = stringPreferencesKey("ctrl_mastering_preset")
        val FORMAT = stringPreferencesKey("ctrl_format")
        val AUTO_SAVE = booleanPreferencesKey("auto_save_script")
        val AUTO_EMOTION = booleanPreferencesKey("auto_detect_emotion")
        val UI_LANG = stringPreferencesKey("studio_ui_lang")
        val USE_ELEVENLABS = booleanPreferencesKey("use_elevenlabs_cloud")
        val ELEVENLABS_API_KEY = stringPreferencesKey("elevenlabs_api_key")
        val ELEVENLABS_MODEL_ID = stringPreferencesKey("elevenlabs_model_id")
        val ELEVENLABS_VOICE_ID = stringPreferencesKey("elevenlabs_voice_id")
    }

    val preferencesFlow: Flow<StudioPreferences> = dataStore.data.map { prefs ->
        val backend = prefs[Keys.BACKEND]?.let {
            runCatching { EngineBackendMode.valueOf(it) }.getOrNull()
        } ?: EngineBackendMode.KOKORO_CPU

        val format = prefs[Keys.FORMAT]?.let {
            runCatching { AudioOutputFormat.valueOf(it) }.getOrNull()
        } ?: AudioOutputFormat.WAV

        val mastering = prefs[Keys.MASTERING]?.let {
            runCatching { StudioMasteringPreset.valueOf(it) }.getOrNull()
        } ?: StudioMasteringPreset.NATURAL

        StudioPreferences(
            preferredBackend = backend,
            allowSystemTtsFallback = prefs[Keys.ALLOW_FALLBACK] ?: true,
            defaultVoiceId = prefs[Keys.DEFAULT_VOICE] ?: "hm_omega_deep",
            voiceControls = VoiceControlSettings(
                speed = prefs[Keys.SPEED] ?: 1.0f,
                pitchSemitones = prefs[Keys.PITCH] ?: 0.0f,
                pauseDurationMs = prefs[Keys.PAUSE_MS] ?: 350,
                sentenceGapMs = prefs[Keys.SENTENCE_GAP_MS] ?: 320,
                paragraphGapMs = prefs[Keys.PARAGRAPH_GAP_MS] ?: 780,
                volumeGainDb = prefs[Keys.VOLUME_DB] ?: 0.0f,
                normalizeLoudness = prefs[Keys.NORMALIZE] ?: true,
                targetLufs = prefs[Keys.TARGET_LUFS] ?: -16.0f,
                masteringPreset = mastering,
                outputFormat = format,
            ).clamped(),
            autoSaveScript = prefs[Keys.AUTO_SAVE] ?: true,
            autoDetectEmotionPerSegment = prefs[Keys.AUTO_EMOTION] ?: true,
            studioUiLanguage = prefs[Keys.UI_LANG] ?: "hi",
            useElevenLabsCloud = prefs[Keys.USE_ELEVENLABS] ?: false,
            elevenLabsApiKey = prefs[Keys.ELEVENLABS_API_KEY] ?: "",
            elevenLabsModelId = prefs[Keys.ELEVENLABS_MODEL_ID] ?: "eleven_multilingual_v2",
            selectedElevenLabsVoiceId = prefs[Keys.ELEVENLABS_VOICE_ID] ?: "",
        )
    }

    suspend fun updateVoiceControls(controls: VoiceControlSettings) {
        val safe = controls.clamped()
        dataStore.edit { prefs ->
            prefs[Keys.SPEED] = safe.speed
            prefs[Keys.PITCH] = safe.pitchSemitones
            prefs[Keys.PAUSE_MS] = safe.pauseDurationMs
            prefs[Keys.SENTENCE_GAP_MS] = safe.sentenceGapMs
            prefs[Keys.PARAGRAPH_GAP_MS] = safe.paragraphGapMs
            prefs[Keys.VOLUME_DB] = safe.volumeGainDb
            prefs[Keys.NORMALIZE] = safe.normalizeLoudness
            prefs[Keys.TARGET_LUFS] = safe.targetLufs
            prefs[Keys.MASTERING] = safe.masteringPreset.name
            prefs[Keys.FORMAT] = safe.outputFormat.name
        }
    }

    suspend fun setPreferredBackend(mode: EngineBackendMode) {
        dataStore.edit { it[Keys.BACKEND] = mode.name }
    }

    suspend fun setAllowSystemFallback(enabled: Boolean) {
        dataStore.edit { it[Keys.ALLOW_FALLBACK] = enabled }
    }

    suspend fun setDefaultVoiceId(voiceId: String) {
        dataStore.edit { it[Keys.DEFAULT_VOICE] = voiceId }
    }

    suspend fun setAutoEmotionDetection(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_EMOTION] = enabled }
    }

    suspend fun setAutoSave(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_SAVE] = enabled }
    }

    suspend fun setUseElevenLabsCloud(enabled: Boolean) {
        dataStore.edit { it[Keys.USE_ELEVENLABS] = enabled }
    }

    suspend fun setElevenLabsApiKey(apiKey: String) {
        dataStore.edit { it[Keys.ELEVENLABS_API_KEY] = apiKey.trim() }
    }

    suspend fun setElevenLabsModelId(modelId: String) {
        dataStore.edit { it[Keys.ELEVENLABS_MODEL_ID] = modelId }
    }

    suspend fun setSelectedElevenLabsVoiceId(voiceId: String) {
        dataStore.edit { it[Keys.ELEVENLABS_VOICE_ID] = voiceId }
    }
}
