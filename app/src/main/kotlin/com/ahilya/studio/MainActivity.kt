package com.ahilya.studio

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.ahilya.studio.core.model.AudioOutputFormat
import com.ahilya.studio.ui.screens.AudioEditorScreen
import com.ahilya.studio.ui.screens.CreateVoiceScreen
import com.ahilya.studio.ui.screens.HomeScreen
import com.ahilya.studio.ui.screens.ProjectsScreen
import com.ahilya.studio.ui.screens.ScriptEditorScreen
import com.ahilya.studio.ui.screens.SettingsScreen
import com.ahilya.studio.ui.screens.VoiceCloningScreen
import com.ahilya.studio.ui.screens.VoiceLibraryScreen
import com.ahilya.studio.ui.theme.AhilyaColors
import com.ahilya.studio.ui.theme.AhilyaTheme
import com.ahilya.studio.viewmodel.StudioViewModel

private sealed class StudioRoute(val route: String, val label: String, val icon: ImageVector) {
    data object Home : StudioRoute("home", "Home", Icons.Rounded.Home)
    data object CreateVoice : StudioRoute("create", "Create Voice", Icons.Rounded.AutoAwesome)
    data object VoiceLibrary : StudioRoute("voices", "Voices", Icons.Rounded.RecordVoiceOver)
    data object Projects : StudioRoute("projects", "Projects", Icons.Rounded.Folder)
    data object Settings : StudioRoute("settings", "Settings", Icons.Rounded.Settings)
}

private const val ROUTE_SCRIPT_EDITOR = "script_editor"
private const val ROUTE_AUDIO_EDITOR = "audio_editor"
private const val ROUTE_VOICE_CLONING = "voice_cloning"

class MainActivity : ComponentActivity() {

