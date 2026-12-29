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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ahilya.studio.core.model.AudioOutputFormat
import com.ahilya.studio.core.util.DurationEstimator
import com.ahilya.studio.database.entity.GenerationJobEntity
import com.ahilya.studio.database.entity.VoiceProjectEntity
import com.ahilya.studio.ui.components.StatusPill
import com.ahilya.studio.ui.components.StudioCard
import com.ahilya.studio.ui.theme.AhilyaColors
import java.io.File

@Composable
fun ProjectsScreen(
    projects: List<VoiceProjectEntity>,
    jobs: List<GenerationJobEntity>,
    onNewProject: () -> Unit,
    onOpenProject: (VoiceProjectEntity) -> Unit,
    onDeleteProject: (VoiceProjectEntity) -> Unit,
    onOpenAudioEditor: (String) -> Unit,
    onExportProjectMp3: (String) -> Unit,
    onPauseJob: (String) -> Unit,
    onResumeJob: (String) -> Unit,
    onCancelJob: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(AhilyaColors.NavyDeep)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("My Projects", style = MaterialTheme.typography.headlineMedium)
                OutlinedButton(onClick = onNewProject) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("New")
                }
            }
        }

        if (jobs.isNotEmpty()) {
            item {
                Text("Long-Audio Background Jobs (WorkManager)", style = MaterialTheme.typography.titleMedium)
            }
            items(jobs, key = { it.jobId }) { job ->
                val progress = if (job.totalSegments > 0) {
                    job.completedSegments.toFloat() / job.totalSegments.toFloat()
                } else 0f
                val statusColor = when (job.status) {
                    "COMPLETED" -> AhilyaColors.EmeraldReady
                    "RUNNING", "QUEUED" -> AhilyaColors.CyanHighlight
                    "PAUSED" -> AhilyaColors.AmberWarn
                    else -> AhilyaColors.RoseDanger
                }
                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Job • ${job.completedSegments}/${job.totalSegments} segments",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        StatusPill(job.status, statusColor)
                    }
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = statusColor,
                    )
                    if (job.currentSegmentText.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(job.currentSegmentText.take(90), style = MaterialTheme.typography.bodySmall)
                    }
                    if (!job.errorMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(job.errorMessage!!, style = MaterialTheme.typography.bodySmall, color = AhilyaColors.RoseDanger)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (job.status == "RUNNING" || job.status == "QUEUED") {
                            OutlinedButton(onClick = { onPauseJob(job.jobId) }) {
                                Icon(Icons.Rounded.Pause, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Pause")
                            }
                        }
                        if (job.status == "PAUSED" || job.status == "FAILED") {
                            OutlinedButton(onClick = { onResumeJob(job.jobId) }) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Resume")
                            }
                        }
                        if (job.status != "COMPLETED" && job.status != "CANCELLED") {
                            OutlinedButton(onClick = { onCancelJob(job.jobId) }) {
                                Icon(Icons.Rounded.Cancel, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Cancel")
                            }
                        }
                        if (job.status == "COMPLETED" && !job.finalWavPath.isNullOrBlank()) {
                            OutlinedButton(onClick = { onOpenAudioEditor(job.finalWavPath!!) }) {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Edit Audio")
                            }
                        }
                    }
                }
            }
        }

        item {
            Text("Saved Voiceover Projects", style = MaterialTheme.typography.titleMedium)
        }

        if (projects.isEmpty()) {
            item {
                StudioCard {
                    Text("No saved projects yet.", style = MaterialTheme.typography.bodySmall)
                }
            }
        } else {
            items(projects, key = { it.id }) { proj ->
                val hasWav = !proj.outputWavPath.isNullOrBlank() && File(proj.outputWavPath!!).exists()
                StudioCard(onClick = { onOpenProject(proj) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(proj.title, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "${proj.wordCount} words • ${proj.emotionName} • ${DurationEstimator.formatMillis(proj.durationMillis)}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        IconButton(onClick = { onDeleteProject(proj) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = AhilyaColors.RoseDanger)
                        }
                    }
                    if (hasWav) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onOpenAudioEditor(proj.outputWavPath!!) }) {
                                Text("Audio Studio")
                            }
                            OutlinedButton(onClick = { onExportProjectMp3(proj.outputWavPath!!) }) {
                                Text("Export ${AudioOutputFormat.MP3.extension.uppercase()}")
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}
