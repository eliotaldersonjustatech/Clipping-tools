package com.clippingtools.app.analysis

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlin.math.floor

/**
 * Decodes the first audio track of a video to 16 kHz mono 16-bit PCM and streams
 * it to a sink. One decode pass feeds both transcription and energy analysis.
 */
class AudioDecoder(private val context: Context) {

    fun interface PcmSink {
        fun onPcm(samples: ShortArray, count: Int)
    }

    fun decode(uri: Uri, onProgress: (Float) -> Unit = {}, sink: PcmSink) {
        val extractor = MediaExtractor()
        extractor.setDataSource(context, uri, null)
        try {
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    trackIndex = i
                    format = f
                    break
                }
            }
            require(trackIndex >= 0 && format != null) { "The video has no audio track" }

            extractor.selectTrack(trackIndex)
            val durationUs =
                if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L

            val mime = requireNotNull(format.getString(MediaFormat.KEY_MIME))
            val codec = MediaCodec.createDecoderByType(mime)
            try {
                codec.configure(format, null, null, 0)
                codec.start()
                drainLoop(extractor, codec, format, durationUs, onProgress, sink)
            } finally {
                runCatching { codec.stop() }
                codec.release()
            }
        } finally {
            extractor.release()
        }
    }

    private fun drainLoop(
        extractor: MediaExtractor,
        codec: MediaCodec,
        inputFormat: MediaFormat,
        durationUs: Long,
        onProgress: (Float) -> Unit,
        sink: PcmSink,
    ) {
        var sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
        var resampler = MonoResampler(sampleRate, TARGET_SAMPLE_RATE)

        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        var lastProgress = -1

        while (!outputDone) {
            if (!inputDone) {
                val inIdx = codec.dequeueInputBuffer(10_000)
                if (inIdx >= 0) {
                    val buf = codec.getInputBuffer(inIdx)!!
                    val n = extractor.readSampleData(buf, 0)
                    if (n < 0) {
                        codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(inIdx, 0, n, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }

            when (val outIdx = codec.dequeueOutputBuffer(info, 10_000)) {
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val f = codec.outputFormat
                    sampleRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    pcmEncoding = if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        f.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    } else {
                        AudioFormat.ENCODING_PCM_16BIT
                    }
                    resampler = MonoResampler(sampleRate, TARGET_SAMPLE_RATE)
                }

                MediaCodec.INFO_TRY_AGAIN_LATER -> Unit

                else -> if (outIdx >= 0) {
                    if (info.size > 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)!!
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val mono = toMono(outBuf.slice(), channels, pcmEncoding)
                        val resampled = resampler.process(mono, mono.size)
                        if (resampled.isNotEmpty()) sink.onPcm(resampled, resampled.size)
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if (durationUs > 0) {
                        val pct = ((info.presentationTimeUs * 100) / durationUs).toInt().coerceIn(0, 100)
                        if (pct != lastProgress) {
                            lastProgress = pct
                            onProgress(pct / 100f)
                        }
                    }
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                }
            }
        }
        onProgress(1f)
    }

    /** Downmixes interleaved PCM to mono 16-bit. */
    private fun toMono(buf: java.nio.ByteBuffer, channels: Int, pcmEncoding: Int): ShortArray {
        buf.order(java.nio.ByteOrder.LITTLE_ENDIAN)
        return if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
            val fb = buf.asFloatBuffer()
            val frames = fb.remaining() / channels
            ShortArray(frames) { i ->
                var acc = 0f
                for (c in 0 until channels) acc += fb.get(i * channels + c)
                ((acc / channels).coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
            }
        } else {
            val sb = buf.asShortBuffer()
            val frames = sb.remaining() / channels
            ShortArray(frames) { i ->
                var acc = 0
                for (c in 0 until channels) acc += sb.get(i * channels + c)
                (acc / channels).toShort()
            }
        }
    }

    companion object {
        const val TARGET_SAMPLE_RATE = 16_000
    }
}

/** Streaming linear resampler that keeps interpolation state across buffers. */
class MonoResampler(srcRate: Int, dstRate: Int) {
    private val step = srcRate.toDouble() / dstRate
    private val passThrough = srcRate == dstRate
    private var pos = 0.0
    private var last: Short = 0

    fun process(input: ShortArray, count: Int): ShortArray {
        if (count <= 0) return ShortArray(0)
        if (passThrough) return input.copyOf(count)

        val out = ShortArray((count / step).toInt() + 2)
        var n = 0
        while (true) {
            val idx = floor(pos).toInt()
            if (idx >= count) break
            val frac = pos - idx
            val s0 = if (idx < 0) last else input[idx]
            val s1 = if (idx + 1 < count) input[idx + 1] else input[count - 1]
            out[n++] = (s0 + (s1 - s0) * frac).toInt().toShort()
            pos += step
        }
        pos -= count
        last = input[count - 1]
        return out.copyOf(n)
    }
}
