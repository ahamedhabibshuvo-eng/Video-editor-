package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ExportedMediaEntity
import com.example.data.ProjectEntity
import com.example.data.StudioDatabase
import com.example.data.StudioRepository
import com.example.media.MediaUtils
import com.example.model.MediaKind
import com.example.model.TimelineClip
import com.example.model.VideoProjectState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class StudioHomeViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = StudioRepository(StudioDatabase.getInstance(application).studioDao())

    val projects: StateFlow<List<ProjectEntity>> = repository.projects.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyList()
    )

    val exportedMedia: StateFlow<List<ExportedMediaEntity>> = repository.exportedMedia.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyList()
    )

    fun createProjectFromUris(
        uris: List<Uri>,
        onProjectReady: (String) -> Unit
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val clips = uris.mapIndexed { index, uri ->
                val info = MediaUtils.probeMediaMetadata(ctx, uri)
                val isImage = info.mimeType.startsWith("image/")
                TimelineClip(
                    uriString = uri.toString(),
                    mediaType = if (isImage) MediaKind.IMAGE else MediaKind.VIDEO,
                    title = info.title.ifBlank { "Clip ${index + 1}" },
                    sourceDurationMs = info.durationMs,
                    trimStartMs = 0L,
                    trimEndMs = info.durationMs
                )
            }
            val project = VideoProjectState(
                title = clips.firstOrNull()?.title?.substringBeforeLast('.') ?: "New Edit",
                clips = clips
            )
            repository.saveProject(project)
            onProjectReady(project.projectId)
        }
    }

    fun deleteProject(id: String) {
        viewModelScope.launch {
            repository.deleteProject(id)
        }
    }

    fun deleteExport(item: ExportedMediaEntity) {
        viewModelScope.launch {
            runCatching { File(item.filePath).delete() }
            repository.deleteExport(item.id)
        }
    }

    fun shareExport(item: ExportedMediaEntity) {
        val file = File(item.filePath)
        if (file.exists()) {
            MediaUtils.shareFile(getApplication(), file, item.isVideo)
        }
    }
}
