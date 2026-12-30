package com.ahilya.studio

import android.app.Application
import android.content.Context
import com.ahilya.studio.aiengine.AiModelRepository
import com.ahilya.studio.audioeditor.AudioEditorProcessor
import com.ahilya.studio.audioeditor.StudioAudioPlayer
import com.ahilya.studio.database.AhilyaDatabase
import com.ahilya.studio.database.preferences.StudioPreferencesRepository
import com.ahilya.studio.export.AudioExporter
import com.ahilya.studio.script.ScriptIntelligenceEngine
import com.ahilya.studio.storage.ModelDownloadManager
import com.ahilya.studio.storage.StudioStorageManager
import com.ahilya.studio.ttsengine.AndroidSystemTtsFallback
import com.ahilya.studio.ttsengine.ElevenLabsCloudClient
import com.ahilya.studio.ttsengine.LongAudioOrchestrator
import com.ahilya.studio.ttsengine.MediaPipeKokoroTtsEngine
import com.ahilya.studio.ttsengine.PocketHindiOnnxEngine

class StudioContainer(context: Context) {
    private val appContext = context.applicationContext

    val database = AhilyaDatabase.getInstance(appContext)
    val preferencesRepository = StudioPreferencesRepository(appContext)
    val storageManager = StudioStorageManager(appContext)
    val modelDownloadManager = ModelDownloadManager(storageManager)
    val aiModelRepository = AiModelRepository(
        context = appContext,
        modelDao = database.installedModelDao(),
        storageManager = storageManager,
        downloadManager = modelDownloadManager,
    )
    val scriptEngine = ScriptIntelligenceEngine()
    val kokoroTtsEngine = MediaPipeKokoroTtsEngine(storageManager)
    val pocketCloningEngine by lazy { PocketHindiOnnxEngine(storageManager.pocketVoiceCacheDir) }
    val systemTtsFallback = AndroidSystemTtsFallback(appContext, storageManager)
    val elevenLabsClient = ElevenLabsCloudClient(storageManager)
    val longAudioOrchestrator = LongAudioOrchestrator(appContext, database, storageManager)
    val audioPlayer = StudioAudioPlayer(appContext)
    val audioEditorProcessor = AudioEditorProcessor(appContext, storageManager)
    val audioExporter = AudioExporter(appContext, storageManager)
}

class AhilyaApplication : Application() {
    lateinit var container: StudioContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = StudioContainer(this)
    }
}
