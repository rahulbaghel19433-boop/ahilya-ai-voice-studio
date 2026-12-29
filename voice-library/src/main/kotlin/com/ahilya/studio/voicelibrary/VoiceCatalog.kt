package com.ahilya.studio.voicelibrary

import com.ahilya.studio.core.model.StudioLanguage
import com.ahilya.studio.core.model.VoiceGender
import com.ahilya.studio.core.model.VoiceProfile

/**
 * Real voice catalog backed strictly by Kokoro-82M bundled voice IDs (`litert-community/Kokoro-82M`).
 *
 * Kokoro-82M natively ships 4 Hindi base voices (`hf_alpha`, `hf_beta`, `hm_omega`, `hm_psi`)
 * and 28 English voices (`af_*`, `am_*`, `bf_*`, `bm_*`). Studio persona profiles map
 * transparently to these real base voice IDs plus documented DSP pitch/speed/warmth presets.
 */
object VoiceCatalog {

    val hindiSamplePhrase = "नमस्ते, अहिल्या एआई वॉइस स्टूडियो में आपका स्वागत है। आपकी कहानी, आपकी आवाज़।"
    val englishSamplePhrase = "Welcome to Ahilya AI Voice Studio. Crystal clear offline neural narration."

    val studioVoices: List<VoiceProfile> = listOf(
        // --- HINDI BASE VOICES (4 real Kokoro-82M Hindi weights) ---
        VoiceProfile(
            id = "hf_alpha_natural",
            kokoroVoiceId = "hf_alpha",
            displayName = "Ahilya Alpha (Natural Female)",
            studioCategory = "Natural Female",
            gender = VoiceGender.FEMALE,
            language = StudioLanguage.HINDI,
            bcp47Locale = "hi",
            styleDescription = "Real Kokoro-82M Hindi voice (hf_alpha) • Balanced, clear Devanagari narration",
            samplePreviewPhrase = hindiSamplePhrase,
            isDerivedDspPreset = false,
        ),
        VoiceProfile(
            id = "hf_beta_soft",
            kokoroVoiceId = "hf_beta",
            displayName = "Kavya Beta (Soft Female)",
            studioCategory = "Soft Female",
            gender = VoiceGender.FEMALE,
            language = StudioLanguage.HINDI,
            bcp47Locale = "hi",
            styleDescription = "Real Kokoro-82M Hindi voice (hf_beta) • Gentle, warm storytelling tone",
            samplePreviewPhrase = hindiSamplePhrase,
            isDerivedDspPreset = false,
        ),
        VoiceProfile(
            id = "hm_omega_deep",
            kokoroVoiceId = "hm_omega",
            displayName = "Aarav Omega (Deep Male)",
            studioCategory = "Deep Male Narrator",
            gender = VoiceGender.MALE,
            language = StudioLanguage.HINDI,
            bcp47Locale = "hi",
            styleDescription = "Real Kokoro-82M Hindi voice (hm_omega) • Resonant male narrator",
            samplePreviewPhrase = hindiSamplePhrase,
            isDerivedDspPreset = false,
        ),
        VoiceProfile(
            id = "hm_psi_clear",
            kokoroVoiceId = "hm_psi",
            displayName = "Vikram Psi (Clear Male)",
            studioCategory = "Documentary Male",
            gender = VoiceGender.MALE,
            language = StudioLanguage.HINDI,
            bcp47Locale = "hi",
            styleDescription = "Real Kokoro-82M Hindi voice (hm_psi) • Crisp, articulate documentary voice",
            samplePreviewPhrase = hindiSamplePhrase,
            isDerivedDspPreset = false,
        ),

        // --- HINDI STUDIO PERSONAS (Transparent DSP presets on top of real Kokoro-82M base voices) ---
        VoiceProfile(
            id = "hm_psi_young",
            kokoroVoiceId = "hm_psi",
            displayName = "Rohan (Young Male • DSP Preset)",
            studioCategory = "Young Male",
            gender = VoiceGender.MALE,
            language = StudioLanguage.HINDI,
            bcp47Locale = "hi",
            styleDescription = "Base: hm_psi + DSP (+1.2 st, 1.06x pace) • Energetic & youthful",
            samplePreviewPhrase = hindiSamplePhrase,
            defaultPitchOffsetSemitones = 1.2f,
            defaultSpeedOffset = 1.06f,
            isDerivedDspPreset = true,
        ),
        VoiceProfile(
            id = "hm_omega_mature",
            kokoroVoiceId = "hm_omega",
            displayName = "Devendra (Mature Male • DSP Preset)",
            studioCategory = "Mature Male",
            gender = VoiceGender.MALE,
            language = StudioLanguage.HINDI,
            bcp47Locale = "hi",
            styleDescription = "Base: hm_omega + DSP (-1.4 st, 0.94x pace, +2 dB warmth) • Seasoned authority",
            samplePreviewPhrase = hindiSamplePhrase,
            defaultPitchOffsetSemitones = -1.4f,
            defaultSpeedOffset = 0.94f,
            defaultWarmthDb = 2.0f,
            isDerivedDspPreset = true,
        ),
        VoiceProfile(
            id = "hm_omega_powerful",
            kokoroVoiceId = "hm_omega",
            displayName = "Veer (Powerful Male • DSP Preset)",
            studioCategory = "Powerful Male",
            gender = VoiceGender.MALE,
            language = StudioLanguage.HINDI,
            bcp47Locale = "hi",
            styleDescription = "Base: hm_omega + DSP (-0.8 st, 1.02x pace, +1.5 dB punch) • Trailer & promo energy",
            samplePreviewPhrase = hindiSamplePhrase,
            defaultPitchOffsetSemitones = -0.8f,
            defaultSpeedOffset = 1.02f,
            defaultWarmthDb = 1.5f,
            isDerivedDspPreset = true,
        ),
        VoiceProfile(
            id = "hm_psi_emotional",
            kokoroVoiceId = "hm_psi",
            displayName = "Kabir (Emotional Male • DSP Preset)",
            studioCategory = "Emotional Male",
            gender = VoiceGender.MALE,
            language = StudioLanguage.HINDI,
            bcp47Locale = "hi",
            styleDescription = "Base: hm_psi + DSP (-0.4 st, 0.92x pace, +1.5 dB warmth) • Heartfelt drama",
            samplePreviewPhrase = hindiSamplePhrase,
            defaultPitchOffsetSemitones = -0.4f,
            defaultSpeedOffset = 0.92f,
            defaultWarmthDb = 1.5f,
            isDerivedDspPreset = true,
        ),
        VoiceProfile(
            id = "hf_beta_young",
            kokoroVoiceId = "hf_beta",
            displayName = "Ananya (Young Female • DSP Preset)",
            studioCategory = "Young Female",
            gender = VoiceGender.FEMALE,
            language = StudioLanguage.HINDI,
            bcp47Locale = "hi",
            styleDescription = "Base: hf_beta + DSP (+1.1 st, 1.06x pace) • Bright & conversational",
            samplePreviewPhrase = hindiSamplePhrase,
            defaultPitchOffsetSemitones = 1.1f,
            defaultSpeedOffset = 1.06f,
            isDerivedDspPreset = true,
        ),
        VoiceProfile(
            id = "hf_alpha_mature",
            kokoroVoiceId = "hf_alpha",
            displayName = "Meera (Mature Female • DSP Preset)",
            studioCategory = "Mature Female",
            gender = VoiceGender.FEMALE,
            language = StudioLanguage.HINDI,
            bcp47Locale = "hi",
            styleDescription = "Base: hf_alpha + DSP (-1.2 st, 0.94x pace, +1.8 dB warmth) • Calm & poised",
            samplePreviewPhrase = hindiSamplePhrase,
            defaultPitchOffsetSemitones = -1.2f,
            defaultSpeedOffset = 0.94f,
            defaultWarmthDb = 1.8f,
            isDerivedDspPreset = true,
        ),
        VoiceProfile(
            id = "hf_alpha_doc",
            kokoroVoiceId = "hf_alpha",
            displayName = "Nandini (Documentary Female • DSP Preset)",
            studioCategory = "Documentary Female",
            gender = VoiceGender.FEMALE,
            language = StudioLanguage.HINDI,
            bcp47Locale = "hi",
            styleDescription = "Base: hf_alpha + DSP (-0.5 st, 0.96x pace) • Steady informative pacing",
            samplePreviewPhrase = hindiSamplePhrase,
            defaultPitchOffsetSemitones = -0.5f,
            defaultSpeedOffset = 0.96f,
            defaultWarmthDb = 1.0f,
            isDerivedDspPreset = true,
        ),
        VoiceProfile(
            id = "hf_beta_emotional",
            kokoroVoiceId = "hf_beta",
            displayName = "Sia (Emotional Female • DSP Preset)",
            studioCategory = "Emotional Female",
            gender = VoiceGender.FEMALE,
            language = StudioLanguage.HINDI,
            bcp47Locale = "hi",
            styleDescription = "Base: hf_beta + DSP (-0.3 st, 0.91x pace, +2.0 dB warmth) • Expressive poetry & fiction",
            samplePreviewPhrase = hindiSamplePhrase,
            defaultPitchOffsetSemitones = -0.3f,
            defaultSpeedOffset = 0.91f,
            defaultWarmthDb = 2.0f,
            isDerivedDspPreset = true,
        ),

        // --- ENGLISH REAL KOKORO-82M VOICES (US & UK) ---
        VoiceProfile(
            id = "af_heart",
            kokoroVoiceId = "af_heart",
            displayName = "Heart (US Natural Female)",
            studioCategory = "Natural Female",
            gender = VoiceGender.FEMALE,
            language = StudioLanguage.ENGLISH,
            bcp47Locale = "en-US",
            styleDescription = "Real Kokoro-82M US voice (af_heart) • Flagship natural English female",
            samplePreviewPhrase = englishSamplePhrase,
        ),
        VoiceProfile(
            id = "af_bella",
            kokoroVoiceId = "af_bella",
            displayName = "Bella (US Warm Female)",
            studioCategory = "Emotional Female",
            gender = VoiceGender.FEMALE,
            language = StudioLanguage.ENGLISH,
            bcp47Locale = "en-US",
            styleDescription = "Real Kokoro-82M US voice (af_bella) • Expressive audiobook narration",
            samplePreviewPhrase = englishSamplePhrase,
        ),
        VoiceProfile(
            id = "af_nicole",
            kokoroVoiceId = "af_nicole",
            displayName = "Nicole (US Soft Female)",
            studioCategory = "Soft Female",
            gender = VoiceGender.FEMALE,
            language = StudioLanguage.ENGLISH,
            bcp47Locale = "en-US",
            styleDescription = "Real Kokoro-82M US voice (af_nicole) • Intimate, calm delivery",
            samplePreviewPhrase = englishSamplePhrase,
        ),
        VoiceProfile(
            id = "bf_emma",
            kokoroVoiceId = "bf_emma",
            displayName = "Emma (UK Documentary Female)",
            studioCategory = "Documentary Female",
            gender = VoiceGender.FEMALE,
            language = StudioLanguage.ENGLISH,
            bcp47Locale = "en-GB",
            styleDescription = "Real Kokoro-82M UK voice (bf_emma) • Crisp British narration",
            samplePreviewPhrase = englishSamplePhrase,
        ),
        VoiceProfile(
            id = "am_adam",
            kokoroVoiceId = "am_adam",
            displayName = "Adam (US Deep Male)",
            studioCategory = "Deep Male Narrator",
            gender = VoiceGender.MALE,
            language = StudioLanguage.ENGLISH,
            bcp47Locale = "en-US",
            styleDescription = "Real Kokoro-82M US voice (am_adam) • Strong cinematic narration",
            samplePreviewPhrase = englishSamplePhrase,
        ),
        VoiceProfile(
            id = "am_michael",
            kokoroVoiceId = "am_michael",
            displayName = "Michael (US Mature Male)",
            studioCategory = "Mature Male",
            gender = VoiceGender.MALE,
            language = StudioLanguage.ENGLISH,
            bcp47Locale = "en-US",
            styleDescription = "Real Kokoro-82M US voice (am_michael) • Confident studio voiceover",
            samplePreviewPhrase = englishSamplePhrase,
        ),
        VoiceProfile(
            id = "bm_george",
            kokoroVoiceId = "bm_george",
            displayName = "George (UK Documentary Male)",
            studioCategory = "Documentary Male",
            gender = VoiceGender.MALE,
            language = StudioLanguage.ENGLISH,
            bcp47Locale = "en-GB",
            styleDescription = "Real Kokoro-82M UK voice (bm_george) • Authoritative documentary style",
            samplePreviewPhrase = englishSamplePhrase,
        ),
        VoiceProfile(
            id = "am_puck",
            kokoroVoiceId = "am_puck",
            displayName = "Puck (US Young Male)",
            studioCategory = "Young Male",
            gender = VoiceGender.MALE,
            language = StudioLanguage.ENGLISH,
            bcp47Locale = "en-US",
            styleDescription = "Real Kokoro-82M US voice (am_puck) • Lively & upbeat",
            samplePreviewPhrase = englishSamplePhrase,
        ),
    )

    fun findById(id: String): VoiceProfile =
        studioVoices.firstOrNull { it.id == id } ?: studioVoices.first()

    fun voicesForGender(gender: VoiceGender): List<VoiceProfile> =
        studioVoices.filter { it.gender == gender }

    fun voicesForLanguage(language: StudioLanguage): List<VoiceProfile> = when (language) {
        StudioLanguage.HINDI, StudioLanguage.MARATHI, StudioLanguage.URDU ->
            studioVoices.filter { it.language == StudioLanguage.HINDI }
        StudioLanguage.ENGLISH ->
            studioVoices.filter { it.language == StudioLanguage.ENGLISH }
    }
}
