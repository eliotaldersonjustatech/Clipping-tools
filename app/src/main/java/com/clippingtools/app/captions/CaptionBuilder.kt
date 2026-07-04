package com.clippingtools.app.captions

import com.clippingtools.app.domain.Caption
import com.clippingtools.app.domain.WordStamp
import kotlin.math.max
import kotlin.math.min

/**
 * Groups word timestamps into short caption "pages" (a few words each, the
 * TikTok/Shorts style) and slices them out for an exported clip.
 */
object CaptionBuilder {

    fun build(
        words: List<WordStamp>,
        maxWordsPerCaption: Int = 4,
        maxCaptionSec: Double = 2.4,
        pauseBreakSec: Double = 0.6,
    ): List<Caption> {
        if (words.isEmpty()) return emptyList()

        val captions = ArrayList<Caption>()
        var group = ArrayList<WordStamp>()

        fun flush() {
            if (group.isEmpty()) return
            captions += Caption(group.toList(), group.first().startSec, group.last().endSec)
            group = ArrayList()
        }

        for (word in words) {
            val breaksOnPause = group.isNotEmpty() && word.startSec - group.last().endSec > pauseBreakSec
            val breaksOnLength = group.isNotEmpty() &&
                (group.size >= maxWordsPerCaption || word.endSec - group.first().startSec > maxCaptionSec)
            if (breaksOnPause || breaksOnLength) flush()
            group.add(word)
        }
        flush()

        // Hold each caption on screen until the next one starts (up to 0.8 s)
        // so text doesn't flicker off during short pauses.
        return captions.mapIndexed { i, c ->
            val nextStart = captions.getOrNull(i + 1)?.startSec ?: (c.endSec + 0.8)
            c.copy(endSec = min(c.endSec + 0.8, nextStart))
        }
    }

    /**
     * Returns the captions visible inside [startSec, endSec] of the source
     * video, re-based so the clip starts at t = 0.
     */
    fun forRange(captions: List<Caption>, startSec: Double, endSec: Double): List<Caption> {
        val clipLen = endSec - startSec
        return captions
            .filter { it.endSec > startSec && it.startSec < endSec }
            .map { c ->
                Caption(
                    words = c.words.map { w ->
                        w.copy(
                            startSec = max(0.0, w.startSec - startSec),
                            endSec = min(clipLen, w.endSec - startSec),
                        )
                    },
                    startSec = max(0.0, c.startSec - startSec),
                    endSec = min(clipLen, c.endSec - startSec),
                )
            }
    }
}
