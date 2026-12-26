package com.abobakerahmed.rafiq.ui.quran

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import com.abobakerahmed.rafiq.R

/**
 * One of the printed page's three ornament frames, drawn with its own text, for the free mode.
 *
 * The free mode used to carry none of them: it showed a card with the surah's name and its numbers
 * above a run of verses, so the same book looked like two different books depending on the mode.
 * This draws the print's own frames — the head of the page, the band that opens a surah, and the
 * foot — with the same panels in the same places, so the two modes read as one mushaf.
 *
 * Every size, face and fit here comes from [ChipSpec], the same one the printed page draws from, so
 * a chip is set identically in both modes.
 */
class MushafStrip(context: Context) : View(context) {

    enum class Kind { HEAD, BAND, FOOT }

    private data class Panel(
        val box: FloatArray,
        val text: String
    )

    var kind: Kind = Kind.HEAD
        set(value) {
            field = value
            frame = null
            requestLayout()
            invalidate()
        }

    /**
     * The colour the frame and its text are drawn in. Zero means "not set": the view then draws in
     * the theme's own accent, so the gold comes from the token and not from a literal.
     */
    var tint: Int = 0
        set(value) { field = value; invalidate() }

    /** The chip's face: the app's own font, the same one the printed page sets its chips in. */
    var face: Typeface? = null
        set(value) { field = value; invalidate() }

    private var panels: List<Panel> = emptyList()
    private var frame: Bitmap? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** The frame's own proportions: the height it needs for a given width. */
    private val aspect: Float
        get() = when (kind) {
            Kind.HEAD -> 98f / 1600f
            Kind.BAND -> 160f / 1437f
            Kind.FOOT -> 98f / 1600f
        }

    private fun frameRes(): Int = when (kind) {
        Kind.HEAD -> R.drawable.mushaf_frame_header
        Kind.BAND -> R.drawable.mushaf_band_chip
        Kind.FOOT -> R.drawable.mushaf_frame_footer
    }

    fun head(surahName: String, juz: String) {
        kind = Kind.HEAD
        panels = listOf(
            Panel(ChipSpec.HEAD_NAME, surahName),
            Panel(ChipSpec.HEAD_JUZ, juz)
        )
        invalidate()
    }

    /**
     * The surah's own band, in his frame and nobody else's: the ayah count in the right cartouche,
     * the name in the wide middle field, the type in the left cartouche, all inside the one shape he
     * drew. The fractions are measured off his drawing, not invented.
     *
     * The right pocket holds the count alone, as his count only — no word beside it, and no second
     * face: it is set exactly as the rest of the chip is.
     */
    fun band(name: String, ayahs: String, place: String) {
        kind = Kind.BAND
        panels = listOf(
            Panel(ChipSpec.BAND_NAME, name),
            Panel(ChipSpec.BAND_COUNT, ayahs),
            Panel(ChipSpec.BAND_PLACE, place)
        )
        invalidate()
    }

    fun foot(number: String) {
        kind = Kind.FOOT
        panels = listOf(Panel(ChipSpec.FOOT_NUMBER, number))
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = (w * aspect).toInt().coerceAtLeast(1)
        setMeasuredDimension(w, h)
    }

    /** The accent as this view's theme draws it, for when no caller has set a tint. */
    private fun themedAccent(): Int {
        val tv = android.util.TypedValue()
        val ok = context.theme.resolveAttribute(
            com.google.android.material.R.attr.colorPrimary, tv, true
        )
        return if (ok) tv.data else 0xFF000000.toInt()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val ink = if (tint != 0) tint else themedAccent()
        val bitmap = frame ?: BitmapFactory.decodeResource(resources, frameRes()).also { frame = it }
        if (bitmap != null) {
            paint.colorFilter = android.graphics.PorterDuffColorFilter(ink, android.graphics.PorterDuff.Mode.SRC_IN)
            val rect = android.graphics.RectF(0f, 0f, w, h)
            // The band is the one frame drawn in the accent, and its lines are fine enough that a
            // single pass left them short of it: laid down once, the ornament read as a darker gold
            // than the text sitting inside it. Laid down the same number of times as the printed
            // page lays it, the lines reach the accent and the chip is one colour.
            val passes = if (kind == Kind.BAND) ChipSpec.FRAME_PASSES else 1
            repeat(passes) { canvas.drawBitmap(bitmap, null, rect, paint) }
        }
        textPaint.typeface = face
        textPaint.color = ink
        textPaint.isFakeBoldText = true
        textPaint.textAlign = Paint.Align.CENTER
        for (panel in panels) {
            if (panel.text.isEmpty()) continue
            val left = panel.box[0] * w
            val right = panel.box[1] * w
            val top = panel.box[2] * h
            val bottom = panel.box[3] * h
            // The size comes from the screen, not from this frame's own width: the printed page's
            // frames sit inside its margins and the free mode's do not, so a frame-relative size
            // gave the same chip two different sizes in the two modes.
            textPaint.textSize = resources.displayMetrics.widthPixels * ChipSpec.TEXT
            // Shrink a long name until it fits its panel, never below a legible size.
            var size = textPaint.textSize
            while (size > 6f && textPaint.measureText(panel.text) > (right - left) * ChipSpec.FIT) {
                size -= 1f
                textPaint.textSize = size
            }
            val baseline = (top + bottom) / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(panel.text, (left + right) / 2f, baseline, textPaint)
        }
    }
}
