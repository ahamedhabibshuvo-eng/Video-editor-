package com.example.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.OverlaySettings
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.TextureOverlay
import com.example.model.AspectRatioPreset
import com.example.model.ClipAnimationPreset
import com.example.model.ColorFilterPreset
import com.example.model.OverlayAnimationStyle
import com.example.model.OverlayBackgroundStyle
import com.example.model.SubtitleSegment
import com.example.model.SubtitleStyle
import com.example.model.TextOverlayItem
import com.example.model.TimelineClip
import com.google.common.collect.ImmutableList
import kotlin.math.abs
import kotlin.math.sin

@OptIn(UnstableApi::class)
object VideoEditorEffects {

    fun buildClipVideoEffects(
        clip: TimelineClip,
        aspectRatio: AspectRatioPreset,
        includePresentation: Boolean = true
    ): List<Effect> {
        val effects = mutableListOf<Effect>()

        // 1. Rotation & Flip
        val scaleX = if (clip.flipHorizontal) -1f else 1f
        val scaleY = if (clip.flipVertical) -1f else 1f
        if (clip.rotationDegrees != 0 || clip.flipHorizontal || clip.flipVertical) {
            effects.add(
                ScaleAndRotateTransformation.Builder()
                    .setRotationDegrees(clip.rotationDegrees.toFloat())
                    .setScale(scaleX, scaleY)
                    .build()
            )
        }

        // 2. Color Filter Presets
        when (clip.colorFilter) {
            ColorFilterPreset.NONE -> Unit
            ColorFilterPreset.CINEMA_WARM -> {
                effects.add(
                    RgbAdjustment.Builder()
                        .setRedScale(1.16f)
                        .setGreenScale(1.03f)
                        .setBlueScale(0.86f)
                        .build()
                )
                effects.add(Contrast(0.12f))
            }
            ColorFilterPreset.CYBER_NEON -> {
                effects.add(
                    HslAdjustment.Builder()
                        .adjustSaturation(38f)
                        .build()
                )
                effects.add(
                    RgbAdjustment.Builder()
                        .setRedScale(1.08f)
                        .setGreenScale(0.95f)
                        .setBlueScale(1.24f)
                        .build()
                )
                effects.add(Contrast(0.22f))
            }
            ColorFilterPreset.VINTAGE_FILM -> {
                effects.add(
                    HslAdjustment.Builder()
                        .adjustSaturation(-28f)
                        .adjustLightness(4f)
                        .build()
                )
                effects.add(
                    RgbAdjustment.Builder()
                        .setRedScale(1.12f)
                        .setGreenScale(1.04f)
                        .setBlueScale(0.82f)
                        .build()
                )
            }
            ColorFilterPreset.NOIR_BW -> {
                effects.add(RgbFilter.createGrayscaleFilter())
                effects.add(Contrast(0.25f))
            }
            ColorFilterPreset.SEPIA -> {
                effects.add(RgbFilter.createGrayscaleFilter())
                effects.add(
                    RgbAdjustment.Builder()
                        .setRedScale(1.20f)
                        .setGreenScale(1.02f)
                        .setBlueScale(0.75f)
                        .build()
                )
            }
            ColorFilterPreset.COOL_TEAL -> {
                effects.add(
                    RgbAdjustment.Builder()
                        .setRedScale(0.88f)
                        .setGreenScale(1.06f)
                        .setBlueScale(1.18f)
                        .build()
                )
            }
            ColorFilterPreset.HIGH_CONTRAST -> {
                effects.add(Contrast(0.32f))
                effects.add(HslAdjustment.Builder().adjustSaturation(22f).build())
            }
            ColorFilterPreset.CARTOON_POP -> {
                effects.add(Contrast(0.45f))
                effects.add(
                    HslAdjustment.Builder()
                        .adjustSaturation(55f)
                        .adjustLightness(6f)
                        .build()
                )
            }
        }

        // 3. Manual Color Grading Sliders
        if (abs(clip.contrast) > 0.01f) {
            effects.add(Contrast(clip.contrast.coerceIn(-0.8f, 0.8f)))
        }
        if (abs(clip.brightness) > 0.01f || abs(clip.saturation) > 0.01f) {
            effects.add(
                HslAdjustment.Builder()
                    .adjustLightness((clip.brightness * 60f).coerceIn(-60f, 60f))
                    .adjustSaturation((clip.saturation * 80f).coerceIn(-90f, 90f))
                    .build()
            )
        }

        // 4. Keyframe Motion Animations (GL MatrixTransformation)
        val clipDurUs = (clip.effectiveDurationMs * 1000L).coerceAtLeast(1_000_000L)
        if (clip.animationPreset != ClipAnimationPreset.NONE) {
            effects.add(buildMotionTransformation(clip.animationPreset, clipDurUs))
        }

        // 5. Output Aspect Ratio & Resolution Framing
        if (includePresentation) {
            effects.add(
                Presentation.createForWidthAndHeight(
                    aspectRatio.widthPx,
                    aspectRatio.heightPx,
                    Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
                )
            )
        }

        return effects
    }

