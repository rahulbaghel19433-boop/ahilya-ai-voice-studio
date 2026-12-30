package com.ahilya.studio.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.ahilya.studio.core.model.CloudVoiceOption
import com.ahilya.studio.core.model.EngineBackendMode
import com.ahilya.studio.database.preferences.StudioPreferences
import com.ahilya.studio.ui.components.StatusPill
import com.ahilya.studio.ui.components.StudioCard
import com.ahilya.studio.ui.theme.AhilyaColors
import com.ahilya.studio.viewmodel.StudioUiState

@Composable
fun SettingsScreen(
    uiState: StudioUiState,
    preferences: StudioPreferences,
    cloudVoices: List<CloudVoiceOption>,
    isLoadingCloudVoices: Boolean,
    onBackendChange: (EngineBackendMode) -> Unit,
    onAllowSystemFallbackChange: (Boolean) -> Unit,
    onAutoEmotionChange: (Boolean) -> Unit,
    onAutoSaveChange: (Boolean) -> Unit,
    onUseElevenLabsChange: (Boolean) -> Unit,
    onSaveElevenLabsKey: (String) -> Unit,
    onSelectElevenLabsModel: (String) -> Unit,
    onSelectElevenLabsVoice: (String) -> Unit,
    onRefreshElevenLabsVoices: () -> Unit,
) {
    var apiKeyInput by remember(preferences.elevenLabsApiKey) {
        mutableStateOf(preferences.elevenLabsApiKey)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AhilyaColors.NavyDeep)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Studio Settings", style = MaterialTheme.typography.headlineMedium)

        StudioCard {
            Text("Inference Acceleration Backend", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = preferences.preferredBackend == EngineBackendMode.KOKORO_CPU,
                    onClick = { onBackendChange(EngineBackendMode.KOKORO_CPU) },
                    label = { Text("CPU XNNPACK (Smooth)") },
                )
                FilterChip(
                    selected = preferences.preferredBackend == EngineBackendMode.KOKORO_GPU,
                    onClick = { onBackendChange(EngineBackendMode.KOKORO_GPU) },
                    label = { Text("GPU + CPU") },
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Allow Android System TTS Fallback", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Used only before Kokoro-82M (.litertlm) is downloaded.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(
                    checked = preferences.allowSystemTtsFallback,
                    onCheckedChange = onAllowSystemFallbackChange,
                )
            }
        }

        // Optional Cloud Engine (BYOK)
        StudioCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Optional Cloud Engine (ElevenLabs BYOK)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                StatusPill(
                    text = if (preferences.useElevenLabsCloud) "CLOUD ON" else "OFFLINE FIRST",
                    color = if (preferences.useElevenLabsCloud) AhilyaColors.AmberWarn else AhilyaColors.EmeraldReady,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "⚠️ Optional: Uses Internet & your own ElevenLabs account API credits (never hardcoded). Turn this ON only if you want ElevenLabs Hindi voices or Instant Voice Cloning from your recorded voice.",
                style = MaterialTheme.typography.bodySmall,
                color = AhilyaColors.AmberWarn,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Use My ElevenLabs API Key", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = preferences.useElevenLabsCloud,
                    onCheckedChange = onUseElevenLabsChange,
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = apiKeyInput,
                onValueChange = { apiKeyInput = it },
                label = { Text("Your ElevenLabs API Key (xi-api-key)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onSaveElevenLabsKey(apiKeyInput) },
                    modifier = Modifier.weight(1f),
                ) { Text("Save Key & Load Voices") }
                OutlinedButton(
                    onClick = onRefreshElevenLabsVoices,
                    enabled = !isLoadingCloudVoices && preferences.elevenLabsApiKey.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) { Text(if (isLoadingCloudVoices) "Loading..." else "Refresh Voices") }
            }

            if (preferences.useElevenLabsCloud || cloudVoices.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text("ElevenLabs Model", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("eleven_multilingual_v2", "eleven_flash_v2_5").forEach { model ->
                        FilterChip(
                            selected = preferences.elevenLabsModelId == model,
                            onClick = { onSelectElevenLabsModel(model) },
                            label = { Text(model) },
                        )
                    }
                }
            }

            if (cloudVoices.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("Available ElevenLabs Voices (${cloudVoices.size})", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    cloudVoices.forEach { cv ->
                        val prefix = if (cv.category == "cloned") "🎙️ Cloned: " else ""
                        FilterChip(
                            selected = preferences.selectedElevenLabsVoiceId == cv.voiceId,
                            onClick = { onSelectElevenLabsVoice(cv.voiceId) },
                            label = { Text("$prefix${cv.name}") },
                        )
                    }
                }
            }
        }

        StudioCard {
            Text("Script Intelligence & Editor", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-Detect Emotion per Segment", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Adjusts rate, pitch, pauses, and warmth EQ automatically per sentence.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(
                    checked = preferences.autoDetectEmotionPerSegment,
                    onCheckedChange = onAutoEmotionChange,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Auto-Save Script to Room DB", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = preferences.autoSaveScript,
                    onCheckedChange = onAutoSaveChange,
                )
            }
        }

        uiState.hardwareCapability?.let { hw ->
            StudioCard {
                Text("Device Diagnostics", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "ABIs: ${hw.supportedAbis.joinToString(", ")}\nTotal RAM: ${hw.totalRamMb} MB (Available: ${hw.availableRamMb} MB)\nLow-RAM Mode: ${hw.isLowRamDevice}\nOpenCL/GPU Detected: ${hw.hasOpenClLibrary}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        StudioCard {
            Text("Transparent Model Capabilities & Limits", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "• Primary Engine (100% Free & Offline): MediaPipe TextToSpeech (LiteRT-LM) + Kokoro-82M INT8/FP16.\n" +
                    "• Native Offline Hindi Voices: 4 bundled Kokoro weights (hf_alpha, hf_beta, hm_omega, hm_psi) + 28 US/UK English voices.\n" +
                    "• Real Voice Mic Recording & Voice Cloning: Offline Kokoro-82M cannot perform zero-shot cloning of your recorded voice into TTS. You can record, enhance, save, merge, and export your own real voice offline anytime; for true TTS voice cloning from your sample or ElevenLabs voices, use the optional ElevenLabs BYOK mode above with your own API key.",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Spacer(Modifier.height(24.dp))
    }
}
