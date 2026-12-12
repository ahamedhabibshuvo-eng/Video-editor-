package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.media.MediaUtils
import com.example.model.ClipAnimationPreset
import com.example.model.ColorFilterPreset
import com.example.model.OverlayAnimationStyle
import com.example.model.OverlayBackgroundStyle
import com.example.model.SubtitleStyle
import com.example.model.TimelineClip
import com.example.model.VideoProjectState
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.ErrorRose
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.SubtitleAiUiState
import com.example.viewmodel.VideoEditorViewModel

@Composable
fun ClipsToolPanel(
    selectedClip: TimelineClip?,
    onAddClips: () -> Unit,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onSplit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onAddClips,
                modifier = Modifier
                    .weight(1f)
                    .testTag("editor_add_clips_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Add Video / Photo")
            }
            OutlinedButton(
                onClick = onSplit,
                enabled = selectedClip != null,
                modifier = Modifier.testTag("editor_split_btn")
            ) {
                Icon(Icons.Default.ContentCut, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Split")
            }
        }
        if (selectedClip != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onMoveLeft, modifier = Modifier.weight(1f)) {
                    Text("< Move")
                }
                OutlinedButton(onClick = onMoveRight, modifier = Modifier.weight(1f)) {
                    Text("Move >")
                }
                OutlinedButton(onClick = onDuplicate, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate", modifier = Modifier.size(16.dp))
                }
                OutlinedButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRose)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete clip", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransformSpeedPanel(
    clip: TimelineClip?,
    viewModel: VideoEditorViewModel
) {
    if (clip == null) {
        Text("Select a clip to trim, rotate, or adjust speed.", color = TextSecondary)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val maxDur = clip.sourceDurationMs.coerceAtLeast(1000L).toFloat()
        var range by remember(clip.id, clip.trimStartMs, clip.trimEndMs) {
            mutableStateOf(clip.trimStartMs.toFloat()..clip.trimEndMs.toFloat().coerceAtLeast(400f))
        }
        Text(
            text = "Trim: ${MediaUtils.formatTimeMs(range.start.toLong())} - ${MediaUtils.formatTimeMs(range.endInclusive.toLong())}",
            style = MaterialTheme.typography.labelMedium,
            color = CyberCyan
        )
        RangeSlider(
            value = range,
            onValueChange = { range = it },
            valueRange = 0f..maxDur,
            onValueChangeFinished = {
                viewModel.updateTrim(range.start.toLong(), range.endInclusive.toLong())
            }
        )

        Text("Speed: ${"%.2f".format(clip.speed)}x", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.5f, 0.75f, 1.0f, 1.5f, 2.0f, 3.0f).forEach { spd ->
                FilterChip(
                    selected = kotlin.math.abs(clip.speed - spd) < 0.05f,
                    onClick = { viewModel.updateSpeed(spd) },
                    label = { Text("${spd}x") }
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { viewModel.rotateSelectedClip90() },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("${clip.rotationDegrees}°")
            }
            OutlinedButton(
                onClick = { viewModel.toggleFlipHorizontal() },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Flip, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (clip.flipHorizontal) "Flipped H" else "Flip H")
            }
            OutlinedButton(
                onClick = { viewModel.toggleFlipVertical() },
                modifier = Modifier.weight(1f)
            ) {
                Text(if (clip.flipVertical) "Flipped V" else "Flip V")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FiltersColorPanel(
    clip: TimelineClip?,
    viewModel: VideoEditorViewModel
) {
    if (clip == null) {
        Text("Select a clip to apply filters and color grading.", color = TextSecondary)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Color Presets", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ColorFilterPreset.entries.forEach { preset ->
                FilterChip(
                    selected = clip.colorFilter == preset,
                    onClick = { viewModel.updateColorFilter(preset) },
                    label = { Text(preset.label) }
                )
            }
        }
        Text("Brightness (${"%.2f".format(clip.brightness)})", style = MaterialTheme.typography.labelMedium)
        Slider(
            value = clip.brightness,
            onValueChange = { viewModel.updateColorGrading(it, clip.contrast, clip.saturation) },
            valueRange = -0.5f..0.5f
        )
        Text("Contrast (${"%.2f".format(clip.contrast)})", style = MaterialTheme.typography.labelMedium)
        Slider(
            value = clip.contrast,
            onValueChange = { viewModel.updateColorGrading(clip.brightness, it, clip.saturation) },
            valueRange = -0.5f..0.5f
        )
        Text("Saturation (${"%.2f".format(clip.saturation)})", style = MaterialTheme.typography.labelMedium)
        Slider(
            value = clip.saturation,
            onValueChange = { viewModel.updateColorGrading(clip.brightness, clip.contrast, it) },
            valueRange = -0.9f..0.9f
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClipAnimationPanel(
    clip: TimelineClip?,
    viewModel: VideoEditorViewModel
) {
    if (clip == null) {
        Text("Select a clip to apply motion & keyframe animations.", color = TextSecondary)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Clip Motion & Keyframe Presets", style = MaterialTheme.typography.labelLarge)
        Text(
            "Applied smoothly with GPU matrix shaders during export.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ClipAnimationPreset.entries.forEach { preset ->
                FilterChip(
                    selected = clip.animationPreset == preset,
                    onClick = { viewModel.updateClipAnimation(preset) },
                    label = { Text(preset.label) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TextOverlaysPanel(
    project: VideoProjectState,
    viewModel: VideoEditorViewModel
) {
    var overlayText by remember { mutableStateOf("") }
    var selectedAnim by remember { mutableStateOf(OverlayAnimationStyle.POP_BOUNCE) }
    var selectedBg by remember { mutableStateOf(OverlayBackgroundStyle.PILL_DARK) }
    var selectedColor by remember { mutableStateOf(0xFFFFFFFF) }
    var yPos by remember { mutableFloatStateOf(0.25f) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = overlayText,
            onValueChange = { overlayText = it },
            label = { Text("Animated Title / Sticker Text") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OverlayAnimationStyle.entries.forEach { anim ->
                FilterChip(
                    selected = selectedAnim == anim,
                    onClick = { selectedAnim = anim },
                    label = { Text(anim.label) }
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OverlayBackgroundStyle.entries.forEach { bg ->
                FilterChip(
                    selected = selectedBg == bg,
                    onClick = { selectedBg = bg },
                    label = { Text(bg.label) }
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(0xFFFFFFFFL, 0xFFFF5E57L, 0xFF00E5FFL, 0xFFFFB74DL).forEach { hex ->
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(hex))
                        .border(
                            width = if (selectedColor == hex) 2.5.dp else 1.dp,
                            color = if (selectedColor == hex) Color.White else StudioBorder,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { selectedColor = hex }
                )
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = {
                    val end = project.totalDurationMs.coerceAtLeast(3000L)
                    viewModel.addTextOverlay(
                        text = overlayText,
                        startMs = 0L,
                        endMs = end,
                        colorHex = selectedColor,
                        animationStyle = selectedAnim,
                        backgroundStyle = selectedBg,
                        yFraction = yPos
                    )
                    overlayText = ""
                },
                enabled = overlayText.isNotBlank()
            ) {
                Text("Add Overlay")
            }
        }

        project.overlays.forEach { item ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = StudioCard,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.text, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${item.animationStyle.label} • ${MediaUtils.formatTimeMs(item.startMs)} - ${MediaUtils.formatTimeMs(item.endMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    IconButton(onClick = { viewModel.removeTextOverlay(item.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove overlay", tint = ErrorRose)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubtitlesToolPanel(
    project: VideoProjectState,
    aiState: SubtitleAiUiState,
    viewModel: VideoEditorViewModel
) {
    var manualSub by remember { mutableStateOf("") }
    var subStyle by remember { mutableStateOf(SubtitleStyle.CLASSIC_PILL) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { viewModel.generateAiSubtitles("Bengali and English (match spoken language)") },
                enabled = aiState !is SubtitleAiUiState.Loading,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_auto_subtitles_btn")
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("AI Auto-Subtitle")
            }
            OutlinedButton(
                onClick = { viewModel.translateSubtitles("Bengali") },
                enabled = project.subtitles.isNotEmpty() && aiState !is SubtitleAiUiState.Loading
            ) {
                Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Translate BN")
            }
        }

        when (aiState) {
            is SubtitleAiUiState.Loading -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text(aiState.status, style = MaterialTheme.typography.bodyMedium, color = CyberCyan)
                }
            }
            is SubtitleAiUiState.Error -> {
                Text(aiState.message, style = MaterialTheme.typography.bodyMedium, color = ErrorRose)
            }
            SubtitleAiUiState.Idle -> Unit
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubtitleStyle.entries.forEach { st ->
                FilterChip(
                    selected = subStyle == st,
                    onClick = {
                        subStyle = st
                        viewModel.updateSubtitleStyle(st)
                    },
                    label = { Text(st.label) }
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = manualSub,
                onValueChange = { manualSub = it },
                label = { Text("Add manual subtitle line") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            Button(
                onClick = {
                    val start = project.subtitles.lastOrNull()?.endMs ?: 0L
                    val end = (start + 2500L).coerceAtMost(project.totalDurationMs.coerceAtLeast(start + 2500L))
                    viewModel.addManualSubtitle(manualSub, start, end, subStyle)
                    manualSub = ""
                },
                enabled = manualSub.isNotBlank()
            ) {
                Icon(Icons.Default.Subtitles, contentDescription = "Add subtitle")
            }
        }

        if (project.subtitles.any { !it.translatedText.isNullOrBlank() }) {
            OutlinedButton(onClick = { viewModel.toggleTranslatedSubtitles() }) {
                Text(
                    if (project.showTranslatedSubtitles) "Showing Translated Subtitles"
                    else "Showing Original Subtitles"
                )
            }
        }

        project.subtitles.forEach { sub ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = StudioCard,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${MediaUtils.formatTimeMs(sub.startMs)} -> ${MediaUtils.formatTimeMs(sub.endMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberGold
                        )
                        Text(sub.text, style = MaterialTheme.typography.bodyMedium)
                        if (!sub.translatedText.isNullOrBlank()) {
                            Text(sub.translatedText, style = MaterialTheme.typography.bodyMedium, color = CyberCyan)
                        }
                    }
                    IconButton(onClick = { viewModel.removeSubtitle(sub.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete subtitle", tint = ErrorRose)
                    }
                }
            }
        }
    }
}

@Composable
fun AudioToolPanel(
    clip: TimelineClip?,
    project: VideoProjectState,
    onPickAudioTrack: () -> Unit,
    viewModel: VideoEditorViewModel
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (clip != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Clip Original Audio", style = MaterialTheme.typography.titleSmall)
                OutlinedButton(onClick = { viewModel.toggleMuteClip() }) {
                    Icon(
                        imageVector = if (clip.muteAudio) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (clip.muteAudio) "Muted" else "Unmuted")
                }
            }
            if (!clip.muteAudio) {
                Slider(
                    value = clip.volume,
                    onValueChange = { viewModel.updateClipVolume(it) },
                    valueRange = 0f..1f
                )
            }
        }

        Button(
            onClick = onPickAudioTrack,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("editor_add_audio_btn")
        ) {
            Icon(Icons.Default.MusicNote, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Add Music / Voiceover Track")
        }

        project.audioTracks.forEach { track ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = StudioCard,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = CyberCyan)
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(track.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            MediaUtils.formatTimeMs(track.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    IconButton(onClick = { viewModel.removeAudioTrack(track.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove audio track", tint = ErrorRose)
                    }
                }
            }
        }
    }
}
