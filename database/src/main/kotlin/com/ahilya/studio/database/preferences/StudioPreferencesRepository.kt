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
    val preferredBackend: EngineBackendMode = EngineBackendMode.KOKORO_GPU,
    val allowSystemTtsFallback: Boolean = true,
    val defaultVoiceId: String = "hf_alpha_natural",
    val voiceControls: VoiceControlSettings = VoiceControlSettings(),
    val autoSaveScript: Boolean = true,
    val autoDetectEmotionPerSegment: Boolean = true,
    val studioUiLanguage: String = "hi",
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
    }

    val preferencesFlow: Flow<StudioPreferences> = dataStore.data.map { prefs ->
        val backend = prefs[Keys.BACKEND]?.let {
            runCatching { EngineBackendMode.valueOf(it) }.getOrNull()
        } ?: EngineBackendMode.KOKORO_GPU

        val format = prefs[Keys.FORMAT]?.let {
            runCatching { AudioOutputFormat.valueOf(it) }.getOrNull()
        } ?: AudioOutputFormat.WAV

        val mastering = prefs[Keys.MASTERING]?.let {
            runCatching { StudioMasteringPreset.valueOf(it) }.getOrNull()
        } ?: StudioMasteringPreset.PODCAST_WARMTH

        StudioPreferences(
            preferredBackend = backend,
            allowSystemTtsFallback = prefs[Keys.ALLOW_FALLBACK] ?: true,
            defaultVoiceId = prefs[Keys.DEFAULT_VOICE] ?: "hf_alpha_natural",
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
}
