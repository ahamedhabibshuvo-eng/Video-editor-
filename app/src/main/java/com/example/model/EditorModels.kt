package com.example.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class MediaKind {
    VIDEO,
    IMAGE
}

@Serializable
enum class AspectRatioPreset(
    val label: String,
    val widthPx: Int,
    val heightPx: Int,
    val displayRatio: Float
) {
    LANDSCAPE_16_9("16:9", 1280, 720, 16f / 9f),
    PORTRAIT_9_16("9:16", 720, 1280, 9f / 16f),
    SQUARE_1_1("1:1", 720, 720, 1f),
    SOCIAL_4_5("4:5", 720, 900, 4f / 5f)
}

@Serializable
enum class ColorFilterPreset(val label: String) {
    NONE("Original"),
    CINEMA_WARM("Cinema Warm"),
    CYBER_NEON("Cyber Neon"),
    VINTAGE_FILM("Vintage Film"),
    NOIR_BW("Noir B&W"),
    SEPIA("Sepia"),
    COOL_TEAL("Cool Teal"),
    HIGH_CONTRAST("Punchy HDR"),
    CARTOON_POP("Cartoon Pop")
}

@Serializable
enum class ClipAnimationPreset(val label: String) {
    NONE("None"),
    KEN_BURNS_ZOOM_IN("Zoom In"),
    KEN_BURNS_ZOOM_OUT("Zoom Out"),
    PAN_LEFT("Pan Left"),
    PAN_RIGHT("Pan Right"),
    SLIDE_IN_BOTTOM("Slide Up"),
    BOUNCE_POP("Bounce Pop"),
    PULSE_BEAT("Pulse Beat"),
    SPIN_REVEAL("Spin Reveal")
}

@Serializable
enum class OverlayAnimationStyle(val label: String) {
    NONE("Static"),
    FADE("Fade In/Out"),
    SLIDE_UP("Slide Up"),
    POP_BOUNCE("Pop Bounce"),
    TYPEWRITER("Typewriter"),
    PULSE("Pulse Glow")
}

@Serializable
enum class OverlayBackgroundStyle(val label: String) {
    NONE("Transparent"),
    PILL_DARK("Dark Pill"),
    NEON_CYAN("Neon Cyan"),
    CINEMA_GOLD("Cinema Gold")
}

@Serializable
enum class SubtitleStyle(val label: String) {
    CLASSIC_PILL("Classic Pill"),
    CINEMA_GOLD("Cinema Gold"),
    NEON_CYAN("Neon Cyan"),
    BOLD_OUTLINE("Bold Outline")
}

@Serializable
enum class VideoToAnimationStyle(
    val label: String,
    val promptInstruction: String,
    val isOnDeviceInstant: Boolean = false
) {
    ANIME_GHIBLI(
        "AI Anime Studio",
        "Transform this video frame into a lush hand-painted Studio Anime style illustration with vibrant cel-shading, expressive lighting, and crisp line art while preserving the exact subject, pose, and composition."
    ),
    PIXAR_3D(
        "AI 3D Animation",
        "Transform this video frame into a stylized 3D animated movie frame with smooth subsurface scattering, cinematic rim lighting, and rich tactile textures while keeping the exact composition and subject."
    ),
    COMIC_INK(
        "AI Comic Ink",
        "Transform this video frame into a dynamic graphic novel comic illustration with bold ink outlines, halftone shading, and vivid pop-art colors while keeping the exact subject."
    ),
    WATERCOLOR_DREAM(
        "AI Watercolor",
        "Transform this video frame into an expressive watercolor painting animation frame with soft pigment bleeds, textured paper grain, and luminous highlights while preserving the scene."
    ),
    CYBERPUNK_NEON(
        "AI Neon Cyber",
        "Transform this video frame into a futuristic cyberpunk animated frame with glowing cyan and coral neon edges, rain-slick reflections, and dramatic synthwave atmosphere while keeping the subject intact."
    ),
    INSTANT_CEL_FILTER(
        "Instant Cel-Shade",
        "Fast on-device cel-shaded cartoon animation effect.",
        isOnDeviceInstant = true
    )
}

@Serializable
data class TimelineClip(
    val id: String = UUID.randomUUID().toString(),
    val uriString: String,
    val mediaType: MediaKind = MediaKind.VIDEO,
    val title: String = "Clip",
    val sourceDurationMs: Long = 5000L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 5000L,
    val speed: Float = 1.0f,
    val rotationDegrees: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val muteAudio: Boolean = false,
    val volume: Float = 1.0f,
    val colorFilter: ColorFilterPreset = ColorFilterPreset.NONE,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val animationPreset: ClipAnimationPreset = ClipAnimationPreset.NONE
) {
    val effectiveDurationMs: Long
        get() = ((trimEndMs - trimStartMs).coerceAtLeast(300L) / speed.coerceIn(0.25f, 3.0f)).toLong()
}

@Serializable
data class TextOverlayItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val startMs: Long = 0L,
    val endMs: Long = 3000L,
    val colorHex: Long = 0xFFFFFFFF,
    val fontSizeSp: Float = 26f,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.25f,
    val animationStyle: OverlayAnimationStyle = OverlayAnimationStyle.POP_BOUNCE,
    val backgroundStyle: OverlayBackgroundStyle = OverlayBackgroundStyle.PILL_DARK
)

@Serializable
data class SubtitleSegment(
    val id: String = UUID.randomUUID().toString(),
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val translatedText: String? = null,
    val style: SubtitleStyle = SubtitleStyle.CLASSIC_PILL
)

@Serializable
data class AudioTrackItem(
    val id: String = UUID.randomUUID().toString(),
    val uriString: String,
    val title: String,
    val durationMs: Long = 5000L,
    val volume: Float = 0.85f,
    val loopToFit: Boolean = true
)

@Serializable
data class VideoProjectState(
    val projectId: String = UUID.randomUUID().toString(),
    val title: String = "Untitled Cut",
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.LANDSCAPE_16_9,
    val clips: List<TimelineClip> = emptyList(),
    val overlays: List<TextOverlayItem> = emptyList(),
    val subtitles: List<SubtitleSegment> = emptyList(),
    val audioTracks: List<AudioTrackItem> = emptyList(),
    val showTranslatedSubtitles: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    val totalDurationMs: Long
        get() = clips.sumOf { it.effectiveDurationMs }
}

data class StoryboardScene(
    val index: Int,
    val visualPrompt: String,
    val narrationText: String,
    val subtitleText: String,
    val animationPreset: ClipAnimationPreset,
    val durationSeconds: Int
)

data class StoryboardPlan(
    val title: String,
    val scenes: List<StoryboardScene>
)
