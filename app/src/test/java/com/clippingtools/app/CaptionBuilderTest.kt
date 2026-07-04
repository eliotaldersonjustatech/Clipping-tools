package com.clippingtools.app

import com.clippingtools.app.captions.CaptionBuilder
import com.clippingtools.app.domain.WordStamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptionBuilderTest {

    private fun words(vararg times: Pair<Double, Double>) =
        times.mapIndexed { i, (s, e) -> WordStamp("w$i", s, e) }

    @Test
    fun `groups at most four words per caption`() {
        val input = words(*(0 until 10).map { it * 0.3 to it * 0.3 + 0.25 }.toTypedArray())
        val captions = CaptionBuilder.build(input)
        assertTrue(captions.all { it.words.size <= 4 })
        assertEquals(10, captions.sumOf { it.words.size })
    }

    @Test
    fun `breaks on long pauses`() {
        val input = words(0.0 to 0.3, 0.4 to 0.7, 3.0 to 3.3)
        val captions = CaptionBuilder.build(input)
        assertEquals(2, captions.size)
        assertEquals(2, captions[0].words.size)
    }

    @Test
    fun `captions hold until next caption starts`() {
        val input = words(0.0 to 0.3, 0.4 to 0.7, 3.0 to 3.3)
        val captions = CaptionBuilder.build(input)
        // First caption ends at word end (0.7) + up to 0.8s hold, capped by next start (3.0).
        assertEquals(1.5, captions[0].endSec, 0.01)
    }

    @Test
    fun `forRange shifts captions to clip time`() {
        val input = words(10.0 to 10.3, 10.4 to 10.7, 20.0 to 20.3)
        val captions = CaptionBuilder.build(input)
        val clipped = CaptionBuilder.forRange(captions, 10.0, 15.0)
        assertEquals(1, clipped.size)
        assertEquals(0.0, clipped[0].startSec, 0.01)
        assertEquals(0.0, clipped[0].words[0].startSec, 0.01)
        assertTrue(clipped[0].endSec <= 5.0)
    }
}
