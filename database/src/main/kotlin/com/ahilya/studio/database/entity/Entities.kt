package com.ahilya.studio.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "voice_projects")
data class VoiceProjectEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val scriptText: String,
    val languageCode: String,
    val voiceProfileId: String,
    val emotionName: String,
    val voiceSettingsJson: String,
    val outputWavPath: String? = null,
    val exportedFilePath: String? = null,
    val durationMillis: Long = 0L,
    val wordCount: Int = 0,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

@Entity(tableName = "pronunciation_rules")
data class PronunciationRuleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val sourceWord: String,
    val phoneticReplacement: String,
    val languageCode: String,
    val isBuiltIn: Boolean = false,
)

@Entity(tableName = "installed_models")
data class InstalledModelEntity(
    @PrimaryKey
    val variantId: String,
    val fileName: String,
    val version: String,
    val localFilePath: String,
    val fileSizeBytes: Long,
    val sha256Hex: String?,
    val isActive: Boolean,
    val downloadedAtEpochMs: Long,
)

@Entity(tableName = "generation_jobs")
data class GenerationJobEntity(
    @PrimaryKey
    val jobId: String,
    val projectId: Long,
    val workRequestId: String?,
    val status: String,
    val totalSegments: Int,
    val completedSegments: Int,
    val currentSegmentText: String,
    val segmentPlanJson: String,
    val segmentWavPathsJson: String,
    val finalWavPath: String? = null,
    val errorMessage: String? = null,
    val updatedAtEpochMs: Long,
)

@Entity(tableName = "voice_clone_profiles")
data class VoiceCloneProfileEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val profileName: String,
    val sampleFilePath: String,
    val durationSeconds: Float,
    val rmsDbfs: Float,
    val snrDb: Float,
    val qualityPassed: Boolean,
    val consentConfirmedAtEpochMs: Long,
    val engineCapabilityStatus: String,
    val createdAtEpochMs: Long,
)

@Entity(tableName = "real_voice_recordings")
data class RealVoiceRecordingEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val filePath: String,
    val durationMillis: Long,
    val sampleRateHz: Int,
    val estimatedPitchHz: Float,
    val rmsDbfs: Float,
    val snrDb: Float,
    val isEnhanced: Boolean = false,
    val createdAtEpochMs: Long,
)
