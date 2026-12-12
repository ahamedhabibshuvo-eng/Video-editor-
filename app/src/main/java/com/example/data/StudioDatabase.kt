package com.example.data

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
import com.example.model.VideoProjectState
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Entity(tableName = "video_projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val title: String,
    val stateJson: String,
    val durationMs: Long,
    val clipCount: Int,
    val previewUri: String?,
    val updatedAtMs: Long
)

@Entity(tableName = "exported_media")
data class ExportedMediaEntity(
    @PrimaryKey val id: String,
    val title: String,
    val filePath: String,
    val mediaCategory: String, // "VIDEO_EDIT", "TEXT_TO_VIDEO", "VIDEO_TO_ANIMATION", "TEXT_TO_AUDIO", "VIDEO_TO_AUDIO"
    val isVideo: Boolean,
    val durationMs: Long,
    val sizeBytes: Long,
    val createdAtMs: Long
)

@Dao
interface StudioDao {
    @Query("SELECT * FROM video_projects ORDER BY updatedAtMs DESC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM video_projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: ProjectEntity)

    @Query("DELETE FROM video_projects WHERE id = :id")
    suspend fun deleteProjectById(id: String)

    @Query("SELECT * FROM exported_media ORDER BY createdAtMs DESC")
    fun observeExportedMedia(): Flow<List<ExportedMediaEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExportedMedia(item: ExportedMediaEntity)

    @Query("DELETE FROM exported_media WHERE id = :id")
    suspend fun deleteExportedMediaById(id: String)
}

@Database(
    entities = [ProjectEntity::class, ExportedMediaEntity::class],
    version = 1,
    exportSchema = false
)
abstract class StudioDatabase : RoomDatabase() {
    abstract fun studioDao(): StudioDao

    companion object {
        @Volatile
        private var INSTANCE: StudioDatabase? = null

        fun getInstance(context: Context): StudioDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StudioDatabase::class.java,
                    "cinecut_studio.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class StudioRepository(private val dao: StudioDao) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val projects: Flow<List<ProjectEntity>> = dao.observeProjects()
    val exportedMedia: Flow<List<ExportedMediaEntity>> = dao.observeExportedMedia()

    suspend fun saveProject(state: VideoProjectState) {
        val updated = state.copy(updatedAtMs = System.currentTimeMillis())
        val entity = ProjectEntity(
            id = updated.projectId,
            title = updated.title,
            stateJson = json.encodeToString(updated),
            durationMs = updated.totalDurationMs,
            clipCount = updated.clips.size,
            previewUri = updated.clips.firstOrNull()?.uriString,
            updatedAtMs = updated.updatedAtMs
        )
        dao.upsertProject(entity)
    }

    suspend fun loadProject(id: String): VideoProjectState? {
        val entity = dao.getProjectById(id) ?: return null
        return runCatching {
            json.decodeFromString<VideoProjectState>(entity.stateJson)
        }.getOrNull()
    }

    suspend fun deleteProject(id: String) {
        dao.deleteProjectById(id)
    }

    suspend fun recordExport(item: ExportedMediaEntity) {
        dao.insertExportedMedia(item)
    }

    suspend fun deleteExport(id: String) {
        dao.deleteExportedMediaById(id)
    }
}
