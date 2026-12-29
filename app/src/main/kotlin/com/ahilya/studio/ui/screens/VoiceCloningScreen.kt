package com.ahilya.studio.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.ahilya.studio.audioeditor.PlaybackState
import com.ahilya.studio.database.entity.VoiceCloneProfileEntity
import com.ahilya.studio.ui.components.GradientActionButton
import com.ahilya.studio.ui.components.StatusPill
import com.ahilya.studio.ui.components.StudioCard
import com.ahilya.studio.ui.theme.AhilyaColors
import com.ahilya.studio.viewmodel.StudioUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceCloningScreen(
    uiState: StudioUiState,
    playbackState: PlaybackState,
    savedProfiles: List<VoiceCloneProfileEntity>,
    onBack: () -> Unit,
    onConsentChange: (Boolean) -> Unit,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onImportWavUri: (Uri) -> Unit,
    onPlayFile: (String) -> Unit,
    onTogglePlayPause: () -> Unit,
    onMatchAiTone: (Float) -> Unit,
    onSaveProfile: (String) -> Unit,
    onDeleteProfile: (VoiceCloneProfileEntity) -> Unit,
) {
    val context = LocalContext.current
    var profileName by remember { mutableStateOf("My Studio Voice") }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onStartRecording()
    }

    val wavPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportWavUri(uri)
    }

    Scaffold(
        containerColor = AhilyaColors.NavyDeep,
        topBar = {
            TopAppBar(
                title = { Text("Voice Cloning & Tone Match Lab") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AhilyaColors.NavySurface,
                    titleContentColor = AhilyaColors.TextPrimary,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = AhilyaColors.TextPrimary)
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Spacer(Modifier.height(6.dp))
                StudioCard {
                    StatusPill("HONEST MODEL DISCLOSURE", AhilyaColors.AmberWarn)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Kokoro-82M (.litertlm) uses fixed pre-trained style embeddings and does NOT support zero-shot neural voice cloning yet. However, you can record/play your real voice anytime, match AI pitch/register to your F0 pitch, or store a consented WAV sample locally for future cloning-capable offline engines.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            item {
                StudioCard {
                    Text("1. Record or Upload WAV Sample (24 kHz PCM)", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (uiState.isRecordingCloneSample) {
                                    onStopRecording()
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO,
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) onStartRecording()
                                    else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = if (uiState.isRecordingCloneSample) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = null,
                                tint = if (uiState.isRecordingCloneSample) AhilyaColors.RoseDanger else AhilyaColors.CyanHighlight,
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (uiState.isRecordingCloneSample) "Stop Rec" else "Record Mic")
                        }

                        OutlinedButton(
                            onClick = { wavPickerLauncher.launch(arrayOf("audio/wav", "audio/x-wav", "audio/*")) },
                            enabled = !uiState.isRecordingCloneSample,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Upload WAV")
                        }
                    }

                    val samplePath = uiState.recordedSamplePath
                    val report = uiState.cloneQualityReport
                    if (report != null && samplePath != null) {
                        Spacer(Modifier.height(12.dp))
                        StatusPill(
                            text = if (report.passedMinimumQuality) "QUALITY PASSED" else "NEEDS BETTER SAMPLE",
                            color = if (report.passedMinimumQuality) AhilyaColors.EmeraldReady else AhilyaColors.AmberWarn,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(report.summaryMessage, style = MaterialTheme.typography.bodySmall)
                        val pitchLabel = if (uiState.cloneSamplePitchHz > 0f) {
                            " • Est. Pitch: ${String.format("%.0f Hz", uiState.cloneSamplePitchHz)}"
                        } else ""
                        Text(
                            text = "Duration: ${String.format("%.1fs", report.durationSeconds)} • SNR: ${String.format("%.1f dB", report.estimatedSnrDb)} • RMS: ${String.format("%.1f dBFS", report.rmsDbfs)}$pitchLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = AhilyaColors.CyanHighlight,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val isPlayingThis = playbackState.loadedFilePath == samplePath && playbackState.isPlaying
                            OutlinedButton(
                                onClick = {
                                    if (playbackState.loadedFilePath == samplePath) onTogglePlayPause()
                                    else onPlayFile(samplePath)
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(if (isPlayingThis) "Pause" else "Play Sample")
                            }
                            if (uiState.cloneSamplePitchHz > 0f) {
                                OutlinedButton(
                                    onClick = { onMatchAiTone(uiState.cloneSamplePitchHz) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Match AI Pitch")
                                }
                            }
                        }
                    }
                }
            }

            item {
                StudioCard {
                    Text("2. Explicit Consent Verification & Save", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = uiState.cloneConsentConfirmed,
                            onCheckedChange = onConsentChange,
                        )
                        Text(
                            text = "I confirm this voice sample is my own voice or I hold explicit permission from the speaker. I will not impersonate anyone without consent.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = profileName,
                        onValueChange = { profileName = it },
                        label = { Text("Voice Profile Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    GradientActionButton(
                        text = "Save Consented Voice Profile",
                        onClick = { onSaveProfile(profileName) },
                        enabled = uiState.cloneConsentConfirmed && uiState.recordedSamplePath != null,
                    )
                }
            }

            item {
                Text("Saved Local Voice Profiles", style = MaterialTheme.typography.titleMedium)
            }

            items(savedProfiles, key = { it.id }) { profile ->
                val isPlayingProfile = playbackState.loadedFilePath == profile.sampleFilePath && playbackState.isPlaying
                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(profile.profileName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${String.format("%.1fs", profile.durationSeconds)} • SNR ${String.format("%.1f dB", profile.snrDb)} • RMS ${String.format("%.1f dBFS", profile.rmsDbfs)}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                profile.engineCapabilityStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = AhilyaColors.AmberWarn,
                            )
                        }
                        IconButton(onClick = {
                            if (playbackState.loadedFilePath == profile.sampleFilePath) onTogglePlayPause()
                            else onPlayFile(profile.sampleFilePath)
                        }) {
                            Icon(
                                imageVector = if (isPlayingProfile) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = "Play profile sample",
                                tint = AhilyaColors.CyanHighlight,
                            )
                        }
                        IconButton(onClick = { onDeleteProfile(profile) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete profile", tint = AhilyaColors.RoseDanger)
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
