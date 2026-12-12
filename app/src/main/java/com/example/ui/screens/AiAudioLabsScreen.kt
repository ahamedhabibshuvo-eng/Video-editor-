package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.media.MediaUtils
import com.example.media.TtsVoiceLanguage
import com.example.ui.components.AudioWaveformPlayerCard
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ErrorRose
import com.example.ui.theme.MintEmerald
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.AiToolsViewModel
import com.example.viewmodel.TextToAudioUiState
import com.example.viewmodel.VideoToAudioUiState
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TextToAudioLabPanel(
    viewModel: AiToolsViewModel
) {
    val state by viewModel.textToAudioState.collectAsStateWithLifecycle()

    var scriptText by remember { mutableStateOf("") }
    var aiTopic by remember { mutableStateOf("") }
    var selectedLang by remember { mutableStateOf(TtsVoiceLanguage.BENGALI) }
    var pitch by remember { mutableFloatStateOf(1.0f) }
    var rate by remember { mutableFloatStateOf(1.0f) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = "Text to Audio Studio",
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            text = "Write narration scripts with AI or type your own text in Bengali or English to synthesize unlimited WAV audio files.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = aiTopic,
                onValueChange = { aiTopic = it },
                label = { Text("AI Script Topic (optional)") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            OutlinedButton(
                onClick = {
                    viewModel.generateAiVoiceoverScript(
                        topic = aiTopic,
                        tone = "Engaging & Clear",
                        languageLabel = selectedLang.label
                    ) { updated -> scriptText = updated }
                },
                enabled = aiTopic.isNotBlank() && state !is TextToAudioUiState.WritingScript
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("AI Write")
            }
        }

        OutlinedTextField(
            value = scriptText,
            onValueChange = { scriptText = it },
            label = { Text("Voiceover Text") },
            minLines = 4,
            maxLines = 7,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("t2a_text_input")
        )

        Text("Voice Language", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TtsVoiceLanguage.entries.forEach { lang ->
                FilterChip(
                    selected = selectedLang == lang,
                    onClick = { selectedLang = lang },
                    label = { Text(lang.label) }
                )
            }
        }

        Text("Pitch: ${"%.2f".format(pitch)}x", style = MaterialTheme.typography.labelMedium)
        Slider(value = pitch, onValueChange = { pitch = it }, valueRange = 0.6f..1.5f)

        Text("Speed: ${"%.2f".format(rate)}x", style = MaterialTheme.typography.labelMedium)
        Slider(value = rate, onValueChange = { rate = it }, valueRange = 0.6f..1.6f)

        Button(
            onClick = {
                viewModel.synthesizeTextToAudio(
                    text = scriptText,
                    language = selectedLang,
                    pitch = pitch,
                    speechRate = rate
                )
            },
            enabled = scriptText.isNotBlank() && state !is TextToAudioUiState.Synthesizing,
            colors = ButtonDefaults.buttonColors(containerColor = MintEmerald),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("t2a_synthesize_btn")
        ) {
            Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = StudioObsidian)
            Spacer(Modifier.width(8.dp))
            Text("Generate Audio File", color = StudioObsidian, fontWeight = FontWeight.Bold)
        }

        when (val s = state) {
            is TextToAudioUiState.WritingScript -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Writing AI script...", color = CyberCyan)
                }
            }
            is TextToAudioUiState.Synthesizing -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(s.status, color = MintEmerald)
                }
            }
            is TextToAudioUiState.Success -> {
                AudioWaveformPlayerCard(
                    file = s.outputFile,
                    waveformBars = s.waveformBars,
                    durationMs = s.durationMs,
                    accentColor = MintEmerald
                )
                OutlinedButton(
                    onClick = { viewModel.shareFile(s.outputFile, isVideo = false) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share Audio WAV")
                }
            }
            is TextToAudioUiState.Error -> {
                Text(s.message, color = ErrorRose, style = MaterialTheme.typography.bodyMedium)
            }
            TextToAudioUiState.Idle -> Unit
        }
    }
}

@Composable
fun VideoToAudioLabPanel(
    viewModel: AiToolsViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.videoToAudioState.collectAsStateWithLifecycle()

    var pickedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var videoTitle by remember { mutableStateOf("") }
    var totalDurationMs by remember { mutableLongStateOf(5000L) }
    var trimRange by remember { mutableStateOf(0f..5000f) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedVideoUri = uri
            scope.launch {
                val info = MediaUtils.probeMediaMetadata(context, uri)
                videoTitle = info.title
                totalDurationMs = info.durationMs.coerceAtLeast(1000L)
                trimRange = 0f..totalDurationMs.toFloat()
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = "Video to Audio Extractor",
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            text = "Extract clean M4A audio from any video clip with precision trim range and waveform preview.",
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
                .testTag("v2audio_pick_btn")
        ) {
            Icon(Icons.Default.VideoLibrary, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(
                if (pickedVideoUri == null) "Choose Video File"
                else "$videoTitle (${MediaUtils.formatTimeMs(totalDurationMs)})"
            )
        }

        if (pickedVideoUri != null) {
            Text(
                text = "Extract Range: ${MediaUtils.formatTimeMs(trimRange.start.toLong())} - ${MediaUtils.formatTimeMs(trimRange.endInclusive.toLong())}",
                style = MaterialTheme.typography.labelMedium,
                color = AmberGold
            )
            RangeSlider(
                value = trimRange,
                onValueChange = { trimRange = it },
                valueRange = 0f..totalDurationMs.toFloat()
            )
        }

        Button(
            onClick = {
                pickedVideoUri?.let { uri ->
                    viewModel.extractAudioFromVideo(
                        videoUri = uri,
                        trimStartMs = trimRange.start.toLong(),
                        trimEndMs = trimRange.endInclusive.toLong()
                    )
                }
            },
            enabled = pickedVideoUri != null && state !is VideoToAudioUiState.Extracting,
            colors = ButtonDefaults.buttonColors(containerColor = AmberGold),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("v2audio_extract_btn")
        ) {
            Icon(Icons.Default.AudioFile, contentDescription = null, tint = StudioObsidian)
            Spacer(Modifier.width(8.dp))
            Text("Extract Audio (M4A)", color = StudioObsidian, fontWeight = FontWeight.Bold)
        }

        when (val s = state) {
            is VideoToAudioUiState.Extracting -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(s.status, color = AmberGold)
                }
            }
            is VideoToAudioUiState.Success -> {
                AudioWaveformPlayerCard(
                    file = s.outputFile,
                    waveformBars = s.waveformBars,
                    durationMs = s.durationMs,
                    accentColor = AmberGold
                )
                OutlinedButton(
                    onClick = { viewModel.shareFile(s.outputFile, isVideo = false) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share Extracted M4A")
                }
            }
            is VideoToAudioUiState.Error -> {
                Text(s.message, color = ErrorRose, style = MaterialTheme.typography.bodyMedium)
            }
            VideoToAudioUiState.Idle -> Unit
        }
    }
}
