package com.ahilya.studio.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.ahilya.studio.database.dao.GenerationJobDao
import com.ahilya.studio.database.dao.InstalledModelDao
import com.ahilya.studio.database.dao.PronunciationRuleDao
import com.ahilya.studio.database.dao.RealVoiceRecordingDao
import com.ahilya.studio.database.dao.VoiceCloneProfileDao
import com.ahilya.studio.database.dao.VoiceProjectDao
import com.ahilya.studio.database.entity.GenerationJobEntity
import com.ahilya.studio.database.entity.InstalledModelEntity
import com.ahilya.studio.database.entity.PronunciationRuleEntity
import com.ahilya.studio.database.entity.RealVoiceRecordingEntity
import com.ahilya.studio.database.entity.VoiceCloneProfileEntity
import com.ahilya.studio.database.entity.VoiceProjectEntity

@Database(
    entities = [
        VoiceProjectEntity::class,
        PronunciationRuleEntity::class,
        InstalledModelEntity::class,
        GenerationJobEntity::class,
        VoiceCloneProfileEntity::class,
        RealVoiceRecordingEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class AhilyaDatabase : RoomDatabase() {
    abstract fun voiceProjectDao(): VoiceProjectDao
    abstract fun pronunciationRuleDao(): PronunciationRuleDao
    abstract fun installedModelDao(): InstalledModelDao
    abstract fun generationJobDao(): GenerationJobDao
    abstract fun voiceCloneProfileDao(): VoiceCloneProfileDao
    abstract fun realVoiceRecordingDao(): RealVoiceRecordingDao

    companion object {
        @Volatile
        private var instance: AhilyaDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `real_voice_recordings` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `filePath` TEXT NOT NULL,
                        `durationMillis` INTEGER NOT NULL,
                        `sampleRateHz` INTEGER NOT NULL,
                        `estimatedPitchHz` REAL NOT NULL,
                        `rmsDbfs` REAL NOT NULL,
                        `snrDb` REAL NOT NULL,
                        `isEnhanced` INTEGER NOT NULL,
                        `createdAtEpochMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AhilyaDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AhilyaDatabase::class.java,
                    "ahilya_voice_studio.db",
                ).addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
        }
    }
}
