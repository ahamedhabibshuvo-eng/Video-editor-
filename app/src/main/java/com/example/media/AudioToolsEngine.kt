package com.example.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class AudioExtractionResult(
    val outputFile: File,
    val durationMs: Long,
    val waveformBars: List<Float>
)

enum class TtsVoiceLanguage(val label: String, val locale: Locale) {
    BENGALI("Bengali (বাংলা)", Locale("bn", "BD")),
    ENGLISH_US("English (US)", Locale.US),
    ENGLISH_UK("English (UK)", Locale.UK),
    HINDI("Hindi (हिन्दी)", Locale("hi", "IN")),
    ARABIC("Arabic (العربية)", Locale("ar", "SA")),
    SPANISH("Spanish (Español)", Locale("es", "ES"))
}

object AudioToolsEngine {

    @OptIn(UnstableApi::class)
    suspend fun extractAudioFromVideo(
        context: Context,
        videoUri: Uri,
        trimStartMs: Long = 0L,
        trimEndMs: Long = -1L,
        outputFile: File
    ): AudioExtractionResult = withContext(Dispatchers.IO) {
        outputFile.parentFile?.mkdirs()
        if (outputFile.exists()) outputFile.delete()

        val fastSuccess = runCatching {
            extractAudioMuxerFast(context, videoUri, trimStartMs, trimEndMs, outputFile)
        }.getOrDefault(false)

        if (!fastSuccess || !outputFile.exists() || outputFile.length() == 0L) {
            extractAudioViaTransformer(context, videoUri, trimStartMs, trimEndMs, outputFile)
        }

        val info = MediaUtils.probeMediaMetadata(context, Uri.fromFile(outputFile))
        val waveform = computeWaveformFromAudioFile(context, Uri.fromFile(outputFile))
        AudioExtractionResult(
            outputFile = outputFile,
            durationMs = info.durationMs,
            waveformBars = waveform
        )
    }

    private fun extractAudioMuxerFast(
        context: Context,
        videoUri: Uri,
        trimStartMs: Long,
        trimEndMs: Long,
        outputFile: File
    ): Boolean {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(context, videoUri, null)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = format
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) return false

            val mime = audioFormat.getString(MediaFormat.KEY_MIME).orEmpty()
            // MediaMuxer MPEG_4 handles AAC/mp4a directly; other codecs fall back to Transformer
            if (!mime.contains("mp4a", ignoreCase = true) && !mime.contains("aac", ignoreCase = true)) {
                return false
            }

