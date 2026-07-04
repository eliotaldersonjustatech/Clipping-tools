package com.clippingtools.app.transcription

import android.content.Context
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/**
 * Downloads and unpacks the small offline English Vosk model (~40 MB) on first
 * use. Kept in app-private storage; subsequent runs are fully offline.
 */
object VoskModelProvider {

    private const val MODEL_NAME = "vosk-model-small-en-us-0.15"
    private const val MODEL_URL = "https://alphacephei.com/vosk/models/$MODEL_NAME.zip"

    /** Returns the model directory, downloading it first if needed. */
    fun ensure(context: Context, onProgress: (Float) -> Unit): File {
        val modelsRoot = File(context.filesDir, "models")
        val modelDir = File(modelsRoot, MODEL_NAME)
        if (isValid(modelDir)) return modelDir

        modelsRoot.mkdirs()
        val zipFile = File(context.cacheDir, "$MODEL_NAME.zip")
        try {
            download(zipFile, onProgress)
            unzip(zipFile, modelsRoot)
        } finally {
            zipFile.delete()
        }
        if (!isValid(modelDir)) throw IOException("Speech model download was incomplete, please retry")
        return modelDir
    }

    private fun isValid(modelDir: File) =
        File(modelDir, "am/final.mdl").exists() || File(modelDir, "final.mdl").exists()

    private fun download(dest: File, onProgress: (Float) -> Unit) {
        val conn = URL(MODEL_URL).openConnection() as HttpURLConnection
        conn.connectTimeout = 20_000
        conn.readTimeout = 30_000
        try {
            if (conn.responseCode !in 200..299) throw IOException("Model download failed: HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var read: Int
                    var done = 0L
                    while (input.read(buf).also { read = it } >= 0) {
                        out.write(buf, 0, read)
                        done += read
                        if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun unzip(zip: File, destRoot: File) {
        val rootPath = destRoot.canonicalPath
        ZipInputStream(zip.inputStream().buffered()).use { zin ->
            var entry = zin.nextEntry
            while (entry != null) {
                val target = File(destRoot, entry.name)
                if (!target.canonicalPath.startsWith(rootPath + File.separator)) {
                    throw IOException("Blocked zip path traversal: ${entry.name}")
                }
                if (entry.isDirectory) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    target.outputStream().use { zin.copyTo(it) }
                }
                zin.closeEntry()
                entry = zin.nextEntry
            }
        }
    }
}
