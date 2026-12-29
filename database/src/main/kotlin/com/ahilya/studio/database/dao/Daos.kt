package com.ahilya.studio.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.ahilya.studio.database.entity.GenerationJobEntity
import com.ahilya.studio.database.entity.InstalledModelEntity
import com.ahilya.studio.database.entity.PronunciationRuleEntity
import com.ahilya.studio.database.entity.VoiceCloneProfileEntity
import com.ahilya.studio.database.entity.RealVoiceRecordingEntity
import com.ahilya.studio.database.entity.VoiceProjectEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VoiceProjectDao {
    @Query("SELECT * FROM voice_projects ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<VoiceProjectEntity>>

    @Query("SELECT * FROM voice_projects ORDER BY updatedAtEpochMs DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<VoiceProjectEntity>>

    @Query("SELECT * FROM voice_projects WHERE id = :id")
    suspend fun getById(id: Long): VoiceProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(project: VoiceProjectEntity): Long

    @Update
    suspend fun update(project: VoiceProjectEntity)

    @Query("DELETE FROM voice_projects WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface PronunciationRuleDao {
    @Query("SELECT * FROM pronunciation_rules ORDER BY isBuiltIn ASC, sourceWord ASC")
    fun observeAll(): Flow<List<PronunciationRuleEntity>>

    @Query("SELECT * FROM pronunciation_rules")
    suspend fun getAll(): List<PronunciationRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: PronunciationRuleEntity): Long

    @Query("DELETE FROM pronunciation_rules WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteUserRule(id: Long)
}

@Dao
interface InstalledModelDao {
    @Query("SELECT * FROM installed_models ORDER BY downloadedAtEpochMs DESC")
    fun observeAll(): Flow<List<InstalledModelEntity>>

    @Query("SELECT * FROM installed_models WHERE isActive = 1 LIMIT 1")
    fun observeActive(): Flow<InstalledModelEntity?>

    @Query("SELECT * FROM installed_models WHERE variantId = :variantId LIMIT 1")
    suspend fun getById(variantId: String): InstalledModelEntity?

    @Query("SELECT * FROM installed_models WHERE isActive = 1 LIMIT 1")
    suspend fun getActive(): InstalledModelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(model: InstalledModelEntity)

    @Query("UPDATE installed_models SET isActive = (variantId = :variantId)")
    suspend fun setActive(variantId: String)

    @Query("DELETE FROM installed_models WHERE variantId = :variantId")
    suspend fun deleteById(variantId: String)
}

@Dao
interface GenerationJobDao {
    @Query("SELECT * FROM generation_jobs ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<GenerationJobEntity>>

    @Query("SELECT * FROM generation_jobs WHERE jobId = :jobId LIMIT 1")
    fun observeById(jobId: String): Flow<GenerationJobEntity?>

    @Query("SELECT * FROM generation_jobs WHERE jobId = :jobId LIMIT 1")
    suspend fun getById(jobId: String): GenerationJobEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(job: GenerationJobEntity)

    @Query("UPDATE generation_jobs SET status = :status, updatedAtEpochMs = :updatedAtMs WHERE jobId = :jobId")
    suspend fun updateStatus(jobId: String, status: String, updatedAtMs: Long)

    @Query("DELETE FROM generation_jobs WHERE jobId = :jobId")
    suspend fun deleteById(jobId: String)
}

@Dao
interface VoiceCloneProfileDao {
    @Query("SELECT * FROM voice_clone_profiles ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<VoiceCloneProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(profile: VoiceCloneProfileEntity): Long

    @Query("DELETE FROM voice_clone_profiles WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface RealVoiceRecordingDao {
    @Query("SELECT * FROM real_voice_recordings ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<RealVoiceRecordingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(recording: RealVoiceRecordingEntity): Long

    @Query("DELETE FROM real_voice_recordings WHERE id = :id")
    suspend fun deleteById(id: Long)
}
