package com.clippingtools.app.captions

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.clippingtools.app.domain.Caption

/**
 * Draws one caption state (which word is being spoken) onto a transparent
 * bitmap sized to the output video, positioned in the lower third.
 */
class CaptionRenderer(
    private val style: CaptionStyle,
    private val width: Int,
    private val height: Int,
) {

    private val textSize = height * 0.042f
    private val maxLineWidth = width * 0.86f

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        textSize = this@CaptionRenderer.textSize
        textAlign = Paint.Align.LEFT
        setShadowLayer(textSize * 0.08f, 0f, textSize * 0.05f, 0xAA000000.toInt())
    }

    private val strokePaint = Paint(fillPaint).apply {
        style = Paint.Style.STROKE
        strokeWidth = textSize * 0.16f
        strokeJoin = Paint.Join.ROUND
        color = this@CaptionRenderer.style.strokeColor
        clearShadowLayer()
    }

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun render(caption: Caption, activeWordIndex: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val displayWords = caption.words.map { if (style.allCaps) it.word.uppercase() else it.word }
        val spaceWidth = fillPaint.measureText(" ")

        // Wrap into lines.
        val lines = ArrayList<MutableList<Int>>()
        var lineWidth = 0f
        for ((i, w) in displayWords.withIndex()) {
            val wWidth = fillPaint.measureText(w)
            if (lines.isEmpty() || lineWidth + spaceWidth + wWidth > maxLineWidth) {
                lines.add(mutableListOf(i))
                lineWidth = wWidth
            } else {
                lines.last().add(i)
                lineWidth += spaceWidth + wWidth
            }
        }

        val lineHeight = textSize * 1.35f
        val blockBottom = height * 0.80f
        var lineTop = blockBottom - lines.size * lineHeight

        for (line in lines) {
            val totalWidth = line.sumOf { fillPaint.measureText(displayWords[it]).toDouble() }.toFloat() +
                spaceWidth * (line.size - 1)
            var x = (width - totalWidth) / 2f
            val baseline = lineTop + textSize

            for (i in line) {
                val word = displayWords[i]
                val wWidth = fillPaint.measureText(word)
                val active = i == activeWordIndex

                if (active && style.activeBgColor != null) {
                    bgPaint.color = style.activeBgColor
                    val padX = textSize * 0.22f
                    val padY = textSize * 0.18f
                    val rect = RectF(x - padX, baseline - textSize - padY, x + wWidth + padX, baseline + padY * 1.6f)
                    canvas.drawRoundRect(rect, textSize * 0.25f, textSize * 0.25f, bgPaint)
                }

                canvas.drawText(word, x, baseline, strokePaint)
                fillPaint.color = if (active) style.activeTextColor else style.textColor
                canvas.drawText(word, x, baseline, fillPaint)

                x += wWidth + spaceWidth
            }
            lineTop += lineHeight
        }
        return bitmap
    }
}
