package com.example.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ui.components.UnlimitedFreeBanner
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.StudioObsidian
import com.example.viewmodel.AiToolsViewModel

enum class AiLabMode(val routeKey: String, val label: String) {
    TEXT_TO_VIDEO("TEXT_TO_VIDEO", "Text to Video"),
    VIDEO_TO_ANIMATION("VIDEO_TO_ANIMATION", "Video to Animation"),
    TEXT_TO_AUDIO("TEXT_TO_AUDIO", "Text to Audio"),
    VIDEO_TO_AUDIO("VIDEO_TO_AUDIO", "Video to Audio")
}

@Composable
fun AiLabContainerScreen(
    initialTool: String,
    viewModel: AiToolsViewModel,
    onOpenInEditor: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedMode by remember {
        mutableStateOf(
            AiLabMode.entries.firstOrNull { it.routeKey == initialTool } ?: AiLabMode.TEXT_TO_VIDEO
        )
    }

    LaunchedEffect(initialTool) {
        AiLabMode.entries.firstOrNull { it.routeKey == initialTool }?.let {
            selectedMode = it
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
        ) {
            ScrollableTabRow(
                selectedTabIndex = AiLabMode.entries.indexOf(selectedMode),
                containerColor = StudioObsidian,
                contentColor = ElectricCoral,
                edgePadding = 12.dp
            ) {
                AiLabMode.entries.forEach { mode ->
                    Tab(
                        selected = selectedMode == mode,
                        onClick = { selectedMode = mode },
                        text = { Text(mode.label, style = MaterialTheme.typography.labelLarge) }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                UnlimitedFreeBanner(modifier = Modifier.padding(bottom = 14.dp))
                when (selectedMode) {
                    AiLabMode.TEXT_TO_VIDEO -> TextToVideoLabPanel(viewModel, onOpenInEditor)
                    AiLabMode.VIDEO_TO_ANIMATION -> VideoToAnimationLabPanel(viewModel, onOpenInEditor)
                    AiLabMode.TEXT_TO_AUDIO -> TextToAudioLabPanel(viewModel)
                    AiLabMode.VIDEO_TO_AUDIO -> VideoToAudioLabPanel(viewModel)
                }
            }
        }
    }
}