    fun buildMotionTransformation(
        preset: ClipAnimationPreset,
        durationUs: Long
    ): MatrixTransformation {
        return MatrixTransformation { presentationTimeUs ->
            val matrix = Matrix()
            val t = (presentationTimeUs.toFloat() / durationUs.toFloat()).coerceIn(0f, 1f)
            when (preset) {
                ClipAnimationPreset.NONE -> Unit
                ClipAnimationPreset.KEN_BURNS_ZOOM_IN -> {
                    val s = 1.0f + 0.24f * t
                    matrix.postScale(s, s)
                }
                ClipAnimationPreset.KEN_BURNS_ZOOM_OUT -> {
                    val s = 1.24f - 0.24f * t
                    matrix.postScale(s, s)
                }
                ClipAnimationPreset.PAN_LEFT -> {
                    matrix.postScale(1.18f, 1.18f)
                    matrix.postTranslate(0.14f - 0.28f * t, 0f)
                }
                ClipAnimationPreset.PAN_RIGHT -> {
                    matrix.postScale(1.18f, 1.18f)
                    matrix.postTranslate(-0.14f + 0.28f * t, 0f)
                }
                ClipAnimationPreset.SLIDE_IN_BOTTOM -> {
                    val ease = (t / 0.28f).coerceIn(0f, 1f)
                    val inv = 1f - ease
                    matrix.postTranslate(0f, -0.45f * inv * inv)
                }
                ClipAnimationPreset.BOUNCE_POP -> {
                    val phase = (t * 4f).coerceAtMost(1f)
                    val bounce = 0.85f + 0.15f * phase + 0.08f * sin(phase * Math.PI.toFloat())
                    matrix.postScale(bounce, bounce)
                }
                ClipAnimationPreset.PULSE_BEAT -> {
                    val pulse = 1.04f + 0.06f * sin(t * 6f * Math.PI.toFloat())
                    matrix.postScale(pulse, pulse)
                }
                ClipAnimationPreset.SPIN_REVEAL -> {
                    val intro = (t / 0.35f).coerceIn(0f, 1f)
                    val angle = (1f - intro) * 18f
                    val scale = 0.82f + 0.18f * intro
                    matrix.postScale(scale, scale)
                    matrix.postRotate(angle)
                }
            }
            matrix
        }
    }

    fun buildGlobalOverlayEffect(
        aspectRatio: AspectRatioPreset,
        overlays: List<TextOverlayItem>,
        subtitles: List<SubtitleSegment>,
        useTranslatedSubtitles: Boolean
    ): OverlayEffect? {
        if (overlays.isEmpty() && subtitles.isEmpty()) return null
        val bitmapOverlay = TimelineCanvasOverlay(
            width = aspectRatio.widthPx,
            height = aspectRatio.heightPx,
            overlays = overlays,
            subtitles = subtitles,
            useTranslatedSubtitles = useTranslatedSubtitles
        )
        return OverlayEffect(listOf<TextureOverlay>(bitmapOverlay))
    }

