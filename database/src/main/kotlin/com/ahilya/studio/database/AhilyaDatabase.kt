package com.ahilya.studio.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.ahilya.studio.database.dao.GenerationJobDao
import com.ahilya.studio.database.dao.InstalledModelDao
import com.ahilya.studio.database.dao.PronunciationRuleDao
import com.ahilya.studio.database.dao.VoiceCloneProfileDao
import com.ahilya.studio.database.dao.VoiceProjectDao
import com.ahilya.studio.database.entity.GenerationJobEntity
import com.ahilya.studio.database.entity.InstalledModelEntity
import com.ahilya.studio.database.entity.PronunciationRuleEntity
import com.ahilya.studio.database.entity.VoiceCloneProfileEntity
import com.ahilya.studio.database.entity.VoiceProjectEntity

@Database(
    entities = [
        VoiceProjectEntity::class,
        PronunciationRuleEntity::class,
        InstalledModelEntity::class,
        GenerationJobEntity::class,
        VoiceCloneProfileEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AhilyaDatabase : RoomDatabase() {
    abstract fun voiceProjectDao(): VoiceProjectDao
    abstract fun pronunciationRuleDao(): PronunciationRuleDao
    abstract fun installedModelDao(): InstalledModelDao
    abstract fun generationJobDao(): GenerationJobDao
    abstract fun voiceCloneProfileDao(): VoiceCloneProfileDao

    companion object {
        @Volatile
        private var instance: AhilyaDatabase? = null

        fun getInstance(context: Context): AhilyaDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AhilyaDatabase::class.java,
                    "ahilya_voice_studio.db",
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }
        }
    }
}
