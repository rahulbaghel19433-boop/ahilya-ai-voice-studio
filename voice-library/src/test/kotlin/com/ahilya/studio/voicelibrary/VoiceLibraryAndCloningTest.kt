package com.ahilya.studio.voicelibrary

import com.ahilya.studio.core.model.StudioLanguage
import com.ahilya.studio.core.model.VoiceGender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import kotlin.math.PI
import kotlin.math.sin

class VoiceLibraryAndCloningTest {

    @Test
    fun `voice catalog contains genuine Hindi and English Kokoro voices across both genders`() {
        val hindiVoices = VoiceCatalog.voicesForLanguage(StudioLanguage.HINDI)
        val englishVoices = VoiceCatalog.voicesForLanguage(StudioLanguage.ENGLISH)
        assertTrue(hindiVoices.any { it.kokoroVoiceId == "hf_alpha" && it.gender == VoiceGender.FEMALE })
        assertTrue(hindiVoices.any { it.kokoroVoiceId == "hm_omega" && it.gender == VoiceGender.MALE })
        assertTrue(englishVoices.any { it.kokoroVoiceId == "af_heart" && !it.isDerivedDspPreset })
        assertEquals("hf_alpha_natural", VoiceCatalog.findById("non_existent_id").id)
    }

    @Test
    fun `voice clone sample analyzer validates clean 12s speech and rejects short clips`() {
        val dir = Files.createTempDirectory("ahilya_clone_test").toFile()
        try {
            val sr = 24_000
            val goodWav = File(dir, "good.wav")
            val shortWav = File(dir, "short.wav")

            writeToneWav(goodWav, sr, durationSec = 12)
            writeToneWav(shortWav, sr, durationSec = 2)

            val goodReport = VoiceCloneSampleAnalyzer.analyzeWavFile(goodWav)
            assertTrue(goodReport.durationSeconds >= 11.9f)
            assertTrue(goodReport.rmsDbfs > -20f)
            assertEquals(0f, goodReport.clippingRatio, 0.001f)

            val pitch = VoiceCloneSampleAnalyzer.estimateFundamentalPitchHz(goodWav)
            assertTrue("Expected ~220Hz pitch, got $pitch", pitch in 200f..240f)
            val femaleSuggestion = VoiceCloneSampleAnalyzer.suggestToneMatch(pitch)
            assertEquals("hf_alpha_natural", femaleSuggestion.recommendedVoiceId)

            val maleWav = File(dir, "male.wav")
            writeToneWav(maleWav, sr, durationSec = 2, freqHz = 120.0)
            val malePitch = VoiceCloneSampleAnalyzer.estimateFundamentalPitchHz(maleWav)
            assertTrue("Expected ~120Hz pitch, got $malePitch", malePitch in 108f..132f)
            val maleSuggestion = VoiceCloneSampleAnalyzer.suggestToneMatch(malePitch)
            assertEquals("hm_omega_deep", maleSuggestion.recommendedVoiceId)

            val shortReport = VoiceCloneSampleAnalyzer.analyzeWavFile(shortWav)
            assertFalse(shortReport.passedMinimumQuality)
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun writeToneWav(file: File, sampleRate: Int, durationSec: Int, freqHz: Double = 220.0) {
        val frames = sampleRate * durationSec
        val pcmBytes = ByteArray(frames * 2)
        val pcmBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val amp = (0.25 * sin(2.0 * PI * freqHz * i / sampleRate) * 32767.0).toInt().toShort()
            pcmBuf.putShort(amp)
        }
        val hdr = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        hdr.put("RIFF".toByteArray(Charsets.US_ASCII))
        hdr.putInt(36 + pcmBytes.size)
        hdr.put("WAVE".toByteArray(Charsets.US_ASCII))
        hdr.put("fmt ".toByteArray(Charsets.US_ASCII))
        hdr.putInt(16)
        hdr.putShort(1)
        hdr.putShort(1)
        hdr.putInt(sampleRate)
        hdr.putInt(sampleRate * 2)
        hdr.putShort(2)
        hdr.putShort(16)
        hdr.put("data".toByteArray(Charsets.US_ASCII))
        hdr.putInt(pcmBytes.size)

        val baos = ByteArrayOutputStream(44 + pcmBytes.size)
        baos.write(hdr.array())
        baos.write(pcmBytes)
        file.writeBytes(baos.toByteArray())
    }
}
