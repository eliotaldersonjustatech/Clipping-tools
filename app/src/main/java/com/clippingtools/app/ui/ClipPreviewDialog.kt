package com.clippingtools.app.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.clippingtools.app.captions.CaptionBuilder
import com.clippingtools.app.captions.CaptionStyle
import com.clippingtools.app.domain.Caption
import com.clippingtools.app.domain.HighlightClip
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Plays the clip range with a zoomed 9:16 crop and live caption preview, so
 * the user can judge the short before spending time on a full export.
 */
@UnstableApi
@Composable
fun ClipPreviewDialog(
    videoUri: Uri,
    clip: HighlightClip,
    captions: List<Caption>,
    style: CaptionStyle,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val clipCaptions = remember(clip) { CaptionBuilder.forRange(captions, clip.startSec, clip.endSec) }
    var currentCaption by remember { mutableStateOf<Caption?>(null) }

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(
                MediaItem.Builder()
                    .setUri(videoUri)
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs((clip.startSec * 1000).toLong())
                            .setEndPositionMs((clip.endSec * 1000).toLong())
                            .build()
                    )
                    .build()
            )
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(Unit) {
        onDispose { player.release() }
    }

    LaunchedEffect(player) {
        while (isActive) {
            val t = player.currentPosition / 1000.0
            currentCaption = clipCaptions.firstOrNull { t >= it.startSec && t < it.endSec }
            delay(100)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(9f / 16f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black)
            ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = player
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        }
                    },
                    modifier = Modifier.fillMaxWidth().aspectRatio(9f / 16f),
                )
                currentCaption?.let { caption ->
                    Text(
                        text = if (style.allCaps) caption.text.uppercase() else caption.text,
                        color = Color(style.textColor),
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 16.dp, vertical = 48.dp),
                    )
                }
            }
            TextButton(onClick = onDismiss) { Text("Close", color = Color.White) }
        }
    }
}
