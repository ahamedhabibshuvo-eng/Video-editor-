package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.model.AspectRatioPreset
import com.example.model.ClipAnimationPreset
import com.example.model.StoryboardPlan
import com.example.model.StoryboardScene
import com.example.model.SubtitleSegment
import com.example.model.VideoToAnimationStyle
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "StudioAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_GEN_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class StudioAiRepository {

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private val storyboardSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short creative title for the generated video"),
            "scenes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "visualPrompt" to Schema.string(description = "Detailed English visual prompt for generating this scene image"),
                        "narrationText" to Schema.string(description = "Voiceover narration line matching user prompt language"),
                        "subtitleText" to Schema.string(description = "Short crisp subtitle caption for the scene"),
                        "motionType" to Schema.enumeration(
                            values = listOf("ZOOM_IN", "ZOOM_OUT", "PAN_LEFT", "PAN_RIGHT", "BOUNCE"),
                            description = "Camera animation movement for this scene"
                        ),
                        "durationSeconds" to Schema.integer(description = "Scene duration in seconds between 3 and 6")
                    )
                ),
                description = "Sequential storyboard scenes"
            )
        )
    )

    private fun storyboardConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = storyboardSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryStoryboardModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = storyboardConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackStoryboardModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = storyboardConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val subtitleSchema = Schema.obj(
        properties = mapOf(
            "segments" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "startMs" to Schema.integer(description = "Start time in milliseconds"),
                        "endMs" to Schema.integer(description = "End time in milliseconds"),
                        "text" to Schema.string(description = "Transcribed or translated subtitle text")
                    )
                ),
                description = "Ordered list of subtitle segments"
            )
        )
    )

    private fun subtitleConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = subtitleSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primarySubtitleModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = subtitleConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackSubtitleModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = subtitleConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryScriptModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            }
        )
    }

    private val fallbackScriptModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    private fun createImageGenModel(aspectRatio: AspectRatioPreset): GenerativeModel {
        val apiAspect = when (aspectRatio) {
            AspectRatioPreset.LANDSCAPE_16_9 -> AspectRatio.LANDSCAPE_16x9
            AspectRatioPreset.PORTRAIT_9_16 -> AspectRatio.PORTRAIT_9x16
            AspectRatioPreset.SQUARE_1_1 -> AspectRatio.SQUARE_1x1
            AspectRatioPreset.SOCIAL_4_5 -> AspectRatio.PORTRAIT_3x4
        }
        return Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(apiAspect)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )
    }

    private val defaultImageEditModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    suspend fun generateVideoStoryboard(
        userPrompt: String,
        visualStyle: String,
        sceneCount: Int
    ): StoryboardPlan {
        val instruction = """
            Create a cohesive $sceneCount-scene video storyboard for the user's idea:
            "$userPrompt"
            Visual style: $visualStyle.
            For each scene, write:
            - visualPrompt: vivid, detailed visual image description in English including the $visualStyle style, lighting, and camera angle, with NO embedded text.
            - narrationText: engaging voiceover line in the same language as the user's prompt (if Bengali, write natural Bengali; if English, write natural English).
            - subtitleText: concise subtitle caption (max 12 words) matching the narration.
            - motionType: one of ZOOM_IN, ZOOM_OUT, PAN_LEFT, PAN_RIGHT, BOUNCE.
            - durationSeconds: integer between 3 and 5.
        """.trimIndent()

        val jsonString = runWithFallback(primaryStoryboardModel, fallbackStoryboardModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(instruction).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty storyboard.")
        }

        val root = JSONObject(jsonString)
        val title = root.optString("title", "AI Story Video").ifBlank { "AI Story Video" }
        val scenesJson = root.getJSONArray("scenes")
        val scenes = (0 until scenesJson.length()).map { i ->
            val item = scenesJson.getJSONObject(i)
            val motion = when (item.optString("motionType", "ZOOM_IN")) {
                "ZOOM_OUT" -> ClipAnimationPreset.KEN_BURNS_ZOOM_OUT
                "PAN_LEFT" -> ClipAnimationPreset.PAN_LEFT
                "PAN_RIGHT" -> ClipAnimationPreset.PAN_RIGHT
                "BOUNCE" -> ClipAnimationPreset.BOUNCE_POP
                else -> ClipAnimationPreset.KEN_BURNS_ZOOM_IN
            }
            StoryboardScene(
                index = i,
                visualPrompt = item.getString("visualPrompt"),
                narrationText = item.optString("narrationText", ""),
                subtitleText = item.optString("subtitleText", ""),
                animationPreset = motion,
                durationSeconds = item.optInt("durationSeconds", 4).coerceIn(3, 6)
            )
        }
        return StoryboardPlan(title = title, scenes = scenes)
    }

    suspend fun generateSceneImage(
        visualPrompt: String,
        aspectRatio: AspectRatioPreset
    ): Bitmap {
        val model = createImageGenModel(aspectRatio)
        return withTimeout(IMAGE_GEN_TIMEOUT_MS) {
            val response = model.generateContent(visualPrompt)
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image ?: throw IllegalStateException("No image returned for scene.")
        }
    }

    suspend fun stylizeFrameToAnimation(
        frameBitmap: Bitmap,
        style: VideoToAnimationStyle,
        customInstruction: String = ""
    ): Bitmap {
        val prompt = buildString {
            append(style.promptInstruction)
            if (customInstruction.isNotBlank()) {
                append(" Additional direction: ")
                append(customInstruction.trim())
            }
        }
        return withTimeout(IMAGE_GEN_TIMEOUT_MS) {
            val response = defaultImageEditModel.generateContent(
                content {
                    image(frameBitmap)
                    text(prompt)
                }
            )
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image ?: throw IllegalStateException("No stylized animation frame returned.")
        }
    }

    suspend fun generateSubtitlesFromMedia(
        mediaBytes: ByteArray,
        mimeType: String,
        durationMs: Long,
        targetLanguage: String
    ): List<SubtitleSegment> {
        val prompt = content {
            inlineData(mediaBytes, mimeType)
            text(
                "Listen carefully to the speech in this media (duration ~${durationMs}ms) and generate accurate timestamped subtitle segments in $targetLanguage. Each segment should have startMs, endMs (between 0 and $durationMs), and crisp subtitle text."
            )
        }

        val jsonString = runWithFallback(primarySubtitleModel, fallbackSubtitleModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned empty subtitles.")
        }

        val root = JSONObject(jsonString)
        val array = root.getJSONArray("segments")
        return (0 until array.length()).mapNotNull { idx ->
            val obj = array.getJSONObject(idx)
            val text = obj.optString("text", "").trim()
            if (text.isEmpty()) return@mapNotNull null
            val start = obj.optLong("startMs", idx * 2000L).coerceAtLeast(0L)
            val end = obj.optLong("endMs", start + 2000L).coerceAtLeast(start + 400L)
            SubtitleSegment(
                startMs = start,
                endMs = end,
                text = text
            )
        }
    }

    suspend fun translateSubtitles(
        subtitles: List<SubtitleSegment>,
        targetLanguage: String
    ): List<SubtitleSegment> {
        if (subtitles.isEmpty()) return emptyList()
        val inputSummary = subtitles.joinToString("\n") {
            "[${it.startMs}-${it.endMs}] ${it.text}"
        }
        val prompt = """
            Translate each subtitle line below into natural $targetLanguage while preserving the exact startMs and endMs timestamps:
            $inputSummary
        """.trimIndent()

        val jsonString = runWithFallback(primarySubtitleModel, fallbackSubtitleModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        val root = JSONObject(jsonString)
        val array = root.getJSONArray("segments")
        return subtitles.mapIndexed { index, original ->
            val translated = if (index < array.length()) {
                array.getJSONObject(index).optString("text", original.text)
            } else {
                original.text
            }
            original.copy(translatedText = translated)
        }
    }

    suspend fun generateVoiceoverScript(
        topic: String,
        tone: String,
        language: String,
        onStreamChunk: (String) -> Unit
    ): String {
        val prompt = """
            Write a punchy, ready-to-narrate video voiceover script about:
            "$topic"
            Tone: $tone. Language: $language.
            Output ONLY the spoken narration script (around 45 to 90 words), without stage directions or brackets, so it sounds natural when spoken aloud by a voice synthesizer.
        """.trimIndent()

        return runWithFallback(primaryScriptModel, fallbackScriptModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onStreamChunk(buffer.toString())
                }
            }
            buffer.toString().trim()
        }
    }
}
