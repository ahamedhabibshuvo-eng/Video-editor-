package com.example.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class ProbedMediaInfo(
    val title: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val mimeType: String
)

object MediaUtils {

    suspend fun probeMediaMetadata(context: Context, uri: Uri): ProbedMediaInfo =
        withContext(Dispatchers.IO) {
            val title = queryDisplayName(context, uri) ?: "Media Clip"
            val mimeType = context.contentResolver.getType(uri) ?: ""
            if (mimeType.startsWith("image/")) {
                return@withContext ProbedMediaInfo(
                    title = title,
                    durationMs = 4000L,
                    width = 1080,
                    height = 1080,
                    mimeType = mimeType
                )
            }
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val durationMs = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()
                    ?.coerceAtLeast(500L)
                    ?: 5000L
                val width = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull()
                    ?: 1280
                val height = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull()
                    ?: 720
                ProbedMediaInfo(
                    title = title,
                    durationMs = durationMs,
                    width = width,
                    height = height,
                    mimeType = mimeType.ifBlank { "video/mp4" }
                )
            } catch (_: Exception) {
                ProbedMediaInfo(
                    title = title,
                    durationMs = 5000L,
                    width = 1280,
                    height = 720,
                    mimeType = mimeType.ifBlank { "video/mp4" }
                )
            } finally {
                runCatching { retriever.release() }
            }
        }

    fun queryDisplayName(context: Context, uri: Uri): String? {
        if (uri.scheme == "file") {
            return uri.lastPathSegment
        }
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull()
    }

    suspend fun extractKeyframes(
        context: Context,
        uri: Uri,
        frameCount: Int,
        maxDimension: Int = 720
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<Bitmap>()
        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(1000L)
                ?: 4000L
            val safeCount = frameCount.coerceIn(1, 12)
            for (i in 0 until safeCount) {
                val fraction = if (safeCount == 1) 0.5 else i.toDouble() / (safeCount - 1).toDouble()
                val timeUs = ((durationMs * 1000L) * (0.05 + 0.90 * fraction)).toLong()
                val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (raw != null) {
                    frames.add(scaleBitmapDown(raw, maxDimension))
                }
            }
        } finally {
            runCatching { retriever.release() }
        }
        frames
    }

    fun scaleBitmapDown(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDimension && h <= maxDimension) return bitmap
        val ratio = if (w >= h) maxDimension.toFloat() / w else maxDimension.toFloat() / h
        val targetW = (w * ratio).toInt().coerceAtLeast(1)
        val targetH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    suspend fun saveBitmapToCacheFile(context: Context, bitmap: Bitmap, fileName: String): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "scene_frames").apply { mkdirs() }
            val file = File(dir, fileName)
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            file
        }

    suspend fun readUriBytesUnderLimit(
        context: Context,
        uri: Uri,
        maxBytes: Int = 18 * 1024 * 1024
    ): Pair<ByteArray, String>? = withContext(Dispatchers.IO) {
        val mime = context.contentResolver.getType(uri) ?: "audio/mp4"
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = input.readBytes()
            if (buffer.size > maxBytes) null else buffer
        } ?: return@withContext null
        bytes to mime
    }

    suspend fun readFileBytesUnderLimit(
        file: File,
        mimeType: String,
        maxBytes: Int = 18 * 1024 * 1024
    ): Pair<ByteArray, String>? = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() > maxBytes) return@withContext null
        file.readBytes() to mimeType
    }

    suspend fun exportToPublicMediaStore(
        context: Context,
        sourceFile: File,
        displayName: String,
        isVideo: Boolean
    ): Uri? = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return@withContext FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                sourceFile
            )
        }
        val resolver = context.contentResolver
        val collection = if (isVideo) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val mime = if (isVideo) "video/mp4" else {
            if (sourceFile.extension.equals("wav", ignoreCase = true)) "audio/wav" else "audio/mp4"
        }
        val relPath = if (isVideo) {
            "${Environment.DIRECTORY_MOVIES}/CineCut Studio"
        } else {
            "${Environment.DIRECTORY_MUSIC}/CineCut Studio"
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val itemUri = resolver.insert(collection, values) ?: return@withContext null
        runCatching {
            resolver.openOutputStream(itemUri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(itemUri, values, null, null)
            itemUri
        }.getOrElse {
            resolver.delete(itemUri, null, null)
            null
        }
    }

    fun shareFile(context: Context, file: File, isVideo: Boolean) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val mime = if (isVideo) "video/mp4" else "audio/*"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share ${file.name}"))
    }

    fun formatTimeMs(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val totalSeconds = clamped / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        val tenths = (clamped % 1000L) / 100L
        return "%02d:%02d.%d".format(minutes, seconds, tenths)
    }
}
