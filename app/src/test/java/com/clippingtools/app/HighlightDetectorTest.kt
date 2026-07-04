package com.clippingtools.app

import com.clippingtools.app.analysis.HighlightDetector
import com.clippingtools.app.domain.WordStamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HighlightDetectorTest {

    private fun flatEnergies(sec: Int, value: Float = 0.05f) = FloatArray(sec * 10) { value }

    @Test
    fun `short video returns single full clip`() {
        val clips = HighlightDetector.detect(flatEnergies(10), emptyList(), 10.0)
        assertEquals(1, clips.size)
        assertEquals(0.0, clips[0].startSec, 0.01)
    }

    @Test
    fun `loud burst is inside the top clip`() {
        // 10 minutes of quiet audio with a loud 20 s burst at 5:00.
        val energies = flatEnergies(600)
        for (i in 3000 until 3200) energies[i] = 0.9f
        val clips = HighlightDetector.detect(energies, emptyList(), 600.0)

        assertTrue(clips.isNotEmpty())
        val top = clips.first()
        assertTrue("clip [${top.startSec}, ${top.endSec}] should cover the 300-320s burst",
            top.startSec <= 305 && top.endSec >= 315)
    }

    @Test
    fun `clips respect length bounds and do not overlap`() {
        val energies = FloatArray(6000) { i -> (Math.sin(i / 50.0) * 0.4 + 0.5).toFloat() }
        val params = HighlightDetector.Params()
        val clips = HighlightDetector.detect(energies, emptyList(), 600.0, params)

        assertTrue(clips.isNotEmpty())
        for (c in clips) {
            assertTrue("too short: ${c.durationSec}", c.durationSec >= params.minClipSec - 0.01)
            assertTrue("too long: ${c.durationSec}", c.durationSec <= params.maxClipSec + 0.01)
        }
        val sorted = clips.sortedBy { it.startSec }
        for (i in 1 until sorted.size) {
            assertTrue("clips overlap", sorted[i].startSec >= sorted[i - 1].endSec - 0.01)
        }
    }

    @Test
    fun `hook words boost their neighborhood`() {
        val energies = flatEnergies(600, 0.3f)
        val words = (0 until 20).map { i ->
            WordStamp("insane", 200.0 + i * 0.5, 200.3 + i * 0.5)
        }
        val clips = HighlightDetector.detect(energies, words, 600.0)
        val top = clips.first()
        assertTrue("top clip [${top.startSec}, ${top.endSec}] should cover the hook cluster near 200s",
            top.startSec <= 205 && top.endSec >= 205)
    }
}
