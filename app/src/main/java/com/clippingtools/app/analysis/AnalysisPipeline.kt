package com.clippingtools.app.analysis

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.clippingtools.app.captions.CaptionBuilder
import com.clippingtools.app.domain.AnalysisResult
import com.clippingtools.app.transcription.VoskTranscriber
import java.io.File

/**
 * One-pass analysis: decodes the audio track once, feeding the speech
 * recognizer and the energy tracker simultaneously, then runs highlight
 * detection over the combined signals.
 */
class AnalysisPipeline(private val context: Context) {

    sealed interface Stage {
        data class Transcribing(val progress: Float) : Stage
        data object Detecting : Stage
    }

    fun analyze(uri: Uri, modelDir: File, onStage: (Stage) -> Unit): AnalysisResult {
        val durationSec = probeDurationSec(uri)

        val energy = EnergyTracker()
        val words = VoskTranscriber(modelDir).use { transcriber ->
            AudioDecoder(context).decode(
                uri,
                onProgress = { onStage(Stage.Transcribing(it)) },
            ) { samples, count ->
                transcriber.accept(samples, count)
                energy.accept(samples, count)
            }
            transcriber.finish()
        }

        onStage(Stage.Detecting)
        val energies = energy.finish()
        val effectiveDuration = if (durationSec > 0) durationSec else energies.size * 0.1
        val clips = HighlightDetector.detect(energies, words, effectiveDuration)
        val captions = CaptionBuilder.build(words)
        return AnalysisResult(effectiveDuration, words, captions, clips)
    }

    private fun probeDurationSec(uri: Uri): Double {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000.0
        } finally {
            retriever.release()
        }
    }
}
