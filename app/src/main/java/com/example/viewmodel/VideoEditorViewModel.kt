package com.example.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.StudioAiRepository
import com.example.data.ExportedMediaEntity
import com.example.data.StudioDatabase
import com.example.data.StudioRepository
import com.example.media.AudioToolsEngine
import com.example.media.MediaUtils
import com.example.media.VideoExportEngine
import com.example.model.AspectRatioPreset
import com.example.model.AudioTrackItem
import com.example.model.ClipAnimationPreset
import com.example.model.ColorFilterPreset
import com.example.model.MediaKind
import com.example.model.OverlayAnimationStyle
import com.example.model.OverlayBackgroundStyle
import com.example.model.SubtitleSegment
import com.example.model.SubtitleStyle
import com.example.model.TextOverlayItem
import com.example.model.TimelineClip
import com.example.model.VideoProjectState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

private const val TAG = "VideoEditorViewModel"

enum class EditorToolTab(val label: String) {
    CLIPS("Clips"),
    TRANSFORM("Cut & Speed"),
    FILTERS("Filters"),
    ANIMATION("Animate"),
    OVERLAYS("Text"),
    SUBTITLES("Subtitles"),
    AUDIO("Audio")
}

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Exporting(val progress: Float, val status: String) : ExportUiState
    data class Success(val file: File, val mediaStoreUri: Uri?) : ExportUiState
    data class Error(val message: String) : ExportUiState
}

sealed interface SubtitleAiUiState {
    data object Idle : SubtitleAiUiState
    data class Loading(val status: String) : SubtitleAiUiState
    data class Error(val message: String) : SubtitleAiUiState
}

class VideoEditorViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = StudioRepository(StudioDatabase.getInstance(application).studioDao())
    private val aiRepository = StudioAiRepository()

    private val _projectState = MutableStateFlow(VideoProjectState())
    val projectState: StateFlow<VideoProjectState> = _projectState.asStateFlow()

    private val _selectedClipId = MutableStateFlow<String?>(null)
    val selectedClipId: StateFlow<String?> = _selectedClipId.asStateFlow()

    private val _selectedTab = MutableStateFlow(EditorToolTab.CLIPS)
    val selectedTab: StateFlow<EditorToolTab> = _selectedTab.asStateFlow()

    private val _exportState = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    private val _subtitleAiState = MutableStateFlow<SubtitleAiUiState>(SubtitleAiUiState.Idle)
    val subtitleAiState: StateFlow<SubtitleAiUiState> = _subtitleAiState.asStateFlow()

    private var loadedProjectId: String? = null

    fun loadProject(projectId: String?) {
        if (projectId == null || projectId == loadedProjectId) return
        loadedProjectId = projectId
        viewModelScope.launch {
            val loaded = repository.loadProject(projectId)
            if (loaded != null) {
                _projectState.value = loaded
                _selectedClipId.value = loaded.clips.firstOrNull()?.id
            }
        }
    }

    fun selectTab(tab: EditorToolTab) {
        _selectedTab.value = tab
    }

    fun selectClip(clipId: String) {
        _selectedClipId.value = clipId
    }

    fun renameProject(newTitle: String) {
        updateProject { it.copy(title = newTitle.ifBlank { "Untitled Cut" }) }
    }

    fun addMediaUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val newClips = uris.mapIndexed { idx, uri ->
                val info = MediaUtils.probeMediaMetadata(ctx, uri)
                val isImage = info.mimeType.startsWith("image/")
                TimelineClip(
                    uriString = uri.toString(),
                    mediaType = if (isImage) MediaKind.IMAGE else MediaKind.VIDEO,
                    title = info.title.ifBlank { "Clip ${idx + 1}" },
                    sourceDurationMs = info.durationMs,
                    trimStartMs = 0L,
                    trimEndMs = info.durationMs
                )
            }
            updateProject { current ->
                val combined = current.clips + newClips
                current.copy(clips = combined)
            }
            if (_selectedClipId.value == null) {
                _selectedClipId.value = newClips.firstOrNull()?.id
            }
        }
    }

    fun moveSelectedClip(delta: Int) {
        val id = _selectedClipId.value ?: return
        updateProject { state ->
            val list = state.clips.toMutableList()
            val idx = list.indexOfFirst { it.id == id }
            if (idx < 0) return@updateProject state
            val target = (idx + delta).coerceIn(0, list.lastIndex)
            if (target == idx) return@updateProject state
            val item = list.removeAt(idx)
            list.add(target, item)
            state.copy(clips = list)
        }
    }

    fun splitSelectedClipMidpoint() {
        val id = _selectedClipId.value ?: return
        updateProject { state ->
            val list = state.clips.toMutableList()
            val idx = list.indexOfFirst { it.id == id }
            if (idx < 0) return@updateProject state
            val clip = list[idx]
            val span = clip.trimEndMs - clip.trimStartMs
            if (span < 1200L) return@updateProject state
            val mid = clip.trimStartMs + span / 2L
            val firstHalf = clip.copy(trimEndMs = mid)
            val secondHalf = clip.copy(
                id = UUID.randomUUID().toString(),
                title = "${clip.title} (Part 2)",
                trimStartMs = mid
            )
            list[idx] = firstHalf
            list.add(idx + 1, secondHalf)
            state.copy(clips = list)
        }
    }

    fun duplicateSelectedClip() {
        val id = _selectedClipId.value ?: return
        updateProject { state ->
            val list = state.clips.toMutableList()
            val idx = list.indexOfFirst { it.id == id }
            if (idx < 0) return@updateProject state
            val copy = list[idx].copy(
                id = UUID.randomUUID().toString(),
                title = "${list[idx].title} Copy"
            )
            list.add(idx + 1, copy)
            state.copy(clips = list)
        }
    }

    fun removeSelectedClip() {
        val id = _selectedClipId.value ?: return
        updateProject { state ->
            val updated = state.clips.filterNot { it.id == id }
            _selectedClipId.value = updated.firstOrNull()?.id
            state.copy(clips = updated)
        }
    }

    fun updateAspectRatio(aspectRatio: AspectRatioPreset) {
        updateProject { it.copy(aspectRatio = aspectRatio) }
    }

    fun updateSelectedClip(transform: (TimelineClip) -> TimelineClip) {
        val id = _selectedClipId.value ?: return
        updateProject { state ->
            state.copy(
                clips = state.clips.map { clip ->
                    if (clip.id == id) transform(clip) else clip
                }
            )
        }
    }

    fun updateTrim(startMs: Long, endMs: Long) {
        updateSelectedClip { clip ->
            val safeStart = startMs.coerceIn(0L, (clip.sourceDurationMs - 500L).coerceAtLeast(0L))
            val safeEnd = endMs.coerceIn(safeStart + 400L, clip.sourceDurationMs.coerceAtLeast(safeStart + 400L))
            clip.copy(trimStartMs = safeStart, trimEndMs = safeEnd)
        }
    }

    fun updateSpeed(speed: Float) {
        updateSelectedClip { it.copy(speed = speed.coerceIn(0.25f, 3.0f)) }
    }

    fun rotateSelectedClip90() {
        updateSelectedClip { it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360) }
    }

    fun toggleFlipHorizontal() {
        updateSelectedClip { it.copy(flipHorizontal = !it.flipHorizontal) }
    }

    fun toggleFlipVertical() {
        updateSelectedClip { it.copy(flipVertical = !it.flipVertical) }
    }

    fun toggleMuteClip() {
        updateSelectedClip { it.copy(muteAudio = !it.muteAudio) }
    }

    fun updateClipVolume(volume: Float) {
        updateSelectedClip { it.copy(volume = volume.coerceIn(0f, 1f)) }
    }

    fun updateColorFilter(filter: ColorFilterPreset) {
        updateSelectedClip { it.copy(colorFilter = filter) }
    }

    fun updateColorGrading(brightness: Float, contrast: Float, saturation: Float) {
        updateSelectedClip {
            it.copy(
                brightness = brightness.coerceIn(-0.5f, 0.5f),
                contrast = contrast.coerceIn(-0.5f, 0.5f),
                saturation = saturation.coerceIn(-1f, 1f)
            )
        }
    }

    fun updateClipAnimation(preset: ClipAnimationPreset) {
        updateSelectedClip { it.copy(animationPreset = preset) }
    }

    fun addTextOverlay(
        text: String,
        startMs: Long,
        endMs: Long,
        colorHex: Long,
        animationStyle: OverlayAnimationStyle,
        backgroundStyle: OverlayBackgroundStyle,
        yFraction: Float
    ) {
        if (text.isBlank()) return
        val overlay = TextOverlayItem(
            text = text.trim(),
            startMs = startMs.coerceAtLeast(0L),
            endMs = endMs.coerceAtLeast(startMs + 500L),
            colorHex = colorHex,
            animationStyle = animationStyle,
            backgroundStyle = backgroundStyle,
            yFraction = yFraction.coerceIn(0.15f, 0.85f)
        )
        updateProject { it.copy(overlays = it.overlays + overlay) }
    }

    fun removeTextOverlay(id: String) {
        updateProject { it.copy(overlays = it.overlays.filterNot { o -> o.id == id }) }
    }

    fun addManualSubtitle(text: String, startMs: Long, endMs: Long, style: SubtitleStyle) {
        if (text.isBlank()) return
        val segment = SubtitleSegment(
            startMs = startMs.coerceAtLeast(0L),
            endMs = endMs.coerceAtLeast(startMs + 400L),
            text = text.trim(),
            style = style
        )
        updateProject {
            it.copy(subtitles = (it.subtitles + segment).sortedBy { s -> s.startMs })
        }
    }

    fun updateSubtitleStyle(style: SubtitleStyle) {
        updateProject { state ->
            state.copy(subtitles = state.subtitles.map { it.copy(style = style) })
        }
    }

    fun removeSubtitle(id: String) {
        updateProject { it.copy(subtitles = it.subtitles.filterNot { s -> s.id == id }) }
    }

    fun toggleTranslatedSubtitles() {
        updateProject { it.copy(showTranslatedSubtitles = !it.showTranslatedSubtitles) }
    }

    fun attachAudioUri(uri: Uri) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val info = MediaUtils.probeMediaMetadata(ctx, uri)
            val track = AudioTrackItem(
                uriString = uri.toString(),
                title = info.title.ifBlank { "Music Track" },
                durationMs = info.durationMs
            )
            updateProject { it.copy(audioTracks = listOf(track)) }
        }
    }

    fun removeAudioTrack(id: String) {
        updateProject { it.copy(audioTracks = it.audioTracks.filterNot { a -> a.id == id }) }
    }

    fun generateAiSubtitles(targetLanguage: String) {
        val clip = _projectState.value.clips.firstOrNull() ?: run {
            _subtitleAiState.value = SubtitleAiUiState.Error("Add a video clip first to generate subtitles.")
            return
        }
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            _subtitleAiState.value = SubtitleAiUiState.Loading("Preparing audio for AI transcription...")
            try {
                val clipUri = Uri.parse(clip.uriString)
                val tempAudio = File(ctx.cacheDir, "ai_sub_audio_${System.currentTimeMillis()}.m4a")
                val payload: Pair<ByteArray, String>? = if (clip.mediaType == MediaKind.VIDEO) {
                    val extracted = runCatching {
                        AudioToolsEngine.extractAudioFromVideo(
                            context = ctx,
                            videoUri = clipUri,
                            trimStartMs = clip.trimStartMs,
                            trimEndMs = clip.trimEndMs,
                            outputFile = tempAudio
                        )
                    }.getOrNull()
                    if (extracted != null) {
                        MediaUtils.readFileBytesUnderLimit(extracted.outputFile, "audio/mp4")
                    } else {
                        MediaUtils.readUriBytesUnderLimit(ctx, clipUri)
                    }
                } else {
                    _projectState.value.audioTracks.firstOrNull()?.let { audio ->
                        MediaUtils.readUriBytesUnderLimit(ctx, Uri.parse(audio.uriString))
                    }
                }

                runCatching { tempAudio.delete() }

                if (payload == null) {
                    _subtitleAiState.value = SubtitleAiUiState.Error(
                        "Audio payload exceeds 18MB or clip has no audio track. Try trimming the clip shorter."
                    )
                    return@launch
                }

                _subtitleAiState.value = SubtitleAiUiState.Loading("Gemini AI transcribing speech...")
                val segments = aiRepository.generateSubtitlesFromMedia(
                    mediaBytes = payload.first,
                    mimeType = payload.second,
                    durationMs = clip.effectiveDurationMs,
                    targetLanguage = targetLanguage
                )
                updateProject { it.copy(subtitles = segments) }
                _subtitleAiState.value = SubtitleAiUiState.Idle
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI subtitle generation timed out", e)
                _subtitleAiState.value = SubtitleAiUiState.Error("Subtitle generation timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI subtitle generation failed", e)
                _subtitleAiState.value = SubtitleAiUiState.Error(
                    e.localizedMessage ?: "Failed to generate AI subtitles."
                )
            }
        }
    }

    fun translateSubtitles(targetLanguage: String) {
        val currentSubs = _projectState.value.subtitles
        if (currentSubs.isEmpty()) {
            _subtitleAiState.value = SubtitleAiUiState.Error("Generate or add subtitles first before translating.")
            return
        }
        viewModelScope.launch {
            _subtitleAiState.value = SubtitleAiUiState.Loading("Translating subtitles to $targetLanguage...")
            try {
                val translated = aiRepository.translateSubtitles(currentSubs, targetLanguage)
                updateProject {
                    it.copy(
                        subtitles = translated,
                        showTranslatedSubtitles = true
                    )
                }
                _subtitleAiState.value = SubtitleAiUiState.Idle
            } catch (e: TimeoutCancellationException) {
                _subtitleAiState.value = SubtitleAiUiState.Error("Translation timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Translation failed", e)
                _subtitleAiState.value = SubtitleAiUiState.Error(
                    e.localizedMessage ?: "Subtitle translation failed."
                )
            }
        }
    }

    fun exportProject() {
        val project = _projectState.value
        if (project.clips.isEmpty()) {
            _exportState.value = ExportUiState.Error("Please add at least one clip before exporting.")
            return
        }
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val outDir = File(ctx.filesDir, "exports").apply { mkdirs() }
            val safeTitle = project.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24).ifBlank { "cut" }
            val fileName = "${safeTitle}_${System.currentTimeMillis()}.mp4"
            val outputFile = File(outDir, fileName)

            _exportState.value = ExportUiState.Exporting(0.02f, "Rendering video timeline...")
            try {
                VideoExportEngine.exportProjectToMp4(
                    context = ctx,
                    project = project,
                    outputFile = outputFile,
                    onProgress = { progress ->
                        _exportState.value = ExportUiState.Exporting(
                            progress = progress,
                            status = "Encoding MP4 ${(progress * 100).toInt()}%"
                        )
                    }
                )
                val publicUri = MediaUtils.exportToPublicMediaStore(ctx, outputFile, fileName, isVideo = true)
                val info = MediaUtils.probeMediaMetadata(ctx, Uri.fromFile(outputFile))
                repository.recordExport(
                    ExportedMediaEntity(
                        id = UUID.randomUUID().toString(),
                        title = "${project.title}.mp4",
                        filePath = outputFile.absolutePath,
                        mediaCategory = "VIDEO_EDIT",
                        isVideo = true,
                        durationMs = info.durationMs,
                        sizeBytes = outputFile.length(),
                        createdAtMs = System.currentTimeMillis()
                    )
                )
                _exportState.value = ExportUiState.Success(outputFile, publicUri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Video export failed", e)
                _exportState.value = ExportUiState.Error(e.localizedMessage ?: "Video export failed.")
            }
        }
    }

    fun dismissExportState() {
        _exportState.value = ExportUiState.Idle
    }

    fun clearSubtitleError() {
        _subtitleAiState.value = SubtitleAiUiState.Idle
    }

    fun shareExportedFile(file: File) {
        MediaUtils.shareFile(getApplication(), file, isVideo = true)
    }

    private fun updateProject(transform: (VideoProjectState) -> VideoProjectState) {
        _projectState.update { current ->
            val next = transform(current).copy(updatedAtMs = System.currentTimeMillis())
            viewModelScope.launch {
                repository.saveProject(next)
            }
            next
        }
    }
}
