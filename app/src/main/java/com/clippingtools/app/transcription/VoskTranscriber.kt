package com.clippingtools.app.transcription

import com.clippingtools.app.domain.WordStamp
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File

/**
 * Streaming wrapper around Vosk: feed 16 kHz mono PCM chunks, collect
 * word-level timestamps at the end.
 */
class VoskTranscriber(modelDir: File) : AutoCloseable {

    private val model = Model(modelDir.absolutePath)
    private val recognizer = Recognizer(model, 16_000f).apply { setWords(true) }
    private val words = ArrayList<WordStamp>()

    fun accept(samples: ShortArray, count: Int) {
        if (recognizer.acceptWaveForm(samples, count)) {
            parse(recognizer.result)
        }
    }

    fun finish(): List<WordStamp> {
        parse(recognizer.finalResult)
        return words.toList()
    }

    private fun parse(json: String) {
        val result = JSONObject(json).optJSONArray("result") ?: return
        for (i in 0 until result.length()) {
            val w = result.getJSONObject(i)
            words += WordStamp(
                word = w.getString("word"),
                startSec = w.getDouble("start"),
                endSec = w.getDouble("end"),
                confidence = w.optDouble("conf", 1.0),
            )
        }
    }

    override fun close() {
        recognizer.close()
        model.close()
    }
}
