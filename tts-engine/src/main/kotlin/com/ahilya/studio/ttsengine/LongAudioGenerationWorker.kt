package com.ahilya.studio.ttsengine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ahilya.studio.aiengine.AiModelRepository
import com.ahilya.studio.audioprocessing.StreamingWavWriter
import com.ahilya.studio.audioprocessing.WavCodec
import com.ahilya.studio.core.model.GenerationJobStatus
import com.ahilya.studio.core.model.ScriptSegmentPlan
import com.ahilya.studio.core.model.VoiceControlSettings
import com.ahilya.studio.core.model.VoiceProfile
import com.ahilya.studio.core.model.WordAlignmentMark
import com.ahilya.studio.database.AhilyaDatabase
import com.ahilya.studio.database.entity.GenerationJobEntity
import com.ahilya.studio.database.preferences.StudioPreferencesRepository
import com.ahilya.studio.script.SubtitleFormatter
import com.ahilya.studio.storage.ModelDownloadManager
import com.ahilya.studio.storage.StudioStorageManager
import com.ahilya.studio.voicelibrary.VoiceCatalog
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * WorkManager Foreground Worker for long-form (20–60+ minute) offline voice generation.
 *
 * Supports:
 * - Multi-character dialogue cast switching per segment (< 1 ms in Kokoro-82M)
 * - Word-level timestamp collection across the full audio timeline -> `.srt` subtitles
 * - Segment-by-segment Room checkpointing for Pause/Resume/Crash recovery
 * - Constant-memory streaming WAV concatenation
 */
class LongAudioGenerationWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val jobId = inputData.getString(KEY_JOB_ID) ?: return Result.failure()
        val db = AhilyaDatabase.getInstance(applicationContext)
        val jobDao = db.generationJobDao()
        val projectDao = db.voiceProjectDao()
        val prefsRepo = StudioPreferencesRepository(applicationContext)
        val storage = StudioStorageManager(applicationContext)
        val modelRepo = AiModelRepository(
            context = applicationContext,
            modelDao = db.installedModelDao(),
            storageManager = storage,
            downloadManager = ModelDownloadManager(storage),
        )

        val job = jobDao.getById(jobId) ?: return Result.failure()
        val project = projectDao.getById(job.projectId) ?: return Result.failure()

        setForeground(createForegroundInfo(jobId, 0, job.totalSegments, "Initializing voice engine..."))

        val json = Json { ignoreUnknownKeys = true }
        val segments = runCatching {
            json.decodeFromString<List<ScriptSegmentPlan>>(job.segmentPlanJson)
        }.getOrNull() ?: return Result.failure()

        val segmentPaths = runCatching {
            json.decodeFromString<MutableList<String>>(job.segmentWavPathsJson)
        }.getOrDefault(mutableListOf())

        val controls = runCatching {
            json.decodeFromString<VoiceControlSettings>(project.voiceSettingsJson)
        }.getOrDefault(VoiceControlSettings())

        val defaultVoice: VoiceProfile = VoiceCatalog.findById(project.voiceProfileId)
        val prefs = prefsRepo.preferencesFlow.first()

        val activeModel = modelRepo.getActiveReadyModel()
        val useCloud = prefs.useElevenLabsCloud && prefs.elevenLabsApiKey.isNotBlank() && prefs.selectedElevenLabsVoiceId.isNotBlank()
        val cloudClient = if (useCloud) ElevenLabsCloudClient(storage) else null

        val engine: OfflineTtsEngine? = if (useCloud) {
            null
        } else if (activeModel != null) {
            MediaPipeKokoroTtsEngine(storage)
        } else if (prefs.allowSystemTtsFallback) {
            AndroidSystemTtsFallback(applicationContext, storage)
        } else {
            jobDao.upsert(
                job.copy(
                    status = GenerationJobStatus.FAILED.name,
                    errorMessage = "No Kokoro-82M model downloaded and system fallback is disabled.",
                    updatedAtEpochMs = System.currentTimeMillis(),
                )
            )
            return Result.failure()
        }

        try {
            if (engine != null) {
                val initResult = engine.ensureInitialized(
                    modelPath = activeModel?.localFilePath,
                    preferredBackend = prefs.preferredBackend,
                    defaultVoiceId = defaultVoice.kokoroVoiceId,
                )
                if (initResult.isFailure) {
                    val err = initResult.exceptionOrNull()?.message ?: "Engine initialization failed."
                    jobDao.upsert(
                        job.copy(
                            status = GenerationJobStatus.FAILED.name,
                            errorMessage = err,
                            updatedAtEpochMs = System.currentTimeMillis(),
                        )
                    )
                    return Result.failure()
                }
            }

            jobDao.updateStatus(jobId, GenerationJobStatus.RUNNING.name, System.currentTimeMillis())

            val segmentsDir = storage.getJobSegmentsDir(jobId)
            val timestampsFile = File(storage.getProjectDir(project.id), "timestamps_${project.id}.json")
            val allWords = if (timestampsFile.exists()) {
                runCatching {
                    json.decodeFromString<MutableList<WordAlignmentMark>>(timestampsFile.readText())
                }.getOrDefault(mutableListOf())
            } else mutableListOf()

            var timelineSec = segmentPaths.sumOf { p ->
                runCatching { WavCodec.inspectWav(File(p)).durationMillis }.getOrDefault(0L)
            } / 1000f

            val startIdx = segmentPaths.size

            for (i in startIdx until segments.size) {
                if (isStopped) {
                    engine?.cancelActiveSynthesis()
                    val latestStatus = jobDao.getById(jobId)?.status
                    if (latestStatus != GenerationJobStatus.PAUSED.name &&
                        latestStatus != GenerationJobStatus.CANCELLED.name
                    ) {
                        jobDao.updateStatus(jobId, GenerationJobStatus.PAUSED.name, System.currentTimeMillis())
                    }
                    return Result.success()
                }

                val currentEntity = jobDao.getById(jobId)
                if (currentEntity?.status == GenerationJobStatus.PAUSED.name ||
                    currentEntity?.status == GenerationJobStatus.CANCELLED.name
                ) {
                    return Result.success()
                }

                val seg = segments[i]
                val segVoice = seg.assignedVoiceProfileId?.let { VoiceCatalog.findById(it) } ?: defaultVoice
                val speakerLabel = seg.speakerTag?.let { "[$it] " }.orEmpty()

                setForeground(
                    createForegroundInfo(
                        jobId = jobId,
                        completed = i,
                        total = segments.size,
                        subtitle = "Segment ${i + 1}/${segments.size}: $speakerLabel${seg.rawText.take(36)}...",
                    )
                )

                val synthRes = if (useCloud && cloudClient != null) {
                    cloudClient.synthesizeSegment(
                        apiKey = prefs.elevenLabsApiKey,
                        voiceId = prefs.selectedElevenLabsVoiceId,
                        modelId = prefs.elevenLabsModelId,
                        segment = seg,
                        controls = controls,
                    )
                } else {
                    engine!!.synthesizeSegment(seg, segVoice, controls)
                }
                if (synthRes.isFailure) {
                    val err = synthRes.exceptionOrNull()?.message ?: "Segment $i synthesis failed"
                    jobDao.upsert(
                        job.copy(
                            status = GenerationJobStatus.FAILED.name,
                            completedSegments = segmentPaths.size,
                            segmentWavPathsJson = json.encodeToString(segmentPaths),
                            errorMessage = err,
                            updatedAtEpochMs = System.currentTimeMillis(),
                        )
                    )
                    return Result.failure()
                }

                val audio = synthRes.getOrThrow()
                val segFile = File(segmentsDir, String.format("seg_%05d.wav", i))
                StreamingWavWriter(segFile, audio.sampleRateHz).use { writer ->
                    writer.writeFloatSamples(audio.samples)
                    writer.writeSilenceMs(seg.postPauseMs)
                }

                audio.wordTimestamps.forEach { wt ->
                    allWords.add(
                        wt.copy(
                            startSec = wt.startSec + timelineSec,
                            endSec = wt.endSec + timelineSec,
                        )
                    )
                }
                val segDurSec = (audio.samples.size.toFloat() / audio.sampleRateHz.toFloat()) + (seg.postPauseMs / 1000f)
                timelineSec += segDurSec
                timestampsFile.writeText(json.encodeToString(allWords))

                segmentPaths.add(segFile.absolutePath)
                jobDao.upsert(
                    job.copy(
                        status = GenerationJobStatus.RUNNING.name,
                        completedSegments = segmentPaths.size,
                        currentSegmentText = "$speakerLabel${seg.rawText}",
                        segmentWavPathsJson = json.encodeToString(segmentPaths),
                        updatedAtEpochMs = System.currentTimeMillis(),
                    )
                )
            }

            setForeground(
                createForegroundInfo(
                    jobId = jobId,
                    completed = segments.size,
                    total = segments.size,
                    subtitle = "Merging ${segmentPaths.size} audio segments...",
                )
            )

            val projectDir = storage.getProjectDir(project.id)
            val finalWav = File(projectDir, "master_${project.id}.wav")
            val files = segmentPaths.map { File(it) }
            WavCodec.concatenateWavFiles(
                segmentFiles = files,
                outputWav = finalWav,
                targetSampleRateHz = WavCodec.STUDIO_SAMPLE_RATE,
                crossfadeMs = 16,
            )

            if (allWords.isNotEmpty()) {
                File(projectDir, "subtitles_${project.id}.srt").writeText(SubtitleFormatter.toSrt(allWords))
            }

            val meta = WavCodec.inspectWav(finalWav)
            val now = System.currentTimeMillis()
            projectDao.update(
                project.copy(
                    outputWavPath = finalWav.absolutePath,
                    durationMillis = meta.durationMillis,
                    updatedAtEpochMs = now,
                )
            )
            jobDao.upsert(
                job.copy(
                    status = GenerationJobStatus.COMPLETED.name,
                    completedSegments = segmentPaths.size,
                    currentSegmentText = "Completed",
                    segmentWavPathsJson = json.encodeToString(segmentPaths),
                    finalWavPath = finalWav.absolutePath,
                    updatedAtEpochMs = now,
                )
            )

            return Result.success(
                Data.Builder()
                    .putString(KEY_FINAL_WAV_PATH, finalWav.absolutePath)
                    .build()
            )
        } catch (t: Throwable) {
            jobDao.upsert(
                job.copy(
                    status = GenerationJobStatus.FAILED.name,
                    completedSegments = segmentPaths.size,
                    segmentWavPathsJson = json.encodeToString(segmentPaths),
                    errorMessage = t.message ?: "Unexpected synthesis error",
                    updatedAtEpochMs = System.currentTimeMillis(),
                )
            )
            return Result.failure()
        } finally {
            engine?.release()
        }
    }

    private fun createForegroundInfo(
        jobId: String,
        completed: Int,
        total: Int,
        subtitle: String,
    ): ForegroundInfo {
        ensureNotificationChannel()
        val notification: Notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setContentTitle("Ahilya AI Voice Studio • Generating Audio")
            .setContentText(subtitle)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(total.coerceAtLeast(1), completed.coerceIn(0, total.coerceAtLeast(1)), total <= 0)
            .build()

        val notifId = jobId.hashCode() and 0x7FFFFFFF
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notifId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notifId, notification)
        }
    }

    private fun ensureNotificationChannel() {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Voice Generation",
                NotificationManager.IMPORTANCE_LOW,
            )
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val KEY_JOB_ID = "job_id"
        const val KEY_FINAL_WAV_PATH = "final_wav_path"
        private const val CHANNEL_ID = "ahilya_voice_generation"
    }
}

