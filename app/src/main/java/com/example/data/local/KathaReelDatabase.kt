package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "video_projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val aspectRatioName: String,
    val slidesJson: String,
    val musicTrackJson: String,
    val musicVolume: Float,
    val voiceoverJson: String,
    val voiceoverVolume: Float,
    val showCaptionsInVideo: Boolean,
    val exportQualityName: String,
    val updatedAtMillis: Long,
    val lastExportPath: String?,
    val lastExportSizeBytes: Long
)

@Dao
interface ProjectDao {
    @Query("SELECT * FROM video_projects ORDER BY updatedAtMillis DESC")
    fun observeAllProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM video_projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ProjectEntity)

    @Query("DELETE FROM video_projects WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Database(
    entities = [ProjectEntity::class],
    version = 1,
    exportSchema = false
)
abstract class KathaReelDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao

    companion object {
        @Volatile
        private var INSTANCE: KathaReelDatabase? = null

        fun getInstance(context: Context): KathaReelDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KathaReelDatabase::class.java,
                    "kathareel_studio.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