            extractor.selectTrack(audioTrackIndex)
            if (trimStartMs > 0L) {
                extractor.seekTo(trimStartMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            }

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val dstTrack = muxer.addTrack(audioFormat)
            muxer.start()

            val buffer = ByteBuffer.allocate(256 * 1024)
            val info = MediaCodec.BufferInfo()
            val startUs = trimStartMs * 1000L
            val endUs = if (trimEndMs > trimStartMs) trimEndMs * 1000L else Long.MAX_VALUE
            var basePtsUs = -1L

            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs < startUs) {
                    extractor.advance()
                    continue
                }
                if (sampleTimeUs > endUs) break
                if (basePtsUs < 0L) basePtsUs = sampleTimeUs

                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = (sampleTimeUs - basePtsUs).coerceAtLeast(0L)
                info.flags = extractor.sampleFlags
                muxer.writeSampleData(dstTrack, buffer, info)
                extractor.advance()
            }
            muxer.stop()
            return true
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun extractAudioViaTransformer(
        context: Context,
        videoUri: Uri,
        trimStartMs: Long,
        trimEndMs: Long,
        outputFile: File
    ) = withContext(Dispatchers.Main) {
        val mediaBuilder = MediaItem.Builder().setUri(videoUri)
        if (trimStartMs > 0L || trimEndMs > trimStartMs) {
            val clipCfg = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(trimStartMs.coerceAtLeast(0L))
            if (trimEndMs > trimStartMs) {
                clipCfg.setEndPositionMs(trimEndMs)
            }
            mediaBuilder.setClippingConfiguration(clipCfg.build())
        }
        val edited = EditedMediaItem.Builder(mediaBuilder.build())
            .setRemoveVideo(true)
            .build()

        suspendCancellableCoroutine { cont ->
            val transformer = Transformer.Builder(context)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exception: ExportException
                    ) {
                        if (cont.isActive) cont.resumeWithException(exception)
                    }
                })
                .build()
            cont.invokeOnCancellation { transformer.cancel() }
            transformer.start(edited, outputFile.absolutePath)
        }
    }

    suspend fun computeWaveformFromAudioFile(
        context: Context,
        uri: Uri,
        barCount: Int = 44
    ): List<Float> = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        val amplitudes = MutableList(barCount) { 0.18f }
        try {
            extractor.setDataSource(context, uri, null)
            var audioIdx = -1
            var durationUs = 0L
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioIdx = i
                    durationUs = if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                        fmt.getLong(MediaFormat.KEY_DURATION)
                    } else 5_000_000L
                    break
                }
            }
            if (audioIdx >= 0 && durationUs > 0L) {
                extractor.selectTrack(audioIdx)
                val stepUs = (durationUs / barCount).coerceAtLeast(10_000L)
                val buf = ByteBuffer.allocate(32 * 1024)
                for (b in 0 until barCount) {
                    extractor.seekTo(b * stepUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    val read = extractor.readSampleData(buf, 0)
                    if (read > 0) {
                        var sum = 0L
                        val sampleLimit = minOf(read, 512)
                        for (j in 0 until sampleLimit) {
                            sum += kotlin.math.abs(buf.get(j).toInt())
                        }
                        val norm = (sum.toFloat() / (sampleLimit * 128f)).coerceIn(0.12f, 1.0f)
                        amplitudes[b] = norm
                    }
                }
            }
        } catch (_: Exception) {
            // Keep default waveform shape
        } finally {
            runCatching { extractor.release() }
        }
        amplitudes
    }

    suspend fun synthesizeTextToAudioFile(
        context: Context,
        text: String,
        language: TtsVoiceLanguage,
        pitch: Float,
        speechRate: Float,
        outputFile: File
    ): File = withContext(Dispatchers.Main) {
        require(text.isNotBlank()) { "Please enter text to synthesize audio." }
        outputFile.parentFile?.mkdirs()
        if (outputFile.exists()) outputFile.delete()

        suspendCancellableCoroutine { cont ->
            var tts: TextToSpeech? = null
            val utteranceId = "tts_${UUID.randomUUID()}"

            tts = TextToSpeech(context.applicationContext) { status ->
                val engine = tts
                if (status != TextToSpeech.SUCCESS || engine == null) {
                    if (cont.isActive) {
                        cont.resumeWithException(IllegalStateException("Text-to-Speech engine unavailable on this device."))
                    }
                    return@TextToSpeech
                }

                val langResult = engine.setLanguage(language.locale)
                if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.setLanguage(Locale.US)
                }
                engine.setPitch(pitch.coerceIn(0.5f, 1.8f))
                engine.setSpeechRate(speechRate.coerceIn(0.5f, 2.0f))

                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) = Unit
                    override fun onDone(id: String?) {
                        if (id == utteranceId) {
                            Handler(Looper.getMainLooper()).post {
                                engine.shutdown()
                                if (cont.isActive) cont.resume(outputFile)
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        if (id == utteranceId) {
                            Handler(Looper.getMainLooper()).post {
                                engine.shutdown()
                                if (cont.isActive) {
                                    cont.resumeWithException(IllegalStateException("Audio synthesis failed."))
                                }
                            }
                        }
                    }

                    override fun onError(id: String?, errorCode: Int) {
                        if (id == utteranceId) {
                            Handler(Looper.getMainLooper()).post {
                                engine.shutdown()
                                if (cont.isActive) {
                                    cont.resumeWithException(IllegalStateException("Audio synthesis error code: $errorCode"))
                                }
                            }
                        }
                    }
                })

                val res = engine.synthesizeToFile(text, Bundle(), outputFile, utteranceId)
                if (res != TextToSpeech.SUCCESS) {
                    engine.shutdown()
                    if (cont.isActive) {
                        cont.resumeWithException(IllegalStateException("Failed to start Text-to-Speech file synthesis."))
                    }
                }
            }

            cont.invokeOnCancellation {
                tts?.stop()
                tts?.shutdown()
            }
        }
    }
}
