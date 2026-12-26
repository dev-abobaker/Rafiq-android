package com.abobakerahmed.rafiq.ui.quran

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import androidx.core.content.res.ResourcesCompat
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.core.TimeFmt

/**
 * One printed page: continuous justified Uthmani text, the ayah rosette inline at the end of its
 * verse, a surah band where a surah starts, and the text size fitted to the page the way a mushaf
 * is typeset rather than scrolled.
 */
class MushafPageView(context: Context) : View(context) {

    /** The Quran face the page falls back to: the Uthmani script, nothing else. */
    private val uthmani: Typeface? by lazy { ResourcesCompat.getFont(context, R.font.uthmanic_hafs) }

    /** The face the page is set in; null keeps the Uthmani face. */
    var faceTypeface: android.graphics.Typeface? = null
        set(value) {
            field = value
            // The page's text, its basmala and its margins and bands all take the face the reader
            // chose: nothing on the page keeps a face of its own.
            val resolved = value ?: uthmani
            body.typeface = resolved
            bismillah.typeface = resolved
            band.typeface = resolved
            requestLayout()
            invalidate()
        }

    private val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = uthmani
        color = 0xFFEDE6DA.toInt()
    }
    private val band = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = uthmani
    }
    private val bismillah = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = uthmani
    }

    private var text: CharSequence = ""
    private var bandText: String = ""
    private var bismillahText: String = ""
    private var ranges: List<IntArray> = emptyList() // [start, end, surah, ayah]
    private var layout: StaticLayout? = null
    private var textSizePx = 0f

    var onAyahTap: ((Int, Int) -> Unit)? = null

    /** A line the page prints centred: the surah name and its basmala. */
    data class CentreLine(val offset: Int, val text: String, val name: Boolean)

    var centreLines: List<CentreLine> = emptyList()

    /** A surah's opening card: name, ayat, number, place, juz and page, drawn over two lines. */
    data class SurahBand(
        val offset: Int,
        val name: String,
        val ayahCount: Int,
        val number: Int,
        val meccan: Boolean,
        val juz: Int,
        val page: Int
    )

    var surahBands: List<SurahBand> = emptyList()

    var accentColor: Int = 0xFFFFFFFF.toInt()
    var mutedColor: Int = 0x99FFFFFF.toInt()
    var outlineColor: Int = 0x33FFFFFF.toInt()

    private val density = resources.displayMetrics.density
    private fun dp(value: Float): Float = value * density

    /** The surah card's name: the face the reader chose, the same one the page is set in. */
    private val nameTypeface: Typeface? get() = faceTypeface ?: uthmani

    private val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val cardText = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val detailTypeface: Typeface? by lazy {
        com.abobakerahmed.rafiq.ui.Fonts.bold(context)
    }

    /** The selected run of ayat: the surah and the first and last ayah numbers. */
    var selSurah: Int = -1
    var selFrom: Int = -1
    var selTo: Int = -1

    private val selPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x40D4A64A
    }

    /** One size for the whole mushaf, worked out once from the densest pages. */
    var fixedTextSizePx: Float = 0f

    fun setPage(
        content: CharSequence,
        ranges: List<IntArray>,
        surahBand: String,
        color: Int,
        bismillahLine: String = ""
    ) {
        this.text = content
        this.ranges = ranges
        this.bandText = surahBand
        this.bismillahText = bismillahLine
        body.color = color
        band.color = color
        bismillah.color = color
        layout = null
        requestLayout()
        invalidate()
    }

    private fun build(width: Int, height: Int) {
        if (width <= 0 || height <= 0 || text.isEmpty()) return
        val bandHeight = bandSpace()
        val available = height - paddingTop - paddingBottom - bandHeight
        if (fixedTextSizePx > 0f) {
            var size = fixedTextSizePx
            body.textSize = size
            val w = width - paddingLeft - paddingRight
            var page = makeLayout(w, size, 1.06f)
            if (page.height > available) {
                // The page is taller than its box: shrink until the last line is inside it.
                var guard = 0
                while (page.height > available && size > fixedTextSizePx * 0.55f && guard < 90) {
                    size *= 0.98f
                    body.textSize = size
                    page = makeLayout(w, size, 1.06f)
                    guard++
                }
            }
            if (page.lineCount > 1 && page.height < available) {
                // A short page still fills its box: the lines are spread down the whole text
                // area at the same type size, the way a printed page is typeset.
                // The leading is capped: past about 1.6 times the normal line height a short page
                // reads as stretched, so it stays a block at the top instead.
                var mult = (1.06f * available / page.height).coerceAtMost(1.7f)
                var spread = makeLayout(w, size, mult)
                var guard = 0
                while (spread.height > available && mult > 1.06f && guard < 60) {
                    mult -= 0.03f
                    spread = makeLayout(w, size, mult)
                    guard++
                }
                if (spread.height <= available) page = spread
            }
            layout = page
            textSizePx = size
            return
        }
        var size = width / 14f
        var chosen: StaticLayout? = null
        var chosenSize = size
        var guard = 0
        while (size > width / 40f && guard < 90) {
            body.textSize = size
            val l = makeLayout(width - paddingLeft - paddingRight, size)
            if (l.height <= available) {
                chosen = l
                chosenSize = size
                break
            }
            size *= 0.985f
            guard++
        }
        if (chosen == null) {
            body.textSize = width / 40f
            chosen = makeLayout(width - paddingLeft - paddingRight, body.textSize)
            chosenSize = body.textSize
        }
        layout = chosen
        textSizePx = chosenSize
    }

    private fun makeLayout(width: Int, size: Float, spacing: Float = 1.06f): StaticLayout {
        val builder = StaticLayout.Builder.obtain(text, 0, text.length, body, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setLineSpacing(0f, spacing)
            .setIncludePad(false)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            builder.setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD)
        }
        return builder.build()
    }

    /** Room the surah band and the bismillah line take above the body text. */
    private fun bandSpace(): Float {
        var space = 0f
        if (bandText.isNotEmpty()) space += body.textSize * 2.2f
        if (bismillahText.isNotEmpty()) space += body.textSize * 1.9f
        return space
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        build(w, h)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        if (layout == null) build(measuredWidth, measuredHeight)
    }

    override fun onDraw(canvas: Canvas) {
        val l = layout ?: return
        var y = paddingTop.toFloat()
        if (bandText.isNotEmpty()) {
            band.textSize = textSizePx * 1.15f
            canvas.drawText(bandText, (width + paddingLeft - paddingRight) / 2f, y + textSizePx * 1.6f, band)
            y += textSizePx * 2.2f
        }
        if (bismillahText.isNotEmpty()) {
            bismillah.textSize = textSizePx
            canvas.drawText(bismillahText, (width + paddingLeft - paddingRight) / 2f, y + textSizePx * 1.25f, bismillah)
            y += textSizePx * 1.9f
        }
        canvas.save()
        canvas.translate(paddingLeft.toFloat(), y)
        if (selSurah > 0 && selFrom > 0) {
            val lo = minOf(selFrom, selTo)
            val hi = maxOf(selFrom, selTo)
            for (r in ranges) {
                if (r[2] != selSurah || r[3] < lo || r[3] > hi) continue
                val firstLine = l.getLineForOffset(r[0].coerceAtMost(l.text.length - 1))
                val lastLine = l.getLineForOffset(r[1].coerceAtMost(l.text.length - 1))
                for (line in firstLine..lastLine) {
                    canvas.drawRect(
                        0f,
                        l.getLineTop(line).toFloat(),
                        (width - paddingLeft - paddingRight).toFloat(),
                        l.getLineBottom(line).toFloat(),
                        selPaint
                    )
                }
            }
        }
        l.draw(canvas)
        canvas.restore()
        // The surah card: a rounded box over the two reserved lines, then its details.
        for (band in surahBands) {
            val len = l.text?.length ?: 0
            if (len <= 0) continue
            val row = l.getLineForOffset(band.offset.coerceIn(0, len - 1))
            val lastRow = (row + 1).coerceAtMost((l.lineCount - 1).coerceAtLeast(row))
            val left = paddingLeft + dp(2f)
            val right = width - paddingRight - dp(2f)
            // The two reserved lines are tall on a short, spread page; the card itself stays a
            // card and is centred on them.
            val lineTop = y + l.getLineTop(row)
            val lineBottom = y + l.getLineBottom(lastRow)
            // A clear gap above and below the card, 20px each, so it does not touch the ayat.
            val gap = dp(20f)
            val boxHeight = (minOf(lineBottom - lineTop, textSizePx * 2.7f) - 2 * gap)
                .coerceAtLeast(textSizePx * 1.6f)
            val middle = (lineTop + lineBottom) / 2f
            val top = middle - boxHeight / 2f
            val bottom = middle + boxHeight / 2f
            cardStroke.color = outlineColor
            cardStroke.strokeWidth = dp(1f)
            canvas.drawRoundRect(left, top, right, bottom, dp(9f), dp(9f), cardStroke)

            val base1 = top + boxHeight * 0.40f
            val base2 = top + boxHeight * 0.80f
            val inset = dp(9f)

            cardText.typeface = nameTypeface
            cardText.textSize = textSizePx * 0.8f
            cardText.color = accentColor
            cardText.textAlign = Paint.Align.CENTER
            canvas.drawText(band.name, (left + right) / 2f, base1, cardText)

            cardText.typeface = detailTypeface
            cardText.textSize = textSizePx * 0.55f
            cardText.color = mutedColor
            cardText.textAlign = Paint.Align.RIGHT
            canvas.drawText(
                context.getString(R.string.quran_card_ayahs, TimeFmt.digits(band.ayahCount.toString())),
                right - inset, base1, cardText
            )
            cardText.textAlign = Paint.Align.LEFT
            val place = context.getString(
                if (band.meccan) R.string.revelation_meccan else R.string.revelation_medinan
            )
            canvas.drawText(
                context.getString(R.string.quran_card_number, TimeFmt.digits(band.number.toString())) +
                    " · " + place,
                left + inset, base1, cardText
            )
            cardText.textAlign = Paint.Align.RIGHT
            canvas.drawText(
                context.getString(R.string.quran_card_juz, TimeFmt.digits(band.juz.toString())),
                right - inset, base2, cardText
            )
            cardText.textAlign = Paint.Align.LEFT
            canvas.drawText(
                context.getString(R.string.quran_card_page, TimeFmt.digits(band.page.toString())),
                left + inset, base2, cardText
            )
        }

        for (line in centreLines) {
            val index = line.offset.coerceIn(0, (l.text?.length ?: 1) - 1)
            val row = l.getLineForOffset(index)
            val baseline = y + l.getLineBaseline(row)
            val paint = if (line.name) band else bismillah
            paint.textSize = if (line.name) textSizePx * 1.15f else textSizePx
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(line.text, (width + paddingLeft - paddingRight) / 2f, baseline, paint)
        }
    }

    /** Which ayah sits under a touch, using the line the finger landed on. */
    fun ayahAt(x: Float, y: Float): Pair<Int, Int>? {
        val l = layout ?: return null
        var bandHeight = 0f
        if (bandText.isNotEmpty()) bandHeight += textSizePx * 2.2f
        if (bismillahText.isNotEmpty()) bandHeight += textSizePx * 1.9f
        val localY = y - paddingTop - bandHeight
        if (localY < 0) return null
        val line = l.getLineForVertical(localY.toInt())
        val offset = l.getOffsetForHorizontal(line, x - paddingLeft)
        val hit = ranges.firstOrNull { offset >= it[0] && offset <= it[1] } ?: return null
        return hit[2] to hit[3]
    }

    companion object {
        /** The largest size at which every sample page fits its page box. */
        fun fitSize(
            context: Context,
            pages: List<CharSequence>,
            widthPx: Int,
            heightPx: Int,
            face: android.graphics.Typeface? = null
        ): Float {
            if (pages.isEmpty() || widthPx <= 0 || heightPx <= 0) return 0f
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = face ?: ResourcesCompat.getFont(context, R.font.uthmanic_hafs)
            }
            fun layoutFor(text: CharSequence, size: Float): StaticLayout {
                paint.textSize = size
                val builder = StaticLayout.Builder.obtain(text, 0, text.length, paint, widthPx)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setTextDirection(TextDirectionHeuristics.RTL)
                    .setLineSpacing(0f, 1.06f)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    builder.setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD)
                }
                return builder.build()
            }
            var size = widthPx / 12f
            var guard = 0
            while (size > widthPx / 40f && guard < 90) {
                if (pages.all { layoutFor(it, size).height <= heightPx }) return size
                size *= 0.985f
                guard++
            }
            return widthPx / 40f
        }
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
