package com.abobakerahmed.rafiq.ui

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable

/**
 * A circle in two colours, split down the middle: the automatic colour entry, drawn so it reads as
 * the two colours it stands for rather than as a third one. The order is the row's own order, so
 * the left half is the colour that entry takes on the dark theme.
 */
class SplitCircle(
    private val left: Int,
    private val right: Int,
    private val ring: Int?,
    private val stroke: Float
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(canvas: Canvas) {
        val b = bounds
        val r = minOf(b.width(), b.height()) / 2f - stroke / 2f
        val cx = b.exactCenterX()
        val cy = b.exactCenterY()
        paint.style = Paint.Style.FILL
        canvas.save()
        canvas.clipRect(cx - r - stroke, cy - r - stroke, cx, cy + r + stroke)
        paint.color = left
        canvas.drawCircle(cx, cy, r, paint)
        canvas.restore()
        canvas.save()
        canvas.clipRect(cx, cy - r - stroke, cx + r + stroke, cy + r + stroke)
        paint.color = right
        canvas.drawCircle(cx, cy, r, paint)
        canvas.restore()
        if (ring != null) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = stroke
            paint.color = ring
            canvas.drawCircle(cx, cy, r, paint)
        }
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}
