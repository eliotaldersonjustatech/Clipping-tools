package com.clippingtools.app.export

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.clippingtools.app.captions.CaptionBuilder
import com.clippingtools.app.captions.CaptionRenderer
import com.clippingtools.app.captions.CaptionStyle
import com.clippingtools.app.domain.Caption
import com.clippingtools.app.domain.HighlightClip
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Renders one highlight clip to a 1080x1920 (9:16) H.264 MP4 with burned-in
 * captions, center-cropping the source frame, and publishes it to
 * Movies/Clipping Tools via MediaStore.
 */
@UnstableApi
class ShortsExporter(private val context: Context) {

    data class Result(val uri: Uri, val displayName: String)

    suspend fun export(
        sourceUri: Uri,
        clip: HighlightClip,
        allCaptions: List<Caption>,
        style: CaptionStyle,
        onProgress: (Float) -> Unit,
    ): Result {
        val clipCaptions = CaptionBuilder.forRange(allCaptions, clip.startSec, clip.endSec)
        val renderer = CaptionRenderer(style, OUT_WIDTH, OUT_HEIGHT)
        val overlay = TimedCaptionOverlay(clipCaptions, renderer)

        val mediaItem = MediaItem.Builder()
            .setUri(sourceUri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs((clip.startSec * 1000).toLong())
                    .setEndPositionMs((clip.endSec * 1000).toLong())
                    .build()
            )
            .build()

        val effects = Effects(
            /* audioProcessors= */ emptyList(),
            /* videoEffects= */ listOf(
                Presentation.createForWidthAndHeight(OUT_WIDTH, OUT_HEIGHT, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP),
                OverlayEffect(ImmutableList.of<TextureOverlay>(overlay)),
            ),
        )
        val editedItem = EditedMediaItem.Builder(mediaItem).setEffects(effects).build()

        val tempFile = File(context.cacheDir, "export_${System.currentTimeMillis()}.mp4")
        try {
            withContext(Dispatchers.Main) { runTransformer(editedItem, tempFile, onProgress) }
            val name = "Short_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            return withContext(Dispatchers.IO) { publishToGallery(tempFile, name) }
        } finally {
            tempFile.delete()
        }
    }

    private suspend fun runTransformer(
        item: EditedMediaItem,
        outFile: File,
        onProgress: (Float) -> Unit,
    ) = suspendCancellableCoroutine { cont ->
        val handler = Handler(Looper.getMainLooper())
        lateinit var transformer: Transformer

        val progressPoller = object : Runnable {
            val holder = ProgressHolder()
            override fun run() {
                if (!cont.isActive) return
                if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                    onProgress(holder.progress / 100f)
                }
                handler.postDelayed(this, 500)
            }
        }

        transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    handler.removeCallbacks(progressPoller)
                    if (cont.isActive) cont.resume(Unit)
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException,
                ) {
                    handler.removeCallbacks(progressPoller)
                    if (cont.isActive) cont.resumeWithException(exportException)
                }
            })
            .build()

        transformer.start(item, outFile.absolutePath)
        handler.post(progressPoller)

        cont.invokeOnCancellation {
            handler.post {
                handler.removeCallbacks(progressPoller)
                transformer.cancel()
            }
        }
    }

    private fun publishToGallery(file: File, displayName: String): Result {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "$displayName.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Clipping Tools")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = context.contentResolver.insert(collection, values)
            ?: throw IOException("Could not create gallery entry")

        context.contentResolver.openOutputStream(uri)?.use { out ->
            file.inputStream().use { it.copyTo(out) }
        } ?: throw IOException("Could not write to gallery")

        values.clear()
        values.put(MediaStore.Video.Media.IS_PENDING, 0)
        context.contentResolver.update(uri, values, null, null)
        return Result(uri, "$displayName.mp4")
    }

    companion object {
        const val OUT_WIDTH = 1080
        const val OUT_HEIGHT = 1920
    }
}
