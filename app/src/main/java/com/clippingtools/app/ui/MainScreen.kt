package com.clippingtools.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import com.clippingtools.app.ExportState
import com.clippingtools.app.UiState
import com.clippingtools.app.captions.CaptionStyle
import com.clippingtools.app.domain.HighlightClip
import java.util.Locale

@UnstableApi
@Composable
fun MainScreen(
    uiState: UiState,
    exportState: ExportState,
    captionStyle: CaptionStyle,
    onPickVideo: () -> Unit,
    onSelectStyle: (CaptionStyle) -> Unit,
    onExport: (HighlightClip) -> Unit,
    onCancelExport: () -> Unit,
    onDismissExportResult: () -> Unit,
    onReset: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(exportState) {
        when (exportState) {
            is ExportState.Done -> {
                snackbarHostState.showSnackbar("Saved ${exportState.fileName} to Movies/Clipping Tools")
                onDismissExportResult()
            }
            is ExportState.Failed -> {
                snackbarHostState.showSnackbar("Export failed: ${exportState.message}")
                onDismissExportResult()
            }
            else -> Unit
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) { Snackbar(it) } }) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
        ) {
            when (uiState) {
                UiState.Idle -> HomeContent(onPickVideo)
                is UiState.Working -> WorkingContent(uiState)
                is UiState.Error -> ErrorContent(uiState.message, onReset)
                is UiState.Ready -> ClipsContent(
                    state = uiState,
                    exportState = exportState,
                    captionStyle = captionStyle,
                    onSelectStyle = onSelectStyle,
                    onExport = onExport,
                    onCancelExport = onCancelExport,
                    onReset = onReset,
                )
            }
        }
    }
}

@Composable
private fun HomeContent(onPickVideo: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Filled.Movie,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(72.dp),
        )
        Spacer(Modifier.height(20.dp))
        Text(
            "Clipping Tools",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Black,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "Turn a long-form video into ready-to-post Shorts. " +
                "We find the most viral moments, crop to 9:16 and burn in animated captions — all on your phone.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(32.dp))
        Button(onClick = onPickVideo, modifier = Modifier.fillMaxWidth()) {
            Text("Pick a video", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "Tip: export your own long-form upload from YouTube Studio, then pick it here.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun WorkingContent(state: UiState.Working) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (state.progress != null) {
            LinearProgressIndicator(
                progress = { state.progress },
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            CircularProgressIndicator()
        }
        Spacer(Modifier.height(20.dp))
        Text(state.stage, style = MaterialTheme.typography.titleMedium)
        if (state.progress != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                "${(state.progress * 100).toInt()}%",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ErrorContent(message: String, onReset: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Something went wrong", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(12.dp))
        Text(message, color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(24.dp))
        OutlinedButton(onClick = onReset) { Text("Start over") }
    }
}

@UnstableApi
@Composable
private fun ClipsContent(
    state: UiState.Ready,
    exportState: ExportState,
    captionStyle: CaptionStyle,
    onSelectStyle: (CaptionStyle) -> Unit,
    onExport: (HighlightClip) -> Unit,
    onCancelExport: () -> Unit,
    onReset: () -> Unit,
) {
    var previewClip by remember { mutableStateOf<HighlightClip?>(null) }

    previewClip?.let { clip ->
        ClipPreviewDialog(
            videoUri = state.videoUri,
            clip = clip,
            captions = state.result.captions,
            style = captionStyle,
            onDismiss = { previewClip = null },
        )
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        state.videoName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${formatTime(state.result.durationSec)} · ${state.result.clips.size} moments found",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onReset) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Start over")
                }
            }
        }

        item {
            Text("Caption style", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CaptionStyle.PRESETS.forEach { preset ->
                    FilterChip(
                        selected = captionStyle.id == preset.id,
                        onClick = { onSelectStyle(preset) },
                        label = { Text(preset.displayName) },
                    )
                }
            }
        }

        items(state.result.clips, key = { it.startSec }) { clip ->
            ClipCard(
                clip = clip,
                rank = state.result.clips.indexOf(clip) + 1,
                exportState = exportState,
                onPreview = { previewClip = clip },
                onExport = { onExport(clip) },
                onCancelExport = onCancelExport,
            )
        }
    }
}

@Composable
private fun ClipCard(
    clip: HighlightClip,
    rank: Int,
    exportState: ExportState,
    onPreview: () -> Unit,
    onExport: () -> Unit,
    onCancelExport: () -> Unit,
) {
    val exportingThis = exportState is ExportState.Running && exportState.clip == clip
    val exportingOther = exportState is ExportState.Running && exportState.clip != clip

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(34.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "#$rank",
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Black,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "${formatTime(clip.startSec)} – ${formatTime(clip.endSec)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        clip.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
                AssistChip(onClick = {}, label = { Text("🔥 ${clip.score}") })
            }

            if (clip.transcript.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "“${clip.transcript}”",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(12.dp))
            if (exportingThis) {
                val progress = (exportState as ExportState.Running).progress
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(12.dp))
                    TextButton(onClick = onCancelExport) { Text("Cancel") }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onPreview, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Preview")
                    }
                    Button(
                        onClick = onExport,
                        modifier = Modifier.weight(1f),
                        enabled = !exportingOther,
                    ) {
                        Text("Export Short", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun formatTime(sec: Double): String {
    val total = sec.toInt()
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
}
