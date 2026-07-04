package com.clippingtools.app.export

import android.graphics.Bitmap
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import com.clippingtools.app.captions.CaptionRenderer
import com.clippingtools.app.domain.Caption

/**
 * A [BitmapOverlay] that shows the caption active at each frame's timestamp,
 * re-rendering only when the visible caption or the highlighted word changes.
 * Caption times are clip-relative (t = 0 at the start of the exported short).
 */
@UnstableApi
class TimedCaptionOverlay(
    private val captions: List<Caption>,
    private val renderer: CaptionRenderer,
) : BitmapOverlay() {

    private val emptyBitmap: Bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
    private var cachedKey: Long = Long.MIN_VALUE
    private var cachedBitmap: Bitmap = emptyBitmap

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val t = presentationTimeUs / 1_000_000.0

        var captionIndex = -1
        for (i in captions.indices) {
            val c = captions[i]
            if (t >= c.startSec && t < c.endSec) {
                captionIndex = i
                break
            }
        }
        if (captionIndex < 0) {
            cachedKey = Long.MIN_VALUE
            cachedBitmap = emptyBitmap
            return emptyBitmap
        }

        val caption = captions[captionIndex]
        var wordIndex = 0
        for (i in caption.words.indices) {
            if (t >= caption.words[i].startSec) wordIndex = i
        }

        val key = captionIndex.toLong() shl 16 or wordIndex.toLong()
        if (key != cachedKey) {
            cachedKey = key
            cachedBitmap = renderer.render(caption, wordIndex)
        }
        return cachedBitmap
    }
}
