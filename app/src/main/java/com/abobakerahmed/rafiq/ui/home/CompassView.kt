package com.abobakerahmed.rafiq.ui.home

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import androidx.core.content.res.ResourcesCompat
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.core.Dates
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** A compass dial that turns with the phone and points a needle at the Kaaba. */
class CompassView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0
) : View(context, attrs, defStyle) {

    var qiblaBearing: Double = 136.85
        set(value) { field = value; invalidate() }

    /** Device heading in degrees from true north, or null when the sensor is missing. */
    var heading: Double? = null
        set(value) { field = value; invalidate() }

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density

    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val needlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val displayTypeface: Typeface? by lazy {
        ResourcesCompat.getFont(context, R.font.amiri_bold)
    }

    private fun color(attr: Int, fallback: Int): Int {
        val ta = context.obtainStyledAttributes(intArrayOf(attr))
        val c = ta.getColor(0, fallback)
        ta.recycle()
        return c
    }

    private val colorPrimary = color(com.google.android.material.R.attr.colorPrimary, Color.parseColor("#0E6B52"))
    private val colorOutline = color(com.google.android.material.R.attr.colorOutlineVariant, Color.parseColor("#33888888"))
    private val colorOnSurface = color(com.google.android.material.R.attr.colorOnSurface, Color.DKGRAY)
    private val colorOnSurfaceVariant = color(com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY)

    private val cardinalsAr = arrayOf("شمال", "شرق", "جنوب", "غرب")
    private val cardinalsEn = arrayOf("N", "E", "S", "W")

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(width, height) / 2f - dp(10f)

        ringPaint.color = colorOutline
        ringPaint.strokeWidth = dp(1.2f)
        canvas.drawCircle(cx, cy, radius, ringPaint)
        canvas.drawCircle(cx, cy, radius - dp(26f), ringPaint)

        val h = heading
        canvas.save()
        canvas.rotate(-(h ?: 0.0).toFloat(), cx, cy)

        // Ticks every five degrees, longer every thirty.
        for (deg in 0 until 360 step 5) {
            val major = deg % 30 == 0
            val outer = radius - dp(4f)
            val inner = outer - dp(if (major) 9f else 4f)
            tickPaint.color = if (major) colorOnSurfaceVariant else colorOutline
            tickPaint.strokeWidth = dp(if (major) 1.6f else 1f)
            val rad = Math.toRadians(deg.toDouble())
            canvas.drawLine(
                cx + (inner * sin(rad)).toFloat(), cy - (inner * cos(rad)).toFloat(),
                cx + (outer * sin(rad)).toFloat(), cy - (outer * cos(rad)).toFloat(),
                tickPaint
            )
        }

        textPaint.typeface = displayTypeface
        textPaint.textSize = dp(if (Dates.isArabic()) 11f else 12f)
        textPaint.color = colorOnSurfaceVariant
        val labels = if (Dates.isArabic()) cardinalsAr else cardinalsEn
        for (i in labels.indices) {
            val rad = Math.toRadians(i * 90.0)
            val r = radius - dp(18f)
            canvas.drawText(
                labels[i],
                cx + (r * sin(rad)).toFloat(),
                cy - (r * cos(rad)).toFloat() + dp(4f),
                textPaint
            )
        }
        // The qibla on the dial: a bar on the scale at the qibla bearing, in the accent colour.
        // It is drawn inside the rotated canvas, so it sits where the qibla is on the screen.
        canvas.save()
        canvas.rotate(qiblaBearing.toFloat(), cx, cy)
        tickPaint.color = colorPrimary
        tickPaint.strokeWidth = dp(4f)
        canvas.drawLine(cx, cy - (radius - dp(1f)), cx, cy - (radius - dp(18f)), tickPaint)
        canvas.restore()
        canvas.restore()

        if (h == null) {
            // No heading: draw the dial and the bearing only, never a made-up needle.
            centerPaint.color = colorOnSurfaceVariant
            canvas.drawCircle(cx, cy, dp(4f), centerPaint)
            return
        }

        // Fixed marker: the direction the phone is pointing right now.
        val marker = Path()
        marker.moveTo(cx, cy - radius + dp(1f))
        marker.lineTo(cx - dp(5f), cy - radius - dp(7f))
        marker.lineTo(cx + dp(5f), cy - radius - dp(7f))
        marker.close()
        needlePaint.color = colorPrimary
        canvas.drawPath(marker, needlePaint)

        // Needle to the qibla.
        canvas.save()
        canvas.rotate((qiblaBearing - (h ?: 0.0)).toFloat(), cx, cy)

        val needle = Path()
        needle.moveTo(cx, cy - radius + dp(30f))
        needle.lineTo(cx - dp(7f), cy)
        needle.lineTo(cx + dp(7f), cy)
        needle.close()
        needlePaint.color = colorPrimary
        canvas.drawPath(needle, needlePaint)

        val tail = Path()
        tail.moveTo(cx, cy + radius - dp(34f))
        tail.lineTo(cx - dp(5f), cy)
        tail.lineTo(cx + dp(5f), cy)
        tail.close()
        needlePaint.color = colorOutline
        canvas.drawPath(tail, needlePaint)

        canvas.restore()

        centerPaint.color = colorOnSurface
        canvas.drawCircle(cx, cy, dp(4f), centerPaint)
        centerPaint.color = colorPrimary
        canvas.drawCircle(cx, cy, dp(2.2f), centerPaint)
    }
}
