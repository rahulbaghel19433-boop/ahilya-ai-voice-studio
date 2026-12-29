package com.ahilya.studio.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ahilya.studio.audioeditor.PlaybackState
import com.ahilya.studio.core.model.AudioOutputFormat
import com.ahilya.studio.core.model.EmotionCategory
import com.ahilya.studio.core.model.StudioLanguage
import com.ahilya.studio.core.model.StudioMasteringPreset
import com.ahilya.studio.core.model.VoiceControlSettings
import com.ahilya.studio.core.util.DurationEstimator
import com.ahilya.studio.ui.components.GradientActionButton
import com.ahilya.studio.ui.components.StatusPill
import com.ahilya.studio.ui.components.StudioAudioPlayerBar
import com.ahilya.studio.ui.components.StudioCard
import com.ahilya.studio.ui.theme.AhilyaColors
import com.ahilya.studio.viewmodel.StudioUiState
import com.ahilya.studio.voicelibrary.VoiceCatalog

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateVoiceScreen(
    uiState: StudioUiState,
    playbackState: PlaybackState,
    onTitleChange: (String) -> Unit,
    onScriptChange: (String) -> Unit,
    onAppendSnippet: (String) -> Unit,
    onInsertDialogueTemplate: () -> Unit,
    onAssignSpeakerVoice: (String, String) -> Unit,
    onOpenFullScriptEditor: () -> Unit,
    onSelectLanguage: (StudioLanguage) -> Unit,
    onOpenVoiceLibrary: () -> Unit,
    onSelectEmotion: (EmotionCategory) -> Unit,
    onControlsChange: (VoiceControlSettings) -> Unit,
    onGenerateVoice: (Boolean) -> Unit,
    onCancelGeneration: () -> Unit,
    onStartLiveStream: () -> Unit,
    onStopLiveStream: () -> Unit,
    onPlayFile: (String) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekMs: (Long) -> Unit,
    onOpenInAudioEditor: (String) -> Unit,
    onExportAudio: (String, AudioOutputFormat) -> Unit,
    onExportSubtitles: (String) -> Unit,
    onShareExported: (String, String) -> Unit,
) {
    val scroll = rememberScrollState()
    var showAdvancedControls by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AhilyaColors.NavyDeep)
            .verticalScroll(scroll)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Create AI Voiceover", style = MaterialTheme.typography.headlineMedium)
            if (uiState.activeBackendUsed != null) {
                StatusPill(uiState.activeBackendUsed.name, AhilyaColors.EmeraldReady)
            }
        }

        // Project Title & Language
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

        // Large Script Input Area + Quick Prosody/Dialogue Chips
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

        // Multi-Character Cast Assignment Card (when [Speaker]: tags detected)
        val detectedSpeakers = uiState.scriptAnalysis?.detectedSpeakers.orEmpty()
        if (detectedSpeakers.isNotEmpty()) {
            StudioCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Groups, contentDescription = null, tint = AhilyaColors.CyanHighlight)
                    Spacer(Modifier.width(8.dp))
                    Text("Multi-Character Cast (${detectedSpeakers.size} Speakers)", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Kokoro switches voices in <1 ms per character automatically during synthesis.",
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

        // Select Voice, Emotion & Mastering Preset
        StudioCard {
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
                    Text("Change")
                }
            }

            Spacer(Modifier.height(12.dp))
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
            Text("Studio Mastering Chain (EQ + Dynamics + Ambience)", style = MaterialTheme.typography.labelMedium)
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

        // Voice Control Sliders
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

        // Generate & Instant Live Stream Buttons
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
            GradientActionButton(
                text = "Generate Offline Voice",
                onClick = { onGenerateVoice(false) },
                icon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = Color.White) },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onStartLiveStream,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = AhilyaColors.CyanHighlight)
                    Spacer(Modifier.width(6.dp))
                    Text("Live Stream")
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

        // Karaoke Word-Level Read-Along Sync Box
        if (uiState.wordTimestamps.isNotEmpty()) {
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

        // Output Audio Player + Editor + MP3/WAV/M4A/SRT/VTT Export
        val wavPath = uiState.generatedWavPath
        if (wavPath != null) {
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

        Spacer(Modifier.height(24.dp))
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
