package com.clippingtools.app.analysis

import com.clippingtools.app.domain.HighlightClip
import com.clippingtools.app.domain.WordStamp
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Finds the most "viral-worthy" moments of a long-form video by scoring the
 * timeline on four signals and picking the best non-overlapping windows:
 *
 *  - audio energy (loud, excited delivery)
 *  - energy onsets (sudden spikes: laughter, reactions, beat drops)
 *  - speech rate (fast, dense talking holds attention)
 *  - hook words in the transcript ("insane", "secret", "money", ...)
 *
 * Pure Kotlin so it can be unit-tested on the JVM.
 */
object HighlightDetector {

    data class Params(
        /** Seconds represented by one energy sample. */
        val hopSec: Double = 0.1,
        val minClipSec: Double = 15.0,
        val maxClipSec: Double = 55.0,
        val targetClipSec: Double = 32.0,
        val maxClips: Int = 6,
        /** Minimum silence-free distance between two picked clips. */
        val minGapSec: Double = 4.0,
    )

    private val HOOK_WORDS = setOf(
        "insane", "crazy", "unbelievable", "incredible", "secret", "secrets", "hack",
        "hacks", "trick", "tricks", "never", "nobody", "everyone", "money", "free",
        "viral", "mistake", "mistakes", "wrong", "best", "worst", "amazing",
        "literally", "actually", "huge", "massive", "wow", "shocking", "truth",
        "stop", "listen", "imagine", "million", "billion", "warning", "danger",
        "instantly", "guaranteed", "proof", "exposed", "banned", "illegal",
    )

    fun detect(
        energies: FloatArray,
        words: List<WordStamp>,
        durationSec: Double,
        params: Params = Params(),
    ): List<HighlightClip> {
        if (durationSec <= params.minClipSec || energies.size < 10) {
            // Video is barely longer than one short: return it whole.
            val end = min(durationSec, params.maxClipSec)
            return listOf(
                HighlightClip(0.0, max(end, 1.0), 50, "Full video (too short to split)", transcriptFor(words, 0.0, end))
            )
        }

        val n = energies.size
        val hop = params.hopSec

        val smoothed = movingAverage(energies, (1.0 / hop).toInt().coerceAtLeast(1))
        val energyN = normalize(smoothed)
        val onsetN = normalize(onsets(smoothed, (0.5 / hop).toInt().coerceAtLeast(1)))
        val rateN = normalize(speechRate(words, n, hop))
        val hookN = normalize(hookSignal(words, n, hop))

        val score = FloatArray(n) { i ->
            0.45f * energyN[i] + 0.20f * onsetN[i] + 0.20f * rateN[i] + 0.15f * hookN[i]
        }

        // Rank fixed-size windows by mean score.
        val winLen = (params.targetClipSec / hop).toInt().coerceIn(1, n)
        val stepLen = (1.0 / hop).toInt().coerceAtLeast(1)
        val prefix = DoubleArray(n + 1)
        for (i in 0 until n) prefix[i + 1] = prefix[i] + score[i]

        data class Candidate(val start: Int, val mean: Double)

        val candidates = ArrayList<Candidate>()
        var s = 0
        while (s + winLen <= n) {
            candidates += Candidate(s, (prefix[s + winLen] - prefix[s]) / winLen)
            s += stepLen
        }
        if (candidates.isEmpty()) candidates += Candidate(0, (prefix[n] - prefix[0]) / n)
        candidates.sortByDescending { it.mean }

        val gapHops = (params.minGapSec / hop).toInt()
        val picked = ArrayList<IntRange>()
        for (c in candidates) {
            if (picked.size >= params.maxClips) break
            val range = c.start..(c.start + winLen - 1)
            val overlaps = picked.any { p ->
                range.first <= p.last + gapHops && p.first <= range.last + gapHops
            }
            if (!overlaps) picked += range
        }

        val meanScores = picked.associateWith { r -> (prefix[r.last + 1] - prefix[r.first]) / (r.last + 1 - r.first) }

        return picked
            .map { r -> refine(r, energyN, words, durationSec, params) to r }
            .map { (window, original) ->
                val (startSec, endSec) = window
                HighlightClip(
                    startSec = startSec,
                    endSec = endSec,
                    score = toDisplayScore(meanScores.getValue(original), candidates.map { it.mean }),
                    reason = dominantReason(original, energyN, onsetN, rateN, hookN),
                    transcript = transcriptFor(words, startSec, endSec),
                )
            }
            .sortedByDescending { it.score }
    }

    /**
     * Snaps a window to natural boundaries: starts just before a spoken word
     * (never mid-word) and, when possible, on a low-energy pause so the cut
     * feels clean.
     */
    private fun refine(
        range: IntRange,
        energyN: FloatArray,
        words: List<WordStamp>,
        durationSec: Double,
        params: Params,
    ): Pair<Double, Double> {
        val hop = params.hopSec
        var start = range.first * hop
        var end = (range.last + 1) * hop

        // Pull the start back to the nearest quiet hop within 3s, so we don't
        // open the clip mid-sentence at full volume.
        val quiet = percentile(energyN, 25f)
        val searchBack = (3.0 / hop).toInt()
        for (i in range.first downTo max(0, range.first - searchBack)) {
            if (energyN[i] <= quiet) {
                start = i * hop
                break
            }
        }

        // Never start in the middle of a word.
        val firstWord = words.firstOrNull { it.endSec > start }
        if (firstWord != null && firstWord.startSec < start) start = max(0.0, firstWord.startSec - 0.15)

        // End right after the last word that finishes inside the window.
        val lastWord = words.lastOrNull { it.endSec <= end && it.startSec >= start }
        if (lastWord != null) end = min(durationSec, lastWord.endSec + 0.4)

        // Clamp length.
        if (end - start > params.maxClipSec) end = start + params.maxClipSec
        if (end - start < params.minClipSec) end = min(durationSec, start + params.minClipSec)
        return start to min(end, durationSec)
    }