    private val viewModel: StudioViewModel by viewModels {
        val app = application as AhilyaApplication
        StudioViewModel.Factory(applicationContext, app.container)
    }

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            AhilyaTheme {
                val navController = rememberNavController()
                val snackbarHostState = remember { SnackbarHostState() }

                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val prefs by viewModel.preferences.collectAsStateWithLifecycle()
                val installedModels by viewModel.installedModels.collectAsStateWithLifecycle()
                val activeModel by viewModel.activeModel.collectAsStateWithLifecycle()
                val projects by viewModel.projects.collectAsStateWithLifecycle()
                val jobs by viewModel.generationJobs.collectAsStateWithLifecycle()
                val pronunciationRules by viewModel.pronunciationRules.collectAsStateWithLifecycle()
                val cloneProfiles by viewModel.voiceCloneProfiles.collectAsStateWithLifecycle()
                val realVoiceRecordings by viewModel.realVoiceRecordings.collectAsStateWithLifecycle()
                val cloudVoices by viewModel.cloudVoices.collectAsStateWithLifecycle()
                val isLoadingCloudVoices by viewModel.isLoadingCloudVoices.collectAsStateWithLifecycle()
                val isCloningCloudVoice by viewModel.isCloningCloudVoice.collectAsStateWithLifecycle()

                LaunchedEffect(Unit) {
                    viewModel.toastEvents.collect { msg ->
                        snackbarHostState.showSnackbar(msg)
                    }
                }

                val bottomTabs = listOf(
                    StudioRoute.Home,
                    StudioRoute.CreateVoice,
                    StudioRoute.VoiceLibrary,
                    StudioRoute.Projects,
                    StudioRoute.Settings,
                )
                val backStack by navController.currentBackStackEntryAsState()
                val currentRoute = backStack?.destination?.route
                val showBottomBar = currentRoute in bottomTabs.map { it.route }

                Scaffold(
                    containerColor = AhilyaColors.NavyDeep,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (showBottomBar) {
                            NavigationBar(
                                containerColor = AhilyaColors.NavySurface,
                            ) {
                                bottomTabs.forEach { tab ->
                                    NavigationBarItem(
                                        selected = currentRoute == tab.route,
                                        onClick = {
                                            navController.navigate(tab.route) {
                                                popUpTo(StudioRoute.Home.route) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                                        label = { Text(tab.label, maxLines = 1) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = AhilyaColors.CyanHighlight,
                                            selectedTextColor = AhilyaColors.CyanHighlight,
                                            indicatorColor = AhilyaColors.PurplePrimary.copy(alpha = 0.25f),
                                            unselectedIconColor = AhilyaColors.TextSecondary,
                                            unselectedTextColor = AhilyaColors.TextSecondary,
                                        ),
                                    )
                                }
                            }
                        }
                    },
                ) { padding ->
                    NavHost(
                        navController = navController,
                        startDestination = StudioRoute.Home.route,
                        modifier = Modifier.padding(padding),
                    ) {
                        composable(StudioRoute.Home.route) {
                            val dlState by viewModel.downloadState.collectAsStateWithLifecycle()
                            HomeScreen(
                                uiState = uiState,
                                downloadState = dlState,
                                installedModels = installedModels,
                                activeModel = activeModel,
                                recentProjects = projects,
                                onCreateNewVoice = {
                                    viewModel.setCreateScreenMode(0)
                                    navController.navigate(StudioRoute.CreateVoice.route)
                                },
                                onRecordOwnVoice = {
                                    viewModel.setCreateScreenMode(1)
                                    navController.navigate(StudioRoute.CreateVoice.route)
                                },
                                onOpenProject = { proj ->
                                    viewModel.setCreateScreenMode(0)
                                    viewModel.openProject(proj)
                                    navController.navigate(StudioRoute.CreateVoice.route)
                                },
                                onDownloadModel = viewModel::downloadModel,
                                onCancelDownload = viewModel::cancelDownload,
                                onActivateModel = viewModel::activateModel,
                                onDeleteModel = viewModel::deleteModel,
                                onClearCache = viewModel::clearCache,
                                onOpenVoiceCloning = {
                                    navController.navigate(ROUTE_VOICE_CLONING)
                                },
                            )
                        }

                        composable(StudioRoute.CreateVoice.route) {
                            CreateVoiceScreen(
                                uiState = uiState,
                                preferences = prefs,
                                playbackStateFlow = viewModel.playbackState,
                                recordingTelemetryFlow = viewModel.recordingTelemetry,
                                downloadStateFlow = viewModel.downloadState,
                                cloudVoices = cloudVoices,
                                isCloningCloudVoice = isCloningCloudVoice,
                                activeModel = activeModel,
                                realVoiceRecordings = realVoiceRecordings,
                                voiceCloneProfiles = cloneProfiles,
                                onTitleChange = viewModel::updateProjectTitle,
                                onScriptChange = { viewModel.updateScriptText(it, pushUndo = true) },
                                onAppendSnippet = viewModel::appendSnippetToScript,
                                onInsertDialogueTemplate = viewModel::insertDialogueCastTemplate,
                                onAssignSpeakerVoice = viewModel::assignSpeakerVoice,
                                onOpenFullScriptEditor = { navController.navigate(ROUTE_SCRIPT_EDITOR) },
                                onSelectLanguage = viewModel::selectLanguage,
                                onSelectVoice = viewModel::selectVoice,
                                onSelectClonedVoice = viewModel::selectClonedVoiceForTts,
                                onSelectCloudVoice = viewModel::selectElevenLabsVoice,
                                onOpenVoiceLibrary = { navController.navigate(StudioRoute.VoiceLibrary.route) },
                                onOpenSettings = { navController.navigate(StudioRoute.Settings.route) },
                                onSelectEmotion = viewModel::selectEmotion,
                                onControlsChange = viewModel::updateVoiceControls,
                                onGenerateVoice = viewModel::generateVoice,
                                onCancelGeneration = viewModel::cancelForegroundGeneration,
                                onStartLiveStream = viewModel::startLiveStreamPreview,
                                onStopLiveStream = viewModel::stopLiveStreamPreview,
                                onDownloadModel = viewModel::downloadModel,
                                onCancelDownload = viewModel::cancelDownload,
                                onModeChange = viewModel::setCreateScreenMode,
                                onStartRecordRealVoice = viewModel::startRecordingRealVoice,
                                onStopRecordRealVoice = viewModel::stopRecordingRealVoice,
                                onToggleEnhanceRealVoice = viewModel::toggleEnhanceRecordedVoice,
                                onSaveRealVoice = viewModel::saveRecordedRealVoice,
                                onDeleteRealVoice = viewModel::deleteRealVoiceRecording,
                                onCloneToElevenLabs = viewModel::cloneRecordedVoiceInElevenLabs,
                                onMatchAiTone = viewModel::applyToneMatchFromPitch,
                                onPlayFile = { path -> viewModel.playFile(path) },
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onSeekMs = viewModel::seekTo,
                                onOpenInAudioEditor = { path ->
                                    viewModel.openInAudioEditor(path)
                                    navController.navigate(ROUTE_AUDIO_EDITOR)
                                },
                                onExportAudio = viewModel::exportAudio,
                                onExportSubtitles = viewModel::exportSubtitles,
                                onShareExported = { path, mime ->
                                    viewModel.buildShareIntent(path, mime)?.let { intent ->
                                        startActivity(android.content.Intent.createChooser(intent, "Share Audio"))
                                    }
                                },
                            )
                        }

                        composable(StudioRoute.VoiceLibrary.route) {
                            VoiceLibraryScreen(
                                selectedVoice = uiState.selectedVoice,
                                previewingVoiceId = uiState.previewingVoiceId,
                                onPreviewVoice = viewModel::previewVoice,
                                onSelectVoice = { voice ->
                                    viewModel.selectVoice(voice)
                                    viewModel.setCreateScreenMode(0)
                                    navController.navigate(StudioRoute.CreateVoice.route)
                                },
                                onOpenVoiceCloning = {
                                    navController.navigate(ROUTE_VOICE_CLONING)
                                },
                            )
                        }

                        composable(StudioRoute.Projects.route) {
                            ProjectsScreen(
                                projects = projects,
                                jobs = jobs,
                                onNewProject = {
                                    viewModel.createNewProject()
                                    navController.navigate(StudioRoute.CreateVoice.route)
                                },
                                onOpenProject = { proj ->
                                    viewModel.openProject(proj)
                                    navController.navigate(StudioRoute.CreateVoice.route)
                                },
                                onDeleteProject = viewModel::deleteProject,
                                onOpenAudioEditor = { path ->
                                    viewModel.openInAudioEditor(path)
                                    navController.navigate(ROUTE_AUDIO_EDITOR)
                                },
                                onExportProjectMp3 = { path ->
                                    viewModel.exportAudio(path, AudioOutputFormat.MP3)
                                },
                                onPauseJob = viewModel::pauseJob,
                                onResumeJob = viewModel::resumeJob,
                                onCancelJob = viewModel::cancelJob,
                            )
                        }

                        composable(StudioRoute.Settings.route) {
                            SettingsScreen(
                                uiState = uiState,
                                preferences = prefs,
                                cloudVoices = cloudVoices,
                                isLoadingCloudVoices = isLoadingCloudVoices,
                                onBackendChange = viewModel::setBackendMode,
                                onAllowSystemFallbackChange = viewModel::setAllowSystemFallback,
                                onAutoEmotionChange = viewModel::setAutoEmotion,
                                onAutoSaveChange = viewModel::setAutoSave,
                                onUseElevenLabsChange = viewModel::setUseElevenLabsCloud,
                                onSaveElevenLabsKey = viewModel::saveElevenLabsApiKey,
                                onSelectElevenLabsModel = viewModel::setElevenLabsModelId,
                                onSelectElevenLabsVoice = viewModel::selectElevenLabsVoice,
                                onRefreshElevenLabsVoices = viewModel::refreshElevenLabsVoices,
                            )
                        }

                        composable(ROUTE_SCRIPT_EDITOR) {
                            ScriptEditorScreen(
                                uiState = uiState,
                                pronunciationRules = pronunciationRules,
                                onBack = { navController.popBackStack() },
                                onScriptChange = { viewModel.updateScriptText(it, pushUndo = true) },
                                onUndo = viewModel::undoScript,
                                onRedo = viewModel::redoScript,
                                onFindReplace = viewModel::findAndReplace,
                                onSaveNow = viewModel::saveProjectNow,
                                onAddPronunciationRule = viewModel::addPronunciationRule,
                                onDeletePronunciationRule = viewModel::deletePronunciationRule,
                            )
                        }

                        composable(ROUTE_AUDIO_EDITOR) {
                            val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
                            AudioEditorScreen(
                                uiState = uiState,
                                playbackState = playbackState,
                                projects = projects,
                                realVoiceRecordings = realVoiceRecordings,
                                onBack = { navController.popBackStack() },
                                onPlayFile = viewModel::playFile,
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onSeekMs = viewModel::seekTo,
                                onTrim = viewModel::editorTrim,
                                onRemoveSilence = viewModel::editorRemoveSilence,
                                onApplyFade = viewModel::editorApplyFade,
                                onAdjustVolume = viewModel::editorAdjustVolume,
                                onApplyMasteringPreset = viewModel::editorApplyMastering,
                                onMergeWith = viewModel::editorMergeWith,
                                onMixBgm = viewModel::editorMixBgm,
                                onUndo = viewModel::editorUndo,
                                onExport = viewModel::exportAudio,
                            )
                        }

                        composable(ROUTE_VOICE_CLONING) {
                            val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
                            VoiceCloningScreen(
                                uiState = uiState,
                                playbackState = playbackState,
                                downloadStateFlow = viewModel.downloadState,
                                savedProfiles = cloneProfiles,
                                onBack = { navController.popBackStack() },
                                onConsentChange = viewModel::setCloneConsent,
                                onStartRecording = viewModel::startRecordingCloneSample,
                                onStopRecording = viewModel::stopRecordingCloneSample,
                                onImportWavUri = viewModel::importCloneWavUri,
                                onPlayFile = { path -> viewModel.playFile(path) },
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onMatchAiTone = { hz ->
                                    viewModel.applyToneMatchFromPitch(hz)
                                    navController.navigate(StudioRoute.CreateVoice.route)
                                },
                                onSaveProfile = viewModel::saveCloneProfile,
                                onDeleteProfile = viewModel::deleteCloneProfile,
                                onDownloadCloningModel = viewModel::downloadPocketCloningModel,
                                onCancelDownload = viewModel::cancelDownload,
                                onUseClonedVoiceForTts = { name, wavPath ->
                                    viewModel.selectClonedVoiceForTts(name, wavPath)
                                    navController.popBackStack()
                                    navController.navigate(StudioRoute.CreateVoice.route)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
