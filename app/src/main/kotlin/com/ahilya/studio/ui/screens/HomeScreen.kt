package com.ahilya.studio.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.OfflineBolt
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ahilya.studio.aiengine.KokoroModelCatalog
import com.ahilya.studio.aiengine.PocketHindiCloningCatalog
import com.ahilya.studio.core.model.KokoroModelVariant
import com.ahilya.studio.core.util.DurationEstimator
import com.ahilya.studio.database.entity.InstalledModelEntity
import com.ahilya.studio.database.entity.VoiceProjectEntity
import com.ahilya.studio.storage.ModelDownloadState
import com.ahilya.studio.storage.StudioStorageManager
import com.ahilya.studio.ui.components.GradientActionButton
import com.ahilya.studio.ui.components.StatusPill
import com.ahilya.studio.ui.components.StudioCard
import com.ahilya.studio.ui.theme.AhilyaColors
import com.ahilya.studio.viewmodel.StudioUiState

@Composable
fun HomeScreen(
    uiState: StudioUiState,
    downloadState: ModelDownloadState,
    installedModels: List<InstalledModelEntity>,
    activeModel: InstalledModelEntity?,
    recentProjects: List<VoiceProjectEntity>,
    onCreateNewVoice: () -> Unit,
    onRecordOwnVoice: () -> Unit,
    onOpenProject: (VoiceProjectEntity) -> Unit,
    onDownloadModel: (KokoroModelVariant) -> Unit,
    onCancelDownload: () -> Unit,
    onActivateModel: (String) -> Unit,
    onDeleteModel: (String) -> Unit,
    onClearCache: () -> Unit,
    onOpenVoiceCloning: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(AhilyaColors.NavyDeep)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(AhilyaColors.SubtleSurfaceGradient)
                    .padding(18.dp),
            ) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "AHILYA AI VOICE STUDIO",
                                style = MaterialTheme.typography.headlineMedium,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Your Story, Your Voice, Your Emotion.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AhilyaColors.CyanHighlight,
                            )
                        }
                        StatusPill(
                            text = if (activeModel != null) "OFFLINE AI READY" else "SETUP MODEL",
                            color = if (activeModel != null) AhilyaColors.EmeraldReady else AhilyaColors.AmberWarn,
                        )
                    }

                    Spacer(Modifier.height(16.dp))
                    GradientActionButton(
                        text = "Create AI Voiceover",
                        onClick = onCreateNewVoice,
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = Color.White,
                            )
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onRecordOwnVoice,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AhilyaColors.CyanHighlight),
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Record My Real Voice (माइक से रिकॉर्ड करें)")
                    }
                }
            }
        }

        // Offline Engine Status & Hardware Info
        item {
            val hw = uiState.hardwareCapability
            StudioCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.OfflineBolt,
                        contentDescription = null,
                        tint = AhilyaColors.CyanHighlight,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("On-Device Engine Status", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (activeModel != null) {
                        "Active Model: ${activeModel.fileName} (${StudioStorageManager.formatBytes(activeModel.fileSizeBytes)})\n100% Offline • Zero API credits or subscription."
                    } else {
                        "No Kokoro-82M bundle downloaded yet. Download the 295 MB model below for ElevenLabs-style offline neural speech, or use Android System TTS fallback."
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
                if (hw != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill(
                            text = if (hw.gpuRecommended) "GPU OpenCL Ready" else "CPU XNNPACK",
                            color = if (hw.gpuRecommended) AhilyaColors.EmeraldReady else AhilyaColors.CyanHighlight,
                        )
                        StatusPill(
                            text = "RAM ${hw.availableRamMb}/${hw.totalRamMb} MB",
                            color = AhilyaColors.PurplePrimary,
                        )
                    }
                }
            }
        }

        // Available Offline AI Models
        item {
            Text("Available Offline AI Models", style = MaterialTheme.typography.titleLarge)
        }

        item(key = PocketHindiCloningCatalog.BUNDLE_ID) {
            val pocketVariant = PocketHindiCloningCatalog.asModelVariant
            val dl = downloadState
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(pocketVariant.displayName, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(pocketVariant.description, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.width(8.dp))
                    StatusPill("FREE CLONE", AhilyaColors.EmeraldReady)
                }
                Spacer(Modifier.height(10.dp))
                if (dl is ModelDownloadState.Downloading && dl.variantId == pocketVariant.id) {
                    LinearProgressIndicator(
                        progress = { dl.progress },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp)),
                        color = AhilyaColors.CyanHighlight,
                        trackColor = AhilyaColors.NavySurface,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${StudioStorageManager.formatBytes(dl.bytesDownloaded)} / ${StudioStorageManager.formatBytes(dl.totalBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        OutlinedButton(onClick = onCancelDownload) { Text("Cancel") }
                    }
                } else if (dl is ModelDownloadState.Verifying && dl.variantId == pocketVariant.id) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text("Verifying Pocket TTS Hindi ONNX files...", style = MaterialTheme.typography.bodySmall)
                } else if (uiState.pocketCloningReady) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        StatusPill("Cloning Ready • 100% Offline", AhilyaColors.EmeraldReady)
                        IconButton(onClick = { onDeleteModel(pocketVariant.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete cloning bundle", tint = AhilyaColors.RoseDanger)
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = { onDownloadModel(pocketVariant) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AhilyaColors.EmeraldReady),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Download Free Voice Cloning (106 MB)")
                    }
                }
            }
        }

        items(KokoroModelCatalog.allVariants, key = { it.id }) { variant ->
            val installed = installedModels.firstOrNull { it.variantId == variant.id }
            val isActive = installed?.isActive == true
            val dl = downloadState

            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(variant.displayName, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(variant.description, style = MaterialTheme.typography.bodySmall)
                    }
                    if (variant.recommendedForGpu) {
                        Spacer(Modifier.width(8.dp))
                        StatusPill("GPU", AhilyaColors.CyanHighlight)
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (dl is ModelDownloadState.Downloading && dl.variantId == variant.id) {
                    LinearProgressIndicator(
                        progress = { dl.progress },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp)),
                        color = AhilyaColors.CyanHighlight,
                        trackColor = AhilyaColors.NavySurface,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${StudioStorageManager.formatBytes(dl.bytesDownloaded)} / ${StudioStorageManager.formatBytes(dl.totalBytes)} (${StudioStorageManager.formatBytes(dl.speedBytesPerSec)}/s)",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        OutlinedButton(onClick = onCancelDownload) {
                            Text("Cancel")
                        }
                    }
                } else if (dl is ModelDownloadState.Verifying && dl.variantId == variant.id) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(4.dp))
                    Text("Verifying SHA-256 checksum...", style = MaterialTheme.typography.bodySmall)
                } else if (installed != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        StatusPill(
                            text = if (isActive) "Active • Ready Offline" else "Downloaded",
                            color = if (isActive) AhilyaColors.EmeraldReady else AhilyaColors.TextSecondary,
                        )
                        Row {
                            if (!isActive) {
                                OutlinedButton(onClick = { onActivateModel(variant.id) }) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Activate")
                                }
                            }
                            IconButton(onClick = { onDeleteModel(variant.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete model", tint = AhilyaColors.RoseDanger)
                            }
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = { onDownloadModel(variant) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AhilyaColors.CyanHighlight),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Download Model (295 MB)")
                    }
                }
            }
        }

        // Storage Summary Card
        item {
            val storage = uiState.storageSummary
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Memory, contentDescription = null, tint = AhilyaColors.PurplePrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Storage Information", style = MaterialTheme.typography.titleMedium)
                    }
                    OutlinedButton(onClick = onClearCache) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Clear Cache")
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (storage != null) {
                    Text(
                        text = "Models: ${StudioStorageManager.formatBytes(storage.modelsBytes)} • Projects: ${StudioStorageManager.formatBytes(storage.projectsBytes)} • Exports: ${StudioStorageManager.formatBytes(storage.exportsBytes)}\nDevice Free Space: ${StudioStorageManager.formatBytes(storage.availableDeviceBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        // Voice Cloning Lab Shortcut
        item {
            StudioCard(onClick = onOpenVoiceCloning) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = AhilyaColors.CyanHighlight)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Voice Cloning Readiness Lab", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Record & quality-test your own voice sample with consent",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    StatusPill("BETA", AhilyaColors.PurplePrimary)
                }
            }
        }

        // Recent Projects
        item {
            Text("Recent Projects", style = MaterialTheme.typography.titleLarge)
        }

        if (recentProjects.isEmpty()) {
            item {
                StudioCard {
                    Text(
                        "No saved projects yet. Tap 'Create New Voice' to generate your first Hindi AI voiceover.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        } else {
            items(recentProjects.take(5), key = { it.id }) { proj ->
                StudioCard(onClick = { onOpenProject(proj) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(proj.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "${proj.wordCount} words • ${proj.emotionName} • ${DurationEstimator.formatMillis(proj.durationMillis)}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        StatusPill(proj.languageCode.uppercase(), AhilyaColors.BlueAccent)
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}
