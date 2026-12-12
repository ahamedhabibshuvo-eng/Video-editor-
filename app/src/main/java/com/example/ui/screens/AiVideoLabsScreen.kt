package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.media.MediaUtils
import com.example.media.TtsVoiceLanguage
import com.example.model.AspectRatioPreset
import com.example.model.VideoToAnimationStyle
import com.example.ui.components.SimpleMp4PlayerCard
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.ErrorRose
import com.example.ui.theme.MintEmerald
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.AiToolsViewModel
import com.example.viewmodel.TextToVideoUiState
import com.example.viewmodel.VideoToAnimUiState
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TextToVideoLabPanel(
    viewModel: AiToolsViewModel,
    onOpenInEditor: (String) -> Unit
) {
    val state by viewModel.textToVideoState.collectAsStateWithLifecycle()

    var prompt by remember { mutableStateOf("") }
    var selectedStyle by remember { mutableStateOf("Cinematic") }
    var selectedAspect by remember { mutableStateOf(AspectRatioPreset.LANDSCAPE_16_9) }
    var sceneCount by remember { mutableIntStateOf(3) }
    var includeVoiceover by remember { mutableStateOf(true) }
    var voiceLanguage by remember { mutableStateOf(TtsVoiceLanguage.BENGALI) }

    val styles = listOf("Cinematic", "3D Animation", "Anime", "Realistic", "Cyberpunk", "Watercolor")
    val samplePrompts = listOf(
        "ঢাকার রাতের বৃষ্টিতে নিয়ন আলোয় ভরা শহর ও রিকশার যাত্রা",
        "A futuristic astronaut exploring a glowing bioluminescent jungle"
    )

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = "Text to Video AI",
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            text = "Type a story or prompt in Bengali or English. Gemini writes scenes, generates art, adds motion & voiceover, and exports a real MP4.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )

        OutlinedTextField(
            value = prompt,
            onValueChange = { prompt = it },
            label = { Text("Describe your video scene or story...") },
            minLines = 3,
            maxLines = 5,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("t2v_prompt_input")
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            samplePrompts.forEachIndexed { idx, sample ->
                FilterChip(
                    selected = false,
                    onClick = { prompt = sample },
                    label = { Text(if (idx == 0) "Sample (বাংলা)" else "Sample (EN)") }
                )
            }
        }

        Text("Visual Style", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            styles.forEach { st ->
                FilterChip(
                    selected = selectedStyle == st,
                    onClick = { selectedStyle = st },
                    label = { Text(st) }
                )
            }
        }

        Text("Aspect Ratio", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                AspectRatioPreset.LANDSCAPE_16_9,
                AspectRatioPreset.PORTRAIT_9_16,
                AspectRatioPreset.SQUARE_1_1
            ).forEach { aspect ->
                FilterChip(
                    selected = selectedAspect == aspect,
                    onClick = { selectedAspect = aspect },
                    label = { Text(aspect.label) }
                )
            }
        }

        Text("Scenes: $sceneCount", style = MaterialTheme.typography.labelLarge)
        Slider(
            value = sceneCount.toFloat(),
            onValueChange = { sceneCount = it.toInt() },
            valueRange = 2f..5f,
            steps = 2
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Auto AI Voiceover Narration", style = MaterialTheme.typography.titleSmall)
                Text("Adds spoken narration & subtitles", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
            Switch(checked = includeVoiceover, onCheckedChange = { includeVoiceover = it })
        }

        if (includeVoiceover) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(TtsVoiceLanguage.BENGALI, TtsVoiceLanguage.ENGLISH_US, TtsVoiceLanguage.HINDI).forEach { lang ->
                    FilterChip(
                        selected = voiceLanguage == lang,
                        onClick = { voiceLanguage = lang },
                        label = { Text(lang.label) }
                    )
                }
            }
        }

        Button(
            onClick = {
                viewModel.generateTextToVideo(
                    prompt = prompt,
                    visualStyle = selectedStyle,
                    aspectRatio = selectedAspect,
                    sceneCount = sceneCount,
                    includeVoiceover = includeVoiceover,
                    voiceLanguage = voiceLanguage
                )
            },
            enabled = state !is TextToVideoUiState.Generating && prompt.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = ElectricCoral),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("t2v_generate_btn")
        ) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Generate Video (Unlimited)", fontWeight = FontWeight.Bold)
        }

        when (val s = state) {
            is TextToVideoUiState.Generating -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = StudioCard,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .border(1.dp, StudioBorder, RoundedCornerShape(16.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
                        Text(s.status, style = MaterialTheme.typography.bodyMedium, color = CyberCyan)
                    }
                }
            }
            is TextToVideoUiState.Success -> {
                SimpleMp4PlayerCard(file = s.outputFile, title = s.title)
                if (s.sceneThumbPaths.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(s.sceneThumbPaths) { path ->
                            AsyncImage(
                                model = File(path),
                                contentDescription = "Generated scene frame",
                                modifier = Modifier
                                    .size(84.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onOpenInEditor(s.projectId) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open in Editor")
                    }
                    OutlinedButton(
                        onClick = { viewModel.shareFile(s.outputFile, isVideo = true) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share MP4")
                    }
                }
            }
            is TextToVideoUiState.Error -> {
                Text(s.message, color = ErrorRose, style = MaterialTheme.typography.bodyMedium)
            }
            TextToVideoUiState.Idle -> Unit
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoToAnimationLabPanel(
    viewModel: AiToolsViewModel,
    onOpenInEditor: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.videoToAnimState.collectAsStateWithLifecycle()

    var pickedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var pickedVideoInfo by remember { mutableStateOf("") }
    var selectedStyle by remember { mutableStateOf(VideoToAnimationStyle.ANIME_GHIBLI) }
    var frameCount by remember { mutableFloatStateOf(4f) }
    var keepOriginalAudio by remember { mutableStateOf(true) }
    var customDirection by remember { mutableStateOf("") }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedVideoUri = uri
            scope.launch {
                val info = MediaUtils.probeMediaMetadata(context, uri)
                pickedVideoInfo = "${info.title} • ${MediaUtils.formatTimeMs(info.durationMs)}"
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = "Video to Animation",
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            text = "Convert any live video into Anime, 3D Pixar, Comic Ink, Watercolor, Neon Cyber, or Instant Cel-Shade animation.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )

        OutlinedButton(
            onClick = {
                videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("v2a_pick_video_btn")
        ) {
            Icon(Icons.Default.VideoLibrary, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (pickedVideoUri == null) "Select Source Video" else pickedVideoInfo)
        }

        Text("Animation Style", style = MaterialTheme.typography.labelLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            VideoToAnimationStyle.entries.forEach { st ->
                FilterChip(
                    selected = selectedStyle == st,
                    onClick = { selectedStyle = st },
                    label = { Text(st.label) }
                )
            }
        }

        if (!selectedStyle.isOnDeviceInstant) {
            Text(
                "AI Animated Keyframes: ${frameCount.toInt()} scenes",
                style = MaterialTheme.typography.labelLarge
            )
            Slider(
                value = frameCount,
                onValueChange = { frameCount = it },
                valueRange = 3f..6f,
                steps = 2
            )
            OutlinedTextField(
                value = customDirection,
                onValueChange = { customDirection = it },
                label = { Text("Optional style details (e.g. cherry blossoms, glowing eyes)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Preserve Original Video Audio", style = MaterialTheme.typography.titleSmall)
            Switch(checked = keepOriginalAudio, onCheckedChange = { keepOriginalAudio = it })
        }

        Button(
            onClick = {
                pickedVideoUri?.let { uri ->
                    viewModel.convertVideoToAnimation(
                        videoUri = uri,
                        style = selectedStyle,
                        frameCount = frameCount.toInt(),
                        customInstruction = customDirection,
                        keepOriginalAudio = keepOriginalAudio
                    )
                }
            },
            enabled = pickedVideoUri != null && state !is VideoToAnimUiState.Processing,
            colors = ButtonDefaults.buttonColors(containerColor = CyberCyan),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("v2a_convert_btn")
        ) {
            Icon(Icons.Default.Animation, contentDescription = null, tint = com.example.ui.theme.StudioObsidian)
            Spacer(Modifier.width(8.dp))
            Text(
                "Transform to Animation",
                color = com.example.ui.theme.StudioObsidian,
                fontWeight = FontWeight.Bold
            )
        }

        when (val s = state) {
            is VideoToAnimUiState.Processing -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = StudioCard,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .border(1.dp, StudioBorder, RoundedCornerShape(16.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
                        Text(s.status, style = MaterialTheme.typography.bodyMedium, color = CyberCyan)
                    }
                }
            }
            is VideoToAnimUiState.Success -> {
                SimpleMp4PlayerCard(file = s.outputFile, title = "Animated Video Ready")
                if (s.stylizedThumbPaths.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(s.stylizedThumbPaths) { path ->
                            AsyncImage(
                                model = File(path),
                                contentDescription = "Animated frame",
                                modifier = Modifier
                                    .size(84.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onOpenInEditor(s.projectId) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open in Editor")
                    }
                    OutlinedButton(
                        onClick = { viewModel.shareFile(s.outputFile, isVideo = true) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share MP4")
                    }
                }
            }
            is VideoToAnimUiState.Error -> {
                Text(s.message, color = ErrorRose, style = MaterialTheme.typography.bodyMedium)
            }
            VideoToAnimUiState.Idle -> Unit
        }
    }
}