    private class TimelineCanvasOverlay(
        private val width: Int,
        private val height: Int,
        private val overlays: List<TextOverlayItem>,
        private val subtitles: List<SubtitleSegment>,
        private val useTranslatedSubtitles: Boolean
    ) : BitmapOverlay() {

        private val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        private val canvas = Canvas(bitmap)
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = Color.BLACK
        }
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        override fun getBitmap(presentationTimeUs: Long): Bitmap {
            bitmap.eraseColor(Color.TRANSPARENT)
            val timeMs = presentationTimeUs / 1000L

            // Draw active animated Text Overlays
            for (overlay in overlays) {
                if (timeMs in overlay.startMs..overlay.endMs && overlay.text.isNotBlank()) {
                    drawAnimatedOverlay(overlay, timeMs)
                }
            }

            // Draw active Subtitles near bottom center
            val activeSub = subtitles.lastOrNull { timeMs in it.startMs..it.endMs }
            if (activeSub != null) {
                val displayText = if (useTranslatedSubtitles && !activeSub.translatedText.isNullOrBlank()) {
                    activeSub.translatedText
                } else {
                    activeSub.text
                }
                if (displayText.isNotBlank()) {
                    drawSubtitle(displayText, activeSub.style)
                }
            }

            return bitmap
        }

