package org.lineageos.aperture.ui.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View

/** Small live brightness histogram. */
class HistogramView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {
    private val bins = FloatArray(BINS)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(170, 255, 255, 255) }
    private val path = Path()

    fun setBins(counts: IntArray) {
        val max = (counts.maxOrNull() ?: 1).coerceAtLeast(1).toFloat()
        for (i in bins.indices) bins[i] = counts[i] / max
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val l = paddingLeft.toFloat()
        val t = paddingTop.toFloat()
        val w = (width - paddingLeft - paddingRight).toFloat()
        val h = (height - paddingTop - paddingBottom).toFloat()
        path.reset()
        path.moveTo(l, t + h)
        for (i in bins.indices) {
            path.lineTo(l + w * i / (BINS - 1), t + h - bins[i] * h)
        }
        path.lineTo(l + w, t + h)
        path.close()
        canvas.drawPath(path, fill)
    }

    companion object {
        const val BINS = 64

        /** Luminance histogram of a downscaled copy of [bitmap]. Safe off the main thread. */
        fun compute(bitmap: android.graphics.Bitmap): IntArray {
            val w = 96
            val h = (bitmap.height * w / bitmap.width).coerceAtLeast(1)
            val small = android.graphics.Bitmap.createScaledBitmap(bitmap, w, h, false)
            val px = IntArray(w * h)
            small.getPixels(px, 0, w, 0, 0, w, h)
            if (small !== bitmap) small.recycle()
            val out = IntArray(BINS)
            for (c in px) {
                val lum = (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)).toInt()
                out[(lum * BINS / 256).coerceIn(0, BINS - 1)]++
            }
            return out
        }
    }
}
