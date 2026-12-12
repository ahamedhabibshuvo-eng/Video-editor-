package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.ProjectEntity
import com.example.media.MediaUtils
import com.example.ui.components.StudioToolCard
import com.example.ui.components.UnlimitedFreeBanner
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.ErrorRose
import com.example.ui.theme.MintEmerald
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletPulse
import com.example.viewmodel.StudioHomeViewModel

@Composable
fun StudioHomeScreen(
    viewModel: StudioHomeViewModel,
    onOpenEditor: (String?) -> Unit,
    onOpenAiLab: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val projects by viewModel.projects.collectAsStateWithLifecycle()

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.createProjectFromUris(uris) { projectId ->
                onOpenEditor(projectId)
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .border(1.dp, StudioBorder, RoundedCornerShape(24.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_studio_hero_1797104151963),
                        contentDescription = "CineCut Studio Backdrop",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        StudioObsidian.copy(alpha = 0.35f),
                                        StudioObsidian.copy(alpha = 0.92f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "CineCut Studio",
                            style = MaterialTheme.typography.displaySmall,
                            color = Color.White
                        )
                        Text(
                            text = "Pro Video Editing, Keyframe Animations, Text-to-Video & AI Audio",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    mediaPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCoral),
                                modifier = Modifier.testTag("home_new_project_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("New Video Project", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            item {
                UnlimitedFreeBanner()
            }

            item {
                Text(
                    text = "AI & Animation Studio",
                    style = MaterialTheme.typography.headlineSmall
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StudioToolCard(
                            title = "Text to Video",
                            subtitle = "Turn text prompts into animated MP4 stories",
                            badge = "UNLIMITED",
                            icon = Icons.Default.AutoAwesome,
                            accentStart = ElectricCoral,
                            accentEnd = AmberGold,
                            testTag = "card_text_to_video",
                            onClick = { onOpenAiLab("TEXT_TO_VIDEO") },
                            modifier = Modifier.weight(1f)
                        )
                        StudioToolCard(
                            title = "Video to Animation",
                            subtitle = "Anime, 3D, Comic & Instant Cel-Shade",
                            badge = "UNLIMITED",
                            icon = Icons.Default.Animation,
                            accentStart = CyberCyan,
                            accentEnd = VioletPulse,
                            testTag = "card_video_to_animation",
                            onClick = { onOpenAiLab("VIDEO_TO_ANIMATION") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StudioToolCard(
                            title = "Text to Audio",
                            subtitle = "AI scripts + multilingual voiceovers",
                            badge = "UNLIMITED",
                            icon = Icons.Default.RecordVoiceOver,
                            accentStart = MintEmerald,
                            accentEnd = CyberCyan,
                            testTag = "card_text_to_audio",
                            onClick = { onOpenAiLab("TEXT_TO_AUDIO") },
                            modifier = Modifier.weight(1f)
                        )
                        StudioToolCard(
                            title = "Video to Audio",
                            subtitle = "Extract trimmed M4A audio & waveforms",
                            badge = "UNLIMITED",
                            icon = Icons.Default.AudioFile,
                            accentStart = AmberGold,
                            accentEnd = ElectricCoral,
                            testTag = "card_video_to_audio",
                            onClick = { onOpenAiLab("VIDEO_TO_AUDIO") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    StudioToolCard(
                        title = "Timeline Editor & AI Subtitles",
                        subtitle = "Trim, split, speed, color filters, keyframe motion & auto-subtitles",
                        badge = "ALL FREE",
                        icon = Icons.Default.Subtitles,
                        accentStart = VioletPulse,
                        accentEnd = ElectricCoral,
                        testTag = "card_timeline_editor",
                        onClick = { onOpenEditor(null) }
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Recent Projects",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "${projects.size} saved",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                }
            }

            if (projects.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = StudioCard,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .border(1.dp, StudioBorder, RoundedCornerShape(18.dp))
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MovieCreation,
                                contentDescription = null,
                                tint = CyberCyan,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "No saved projects yet",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Tap 'New Video Project' or launch Text-to-Video to create your first cut.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else {
                items(projects, key = { it.id }) { project ->
                    ProjectRowCard(
                        project = project,
                        onOpen = { onOpenEditor(project.id) },
                        onDelete = { viewModel.deleteProject(project.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ProjectRowCard(
    project: ProjectEntity,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(16.dp),
        color = StudioCard
    ) {
        Row(
            modifier = Modifier
                .border(1.dp, StudioBorder, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ElectricCoral.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.MovieCreation,
                    contentDescription = project.title,
                    tint = ElectricCoral
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${project.clipCount} clips • ${MediaUtils.formatTimeMs(project.durationMs)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete project",
                    tint = ErrorRose
                )
            }
        }
    }
}
