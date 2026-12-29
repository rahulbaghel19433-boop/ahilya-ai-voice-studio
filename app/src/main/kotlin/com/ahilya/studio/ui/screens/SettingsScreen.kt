package com.ahilya.studio.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ahilya.studio.core.model.EngineBackendMode
import com.ahilya.studio.database.preferences.StudioPreferences
import com.ahilya.studio.ui.components.StudioCard
import com.ahilya.studio.ui.theme.AhilyaColors
import com.ahilya.studio.viewmodel.StudioUiState

@Composable
fun SettingsScreen(
    uiState: StudioUiState,
    preferences: StudioPreferences,
    onBackendChange: (EngineBackendMode) -> Unit,
    onAllowSystemFallbackChange: (Boolean) -> Unit,
    onAutoEmotionChange: (Boolean) -> Unit,
    onAutoSaveChange: (Boolean) -> Unit,
) {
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
                    selected = preferences.preferredBackend == EngineBackendMode.KOKORO_GPU,
                    onClick = { onBackendChange(EngineBackendMode.KOKORO_GPU) },
                    label = { Text("GPU + CPU") },
                )
                FilterChip(
                    selected = preferences.preferredBackend == EngineBackendMode.KOKORO_CPU,
                    onClick = { onBackendChange(EngineBackendMode.KOKORO_CPU) },
                    label = { Text("CPU XNNPACK") },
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
                text = "• Engine: MediaPipe TextToSpeech Task (LiteRT-LM) + Kokoro-82M INT8/FP16 (Apache-2.0).\n" +
                    "• 100% Offline & Free: Zero subscriptions, zero server API keys, zero credit limits.\n" +
                    "• Native Hindi Voices: 4 bundled Kokoro weights (hf_alpha, hf_beta, hm_omega, hm_psi) + 28 US/UK English voices. Additional studio personas apply real DSP pitch/warmth presets.\n" +
                    "• Emotions: Kokoro-82M does not accept native neural emotion tokens; emotion expression is achieved via sentence segmentation, speaking rate, pauses, and DSP EQ/pitch.\n" +
                    "• Marathi / Urdu: Kokoro-82M has no dedicated Marathi/Urdu G2P; Devanagari Marathi maps via phonetic rules, while Perso-Arabic Urdu requires Devanagari/Hinglish text or System TTS.\n" +
                    "• Voice Cloning: Kokoro-82M does not support zero-shot cloning; the Voice Cloning Lab validates your consented WAV sample locally for future cloning-capable models.",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Spacer(Modifier.height(24.dp))
    }
}