    private fun dominantReason(
        r: IntRange,
        energy: FloatArray,
        onset: FloatArray,
        rate: FloatArray,
        hook: FloatArray,
    ): String {
        fun mean(a: FloatArray): Double {
            var acc = 0.0
            for (i in r) acc += a[i]
            return acc / (r.last - r.first + 1)
        }

        val scores = listOf(
            "High-energy delivery" to mean(energy) * 0.45,
            "Sudden spike (reaction / laughter)" to mean(onset) * 0.20,
            "Fast-paced speech" to mean(rate) * 0.20,
            "Strong hook words" to mean(hook) * 0.15,
        )
        return scores.maxBy { it.second }.first
    }

    private fun transcriptFor(words: List<WordStamp>, start: Double, end: Double): String {
        val text = words.filter { it.startSec >= start && it.startSec < end }.joinToString(" ") { it.word }
        return if (text.length <= 110) text else text.take(107).trimEnd() + "..."
    }

    private fun toDisplayScore(mean: Double, all: List<Double>): Int {
        val lo = all.minOrNull() ?: 0.0
        val hi = all.maxOrNull() ?: 1.0
        if (hi - lo < 1e-9) return 75
        return (55 + 44 * (mean - lo) / (hi - lo)).toInt().coerceIn(0, 99)
    }

    // --- signal helpers -----------------------------------------------------

    private fun movingAverage(x: FloatArray, window: Int): FloatArray {
        if (window <= 1) return x.copyOf()
        val out = FloatArray(x.size)
        var acc = 0.0
        for (i in x.indices) {
            acc += x[i]
            if (i >= window) acc -= x[i - window]
            out[i] = (acc / min(i + 1, window)).toFloat()
        }
        return out
    }

    /** Positive energy deltas over [lag] hops — spikes of loudness. */
    private fun onsets(x: FloatArray, lag: Int): FloatArray {
        val out = FloatArray(x.size)
        for (i in x.indices) {
            val prev = if (i >= lag) x[i - lag] else x[0]
            out[i] = max(0f, x[i] - prev)
        }
        return out
    }

    /** Words per second around each hop (±2 s window). */
    private fun speechRate(words: List<WordStamp>, n: Int, hop: Double): FloatArray {
        val out = FloatArray(n)
        if (words.isEmpty()) return out
        val counts = IntArray(n)
        for (w in words) {
            val idx = (w.startSec / hop).toInt()
            if (idx in 0 until n) counts[idx]++
        }
        val half = (2.0 / hop).toInt()
        var acc = 0
        var lo = 0
        var hi = -1
        for (i in 0 until n) {
            val newLo = max(0, i - half)
            val newHi = min(n - 1, i + half)
            while (hi < newHi) acc += counts[++hi]
            while (lo < newLo) acc -= counts[lo++]
            out[i] = acc / (4.0f + 1e-3f)
        }
        return out
    }

    /** Gaussian bumps around hook-word occurrences. */
    private fun hookSignal(words: List<WordStamp>, n: Int, hop: Double): FloatArray {
        val out = FloatArray(n)
        val sigmaHops = 1.5 / hop
        for (w in words) {
            if (w.word.lowercase() !in HOOK_WORDS) continue
            val center = (w.startSec / hop).toInt()
            val span = (sigmaHops * 3).toInt()
            for (i in max(0, center - span)..min(n - 1, center + span)) {
                val d = (i - center) / sigmaHops
                out[i] += exp(-0.5 * d * d).toFloat()
            }
        }
        return out
    }

    /**
     * Rescales to 0..1 using robust (5th/95th percentile) bounds, falling back
     * to min/max when the signal is flat outside rare spikes (e.g. a quiet
     * video with one loud burst).
     */
    private fun normalize(x: FloatArray): FloatArray {
        if (x.isEmpty()) return x
        var lo = percentile(x, 5f)
        var hi = percentile(x, 95f)
        if (hi - lo < 1e-9f) {
            lo = x.min()
            hi = x.max()
        }
        val range = hi - lo
        if (range < 1e-9f) return FloatArray(x.size)
        return FloatArray(x.size) { ((x[it] - lo) / range).coerceIn(0f, 1f) }
    }

    private fun percentile(x: FloatArray, p: Float): Float {
        if (x.isEmpty()) return 0f
        val sorted = x.copyOf().also { it.sort() }
        val idx = ((p / 100f) * (sorted.size - 1)).toInt().coerceIn(0, sorted.size - 1)
        return sorted[idx]
    }
}

/** Accumulates RMS energy per fixed-size hop from streaming PCM. */
class EnergyTracker(private val hopSamples: Int = 1_600) {
    private val energies = ArrayList<Float>(1 shl 16)
    private var sumSquares = 0.0
    private var filled = 0

    fun accept(samples: ShortArray, count: Int) {
        for (i in 0 until count) {
            val v = samples[i] / 32768.0
            sumSquares += v * v
            if (++filled == hopSamples) {
                energies.add(sqrt(sumSquares / hopSamples).toFloat())
                sumSquares = 0.0
                filled = 0
            }
        }
    }

    fun finish(): FloatArray {
        if (filled > hopSamples / 4) energies.add(sqrt(sumSquares / filled).toFloat())
        return energies.toFloatArray()
    }
}