        override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
            return StaticOverlaySettings.Builder().build()
        }

        private fun drawAnimatedOverlay(overlay: TextOverlayItem, timeMs: Long) {
            val dur = (overlay.endMs - overlay.startMs).coerceAtLeast(300L).toFloat()
            val progress = ((timeMs - overlay.startMs).toFloat() / dur).coerceIn(0f, 1f)

            var alpha = 255
            var scale = 1f
            var yOffset = 0f
            var visibleText = overlay.text

            when (overlay.animationStyle) {
                OverlayAnimationStyle.NONE -> Unit
                OverlayAnimationStyle.FADE -> {
                    val fadeIn = (progress / 0.2f).coerceIn(0f, 1f)
                    val fadeOut = ((1f - progress) / 0.2f).coerceIn(0f, 1f)
                    alpha = (255 * minOf(fadeIn, fadeOut)).toInt()
                }
                OverlayAnimationStyle.SLIDE_UP -> {
                    val intro = (progress / 0.25f).coerceIn(0f, 1f)
                    yOffset = (1f - intro) * 55f
                    alpha = (255 * intro).toInt()
                }
                OverlayAnimationStyle.POP_BOUNCE -> {
                    val intro = (progress / 0.22f).coerceIn(0f, 1f)
                    scale = 0.65f + 0.35f * intro + 0.14f * sin(intro * Math.PI.toFloat())
                }
                OverlayAnimationStyle.TYPEWRITER -> {
                    val chars = ((progress * 1.4f).coerceIn(0f, 1f) * overlay.text.length)
                        .toInt()
                        .coerceIn(1, overlay.text.length)
                    visibleText = overlay.text.substring(0, chars)
                }
                OverlayAnimationStyle.PULSE -> {
                    scale = 1f + 0.08f * sin(progress * 6f * Math.PI.toFloat())
                }
            }

            val cx = width * overlay.xFraction.coerceIn(0.15f, 0.85f)
            val cy = height * overlay.yFraction.coerceIn(0.12f, 0.88f) + yOffset

            val scaledSize = (overlay.fontSizeSp * (width / 720f) * 1.35f) * scale
            textPaint.textSize = scaledSize
            strokePaint.textSize = scaledSize

            val textW = textPaint.measureText(visibleText)
            val padX = 28f
            val padY = 18f
            val rect = RectF(
                cx - textW / 2f - padX,
                cy - scaledSize - padY / 2f,
                cx + textW / 2f + padX,
                cy + padY * 1.1f
            )

            when (overlay.backgroundStyle) {
                OverlayBackgroundStyle.NONE -> Unit
                OverlayBackgroundStyle.PILL_DARK -> {
                    bgPaint.color = Color.argb((195 * (alpha / 255f)).toInt(), 11, 13, 20)
                    canvas.drawRoundRect(rect, 22f, 22f, bgPaint)
                }
                OverlayBackgroundStyle.NEON_CYAN -> {
                    bgPaint.color = Color.argb((210 * (alpha / 255f)).toInt(), 0, 175, 210)
                    canvas.drawRoundRect(rect, 22f, 22f, bgPaint)
                }
                OverlayBackgroundStyle.CINEMA_GOLD -> {
                    bgPaint.color = Color.argb((220 * (alpha / 255f)).toInt(), 255, 183, 77)
                    canvas.drawRoundRect(rect, 22f, 22f, bgPaint)
                }
            }

            strokePaint.alpha = alpha
            textPaint.color = overlay.colorHex.toInt()
            textPaint.alpha = alpha
            canvas.drawText(visibleText, cx, cy, strokePaint)
            canvas.drawText(visibleText, cx, cy, textPaint)
        }

        private fun drawSubtitle(text: String, style: SubtitleStyle) {
            val fontSize = 30f * (width / 720f)
            textPaint.textSize = fontSize
            strokePaint.textSize = fontSize

            val cx = width / 2f
            val cy = height * 0.86f
            val lines = wrapText(text, width * 0.82f, textPaint)
            val lineHeight = fontSize * 1.28f
            val totalH = lines.size * lineHeight
            val topY = cy - totalH + lineHeight

            val maxW = lines.maxOfOrNull { textPaint.measureText(it) } ?: 0f
            val bgRect = RectF(
                cx - maxW / 2f - 28f,
                topY - fontSize - 10f,
                cx + maxW / 2f + 28f,
                topY + (lines.size - 1) * lineHeight + 22f
            )

            when (style) {
                SubtitleStyle.CLASSIC_PILL -> {
                    bgPaint.color = Color.argb(200, 11, 13, 20)
                    canvas.drawRoundRect(bgRect, 18f, 18f, bgPaint)
                    textPaint.color = Color.WHITE
                }
                SubtitleStyle.CINEMA_GOLD -> {
                    bgPaint.color = Color.argb(170, 10, 10, 14)
                    canvas.drawRoundRect(bgRect, 14f, 14f, bgPaint)
                    textPaint.color = Color.rgb(255, 214, 79)
                }
                SubtitleStyle.NEON_CYAN -> {
                    bgPaint.color = Color.argb(185, 8, 24, 38)
                    canvas.drawRoundRect(bgRect, 18f, 18f, bgPaint)
                    textPaint.color = Color.rgb(0, 229, 255)
                }
                SubtitleStyle.BOLD_OUTLINE -> {
                    textPaint.color = Color.WHITE
                }
            }

            strokePaint.alpha = 240
            textPaint.alpha = 255
            lines.forEachIndexed { idx, line ->
                val y = topY + idx * lineHeight
                canvas.drawText(line, cx, y, strokePaint)
                canvas.drawText(line, cx, y, textPaint)
            }
        }

        private fun wrapText(text: String, maxWidth: Float, paint: Paint): List<String> {
            val words = text.split(" ")
            val lines = mutableListOf<String>()
            var current = StringBuilder()
            for (word in words) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current = StringBuilder(candidate)
                } else {
                    if (current.isNotEmpty()) lines.add(current.toString())
                    current = StringBuilder(word)
                }
            }
            if (current.isNotEmpty()) lines.add(current.toString())
            return if (lines.isEmpty()) listOf(text) else lines
        }
    }
}
