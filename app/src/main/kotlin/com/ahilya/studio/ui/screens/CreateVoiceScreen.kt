package com.ahilya.studio.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahilya.studio.aiengine.KokoroModelCatalog
import com.ahilya.studio.aiengine.PocketHindiCloningCatalog
import com.ahilya.studio.audioeditor.PlaybackState
import com.ahilya.studio.core.model.AudioOutputFormat
import com.ahilya.studio.core.model.CloudVoiceOption
import com.ahilya.studio.core.model.EmotionCategory
import com.ahilya.studio.core.model.EngineBackendMode
import com.ahilya.studio.core.model.KokoroModelVariant
import com.ahilya.studio.core.model.StudioLanguage
import com.ahilya.studio.core.model.StudioMasteringPreset
import com.ahilya.studio.core.model.VoiceControlSettings
import com.ahilya.studio.core.model.VoiceProfile
import com.ahilya.studio.core.util.DurationEstimator
import com.ahilya.studio.database.entity.InstalledModelEntity
import com.ahilya.studio.database.entity.RealVoiceRecordingEntity
import com.ahilya.studio.database.entity.VoiceCloneProfileEntity
import com.ahilya.studio.database.preferences.StudioPreferences
import com.ahilya.studio.storage.ModelDownloadState
import com.ahilya.studio.storage.StudioStorageManager
import com.ahilya.studio.ui.components.GradientActionButton
import com.ahilya.studio.ui.components.StatusPill
import com.ahilya.studio.ui.components.StudioAudioPlayerBar
import com.ahilya.studio.ui.components.StudioCard
import com.ahilya.studio.ui.theme.AhilyaColors
import com.ahilya.studio.viewmodel.RecordingTelemetry
import com.ahilya.studio.viewmodel.StudioUiState
import com.ahilya.studio.voicelibrary.VoiceCatalog
import kotlinx.coroutines.flow.StateFlow

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateVoiceScreen(
    uiState: StudioUiState,
    preferences: StudioPreferences,
    playbackStateFlow: StateFlow<PlaybackState>,
    recordingTelemetryFlow: StateFlow<RecordingTelemetry>,
    downloadStateFlow: StateFlow<ModelDownloadState>,
    cloudVoices: List<CloudVoiceOption>,
    isCloningCloudVoice: Boolean,
    activeModel: InstalledModelEntity?,
    realVoiceRecordings: List<RealVoiceRecordingEntity>,
    voiceCloneProfiles: List<VoiceCloneProfileEntity>,
    onTitleChange: (String) -> Unit,
    onScriptChange: (String) -> Unit,
    onAppendSnippet: (String) -> Unit,
    onInsertDialogueTemplate: () -> Unit,
    onAssignSpeakerVoice: (String, String) -> Unit,
    onOpenFullScriptEditor: () -> Unit,
    onSelectLanguage: (StudioLanguage) -> Unit,
    onSelectVoice: (VoiceProfile) -> Unit,
    onSelectClonedVoice: (String, String) -> Unit,
    onSelectCloudVoice: (String) -> Unit,
    onOpenVoiceLibrary: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectEmotion: (EmotionCategory) -> Unit,
    onControlsChange: (VoiceControlSettings) -> Unit,
    onGenerateVoice: (Boolean) -> Unit,
    onCancelGeneration: () -> Unit,
    onStartLiveStream: () -> Unit,
    onStopLiveStream: () -> Unit,
    onDownloadModel: (KokoroModelVariant) -> Unit,
    onCancelDownload: () -> Unit,
    onModeChange: (Int) -> Unit,
    onStartRecordRealVoice: () -> Unit,
    onStopRecordRealVoice: () -> Unit,
    onToggleEnhanceRealVoice: (Boolean) -> Unit,
    onSaveRealVoice: (String) -> Unit,
    onDeleteRealVoice: (RealVoiceRecordingEntity) -> Unit,
    onCloneToElevenLabs: (String, String) -> Unit,
    onMatchAiTone: (Float) -> Unit,
    onPlayFile: (String) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekMs: (Long) -> Unit,
    onOpenInAudioEditor: (String) -> Unit,
    onExportAudio: (String, AudioOutputFormat) -> Unit,
    onExportSubtitles: (String) -> Unit,
    onShareExported: (String, String) -> Unit,
) {
    val context = LocalContext.current
    var showAdvancedControls by remember { mutableStateOf(false) }
    var realVoiceTitle by remember { mutableStateOf("मेरी असली आवाज़") }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onStartRecordRealVoice()
    }

    val useCloud = preferences.useElevenLabsCloud && preferences.elevenLabsApiKey.isNotBlank()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(AhilyaColors.NavyDeep)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "header") {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (uiState.createScreenMode == 1) "Record Own Real Voice" else "Create AI Voiceover",
                    style = MaterialTheme.typography.headlineMedium,
                )
                val badgeText = when {
                    uiState.createScreenMode == 1 -> "REAL MIC 24kHz"
                    useCloud -> "ELEVENLABS BYOK"
                    uiState.selectedVoice.isClonedVoice && uiState.pocketCloningReady -> "FREE CLONE AI"
                    uiState.selectedVoice.isClonedVoice -> "CLONE MODEL NEEDED"
                    uiState.activeBackendUsed == EngineBackendMode.SYSTEM_TTS_FALLBACK -> "BASIC SYSTEM TTS"
                    activeModel != null -> uiState.activeBackendUsed?.name ?: "KOKORO AI READY"
                    else -> "MODEL MISSING"
                }
                val badgeColor = when {
                    uiState.createScreenMode == 1 -> AhilyaColors.CyanHighlight
                    useCloud -> AhilyaColors.PurplePrimary
                    uiState.selectedVoice.isClonedVoice && uiState.pocketCloningReady -> AhilyaColors.EmeraldReady
                    uiState.selectedVoice.isClonedVoice -> AhilyaColors.AmberWarn
                    uiState.activeBackendUsed == EngineBackendMode.SYSTEM_TTS_FALLBACK || activeModel == null -> AhilyaColors.AmberWarn
                    else -> AhilyaColors.EmeraldReady
                }
                StatusPill(badgeText, badgeColor)
            }
        }

        item(key = "mode_switcher") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilterChip(
                    selected = uiState.createScreenMode == 0,
                    onClick = { onModeChange(0) },
                    leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                    label = { Text("AI Voice Script") },
                    modifier = Modifier.weight(1f),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AhilyaColors.PurplePrimary,
                        selectedLabelColor = Color.White,
                    ),
                )
                FilterChip(
                    selected = uiState.createScreenMode == 1,
                    onClick = { onModeChange(1) },
                    leadingIcon = { Icon(Icons.Rounded.Mic, contentDescription = null) },
                    label = { Text("Record Own Voice") },
                    modifier = Modifier.weight(1f),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AhilyaColors.BlueAccent,
                        selectedLabelColor = Color.White,
                    ),
                )
            }
        }

        if (uiState.createScreenMode == 1) {
            item(key = "recorder_card") {
                val playbackState by playbackStateFlow.collectAsStateWithLifecycle()
                val telemetry by recordingTelemetryFlow.collectAsStateWithLifecycle()

                StudioCard {
                    Text("अपनी असली आवाज़ रिकॉर्ड और सेव करें", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "सीधे मोबाइल माइक से 24 kHz Studio WAV में अपनी आवाज़ रिकॉर्ड करें, Studio Enhance से साफ करें, सेव करें, Audio Studio में एडिट करें या Optional ElevenLabs BYOK से अपनी ही आवाज़ में TTS क्लोन बनाएं।",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(12.dp))

                    if (uiState.isRecordingRealVoice) {
                        StatusPill(
                            text = "RECORDING • ${DurationEstimator.formatMillis(telemetry.elapsedMs)}",
                            color = AhilyaColors.RoseDanger,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("Mic Level", style = MaterialTheme.typography.bodySmall, color = AhilyaColors.CyanHighlight)
                        LinearProgressIndicator(
                            progress = { telemetry.liveLevel },
                            modifier = Modifier.fillMaxWidth().height(10.dp),
                            color = AhilyaColors.CyanHighlight,
                            trackColor = AhilyaColors.NavySurface,
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onStopRecordRealVoice,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AhilyaColors.RoseDanger),
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Stop Recording (रिकॉर्डिंग रोकें)")
                        }
                    } else {
                        GradientActionButton(
                            text = "Start Mic Recording (माइक रिकॉर्डिंग शुरू करें)",
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) onStartRecordRealVoice()
                                else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            icon = { Icon(Icons.Rounded.Mic, contentDescription = null, tint = Color.White) },
                        )
                    }

                    val recPath = uiState.recordedRealVoicePath
                    if (!uiState.isRecordingRealVoice && recPath != null) {
                        Spacer(Modifier.height(14.dp))
                        StudioAudioPlayerBar(
                            playbackState = playbackState,
                            waveformPeaks = uiState.recordedRealVoicePeaks,
                            targetFilePath = recPath,
                            onPlayFile = onPlayFile,
                            onTogglePlayPause = onTogglePlayPause,
                            onSeekMs = onSeekMs,
                        )

                        val recReport = uiState.recordedRealVoiceQuality
                        if (recReport != null) {
                            Spacer(Modifier.height(6.dp))
                            val pitchText = if (uiState.recordedRealVoicePitchHz > 0f) {
                                " • Pitch ${String.format("%.0f Hz", uiState.recordedRealVoicePitchHz)}"
                            } else ""
                            Text(
                                text = "Duration: ${DurationEstimator.formatMillis(uiState.recordedRealVoiceDurationMs)} • SNR ${String.format("%.1f dB", recReport.estimatedSnrDb)} • RMS ${String.format("%.1f dBFS", recReport.rmsDbfs)}$pitchText",
                                style = MaterialTheme.typography.bodySmall,
                                color = AhilyaColors.CyanHighlight,
                            )
                        }

                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Studio Mic Enhance (Noise Gate + Warmth)", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "माइक का हल्का शोर हटाकर आवाज़ को ब्रॉडकास्ट जैसा साफ बनाएं",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            Switch(
                                checked = uiState.recordedRealVoiceEnhanced,
                                onCheckedChange = onToggleEnhanceRealVoice,
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = realVoiceTitle,
                            onValueChange = { realVoiceTitle = it },
                            label = { Text("Recording Name (आवाज़ का नाम)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AhilyaColors.CyanHighlight,
                                unfocusedBorderColor = AhilyaColors.NavyCardBorder,
                                focusedTextColor = AhilyaColors.TextPrimary,
                                unfocusedTextColor = AhilyaColors.TextPrimary,
                            ),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onSaveRealVoice(realVoiceTitle) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Save, contentDescription = null, tint = AhilyaColors.EmeraldReady)
                                Spacer(Modifier.width(4.dp))
                                Text("Save Real Voice")
                            }
                            OutlinedButton(
                                onClick = { onOpenInAudioEditor(recPath) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Audio Studio")
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onExportAudio(recPath, AudioOutputFormat.MP3) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("MP3")
                            }
                            OutlinedButton(
                                onClick = { onExportAudio(recPath, AudioOutputFormat.WAV) },
                                modifier = Modifier.weight(1f),
                            ) { Text("WAV") }
                            if (uiState.recordedRealVoicePitchHz > 0f) {
                                OutlinedButton(
                                    onClick = { onMatchAiTone(uiState.recordedRealVoicePitchHz) },
                                    modifier = Modifier.weight(1.2f),
                                ) { Text("Match AI Tone") }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        GradientActionButton(
                            text = "🧬 Create Free Cloned AI Voice (100% Free Offline)",
                            onClick = { onSelectClonedVoice(realVoiceTitle, recPath) },
                            icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White) },
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                if (preferences.elevenLabsApiKey.isBlank()) {
                                    onOpenSettings()
                                } else {
                                    onCloneToElevenLabs(recPath, realVoiceTitle)
                                }
                            },
                            enabled = !isCloningCloudVoice,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Cloud, contentDescription = null, tint = AhilyaColors.CyanHighlight)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                when {
                                    isCloningCloudVoice -> "Cloning Voice in ElevenLabs..."
                                    preferences.elevenLabsApiKey.isBlank() -> "Optional: ElevenLabs Cloud Clone (API Key)"
                                    else -> "Optional: Clone in ElevenLabs Cloud"
                                }
                            )
                        }
                        Text(
                            "100% Free Offline: Pocket TTS Hindi (106 MB) आपकी अपनी रिकॉर्ड की गई आवाज़ से सीधे हिंदी TTS बनाता है — कोई API Key या Subscription नहीं!",
                            style = MaterialTheme.typography.bodySmall,
                            color = AhilyaColors.EmeraldReady,
                        )
                    }
                }
            }

            item(key = "saved_real_header") {
                Text("Saved Real Voices (${realVoiceRecordings.size})", style = MaterialTheme.typography.titleMedium)
            }

            if (realVoiceRecordings.isEmpty()) {
                item(key = "saved_real_empty") {
                    StudioCard {
                        Text(
                            "अभी कोई रिकॉर्डेड आवाज़ सेव नहीं है। ऊपर से अपनी आवाज़ रिकॉर्ड करके Save Real Voice दबाएं।",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            } else {
                items(realVoiceRecordings, key = { it.id }) { rec ->
                    val playbackState by playbackStateFlow.collectAsStateWithLifecycle()
                    val isPlayingThis = playbackState.loadedFilePath == rec.filePath && playbackState.isPlaying
                    StudioCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rec.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                val enhTag = if (rec.isEnhanced) " • Studio Enhanced" else " • Raw Mic"
                                Text(
                                    "${DurationEstimator.formatMillis(rec.durationMillis)} • SNR ${String.format("%.1f dB", rec.snrDb)}$enhTag",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AhilyaColors.CyanHighlight,
                                )
                            }
                            IconButton(onClick = {
                                if (playbackState.loadedFilePath == rec.filePath) onTogglePlayPause()
                                else onPlayFile(rec.filePath)
                            }) {
                                Icon(
                                    imageVector = if (isPlayingThis) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = "Play",
                                    tint = AhilyaColors.CyanHighlight,
                                )
                            }
                            IconButton(onClick = { onDeleteRealVoice(rec) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = AhilyaColors.RoseDanger)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        GradientActionButton(
                            text = "🧬 Speak Hindi In This Cloned Voice (Free)",
                            onClick = { onSelectClonedVoice(rec.title, rec.filePath) },
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onOpenInAudioEditor(rec.filePath) },
                                modifier = Modifier.weight(1f),
                            ) { Text("Edit / Merge") }
                            OutlinedButton(
                                onClick = { onExportAudio(rec.filePath, AudioOutputFormat.MP3) },
                                modifier = Modifier.weight(1f),
                            ) { Text("Export MP3") }
                        }
                    }
                }
            }

            item(key = "rec_footer_pad") { Spacer(Modifier.height(24.dp)) }
        } else {
            // --- AI VOICE SCRIPT MODE ---
            val needPocketDownload = !useCloud && uiState.selectedVoice.isClonedVoice && !uiState.pocketCloningReady
            val needKokoroDownload = !useCloud && !uiState.selectedVoice.isClonedVoice && activeModel == null
            if (needPocketDownload || needKokoroDownload) {
                item(key = "model_warning") {
                    val targetVariant = if (needPocketDownload) PocketHindiCloningCatalog.asModelVariant else KokoroModelCatalog.CPU_FP16
                    val dl by downloadStateFlow.collectAsStateWithLifecycle()
                    StudioCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = AhilyaColors.AmberWarn)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (needPocketDownload) "Free Offline Voice Cloning Model Needed (106 MB)" else "Robotic System Voice Warning",
                                style = MaterialTheme.typography.titleMedium,
                                color = AhilyaColors.AmberWarn,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (needPocketDownload) {
                                "आपकी खुद की रिकॉर्डेड आवाज़ में मुफ्त हिंदी AI TTS बनाने के लिए 106 MB का Pocket TTS Hindi ONNX मॉडल डाउनलोड करें — एक बार डाउनलोड होने पर हमेशा Free और Offline चलता है!"
                            } else {
                                "अभी 295 MB का Kokoro-82M Neural AI मॉडल डाउनलोड नहीं है, इसलिए फ़ोन का बेसिक System TTS चल रहा है (रोबोटिक आवाज़)। असली इंसान जैसी पुरुष व महिला आवाज़ों के लिए मॉडल डाउनलोड करें या ऊपर से Free Voice Cloning (106 MB) चुनें।"
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(10.dp))
                        val activeDl = dl
                        if (activeDl is ModelDownloadState.Downloading && activeDl.variantId == targetVariant.id) {
                            LinearProgressIndicator(
                                progress = { activeDl.progress },
                                modifier = Modifier.fillMaxWidth().height(8.dp),
                                color = AhilyaColors.CyanHighlight,
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "${StudioStorageManager.formatBytes(activeDl.bytesDownloaded)} / ${StudioStorageManager.formatBytes(activeDl.totalBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                OutlinedButton(onClick = onCancelDownload) { Text("Cancel") }
                            }
                        } else if (activeDl is ModelDownloadState.Verifying && activeDl.variantId == targetVariant.id) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text("Verifying model...", style = MaterialTheme.typography.bodySmall)
                        } else {
                            GradientActionButton(
                                text = if (needPocketDownload) "Download Free Voice Cloning (106 MB)" else "Download Offline AI Voices (295 MB)",
                                onClick = { onDownloadModel(targetVariant) },
                                icon = { Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.White) },
                            )
                            if (needKokoroDownload) {
                                Spacer(Modifier.height(6.dp))
                                OutlinedButton(
                                    onClick = { onDownloadModel(PocketHindiCloningCatalog.asModelVariant) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AhilyaColors.EmeraldReady)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Or Download Free Own-Voice Cloning (106 MB)")
                                }
                            }
                        }
                    }
                }
            }

            if (useCloud) {
                item(key = "cloud_active_card") {
                    StudioCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("ElevenLabs BYOK Active (Cloud)", style = MaterialTheme.typography.titleMedium, color = AhilyaColors.CyanHighlight)
                                val activeCloudVoice = cloudVoices.firstOrNull { it.voiceId == preferences.selectedElevenLabsVoiceId }
                                Text(
                                    text = if (activeCloudVoice != null) {
                                        "Voice: ${activeCloudVoice.name} (${activeCloudVoice.category}) • Model: ${preferences.elevenLabsModelId}"
                                    } else {
                                        "Select a cloud or cloned voice below:"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            OutlinedButton(onClick = onOpenSettings) { Text("Settings") }
                        }
                        if (cloudVoices.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                cloudVoices.forEach { cv ->
                                    val prefix = if (cv.category == "cloned") "🧬 " else ""
                                    FilterChip(
                                        selected = preferences.selectedElevenLabsVoiceId == cv.voiceId,
                                        onClick = { onSelectCloudVoice(cv.voiceId) },
                                        label = { Text("$prefix${cv.name}") },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "title_and_lang") {
                StudioCard {
                    OutlinedTextField(
                        value = uiState.projectTitle,
                        onValueChange = onTitleChange,
                        label = { Text("Project Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AhilyaColors.PurplePrimary,
                            unfocusedBorderColor = AhilyaColors.NavyCardBorder,
                            focusedTextColor = AhilyaColors.TextPrimary,
                            unfocusedTextColor = AhilyaColors.TextPrimary,
                        ),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("Script Language", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StudioLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = uiState.selectedLanguage == lang,
                                onClick = { onSelectLanguage(lang) },
                                label = { Text("${lang.nativeName} (${lang.displayName})") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AhilyaColors.PurplePrimary,
                                    selectedLabelColor = Color.White,
                                ),
                            )
                        }
                    }
                    if (uiState.selectedLanguage == StudioLanguage.MARATHI || uiState.selectedLanguage == StudioLanguage.URDU) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = uiState.selectedLanguage.nativeSupportNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = AhilyaColors.AmberWarn,
                        )
                    }
                }
            }

            item(key = "script_box") {
                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Hindi / Dialogue Script", style = MaterialTheme.typography.titleMedium)
                        OutlinedButton(onClick = onOpenFullScriptEditor) {
                            Icon(Icons.Rounded.EditNote, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Pro Editor")
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(onClick = onInsertDialogueTemplate) {
                            Icon(Icons.Rounded.Groups, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Multi-Voice Drama")
                        }
                        OutlinedButton(onClick = { onAppendSnippet("[pause 1.2s]") }) {
                            Text("+ Pause 1.2s")
                        }
                        OutlinedButton(onClick = { onAppendSnippet("[emotion:suspense]") }) {
                            Text("+ Suspense Tag")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = uiState.scriptText,
                        onValueChange = onScriptChange,
                        placeholder = { Text("यहाँ अपनी हिंदी कहानी, पॉडकास्ट संवाद [Aarav]: ... या डॉक्यूमेंट्री स्क्रिप्ट लिखें...") },
                        minLines = 6,
                        maxLines = 12,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AhilyaColors.CyanHighlight,
                            unfocusedBorderColor = AhilyaColors.NavyCardBorder,
                            focusedTextColor = AhilyaColors.TextPrimary,
                            unfocusedTextColor = AhilyaColors.TextPrimary,
                        ),
                    )
                    Spacer(Modifier.height(8.dp))
                    val analysis = uiState.scriptAnalysis
                    val words = analysis?.wordCount ?: DurationEstimator.countWords(uiState.scriptText)
                    val chars = analysis?.characterCount ?: uiState.scriptText.length
                    val estSecs = analysis?.estimatedDurationSeconds
                        ?: DurationEstimator.estimateDurationSeconds(uiState.scriptText, uiState.voiceControls.speed)
                    val segCount = analysis?.segments?.size ?: 0
                    Text(
                        text = "$words words • $chars chars • $segCount segments • Est. ${DurationEstimator.formatDuration(estSecs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = AhilyaColors.CyanHighlight,
                    )
                    if (analysis?.hasPersoArabicUrduWarning == true) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Perso-Arabic Urdu script detected: Kokoro-82M uses Devanagari/Latin G2P; write Urdu in Devanagari/Hinglish or enable System TTS Urdu voice.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AhilyaColors.AmberWarn,
                        )
                    }
                }
            }

            val detectedSpeakers = uiState.scriptAnalysis?.detectedSpeakers.orEmpty()
            if (detectedSpeakers.isNotEmpty() && !useCloud) {
                item(key = "multi_speaker_cast") {
                    StudioCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Groups, contentDescription = null, tint = AhilyaColors.CyanHighlight)
                            Spacer(Modifier.width(8.dp))
                            Text("Multi-Character Cast (${detectedSpeakers.size} Speakers)", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Kokoro switches voices automatically per character without model reload.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(8.dp))
                        val castVoices = VoiceCatalog.voicesForLanguage(uiState.selectedLanguage)
                        detectedSpeakers.forEach { spk ->
                            val assignedId = uiState.speakerVoiceMap[spk]
                                ?: uiState.scriptAnalysis?.segments?.firstOrNull { it.speakerTag == spk }?.assignedVoiceProfileId
                                ?: uiState.selectedVoice.id
                            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                Text(
                                    text = "Character: $spk → ${VoiceCatalog.findById(assignedId).displayName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AhilyaColors.CyanHighlight,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    castVoices.take(8).forEach { v ->
                                        FilterChip(
                                            selected = assignedId == v.id,
                                            onClick = { onAssignSpeakerVoice(spk, v.id) },
                                            label = { Text(v.displayName.substringBefore(" (")) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "voice_emotion_mastering") {
                StudioCard {
                    if (!useCloud) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Primary / Narrator Voice", style = MaterialTheme.typography.labelMedium)
                                Text(uiState.selectedVoice.displayName, style = MaterialTheme.typography.titleMedium)
                                Text(uiState.selectedVoice.styleDescription, style = MaterialTheme.typography.bodySmall)
                            }
                            OutlinedButton(onClick = onOpenVoiceLibrary) {
                                Text("All Voices")
                            }
                        }

                        if (realVoiceRecordings.isNotEmpty() || voiceCloneProfiles.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "🧬 My Free Cloned Voices (100% Free Offline Hindi)",
                                style = MaterialTheme.typography.labelMedium,
                                color = AhilyaColors.EmeraldReady,
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                realVoiceRecordings.forEach { rec ->
                                    val selected = uiState.selectedVoice.isClonedVoice &&
                                        uiState.selectedVoice.referenceAudioPath == rec.filePath
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSelectClonedVoice(rec.title, rec.filePath) },
                                        label = { Text("🧬 ${rec.title}") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = AhilyaColors.EmeraldReady.copy(alpha = 0.30f),
                                            selectedLabelColor = AhilyaColors.CyanHighlight,
                                        ),
                                    )
                                }
                                voiceCloneProfiles.forEach { prof ->
                                    val selected = uiState.selectedVoice.isClonedVoice &&
                                        uiState.selectedVoice.referenceAudioPath == prof.sampleFilePath
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSelectClonedVoice(prof.profileName, prof.sampleFilePath) },
                                        label = { Text("🧬 ${prof.profileName}") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = AhilyaColors.EmeraldReady.copy(alpha = 0.30f),
                                            selectedLabelColor = AhilyaColors.CyanHighlight,
                                        ),
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Text("Quick Switch (Male / Female Native Voices)", style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.height(4.dp))
                        val quickNativeVoices = remember(uiState.selectedLanguage) {
                            VoiceCatalog.voicesForLanguage(uiState.selectedLanguage).filter { !it.isDerivedDspPreset }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            quickNativeVoices.forEach { v ->
                                val genderBadge = if (v.gender.name == "MALE") "Male" else "Female"
                                FilterChip(
                                    selected = uiState.selectedVoice.id == v.id,
                                    onClick = { onSelectVoice(v) },
                                    label = { Text("${v.displayName.substringBefore(" (")} • $genderBadge") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = AhilyaColors.EmeraldReady.copy(alpha = 0.25f),
                                        selectedLabelColor = AhilyaColors.CyanHighlight,
                                    ),
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }

                    Text("Emotion & Voice Direction (Prosody + DSP)", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        EmotionCategory.entries.forEach { emotion ->
                            FilterChip(
                                selected = uiState.selectedEmotion == emotion,
                                onClick = { onSelectEmotion(emotion) },
                                label = { Text("${emotion.displayName} (${emotion.hindiLabel})") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AhilyaColors.BlueAccent,
                                    selectedLabelColor = Color.White,
                                ),
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Text("Studio Mastering Chain (EQ + Dynamics)", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StudioMasteringPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = uiState.voiceControls.masteringPreset == preset,
                                onClick = { onControlsChange(uiState.voiceControls.copy(masteringPreset = preset)) },
                                label = { Text(preset.displayName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AhilyaColors.PurplePrimary,
                                    selectedLabelColor = Color.White,
                                ),
                            )
                        }
                    }
                    Text(
                        text = uiState.voiceControls.masteringPreset.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = AhilyaColors.TextSecondary,
                    )
                }
            }

            item(key = "sliders") {
                StudioCard {
                    val ctrl = uiState.voiceControls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, tint = AhilyaColors.CyanHighlight)
                            Spacer(Modifier.width(8.dp))
                            Text("Voice Control Studio", style = MaterialTheme.typography.titleMedium)
                        }
                        OutlinedButton(onClick = { showAdvancedControls = !showAdvancedControls }) {
                            Text(if (showAdvancedControls) "Hide Advanced" else "Advanced")
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    ControlSliderRow(
                        label = "Speed: ${String.format("%.2fx", ctrl.speed)}",
                        value = ctrl.speed,
                        range = 0.5f..2.0f,
                        onValueChange = { onControlsChange(ctrl.copy(speed = it)) },
                    )
                    ControlSliderRow(
                        label = "Pitch: ${String.format("%+.1f st", ctrl.pitchSemitones)}",
                        value = ctrl.pitchSemitones,
                        range = -6.0f..6.0f,
                        onValueChange = { onControlsChange(ctrl.copy(pitchSemitones = it)) },
                    )

                    if (showAdvancedControls) {
                        ControlSliderRow(
                            label = "Sentence Gap: ${ctrl.sentenceGapMs} ms",
                            value = ctrl.sentenceGapMs.toFloat(),
                            range = 80f..1500f,
                            onValueChange = { onControlsChange(ctrl.copy(sentenceGapMs = it.toInt())) },
                        )
                        ControlSliderRow(
                            label = "Paragraph Gap: ${ctrl.paragraphGapMs} ms",
                            value = ctrl.paragraphGapMs.toFloat(),
                            range = 200f..3000f,
                            onValueChange = { onControlsChange(ctrl.copy(paragraphGapMs = it.toInt())) },
                        )
                        ControlSliderRow(
                            label = "Volume Gain: ${String.format("%+.1f dB", ctrl.volumeGainDb)}",
                            value = ctrl.volumeGainDb,
                            range = -12f..12f,
                            onValueChange = { onControlsChange(ctrl.copy(volumeGainDb = it)) },
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Loudness Normalization (-16 LUFS)", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = ctrl.normalizeLoudness,
                                onCheckedChange = { onControlsChange(ctrl.copy(normalizeLoudness = it)) },
                            )
                        }
                    }
                }
            }

            item(key = "generate_buttons") {
                if (uiState.isGenerating || uiState.isLiveStreaming) {
                    StudioCard {
                        Text(uiState.generationStatusLabel, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { uiState.generationProgress },
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                            color = AhilyaColors.CyanHighlight,
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                if (uiState.isLiveStreaming) onStopLiveStream() else onCancelGeneration()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                imageVector = if (uiState.isLiveStreaming) Icons.Rounded.StopCircle else Icons.Rounded.Cancel,
                                contentDescription = null,
                                tint = AhilyaColors.RoseDanger,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (uiState.isLiveStreaming) "Stop Live Stream" else "Cancel Generation")
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GradientActionButton(
                            text = if (useCloud) "Generate Cloud Voice (ElevenLabs)" else "Generate Offline Voice",
                            onClick = { onGenerateVoice(false) },
                            icon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = Color.White) },
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (!useCloud) {
                                OutlinedButton(
                                    onClick = onStartLiveStream,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = AhilyaColors.CyanHighlight)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Live Stream")
                                }
                            }
                            val segs = uiState.scriptAnalysis?.segments?.size ?: 0
                            if (segs > 1) {
                                OutlinedButton(
                                    onClick = { onGenerateVoice(true) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Long Job ($segs)")
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.wordTimestamps.isNotEmpty()) {
                item(key = "karaoke_box") {
                    val playbackState by playbackStateFlow.collectAsStateWithLifecycle()
                    val currentSec = if (playbackState.loadedFilePath == uiState.generatedWavPath) {
                        playbackState.positionMs / 1000f
                    } else -1f

                    StudioCard {
                        Text("Synced Word Read-Along (${uiState.wordTimestamps.size} words)", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            uiState.wordTimestamps.take(80).forEach { wt ->
                                val active = currentSec >= wt.startSec && currentSec <= wt.endSec
                                Text(
                                    text = wt.word,
                                    color = if (active) AhilyaColors.CyanHighlight else AhilyaColors.TextPrimary,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
            }

            val wavPath = uiState.generatedWavPath
            if (wavPath != null) {
                item(key = "output_player") {
                    val playbackState by playbackStateFlow.collectAsStateWithLifecycle()
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioAudioPlayerBar(
                            playbackState = playbackState,
                            waveformPeaks = uiState.generatedWaveformPeaks,
                            targetFilePath = wavPath,
                            onPlayFile = onPlayFile,
                            onTogglePlayPause = onTogglePlayPause,
                            onSeekMs = onSeekMs,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { onOpenInAudioEditor(wavPath) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Audio Studio")
                            }
                            OutlinedButton(
                                onClick = { onExportAudio(wavPath, AudioOutputFormat.MP3) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Download MP3")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { onExportAudio(wavPath, AudioOutputFormat.WAV) },
                                modifier = Modifier.weight(1f),
                            ) { Text("WAV") }
                            OutlinedButton(
                                onClick = { onExportAudio(wavPath, AudioOutputFormat.M4A) },
                                modifier = Modifier.weight(1f),
                            ) { Text("M4A") }
                            OutlinedButton(
                                onClick = { onExportSubtitles("srt") },
                                enabled = uiState.wordTimestamps.isNotEmpty(),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.ClosedCaption, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("SRT")
                            }
                            OutlinedButton(
                                onClick = { onExportSubtitles("vtt") },
                                enabled = uiState.wordTimestamps.isNotEmpty(),
                                modifier = Modifier.weight(1f),
                            ) { Text("VTT") }
                        }

                        val exported = uiState.lastExportedResult
                        if (exported != null) {
                            StudioCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Exported ${exported.format.extension.uppercase()} Ready", style = MaterialTheme.typography.titleMedium)
                                        Text("Saved in Music/AhilyaVoiceStudio", style = MaterialTheme.typography.bodySmall)
                                    }
                                    OutlinedButton(
                                        onClick = { onShareExported(exported.localFilePath, exported.format.mimeType) }
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Share")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "footer_pad") { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun ControlSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = AhilyaColors.TextPrimary)
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = AhilyaColors.CyanHighlight,
                activeTrackColor = AhilyaColors.PurplePrimary,
            ),
        )
    }
}
