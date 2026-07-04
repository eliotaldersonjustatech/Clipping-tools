package com.clippingtools.app.captions

/**
 * A burned-in caption look. Colors are ARGB ints so this stays free of
 * Compose/UI dependencies and can be used by the GL export pipeline.
 */
data class CaptionStyle(
    val id: String,
    val displayName: String,
    val textColor: Int,
    val activeTextColor: Int,
    /** Rounded pill drawn behind the word being spoken; null = none. */
    val activeBgColor: Int?,
    val strokeColor: Int,
    val allCaps: Boolean = true,
) {
    companion object {
        val BOLD_POP = CaptionStyle(
            id = "bold_pop",
            displayName = "Bold Pop",
            textColor = 0xFFFFFFFF.toInt(),
            activeTextColor = 0xFFFFFFFF.toInt(),
            activeBgColor = 0xFFFF3B30.toInt(),
            strokeColor = 0xFF000000.toInt(),
        )

        val KARAOKE = CaptionStyle(
            id = "karaoke",
            displayName = "Karaoke",
            textColor = 0xFFFFFFFF.toInt(),
            activeTextColor = 0xFFFFD60A.toInt(),
            activeBgColor = null,
            strokeColor = 0xFF000000.toInt(),
        )

        val NEON = CaptionStyle(
            id = "neon",
            displayName = "Neon",
            textColor = 0xFFE0FFF9.toInt(),
            activeTextColor = 0xFF00FFC8.toInt(),
            activeBgColor = null,
            strokeColor = 0xFF003D33.toInt(),
        )

        val PRESETS = listOf(BOLD_POP, KARAOKE, NEON)
    }
}
