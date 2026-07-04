package com.clippingtools.app.domain

/** A single recognized word with its position on the source-video timeline. */
data class WordStamp(
    val word: String,
    val startSec: Double,
    val endSec: Double,
    val confidence: Double = 1.0,
)

/** A short group of words shown on screen together (one caption "page"). */
data class Caption(
    val words: List<WordStamp>,
    val startSec: Double,
    val endSec: Double,
) {
    val text: String get() = words.joinToString(" ") { it.word }
}

/** A candidate short extracted from the long-form video. */
data class HighlightClip(
    val startSec: Double,
    val endSec: Double,
    /** 0..100, higher = more likely to perform well as a short. */
    val score: Int,
    /** Human-readable explanation of why this moment was picked. */
    val reason: String,
    /** Transcript snippet for the clip, used as a title suggestion. */
    val transcript: String,
) {
    val durationSec: Double get() = endSec - startSec
}

data class AnalysisResult(
    val durationSec: Double,
    val words: List<WordStamp>,
    val captions: List<Caption>,
    val clips: List<HighlightClip>,
)
