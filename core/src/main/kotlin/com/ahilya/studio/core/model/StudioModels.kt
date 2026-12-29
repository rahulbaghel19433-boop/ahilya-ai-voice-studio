package com.ahilya.studio.core.model

import kotlinx.serialization.Serializable

enum class StudioLanguage(
    val code: String,
    val bcp47: String,
    val displayName: String,
    val nativeName: String,
    val nativeSupportNote: String,
) {
    HINDI(
        code = "hi",
        bcp47 = "hi",
        displayName = "Hindi",
        nativeName = "हिन्दी",
        nativeSupportNote = "Natively supported by Kokoro-82M (hf_alpha, hf_beta, hm_omega, hm_psi).",
    ),
    ENGLISH(
        code = "en",
        bcp47 = "en-US",
        displayName = "English",
        nativeName = "English",
        nativeSupportNote = "Natively supported by Kokoro-82M (28 US/UK voices).",
    ),
    MARATHI(
        code = "mr",
        bcp47 = "hi",
        displayName = "Marathi",
        nativeName = "मराठी",
        nativeSupportNote = "Experimental: Kokoro-82M has no dedicated Marathi voice; routed via Devanagari phonetic normalization + Hindi G2P.",
    ),
    URDU(
        code = "ur",
        bcp47 = "hi",
        displayName = "Urdu",
        nativeName = "اردو / हिन्दी",
        nativeSupportNote = "Experimental: Perso-Arabic Urdu script requires Devanagari/Hinglish text or Android System TTS Urdu voice if installed.",
    ),
}

@Serializable
enum class EmotionCategory(
    val displayName: String,
    val hindiLabel: String,
    val defaultRateMultiplier: Float,
    val defaultPitchSemitones: Float,
    val sentencePauseMultiplier: Float,
    val energyGainDb: Float,
    val warmthBoostDb: Float,
) {
    HAPPY("Happy", "प्रसन्न", 1.05f, 0.5f, 0.85f, 0.8f, 0.4f),
    SAD("Sad", "उदास", 0.90f, -0.7f, 1.35f, -1.0f, 1.5f),
    ANGRY("Angry", "क्रोधित", 1.08f, 0.3f, 0.78f, 1.8f, -0.8f),
    FEAR("Fear", "भय", 1.04f, 0.6f, 1.20f, -0.8f, -1.0f),
    SUSPENSE("Suspense", "रोमांच / सस्पेंस", 0.92f, -0.4f, 1.45f, -0.4f, 1.2f),
    MOTIVATIONAL("Motivational", "प्रेरणादायक", 1.03f, 0.0f, 0.95f, 1.5f, 0.8f),
    PATRIOTIC("Patriotic", "देशभक्ति", 0.98f, 0.0f, 1.05f, 1.5f, 1.0f),
    EMOTIONAL("Emotional", "भावुक", 0.92f, -0.3f, 1.30f, -0.4f, 1.6f),
    SERIOUS("Serious", "गंभीर", 0.95f, -0.4f, 1.15f, 0.2f, 1.2f),
    DOCUMENTARY_NARRATION("Documentary Narration", "डॉक्यूमेंट्री नैरेशन", 0.96f, 0.0f, 1.10f, 0.4f, 1.2f),
    STORYTELLING("Storytelling", "कथावाचन", 0.97f, 0.0f, 1.15f, 0.2f, 0.8f),
    WHISPERING("Whispering", "धीमी / फुसफुसाहट", 0.88f, 0.0f, 1.25f, -4.0f, -2.0f),
}

@Serializable
enum class StudioMasteringPreset(
    val displayName: String,
    val description: String,
    val targetLufs: Float,
    val warmthDb: Float,
    val presenceDb: Float,
    val compressionStrength: Float,
    val reverbWetMix: Float,
) {
    NATURAL("Natural Human", "Pure uncolored Kokoro-82M neural human voice", -16.0f, 0.0f, 0.0f, 0.0f, 0.0f),
    PODCAST_WARMTH("Podcast Studio", "Clean broadcast warmth, gentle compression & -16 LUFS", -16.0f, 1.8f, 1.0f, 0.45f, 0.0f),
    CINEMATIC_EPIC("Cinematic Drama", "Deep chest tone, punchy limiter & subtle hall ambience", -14.5f, 2.4f, 1.2f, 0.65f, 0.06f),
    AUDIOBOOK_INTIMATE("Audiobook Calm", "Warm storytelling tone with de-essed highs (-18 LUFS)", -18.0f, 1.4f, -1.0f, 0.30f, 0.0f),
    REELS_PUNCHY("Reels / Shorts", "Loud, crisp, high-presence social media voiceover (-14 LUFS)", -14.0f, 0.8f, 2.0f, 0.72f, 0.0f),
}

enum class VoiceGender {
    MALE,
    FEMALE,
}

enum class AudioOutputFormat(
    val extension: String,
    val mimeType: String,
    val label: String,
) {
    WAV("wav", "audio/wav", "WAV (Lossless 24kHz 16-bit)"),
    MP3("mp3", "audio/mpeg", "MP3 (192 kbps via LAME)"),
    M4A("m4a", "audio/mp4", "M4A / AAC (Native Hardware Codec)"),
}

@Serializable
data class VoiceControlSettings(
    val speed: Float = 1.0f,
    val pitchSemitones: Float = 0.0f,
    val pauseDurationMs: Int = 350,
    val sentenceGapMs: Int = 320,
    val paragraphGapMs: Int = 780,
    val volumeGainDb: Float = 0.0f,
    val normalizeLoudness: Boolean = true,
    val targetLufs: Float = -16.0f,
    val masteringPreset: StudioMasteringPreset = StudioMasteringPreset.NATURAL,
    val outputFormat: AudioOutputFormat = AudioOutputFormat.WAV,
) {
    fun clamped(): VoiceControlSettings = copy(
        speed = speed.coerceIn(0.5f, 2.0f),
        pitchSemitones = pitchSemitones.coerceIn(-6.0f, 6.0f),
        pauseDurationMs = pauseDurationMs.coerceIn(0, 5000),
        sentenceGapMs = sentenceGapMs.coerceIn(50, 2500),
        paragraphGapMs = paragraphGapMs.coerceIn(150, 4000),
        volumeGainDb = volumeGainDb.coerceIn(-12.0f, 12.0f),
        targetLufs = targetLufs.coerceIn(-24.0f, -10.0f),
    )
}
