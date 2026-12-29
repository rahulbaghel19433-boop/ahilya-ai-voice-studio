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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ahilya.studio.core.model.StudioLanguage
import com.ahilya.studio.core.model.VoiceGender
import com.ahilya.studio.core.model.VoiceProfile
import com.ahilya.studio.ui.components.StatusPill
import com.ahilya.studio.ui.components.StudioCard
import com.ahilya.studio.ui.theme.AhilyaColors
import com.ahilya.studio.voicelibrary.VoiceCatalog

@Composable
fun VoiceLibraryScreen(
    selectedVoice: VoiceProfile,
    previewingVoiceId: String?,
    onPreviewVoice: (VoiceProfile) -> Unit,
    onSelectVoice: (VoiceProfile) -> Unit,
    onOpenVoiceCloning: () -> Unit,
) {
    var genderFilter by remember { mutableStateOf<VoiceGender?>(null) }
    var langFilter by remember { mutableStateOf<StudioLanguage?>(StudioLanguage.HINDI) }

    val filteredVoices = remember(genderFilter, langFilter) {
        VoiceCatalog.studioVoices.filter { voice ->
            val genderOk = genderFilter == null || voice.gender == genderFilter
            val langOk = langFilter == null || voice.language == langFilter
            genderOk && langOk
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(AhilyaColors.NavyDeep)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Spacer(Modifier.height(10.dp))
            Text("Voice Library", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "Only genuine Kokoro-82M voices (4 native Hindi weights + 8 US/UK English weights + transparent DSP studio personas).",
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = genderFilter == null,
                    onClick = { genderFilter = null },
                    label = { Text("All Genders") },
                )
                FilterChip(
                    selected = genderFilter == VoiceGender.FEMALE,
                    onClick = { genderFilter = VoiceGender.FEMALE },
                    label = { Text("Female") },
                )
                FilterChip(
                    selected = genderFilter == VoiceGender.MALE,
                    onClick = { genderFilter = VoiceGender.MALE },
                    label = { Text("Male") },
                )
                FilterChip(
                    selected = langFilter == StudioLanguage.HINDI,
                    onClick = { langFilter = if (langFilter == StudioLanguage.HINDI) null else StudioLanguage.HINDI },
                    label = { Text("Hindi") },
                )
                FilterChip(
                    selected = langFilter == StudioLanguage.ENGLISH,
                    onClick = { langFilter = if (langFilter == StudioLanguage.ENGLISH) null else StudioLanguage.ENGLISH },
                    label = { Text("English") },
                )
            }
        }

        item {
            StudioCard(onClick = onOpenVoiceCloning) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Mic, contentDescription = null, tint = AhilyaColors.CyanHighlight)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Custom Voice Cloning Architecture", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Record & analyze your own voice sample with consent",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    StatusPill("OPEN LAB", AhilyaColors.PurplePrimary)
                }
            }
        }

        items(filteredVoices, key = { it.id }) { voice ->
            val isSelected = voice.id == selectedVoice.id
            val isPreviewing = voice.id == previewingVoiceId

            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(voice.displayName, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "${voice.studioCategory} • ${voice.language.displayName} (${voice.bcp47Locale})",
                            style = MaterialTheme.typography.bodySmall,
                            color = AhilyaColors.CyanHighlight,
                        )
                    }
                    StatusPill(
                        text = if (voice.isDerivedDspPreset) "DSP Preset" else "Native Weight",
                        color = if (voice.isDerivedDspPreset) AhilyaColors.PurplePrimary else AhilyaColors.EmeraldReady,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(voice.styleDescription, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { onPreviewVoice(voice) },
                        enabled = previewingVoiceId == null,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (isPreviewing) {
                            CircularProgressIndicator(modifier = Modifier.height(16.dp).width(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (isPreviewing) "Generating..." else "Preview")
                    }

                    Button(
                        onClick = { onSelectVoice(voice) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSelected) AhilyaColors.EmeraldReady else AhilyaColors.PurplePrimary,
                        ),
                    ) {
                        if (isSelected) {
                            Icon(Icons.Rounded.Check, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(if (isSelected) "Selected" else "Select Voice")
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}
