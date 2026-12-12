package com.example.media

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.model.MediaKind
import com.example.model.VideoProjectState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@OptIn(UnstableApi::class)
object VideoExportEngine {

    suspend fun exportProjectToMp4(
        context: Context,
        project: VideoProjectState,
        outputFile: File,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.Main) {
        require(project.clips.isNotEmpty()) { "Add at least one video or image clip to export." }
        outputFile.parentFile?.mkdirs()
        if (outputFile.exists()) outputFile.delete()

        val videoEditedItems = project.clips.map { clip ->
            val mediaBuilder = MediaItem.Builder().setUri(Uri.parse(clip.uriString))
            if (clip.mediaType == MediaKind.IMAGE) {
                mediaBuilder.setImageDurationMs(clip.effectiveDurationMs.coerceAtLeast(1000L))
            } else {
                mediaBuilder.setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(clip.trimStartMs.coerceAtLeast(0L))
                        .setEndPositionMs(clip.trimEndMs.coerceAtLeast(clip.trimStartMs + 300L))
                        .build()
                )
            }

            val videoEffects = VideoEditorEffects.buildClipVideoEffects(
                clip = clip,
                aspectRatio = project.aspectRatio,
                includePresentation = true
            )

            val itemBuilder = EditedMediaItem.Builder(mediaBuilder.build())
                .setEffects(Effects(emptyList(), videoEffects))

            if (clip.mediaType == MediaKind.IMAGE) {
                itemBuilder.setFrameRate(30)
                itemBuilder.setRemoveAudio(true)
            } else if (clip.muteAudio || clip.volume <= 0.02f) {
                itemBuilder.setRemoveAudio(true)
            }

            if (kotlin.math.abs(clip.speed - 1.0f) > 0.05f && clip.mediaType == MediaKind.VIDEO) {
                val targetSpeed = clip.speed.coerceIn(0.25f, 3.0f)
                itemBuilder.setSpeed(object : SpeedProvider {
                    override fun getSpeed(timeUs: Long): Float = targetSpeed
                    override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
                })
            }

            itemBuilder.build()
        }

        val hasAnySourceAudio = project.clips.any {
            it.mediaType == MediaKind.VIDEO && !it.muteAudio && it.volume > 0.02f
        }
        val mainSequence = if (hasAnySourceAudio) {
            EditedMediaItemSequence.withAudioAndVideoFrom(videoEditedItems)
        } else {
            EditedMediaItemSequence.withVideoFrom(videoEditedItems)
        }

        val sequences = mutableListOf(mainSequence)

        // Optional added voiceover or music audio tracks
        val validAudio = project.audioTracks.firstOrNull()
        if (validAudio != null) {
            val audioItem = EditedMediaItem.Builder(
                MediaItem.fromUri(Uri.parse(validAudio.uriString))
            ).build()
            val audioSequence = EditedMediaItemSequence.withAudioFrom(listOf(audioItem))
                .buildUpon()
                .setIsLooping(validAudio.loopToFit)
                .build()
            sequences.add(audioSequence)
        }

        val globalOverlay = VideoEditorEffects.buildGlobalOverlayEffect(
            aspectRatio = project.aspectRatio,
            overlays = project.overlays,
            subtitles = project.subtitles,
            useTranslatedSubtitles = project.showTranslatedSubtitles
        )

        val compositionBuilder = Composition.Builder(sequences)
        if (globalOverlay != null) {
            compositionBuilder.setEffects(Effects(emptyList(), listOf(globalOverlay)))
        }
        val composition = compositionBuilder.build()

        suspendCancellableCoroutine { cont ->
            val handler = Handler(Looper.getMainLooper())
            val progressHolder = ProgressHolder()
            var finished = false

            lateinit var transformer: Transformer
            val progressRunnable = object : Runnable {
                override fun run() {
                    if (finished) return
                    val state = transformer.getProgress(progressHolder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress((progressHolder.progress / 100f).coerceIn(0f, 0.99f))
                    }
                    if (!finished && state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                        handler.postDelayed(this, 250L)
                    }
                }
            }

            transformer = Transformer.Builder(context)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        finished = true
                        handler.removeCallbacks(progressRunnable)
                        onProgress(1f)
                        if (cont.isActive) cont.resume(outputFile)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exception: ExportException
                    ) {
                        finished = true
                        handler.removeCallbacks(progressRunnable)
                        if (cont.isActive) cont.resumeWithException(exception)
                    }
                })
                .build()

            cont.invokeOnCancellation {
                finished = true
                handler.removeCallbacks(progressRunnable)
                transformer.cancel()
            }

            transformer.start(composition, outputFile.absolutePath)
            handler.postDelayed(progressRunnable, 200L)
        }
    }
}
