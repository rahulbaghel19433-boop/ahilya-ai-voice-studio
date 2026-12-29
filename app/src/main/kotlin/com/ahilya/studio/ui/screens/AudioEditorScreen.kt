package com.ahilya.studio.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ahilya.studio.audioeditor.PlaybackState
import com.ahilya.studio.core.model.AudioOutputFormat
import com.ahilya.studio.core.model.StudioMasteringPreset
import com.ahilya.studio.core.util.DurationEstimator
import com.ahilya.studio.database.entity.RealVoiceRecordingEntity
import com.ahilya.studio.database.entity.VoiceProjectEntity
import com.ahilya.studio.ui.components.AudioWaveformView
import com.ahilya.studio.ui.components.StudioAudioPlayerBar
import com.ahilya.studio.ui.components.StudioCard
import com.ahilya.studio.ui.theme.AhilyaColors
import com.ahilya.studio.viewmodel.StudioUiState
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioEditorScreen(
    uiState: StudioUiState,
    playbackState: PlaybackState,
    projects: List<VoiceProjectEntity>,
    realVoiceRecordings: List<RealVoiceRecordingEntity>,
    onBack: () -> Unit,
    onPlayFile: (String, Long, Long?) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekMs: (Long) -> Unit,
    onTrim: (Long, Long) -> Unit,
    onRemoveSilence: () -> Unit,
    onApplyFade: (Int, Int) -> Unit,
    onAdjustVolume: (Float, Boolean) -> Unit,
    onApplyMasteringPreset: (StudioMasteringPreset) -> Unit,
    onMergeWith: (String) -> Unit,
    onMixBgm: (Uri, Float, Boolean) -> Unit,
    onUndo: () -> Unit,
    onExport: (String, AudioOutputFormat) -> Unit,
) {
    val wavPath = uiState.editorWavPath
    val durationMs = uiState.editorDurationMs.coerceAtLeast(1L)

    var trimRange by remember(wavPath, durationMs) { mutableStateOf(0f..1f) }
    var fadeInMs by remember { mutableFloatStateOf(400f) }
    var fadeOutMs by remember { mutableFloatStateOf(600f) }
    var volumeDb by remember { mutableFloatStateOf(0f) }
    var normalizeOnAdjust by remember { mutableStateOf(true) }
    var bgmLevelDb by remember { mutableFloatStateOf(-18f) }
    var bgmAutoDuck by remember { mutableStateOf(true) }
    var showMergeList by remember { mutableStateOf(false) }

    val bgmLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onMixBgm(uri, bgmLevelDb, bgmAutoDuck)
        }
    }

    Scaffold(
        containerColor = AhilyaColors.NavyDeep,
        topBar = {
            TopAppBar(
                title = { Text("Audio Studio Editor") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AhilyaColors.NavySurface,
                    titleContentColor = AhilyaColors.TextPrimary,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = AhilyaColors.TextPrimary)
                    }
                },
                actions = {
                    IconButton(onClick = onUndo, enabled = uiState.editorCanUndo && !uiState.editorBusy) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo Edit")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (uiState.editorBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (wavPath == null) {
                StudioCard {
                    Text("No audio file loaded in Audio Studio. Generate a voiceover first.", style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                val isLoaded = playbackState.loadedFilePath == wavPath
                val playFrac = if (isLoaded && playbackState.durationMs > 0L) {
                    playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()
                } else 0f

                StudioCard {
                    Text("Master Waveform (${DurationEstimator.formatMillis(durationMs)})", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    AudioWaveformView(
                        peaks = uiState.editorWaveformPeaks,
                        progressFraction = playFrac,
                        selectionStartFraction = trimRange.start,
                        selectionEndFraction = trimRange.endInclusive,
                        onSeekFraction = { f -> onPlayFile(wavPath, (f * durationMs).toLong(), null) },
                    )
                }

                StudioAudioPlayerBar(
                    playbackState = playbackState,
                    waveformPeaks = uiState.editorWaveformPeaks,
                    targetFilePath = wavPath,
                    onPlayFile = { onPlayFile(it, 0L, null) },
                    onTogglePlayPause = onTogglePlayPause,
                    onSeekMs = onSeekMs,
                )

                // One-Tap Studio Mastering Rack
                StudioCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AhilyaColors.CyanHighlight)
                        Spacer(Modifier.width(6.dp))
                        Text("Broadcast Mastering Rack", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Apply real EQ, RMS compression, room ambience, and loudness mastering:",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StudioMasteringPreset.entries.filter { it != StudioMasteringPreset.NATURAL }.forEach { preset ->
                            OutlinedButton(
                                onClick = { onApplyMasteringPreset(preset) },
                                enabled = !uiState.editorBusy,
                            ) {
                                Text(preset.displayName)
                            }
                        }
                    }
                }

                // Trim & Segment Preview
                StudioCard {
                    Text("Trim & Segment Preview", style = MaterialTheme.typography.titleMedium)
                    val startMs = (trimRange.start * durationMs).toLong()
                    val endMs = (trimRange.endInclusive * durationMs).toLong()
                    Text(
                        "Selection: ${DurationEstimator.formatMillis(startMs)} → ${DurationEstimator.formatMillis(endMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = AhilyaColors.CyanHighlight,
                    )
                    RangeSlider(
                        value = trimRange,
                        onValueChange = { trimRange = it },
                        valueRange = 0f..1f,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onPlayFile(wavPath, startMs, endMs) },
                            enabled = !uiState.editorBusy,
                            modifier = Modifier.weight(1f),
                        ) { Text("Segment Preview") }
                        OutlinedButton(
                            onClick = { onTrim(startMs, endMs) },
                            enabled = !uiState.editorBusy && endMs > startMs + 50,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.ContentCut, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Trim")
                        }
                    }
                }

                // Silence Removal & Merge
                StudioCard {
                    Text("Cleanup & Merge", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onRemoveSilence,
                            enabled = !uiState.editorBusy,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Remove Silence")
                        }
                        OutlinedButton(
                            onClick = { showMergeList = !showMergeList },
                            enabled = !uiState.editorBusy,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.MergeType, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Merge Audio")
                        }
                    }

                    if (showMergeList) {
                        Spacer(Modifier.height(8.dp))
                        val projCandidates = projects.filter { !it.outputWavPath.isNullOrBlank() && File(it.outputWavPath!!).exists() }
                        val recCandidates = realVoiceRecordings.filter { File(it.filePath).exists() }
                        if (projCandidates.isEmpty() && recCandidates.isEmpty()) {
                            Text("No saved project or real voice recordings available to merge.", style = MaterialTheme.typography.bodySmall)
                        } else {
                            recCandidates.forEach { rec ->
                                OutlinedButton(
                                    onClick = {
                                        onMergeWith(rec.filePath)
                                        showMergeList = false
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Append Real Voice: ${rec.title} (${DurationEstimator.formatMillis(rec.durationMillis)})")
                                }
                            }
                            projCandidates.forEach { cand ->
                                OutlinedButton(
                                    onClick = {
                                        onMergeWith(cand.outputWavPath!!)
                                        showMergeList = false
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Append Project: ${cand.title}")
                                }
                            }
                        }
                    }
                }

                // Volume & Fade
                StudioCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, tint = AhilyaColors.CyanHighlight)
                        Spacer(Modifier.width(6.dp))
                        Text("Volume & Fade In/Out", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Volume Gain: ${String.format("%+.1f dB", volumeDb)}", style = MaterialTheme.typography.bodySmall)
                    Slider(value = volumeDb, onValueChange = { volumeDb = it }, valueRange = -12f..12f)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Normalize Loudness", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = normalizeOnAdjust, onCheckedChange = { normalizeOnAdjust = it })
                    }
                    OutlinedButton(
                        onClick = { onAdjustVolume(volumeDb, normalizeOnAdjust) },
                        enabled = !uiState.editorBusy,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Apply Volume & Normalize") }

                    Spacer(Modifier.height(8.dp))
                    Text("Fade In: ${fadeInMs.toInt()} ms • Fade Out: ${fadeOutMs.toInt()} ms", style = MaterialTheme.typography.bodySmall)
                    Slider(value = fadeInMs, onValueChange = { fadeInMs = it }, valueRange = 0f..3000f)
                    Slider(value = fadeOutMs, onValueChange = { fadeOutMs = it }, valueRange = 0f..3000f)
                    OutlinedButton(
                        onClick = { onApplyFade(fadeInMs.toInt(), fadeOutMs.toInt()) },
                        enabled = !uiState.editorBusy,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Apply Fade In / Fade Out") }
                }

                // Background Music Mixer
                StudioCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = AhilyaColors.PurplePrimary)
                        Spacer(Modifier.width(6.dp))
                        Text("Background Music Mixer", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("BGM Level: ${String.format("%.1f dB", bgmLevelDb)}", style = MaterialTheme.typography.bodySmall)
                    Slider(value = bgmLevelDb, onValueChange = { bgmLevelDb = it }, valueRange = -32f..-6f)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Auto-Duck BGM Under Voice", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = bgmAutoDuck, onCheckedChange = { bgmAutoDuck = it })
                    }
                    OutlinedButton(
                        onClick = { bgmLauncher.launch(arrayOf("audio/*")) },
                        enabled = !uiState.editorBusy,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Pick BGM Track (MP3/WAV/M4A) & Mix") }
                }

                // Export MP3 / WAV / M4A
                StudioCard {
                    Text("Export Master Audio", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onExport(wavPath, AudioOutputFormat.MP3) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("MP3")
                        }
                        OutlinedButton(
                            onClick = { onExport(wavPath, AudioOutputFormat.WAV) },
                            modifier = Modifier.weight(1f),
                        ) { Text("WAV") }
                        OutlinedButton(
                            onClick = { onExport(wavPath, AudioOutputFormat.M4A) },
                            modifier = Modifier.weight(1f),
                        ) { Text("M4A") }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
