package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ExportedMediaEntity
import com.example.media.MediaUtils
import com.example.ui.components.AudioWaveformPlayerCard
import com.example.ui.components.SimpleMp4PlayerCard
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.ErrorRose
import com.example.ui.theme.MintEmerald
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.StudioHomeViewModel
import java.io.File

@Composable
fun MediaLibraryScreen(
    viewModel: StudioHomeViewModel,
    modifier: Modifier = Modifier
) {
    val exports by viewModel.exportedMedia.collectAsStateWithLifecycle()
    var previewItem by remember { mutableStateOf<ExportedMediaEntity?>(null) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = "Exported Library",
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = "All exported MP4 videos, animations, and audio files",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }

            if (exports.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = StudioCard,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .border(1.dp, StudioBorder, RoundedCornerShape(18.dp))
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Movie,
                                contentDescription = null,
                                tint = CyberCyan,
                                modifier = Modifier.size(38.dp)
                            )
                            Text("Your Studio Library is empty", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Exported videos, AI animations, and voiceovers appear here for instant playback & sharing.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else {
                items(exports, key = { it.id }) { item ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = StudioCard,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .border(1.dp, StudioBorder, RoundedCornerShape(16.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (item.isVideo) ElectricCoral.copy(alpha = 0.16f)
                                        else CyberCyan.copy(alpha = 0.16f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (item.isVideo) Icons.Default.Movie else Icons.Default.AudioFile,
                                    contentDescription = item.title,
                                    tint = if (item.isVideo) ElectricCoral else CyberCyan
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.mediaCategory.replace('_', ' ')} • ${MediaUtils.formatTimeMs(item.durationMs)} • ${(item.sizeBytes / 1024)} KB",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MintEmerald
                                )
                            }
                            IconButton(
                                onClick = { previewItem = item },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Play media", tint = CyberCyan)
                            }
                            IconButton(
                                onClick = { viewModel.shareExport(item) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Share, contentDescription = "Share media")
                            }
                            IconButton(
                                onClick = { viewModel.deleteExport(item) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete media", tint = ErrorRose)
                            }
                        }
                    }
                }
            }
        }
    }

    previewItem?.let { item ->
        val file = File(item.filePath)
        AlertDialog(
            onDismissRequest = { previewItem = null },
            title = { Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                if (!file.exists()) {
                    Text("Media file is no longer on disk.")
                } else if (item.isVideo) {
                    SimpleMp4PlayerCard(file = file, title = item.title)
                } else {
                    AudioWaveformPlayerCard(
                        file = file,
                        waveformBars = emptyList(),
                        durationMs = item.durationMs
                    )
                }
            },
            confirmButton = {
                if (file.exists()) {
                    TextButton(onClick = { viewModel.shareExport(item) }) {
                        Text("Share")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { previewItem = null }) {
                    Text("Close")
                }
            }
        )
    }
}
