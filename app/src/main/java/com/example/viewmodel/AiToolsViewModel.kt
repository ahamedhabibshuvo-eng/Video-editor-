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
import com.example.media.TtsVoiceLanguage
import com.example.media.VideoExportEngine
import com.example.model.AspectRatioPreset
import com.example.model.AudioTrackItem
import com.example.model.ClipAnimationPreset
import com.example.model.ColorFilterPreset
import com.example.model.MediaKind
import com.example.model.SubtitleSegment
import com.example.model.SubtitleStyle
import com.example.model.TimelineClip
import com.example.model.VideoProjectState
import com.example.model.VideoToAnimationStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

private const val TAG = "AiToolsViewModel"

sealed interface TextToVideoUiState {
    data object Idle : TextToVideoUiState
    data class Generating(val status: String, val progress: Float) : TextToVideoUiState
    data class Success(
        val outputFile: File,
        val projectId: String,
        val title: String,
        val sceneThumbPaths: List<String>
    ) : TextToVideoUiState
    data class Error(val message: String) : TextToVideoUiState
}

sealed interface VideoToAnimUiState {
    data object Idle : VideoToAnimUiState
    data class Processing(val status: String, val progress: Float) : VideoToAnimUiState
    data class Success(
        val outputFile: File,
        val projectId: String,
        val stylizedThumbPaths: List<String>
    ) : VideoToAnimUiState
    data class Error(val message: String) : VideoToAnimUiState
}

sealed interface TextToAudioUiState {
    data object Idle : TextToAudioUiState
    data class WritingScript(val streamingText: String) : TextToAudioUiState
    data class Synthesizing(val status: String) : TextToAudioUiState
    data class Success(
        val outputFile: File,
        val durationMs: Long,
        val waveformBars: List<Float>
    ) : TextToAudioUiState
    data class Error(val message: String) : TextToAudioUiState
}

sealed interface VideoToAudioUiState {
    data object Idle : VideoToAudioUiState
    data class Extracting(val status: String) : VideoToAudioUiState
    data class Success(
        val outputFile: File,
        val durationMs: Long,
        val waveformBars: List<Float>
    ) : VideoToAudioUiState
    data class Error(val message: String) : VideoToAudioUiState
}

class AiToolsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = StudioRepository(StudioDatabase.getInstance(application).studioDao())
    private val aiRepository = StudioAiRepository()

    private val _textToVideoState = MutableStateFlow<TextToVideoUiState>(TextToVideoUiState.Idle)
    val textToVideoState: StateFlow<TextToVideoUiState> = _textToVideoState.asStateFlow()

    private val _videoToAnimState = MutableStateFlow<VideoToAnimUiState>(VideoToAnimUiState.Idle)
    val videoToAnimState: StateFlow<VideoToAnimUiState> = _videoToAnimState.asStateFlow()

    private val _textToAudioState = MutableStateFlow<TextToAudioUiState>(TextToAudioUiState.Idle)
    val textToAudioState: StateFlow<TextToAudioUiState> = _textToAudioState.asStateFlow()

    private val _videoToAudioState = MutableStateFlow<VideoToAudioUiState>(VideoToAudioUiState.Idle)
    val videoToAudioState: StateFlow<VideoToAudioUiState> = _videoToAudioState.asStateFlow()

    // 1. Text to Video Generator (Gemini Storyboard + Nano Banana 2.1 Scenes + TTS Narration + Media3 MP4)
    fun generateTextToVideo(
        prompt: String,
        visualStyle: String,
        aspectRatio: AspectRatioPreset,
        sceneCount: Int,
        includeVoiceover: Boolean,
        voiceLanguage: TtsVoiceLanguage
    ) {
        if (prompt.isBlank()) {
            _textToVideoState.value = TextToVideoUiState.Error("Please enter a prompt describing your video.")
            return
        }
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            try {
                _textToVideoState.value = TextToVideoUiState.Generating(
                    status = "Step 1/4: Planning AI Storyboard & Scenes...",
                    progress = 0.08f
                )
                val storyboard = aiRepository.generateVideoStoryboard(
                    userPrompt = prompt.trim(),
                    visualStyle = visualStyle,
                    sceneCount = sceneCount.coerceIn(2, 5)
                )

                val sceneClips = mutableListOf<TimelineClip>()
                val subtitleSegments = mutableListOf<SubtitleSegment>()
                val thumbPaths = mutableListOf<String>()
                var cursorMs = 0L

                val totalScenes = storyboard.scenes.size.coerceAtLeast(1)
                for ((idx, scene) in storyboard.scenes.withIndex()) {
                    val baseProgress = 0.15f + (idx.toFloat() / totalScenes.toFloat()) * 0.50f
                    _textToVideoState.value = TextToVideoUiState.Generating(
                        status = "Step 2/4: Generating Scene ${idx + 1}/$totalScenes...",
                        progress = baseProgress
                    )
                    val bitmap = aiRepository.generateSceneImage(scene.visualPrompt, aspectRatio)
                    val file = MediaUtils.saveBitmapToCacheFile(
                        ctx,
                        bitmap,
                        "t2v_${System.currentTimeMillis()}_$idx.png"
                    )
                    thumbPaths.add(file.absolutePath)
                    val durMs = scene.durationSeconds * 1000L
                    sceneClips.add(
                        TimelineClip(
                            uriString = Uri.fromFile(file).toString(),
                            mediaType = MediaKind.IMAGE,
                            title = "Scene ${idx + 1}",
                            sourceDurationMs = durMs,
                            trimStartMs = 0L,
                            trimEndMs = durMs,
                            animationPreset = scene.animationPreset
                        )
                    )
                    if (scene.subtitleText.isNotBlank()) {
                        subtitleSegments.add(
                            SubtitleSegment(
                                startMs = cursorMs,
                                endMs = cursorMs + durMs - 150L,
                                text = scene.subtitleText,
                                style = SubtitleStyle.CLASSIC_PILL
                            )
                        )
                    }
                    cursorMs += durMs
                }

                val audioTracks = mutableListOf<AudioTrackItem>()
                if (includeVoiceover) {
                    val fullNarration = storyboard.scenes
                        .map { it.narrationText.trim() }
                        .filter { it.isNotEmpty() }
                        .joinToString(". ")
                    if (fullNarration.isNotBlank()) {
                        _textToVideoState.value = TextToVideoUiState.Generating(
                            status = "Step 3/4: Synthesizing Voiceover Audio...",
                            progress = 0.70f
                        )
                        val audioDir = File(ctx.filesDir, "generated_audio").apply { mkdirs() }
                        val ttsFile = File(audioDir, "t2v_voice_${System.currentTimeMillis()}.wav")
                        runCatching {
                            AudioToolsEngine.synthesizeTextToAudioFile(
                                context = ctx,
                                text = fullNarration,
                                language = voiceLanguage,
                                pitch = 1.0f,
                                speechRate = 1.0f,
                                outputFile = ttsFile
                            )
                            val info = MediaUtils.probeMediaMetadata(ctx, Uri.fromFile(ttsFile))
                            audioTracks.add(
                                AudioTrackItem(
                                    uriString = Uri.fromFile(ttsFile).toString(),
                                    title = "AI Narration",
                                    durationMs = info.durationMs,
                                    loopToFit = false
                                )
                            )
                        }.onFailure { err ->
                            Log.w(TAG, "Optional voiceover synthesis skipped: ${err.message}")
                        }
                    }
                }

                val project = VideoProjectState(
                    title = storyboard.title,
                    aspectRatio = aspectRatio,
                    clips = sceneClips,
                    subtitles = subtitleSegments,
                    audioTracks = audioTracks
                )
                repository.saveProject(project)

                val outDir = File(ctx.filesDir, "generated_video").apply { mkdirs() }
                val fileName = "AI_Video_${System.currentTimeMillis()}.mp4"
                val outputFile = File(outDir, fileName)

                _textToVideoState.value = TextToVideoUiState.Generating(
                    status = "Step 4/4: Rendering Animated MP4 Video...",
                    progress = 0.78f
                )
                VideoExportEngine.exportProjectToMp4(
                    context = ctx,
                    project = project,
                    outputFile = outputFile,
                    onProgress = { encodeProg ->
                        _textToVideoState.value = TextToVideoUiState.Generating(
                            status = "Step 4/4: Rendering MP4 ${(encodeProg * 100).toInt()}%",
                            progress = 0.78f + encodeProg * 0.22f
                        )
                    }
                )

                MediaUtils.exportToPublicMediaStore(ctx, outputFile, fileName, isVideo = true)
                val info = MediaUtils.probeMediaMetadata(ctx, Uri.fromFile(outputFile))
                repository.recordExport(
                    ExportedMediaEntity(
                        id = UUID.randomUUID().toString(),
                        title = "${storyboard.title}.mp4",
                        filePath = outputFile.absolutePath,
                        mediaCategory = "TEXT_TO_VIDEO",
                        isVideo = true,
                        durationMs = info.durationMs,
                        sizeBytes = outputFile.length(),
                        createdAtMs = System.currentTimeMillis()
                    )
                )

                _textToVideoState.value = TextToVideoUiState.Success(
                    outputFile = outputFile,
                    projectId = project.projectId,
                    title = storyboard.title,
                    sceneThumbPaths = thumbPaths
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Text-to-Video timed out", e)
                _textToVideoState.value = TextToVideoUiState.Error("AI video generation timed out. Try fewer scenes or retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Text-to-Video failed", e)
                _textToVideoState.value = TextToVideoUiState.Error(
                    e.localizedMessage ?: "Failed to generate video from prompt."
                )
            }
        }
    }

    // 2. Video to Animation (AI Keyframe Animation OR Fast On-Device Cel-Shade)
    fun convertVideoToAnimation(
        videoUri: Uri,
        style: VideoToAnimationStyle,
        frameCount: Int = 4,
        customInstruction: String = "",
        keepOriginalAudio: Boolean = true
    ) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            try {
                val info = MediaUtils.probeMediaMetadata(ctx, videoUri)
                val outDir = File(ctx.filesDir, "animated_video").apply { mkdirs() }
                val fileName = "Animated_${System.currentTimeMillis()}.mp4"
                val outputFile = File(outDir, fileName)

                if (style.isOnDeviceInstant) {
                    _videoToAnimState.value = VideoToAnimUiState.Processing(
                        status = "Applying Instant Cel-Shade & Motion Animation...",
                        progress = 0.2f
                    )
                    val project = VideoProjectState(
                        title = "${info.title.substringBeforeLast('.')} Animated",
                        aspectRatio = AspectRatioPreset.LANDSCAPE_16_9,
                        clips = listOf(
                            TimelineClip(
                                uriString = videoUri.toString(),
                                mediaType = MediaKind.VIDEO,
                                title = "Cel-Shade Cut",
                                sourceDurationMs = info.durationMs,
                                trimStartMs = 0L,
                                trimEndMs = info.durationMs,
                                muteAudio = !keepOriginalAudio,
                                colorFilter = ColorFilterPreset.CARTOON_POP,
                                animationPreset = ClipAnimationPreset.PULSE_BEAT
                            )
                        )
                    )
                    repository.saveProject(project)
                    VideoExportEngine.exportProjectToMp4(ctx, project, outputFile) { p ->
                        _videoToAnimState.value = VideoToAnimUiState.Processing(
                            status = "Rendering Cel-Shade MP4 ${(p * 100).toInt()}%",
                            progress = 0.2f + p * 0.8f
                        )
                    }
                    MediaUtils.exportToPublicMediaStore(ctx, outputFile, fileName, isVideo = true)
                    repository.recordExport(
                        ExportedMediaEntity(
                            id = UUID.randomUUID().toString(),
                            title = "${project.title}.mp4",
                            filePath = outputFile.absolutePath,
                            mediaCategory = "VIDEO_TO_ANIMATION",
                            isVideo = true,
                            durationMs = info.durationMs,
                            sizeBytes = outputFile.length(),
                            createdAtMs = System.currentTimeMillis()
                        )
                    )
                    _videoToAnimState.value = VideoToAnimUiState.Success(
                        outputFile = outputFile,
                        projectId = project.projectId,
                        stylizedThumbPaths = emptyList()
                    )
                    return@launch
                }

                // AI Generative Video-to-Animation pipeline
                _videoToAnimState.value = VideoToAnimUiState.Processing(
                    status = "Extracting keyframes from source video...",
                    progress = 0.08f
                )
                val keyframes = MediaUtils.extractKeyframes(
                    context = ctx,
                    uri = videoUri,
                    frameCount = frameCount.coerceIn(3, 6),
                    maxDimension = 768
                )
                if (keyframes.isEmpty()) {
                    _videoToAnimState.value = VideoToAnimUiState.Error("Could not extract frames from selected video.")
                    return@launch
                }

                val stylizedClips = mutableListOf<TimelineClip>()
                val stylizedThumbs = mutableListOf<String>()
                val perFrameMs = (info.durationMs / keyframes.size).coerceIn(1800L, 4000L)
                val motionCycle = listOf(
                    ClipAnimationPreset.KEN_BURNS_ZOOM_IN,
                    ClipAnimationPreset.PAN_RIGHT,
                    ClipAnimationPreset.KEN_BURNS_ZOOM_OUT,
                    ClipAnimationPreset.PAN_LEFT
                )

                for ((index, frame) in keyframes.withIndex()) {
                    val prog = 0.14f + (index.toFloat() / keyframes.size.toFloat()) * 0.56f
                    _videoToAnimState.value = VideoToAnimUiState.Processing(
                        status = "Animating Frame ${index + 1}/${keyframes.size} (${style.label})...",
                        progress = prog
                    )
                    val animatedBitmap = aiRepository.stylizeFrameToAnimation(
                        frameBitmap = frame,
                        style = style,
                        customInstruction = customInstruction
                    )
                    val savedFile = MediaUtils.saveBitmapToCacheFile(
                        ctx,
                        animatedBitmap,
                        "anim_${System.currentTimeMillis()}_$index.png"
                    )
                    stylizedThumbs.add(savedFile.absolutePath)
                    stylizedClips.add(
                        TimelineClip(
                            uriString = Uri.fromFile(savedFile).toString(),
                            mediaType = MediaKind.IMAGE,
                            title = "Frame ${index + 1}",
                            sourceDurationMs = perFrameMs,
                            trimStartMs = 0L,
                            trimEndMs = perFrameMs,
                            animationPreset = motionCycle[index % motionCycle.size]
                        )
                    )
                }

                val audioTracks = mutableListOf<AudioTrackItem>()
                if (keepOriginalAudio) {
                    _videoToAnimState.value = VideoToAnimUiState.Processing(
                        status = "Extracting original audio track...",
                        progress = 0.74f
                    )
                    val extractedAudio = File(ctx.cacheDir, "anim_src_audio_${System.currentTimeMillis()}.m4a")
                    runCatching {
                        val res = AudioToolsEngine.extractAudioFromVideo(
                            context = ctx,
                            videoUri = videoUri,
                            outputFile = extractedAudio
                        )
                        audioTracks.add(
                            AudioTrackItem(
                                uriString = Uri.fromFile(res.outputFile).toString(),
                                title = "Original Audio",
                                durationMs = res.durationMs,
                                loopToFit = false
                            )
                        )
                    }
                }

                val aspect = if (info.height > info.width) {
                    AspectRatioPreset.PORTRAIT_9_16
                } else {
                    AspectRatioPreset.LANDSCAPE_16_9
                }

                val project = VideoProjectState(
                    title = "${style.label} Cut",
                    aspectRatio = aspect,
                    clips = stylizedClips,
                    audioTracks = audioTracks
                )
                repository.saveProject(project)

                _videoToAnimState.value = VideoToAnimUiState.Processing(
                    status = "Rendering animated MP4 video...",
                    progress = 0.80f
                )
                VideoExportEngine.exportProjectToMp4(ctx, project, outputFile) { p ->
                    _videoToAnimState.value = VideoToAnimUiState.Processing(
                        status = "Rendering animated MP4 ${(p * 100).toInt()}%",
                        progress = 0.80f + p * 0.20f
                    )
                }

                MediaUtils.exportToPublicMediaStore(ctx, outputFile, fileName, isVideo = true)
                val outInfo = MediaUtils.probeMediaMetadata(ctx, Uri.fromFile(outputFile))
                repository.recordExport(
                    ExportedMediaEntity(
                        id = UUID.randomUUID().toString(),
                        title = "${project.title}.mp4",
                        filePath = outputFile.absolutePath,
                        mediaCategory = "VIDEO_TO_ANIMATION",
                        isVideo = true,
                        durationMs = outInfo.durationMs,
                        sizeBytes = outputFile.length(),
                        createdAtMs = System.currentTimeMillis()
                    )
                )

                _videoToAnimState.value = VideoToAnimUiState.Success(
                    outputFile = outputFile,
                    projectId = project.projectId,
                    stylizedThumbPaths = stylizedThumbs
                )
            } catch (e: TimeoutCancellationException) {
                _videoToAnimState.value = VideoToAnimUiState.Error("Animation timed out. Try fewer frames or Instant Cel-Shade.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Video to Animation failed", e)
                _videoToAnimState.value = VideoToAnimUiState.Error(
                    e.localizedMessage ?: "Video-to-Animation failed."
                )
            }
        }
    }

    // 3. Text to Audio (AI Script + Real TTS Audio Synthesis)
    fun generateAiVoiceoverScript(
        topic: String,
        tone: String,
        languageLabel: String,
        onTextReady: (String) -> Unit
    ) {
        if (topic.isBlank()) {
            _textToAudioState.value = TextToAudioUiState.Error("Enter a topic or idea for the AI script.")
            return
        }
        viewModelScope.launch {
            _textToAudioState.value = TextToAudioUiState.WritingScript("")
            try {
                val finalScript = aiRepository.generateVoiceoverScript(
                    topic = topic.trim(),
                    tone = tone,
                    language = languageLabel
                ) { partial ->
                    _textToAudioState.value = TextToAudioUiState.WritingScript(partial)
                    onTextReady(partial)
                }
                onTextReady(finalScript)
                _textToAudioState.value = TextToAudioUiState.Idle
            } catch (e: TimeoutCancellationException) {
                _textToAudioState.value = TextToAudioUiState.Error("Script generation timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI script failed", e)
                _textToAudioState.value = TextToAudioUiState.Error(
                    e.localizedMessage ?: "Failed to write AI voiceover script."
                )
            }
        }
    }

    fun synthesizeTextToAudio(
        text: String,
        language: TtsVoiceLanguage,
        pitch: Float,
        speechRate: Float
    ) {
        if (text.isBlank()) {
            _textToAudioState.value = TextToAudioUiState.Error("Please enter text to convert to audio.")
            return
        }
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            _textToAudioState.value = TextToAudioUiState.Synthesizing("Synthesizing audio file...")
            try {
                val dir = File(ctx.filesDir, "generated_audio").apply { mkdirs() }
                val fileName = "Voice_${System.currentTimeMillis()}.wav"
                val outFile = File(dir, fileName)

                AudioToolsEngine.synthesizeTextToAudioFile(
                    context = ctx,
                    text = text.trim(),
                    language = language,
                    pitch = pitch,
                    speechRate = speechRate,
                    outputFile = outFile
                )

                val info = MediaUtils.probeMediaMetadata(ctx, Uri.fromFile(outFile))
                val waveform = AudioToolsEngine.computeWaveformFromAudioFile(ctx, Uri.fromFile(outFile))
                MediaUtils.exportToPublicMediaStore(ctx, outFile, fileName, isVideo = false)

                repository.recordExport(
                    ExportedMediaEntity(
                        id = UUID.randomUUID().toString(),
                        title = fileName,
                        filePath = outFile.absolutePath,
                        mediaCategory = "TEXT_TO_AUDIO",
                        isVideo = false,
                        durationMs = info.durationMs,
                        sizeBytes = outFile.length(),
                        createdAtMs = System.currentTimeMillis()
                    )
                )

                _textToAudioState.value = TextToAudioUiState.Success(
                    outputFile = outFile,
                    durationMs = info.durationMs,
                    waveformBars = waveform
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Text-to-Audio failed", e)
                _textToAudioState.value = TextToAudioUiState.Error(
                    e.localizedMessage ?: "Text-to-Audio synthesis failed."
                )
            }
        }
    }

    // 4. Video to Audio Extractor
    fun extractAudioFromVideo(
        videoUri: Uri,
        trimStartMs: Long,
        trimEndMs: Long
    ) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            _videoToAudioState.value = VideoToAudioUiState.Extracting("Extracting clean M4A audio track...")
            try {
                val dir = File(ctx.filesDir, "generated_audio").apply { mkdirs() }
                val fileName = "Extracted_Audio_${System.currentTimeMillis()}.m4a"
                val outFile = File(dir, fileName)

                val result = AudioToolsEngine.extractAudioFromVideo(
                    context = ctx,
                    videoUri = videoUri,
                    trimStartMs = trimStartMs,
                    trimEndMs = trimEndMs,
                    outputFile = outFile
                )

                MediaUtils.exportToPublicMediaStore(ctx, outFile, fileName, isVideo = false)
                repository.recordExport(
                    ExportedMediaEntity(
                        id = UUID.randomUUID().toString(),
                        title = fileName,
                        filePath = outFile.absolutePath,
                        mediaCategory = "VIDEO_TO_AUDIO",
                        isVideo = false,
                        durationMs = result.durationMs,
                        sizeBytes = outFile.length(),
                        createdAtMs = System.currentTimeMillis()
                    )
                )

                _videoToAudioState.value = VideoToAudioUiState.Success(
                    outputFile = outFile,
                    durationMs = result.durationMs,
                    waveformBars = result.waveformBars
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Video-to-Audio failed", e)
                _videoToAudioState.value = VideoToAudioUiState.Error(
                    e.localizedMessage ?: "Could not extract audio from this video."
                )
            }
        }
    }

    fun shareFile(file: File, isVideo: Boolean) {
        MediaUtils.shareFile(getApplication(), file, isVideo)
    }
}
