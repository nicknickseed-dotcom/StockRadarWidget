package com.stockradar.widget.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader

/** Draws a small price line chart (with a soft fill under it) into a bitmap for Glance. */
object Sparkline {

    fun render(values: List<Double>, widthPx: Int, heightPx: Int, color: Int): Bitmap {
        val w = widthPx.coerceAtLeast(8)
        val h = heightPx.coerceAtLeast(8)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        if (values.size < 2) return bmp

        val canvas = Canvas(bmp)
        val stroke = (h / 14f).coerceIn(2f, 5f)
        val pad = stroke
        val min = values.min()
        val max = values.max()
        val range = if (max - min > 0.0) max - min else 1.0
        val stepX = (w - pad * 2) / (values.size - 1)

        fun x(i: Int) = pad + i * stepX
        fun y(v: Double) = (pad + (h - pad * 2) * (1.0 - (v - min) / range)).toFloat()

        val line = Path().apply {
            moveTo(x(0), y(values[0]))
            for (i in 1 until values.size) lineTo(x(i), y(values[i]))
        }
        val fill = Path(line).apply {
            lineTo(x(values.lastIndex), h.toFloat())
            lineTo(x(0), h.toFloat())
            close()
        }

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                withAlpha(color, 0x66), withAlpha(color, 0x00),
                Shader.TileMode.CLAMP
            )
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            this.color = color
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
        }

        canvas.drawPath(fill, fillPaint)
        canvas.drawPath(line, linePaint)
        canvas.drawCircle(x(values.lastIndex), y(values.last()), stroke * 1.3f, dotPaint)
        return bmp
    }

    private fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha shl 24)
}
