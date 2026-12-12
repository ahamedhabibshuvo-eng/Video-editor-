package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import com.example.media.MediaUtils
import com.example.media.VideoEditorEffects
import com.example.model.AspectRatioPreset
import com.example.model.ClipAnimationPreset
import com.example.model.ColorFilterPreset
import com.example.model.MediaKind
import com.example.model.TimelineClip
import com.example.ui.components.StudioVideoPreview
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.MintEmerald
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioCardElevated
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.EditorToolTab
import com.example.viewmodel.ExportUiState
import com.example.viewmodel.VideoEditorViewModel

@OptIn(UnstableApi::class)
@Composable
fun VideoEditorScreen(
    projectId: String?,
    viewModel: VideoEditorViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(projectId) {
        viewModel.loadProject(projectId)
    }

    val project by viewModel.projectState.collectAsStateWithLifecycle()
    val selectedClipId by viewModel.selectedClipId.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val subtitleAiState by viewModel.subtitleAiState.collectAsStateWithLifecycle()

    val selectedClip = project.clips.firstOrNull { it.id == selectedClipId } ?: project.clips.firstOrNull()
    var showAspectMenu by remember { mutableStateOf(false) }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris ->
        viewModel.addMediaUris(uris)
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.attachAudioUri(uri)
        }
    }

    val previewEffects = remember(
        selectedClip?.id,
        selectedClip?.rotationDegrees,
        selectedClip?.flipHorizontal,
        selectedClip?.flipVertical,
        selectedClip?.colorFilter,
        selectedClip?.brightness,
        selectedClip?.contrast,
        selectedClip?.saturation,
        selectedClip?.animationPreset,
        project.aspectRatio
    ) {
        if (selectedClip == null) emptyList()
        else VideoEditorEffects.buildClipVideoEffects(
            clip = selectedClip,
            aspectRatio = project.aspectRatio,
            includePresentation = false
        )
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
            // Top Studio Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = project.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${project.clips.size} clips • ${MediaUtils.formatTimeMs(project.totalDurationMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }

                Box {
                    OutlinedButton(onClick = { showAspectMenu = true }) {
                        Text(project.aspectRatio.label)
                    }
                    DropdownMenu(
                        expanded = showAspectMenu,
                        onDismissRequest = { showAspectMenu = false }
                    ) {
                        AspectRatioPreset.entries.forEach { preset ->
                            DropdownMenuItem(
                                text = { Text("${preset.label} (${preset.widthPx}x${preset.heightPx})") },
                                onClick = {
                                    viewModel.updateAspectRatio(preset)
                                    showAspectMenu = false
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.width(8.dp))

                Button(
                    onClick = { viewModel.exportProject() },
                    enabled = project.clips.isNotEmpty() && exportState !is ExportUiState.Exporting,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCoral),
                    modifier = Modifier.testTag("editor_export_btn")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Export")
                }
            }

            // Video Monitor Preview
            StudioVideoPreview(
                uriString = selectedClip?.uriString,
                mediaType = selectedClip?.mediaType ?: MediaKind.VIDEO,
                aspectRatio = project.aspectRatio.displayRatio,
                videoEffects = previewEffects,
                trimStartMs = selectedClip?.trimStartMs ?: 0L,
                trimEndMs = selectedClip?.trimEndMs ?: 0L,
                speed = selectedClip?.speed ?: 1f,
                muteAudio = selectedClip?.muteAudio ?: false,
                volume = selectedClip?.volume ?: 1f,
                overlays = project.overlays,
                subtitles = project.subtitles,
                showTranslatedSubtitles = project.showTranslatedSubtitles,
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .height(230.dp)
            )

            Spacer(Modifier.height(10.dp))

            // Timeline Strip
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(project.clips, key = { it.id }) { clip ->
                    TimelineClipChip(
                        clip = clip,
                        selected = clip.id == selectedClip?.id,
                        onClick = { viewModel.selectClip(clip.id) }
                    )
                }
                item {
                    Surface(
                        modifier = Modifier
                            .height(58.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                mediaPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            }
                            .testTag("timeline_add_clip_chip"),
                        shape = RoundedCornerShape(12.dp),
                        color = StudioCardElevated
                    ) {
                        Box(
                            modifier = Modifier
                                .border(1.dp, CyberCyan.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Add, contentDescription = "Add clip", tint = CyberCyan)
                                Spacer(Modifier.width(4.dp))
                                Text("Add", color = CyberCyan, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Tool Tabs
            ScrollableTabRow(
                selectedTabIndex = EditorToolTab.entries.indexOf(selectedTab),
                containerColor = StudioObsidian,
                contentColor = ElectricCoral,
                edgePadding = 12.dp
            ) {
                EditorToolTab.entries.forEach { tab ->
                    Tab(
                        selected = selectedTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        text = { Text(tab.label, style = MaterialTheme.typography.labelLarge) }
                    )
                }
            }

            // Active Tool Panel
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                when (selectedTab) {
                    EditorToolTab.CLIPS -> ClipsToolPanel(
                        selectedClip = selectedClip,
                        onAddClips = {
                            mediaPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        onMoveLeft = { viewModel.moveSelectedClip(-1) },
                        onMoveRight = { viewModel.moveSelectedClip(1) },
                        onSplit = { viewModel.splitSelectedClipMidpoint() },
                        onDuplicate = { viewModel.duplicateSelectedClip() },
                        onDelete = { viewModel.removeSelectedClip() }
                    )
                    EditorToolTab.TRANSFORM -> TransformSpeedPanel(selectedClip, viewModel)
                    EditorToolTab.FILTERS -> FiltersColorPanel(selectedClip, viewModel)
                    EditorToolTab.ANIMATION -> ClipAnimationPanel(selectedClip, viewModel)
                    EditorToolTab.OVERLAYS -> TextOverlaysPanel(project, viewModel)
                    EditorToolTab.SUBTITLES -> SubtitlesToolPanel(project, subtitleAiState, viewModel)
                    EditorToolTab.AUDIO -> AudioToolPanel(
                        clip = selectedClip,
                        project = project,
                        onPickAudioTrack = { audioPicker.launch(arrayOf("audio/*")) },
                        viewModel = viewModel
                    )
                }
            }
        }
    }

    // Export Dialogs
    when (val state = exportState) {
        is ExportUiState.Exporting -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Exporting MP4 Video") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        LinearProgressIndicator(
                            progress = { state.progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(state.status, style = MaterialTheme.typography.bodyMedium)
                    }
                },
                confirmButton = {}
            )
        }
        is ExportUiState.Success -> {
            AlertDialog(
                onDismissRequest = { viewModel.dismissExportState() },
                icon = { Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MintEmerald) },
                title = { Text("Video Exported") },
                text = {
                    Text(
                        "Saved watermark-free MP4 (${state.file.name}) to Movies/CineCut Studio and your Library.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Button(onClick = { viewModel.shareExportedFile(state.file) }) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share MP4")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.dismissExportState() }) {
                        Text("Done")
                    }
                }
            )
        }
        is ExportUiState.Error -> {
            AlertDialog(
                onDismissRequest = { viewModel.dismissExportState() },
                title = { Text("Export Issue") },
                text = { Text(state.message) },
                confirmButton = {
                    TextButton(onClick = { viewModel.dismissExportState() }) {
                        Text("OK")
                    }
                }
            )
        }
        ExportUiState.Idle -> Unit
    }
}

@Composable
private fun TimelineClipChip(
    clip: TimelineClip,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .height(58.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) ElectricCoral.copy(alpha = 0.22f) else StudioCard
    ) {
        Column(
            modifier = Modifier
                .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) ElectricCoral else StudioBorder,
                    shape = RoundedCornerShape(12.dp)
                )
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = clip.title,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 110.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = MediaUtils.formatTimeMs(clip.effectiveDurationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = CyberCyan
                )
                if (clip.colorFilter != ColorFilterPreset.NONE) {
                    Text("FLT", style = MaterialTheme.typography.labelSmall, color = AmberGold)
                }
                if (clip.animationPreset != ClipAnimationPreset.NONE) {
                    Text("ANIM", style = MaterialTheme.typography.labelSmall, color = MintEmerald)
                }
            }
        }
    }
}