class LongAudioOrchestrator(
    private val context: Context,
    private val database: AhilyaDatabase,
    private val storageManager: StudioStorageManager,
) {
    private val workManager = WorkManager.getInstance(context.applicationContext)
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun enqueueLongGeneration(
        projectId: Long,
        segments: List<ScriptSegmentPlan>,
    ): String {
        val jobId = "job_${projectId}_${UUID.randomUUID().toString().take(8)}"
        val now = System.currentTimeMillis()
        val request = OneTimeWorkRequestBuilder<LongAudioGenerationWorker>()
            .setInputData(Data.Builder().putString(LongAudioGenerationWorker.KEY_JOB_ID, jobId).build())
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()

        database.generationJobDao().upsert(
            GenerationJobEntity(
                jobId = jobId,
                projectId = projectId,
                workRequestId = request.id.toString(),
                status = GenerationJobStatus.QUEUED.name,
                totalSegments = segments.size,
                completedSegments = 0,
                currentSegmentText = segments.firstOrNull()?.rawText.orEmpty(),
                segmentPlanJson = json.encodeToString(segments),
                segmentWavPathsJson = "[]",
                updatedAtEpochMs = now,
            )
        )

        workManager.enqueueUniqueWork(
            "ahilya_gen_$jobId",
            ExistingWorkPolicy.REPLACE,
            request,
        )
        return jobId
    }

    suspend fun pauseJob(jobId: String) {
        val job = database.generationJobDao().getById(jobId) ?: return
        database.generationJobDao().updateStatus(
            jobId = jobId,
            status = GenerationJobStatus.PAUSED.name,
            updatedAtMs = System.currentTimeMillis(),
        )
        job.workRequestId?.let { runCatching { workManager.cancelWorkById(UUID.fromString(it)) } }
    }

    suspend fun resumeJob(jobId: String) {
        val job = database.generationJobDao().getById(jobId) ?: return
        val request = OneTimeWorkRequestBuilder<LongAudioGenerationWorker>()
            .setInputData(Data.Builder().putString(LongAudioGenerationWorker.KEY_JOB_ID, jobId).build())
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()

        database.generationJobDao().upsert(
            job.copy(
                workRequestId = request.id.toString(),
                status = GenerationJobStatus.QUEUED.name,
                errorMessage = null,
                updatedAtEpochMs = System.currentTimeMillis(),
            )
        )
        workManager.enqueueUniqueWork(
            "ahilya_gen_$jobId",
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    suspend fun cancelJob(jobId: String) {
        val job = database.generationJobDao().getById(jobId) ?: return
        database.generationJobDao().updateStatus(
            jobId = jobId,
            status = GenerationJobStatus.CANCELLED.name,
            updatedAtMs = System.currentTimeMillis(),
        )
        job.workRequestId?.let { runCatching { workManager.cancelWorkById(UUID.fromString(it)) } }
        storageManager.getJobSegmentsDir(jobId).parentFile?.deleteRecursively()
    }
}
