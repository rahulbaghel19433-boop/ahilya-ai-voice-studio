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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.Save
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
import androidx.compose.ui.unit.dp
import com.ahilya.studio.core.util.DurationEstimator
import com.ahilya.studio.database.entity.PronunciationRuleEntity
import com.ahilya.studio.ui.components.StatusPill
import com.ahilya.studio.ui.components.StudioCard
import com.ahilya.studio.ui.theme.AhilyaColors
import com.ahilya.studio.viewmodel.StudioUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScriptEditorScreen(
    uiState: StudioUiState,
    pronunciationRules: List<PronunciationRuleEntity>,
    onBack: () -> Unit,
    onScriptChange: (String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onFindReplace: (String, String, Boolean) -> Int,
    onSaveNow: () -> Unit,
    onAddPronunciationRule: (String, String, String) -> Unit,
    onDeletePronunciationRule: (Long) -> Unit,
) {
    var showFindReplace by remember { mutableStateOf(false) }
    var showDictionary by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }

    var findText by remember { mutableStateOf("") }
    var replaceText by remember { mutableStateOf("") }
    var replaceStatus by remember { mutableStateOf<String?>(null) }

    var dictWord by remember { mutableStateOf("") }
    var dictPhonetic by remember { mutableStateOf("") }

    val analysis = uiState.scriptAnalysis

    Scaffold(
        containerColor = AhilyaColors.NavyDeep,
        topBar = {
            TopAppBar(
                title = { Text("Hindi Script Editor") },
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
                    IconButton(onClick = onUndo, enabled = uiState.canUndoScript) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                    }
                    IconButton(onClick = onRedo, enabled = uiState.canRedoScript) {
                        Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo")
                    }
                    IconButton(onClick = { showFindReplace = !showFindReplace }) {
                        Icon(Icons.Rounded.FindReplace, contentDescription = "Find and Replace")
                    }
                    IconButton(onClick = { showDictionary = !showDictionary }) {
                        Icon(Icons.Rounded.Book, contentDescription = "Pronunciation Dictionary")
                    }
                    IconButton(onClick = onSaveNow) {
                        Icon(Icons.Rounded.Save, contentDescription = "Save")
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val words = analysis?.wordCount ?: DurationEstimator.countWords(uiState.scriptText)
                    val chars = analysis?.characterCount ?: uiState.scriptText.length
                    val dur = analysis?.estimatedDurationSeconds ?: 0
                    val paras = analysis?.paragraphCount ?: 0
                    Text(
                        text = "$words words • $chars chars • $paras paragraphs • ~${DurationEstimator.formatDuration(dur)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = AhilyaColors.CyanHighlight,
                    )
                    if (uiState.lastAutoSaveTimeMs != null) {
                        StatusPill("Auto-saved", AhilyaColors.EmeraldReady)
                    }
                }
            }

            if (showFindReplace) {
                item {
                    StudioCard {
                        Text("Find & Replace", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = findText,
                            onValueChange = { findText = it },
                            label = { Text("Find word or phrase") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = replaceText,
                            onValueChange = { replaceText = it },
                            label = { Text("Replace with") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                val c = onFindReplace(findText, replaceText, false)
                                replaceStatus = "Replaced $c occurrence"
                            }) { Text("Replace Next") }
                            OutlinedButton(onClick = {
                                val c = onFindReplace(findText, replaceText, true)
                                replaceStatus = "Replaced $c occurrences"
                            }) { Text("Replace All") }
                        }
                        if (replaceStatus != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(replaceStatus!!, style = MaterialTheme.typography.bodySmall, color = AhilyaColors.EmeraldReady)
                        }
                    }
                }
            }

            if (showDictionary) {
                item {
                    StudioCard {
                        Text("Difficult Word Pronunciation Editor", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = dictWord,
                            onValueChange = { dictWord = it },
                            label = { Text("Original word (e.g., कृत्रिम or Dr.)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = dictPhonetic,
                            onValueChange = { dictPhonetic = it },
                            label = { Text("Spoken form (e.g., क्रित्रिम or डॉक्टर)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = {
                            onAddPronunciationRule(dictWord, dictPhonetic, uiState.selectedLanguage.code)
                            dictWord = ""
                            dictPhonetic = ""
                        }) {
                            Text("Add Pronunciation Rule")
                        }
                        if (pronunciationRules.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            pronunciationRules.forEach { rule ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("${rule.sourceWord} → ${rule.phoneticReplacement}", style = MaterialTheme.typography.bodySmall)
                                    if (!rule.isBuiltIn) {
                                        OutlinedButton(onClick = { onDeletePronunciationRule(rule.id) }) {
                                            Text("Remove")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = uiState.scriptText,
                    onValueChange = onScriptChange,
                    label = { Text("Full Script (Supports 10,000+ words)") },
                    minLines = 12,
                    maxLines = 24,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Script Intelligence Preview", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = { showPreview = !showPreview }) {
                        Text(if (showPreview) "Hide Segments" else "Show Segments (${analysis?.segments?.size ?: 0})")
                    }
                }
            }

            if (showPreview && analysis != null) {
                items(analysis.segments, key = { it.index }) { seg ->
                    StudioCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Paragraph ${seg.paragraphIndex + 1} • Seg ${seg.index + 1}", style = MaterialTheme.typography.labelMedium)
                            StatusPill("${seg.emotion.displayName} (${String.format("%.2fx", seg.effectiveSpeed)})", AhilyaColors.PurplePrimary)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("Normalized: ${seg.normalizedText}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Pitch ${String.format("%+.1f st", seg.effectivePitchSemitones)} • Pause ${seg.postPauseMs}ms",
                            style = MaterialTheme.typography.bodySmall,
                            color = AhilyaColors.CyanHighlight,
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
