package com.abobakerahmed.rafiq.ui.quran

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import androidx.core.content.res.ResourcesCompat
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.core.MushafLayout

/**
 * A page of the printed Madinah mushaf, drawn as a page: fifteen lines where the print puts them,
 * each line justified to the width of the text block, the surah band and the basmala on their own
 * lines, the ayah rosettes inline, the juz and the page number in the margins. The page is laid out
 * in page units and then scaled whole, so raising the size never reflows a line.
 *
 * The words are hit-tested as they are drawn, so a tap on an ayah opens its tafsir and a long press
 * selects it, exactly as the reflowing page does.
 */
class MushafPrintPageView(context: Context) : View(context) {

    companion object {
        const val PAGE_W = 600f
        const val PAGE_H = 866f
        private const val MARGIN_X = 34f
        private const val HEADER_Y = 24f
        private const val TEXT_TOP = 46f
        private const val TEXT_BOTTOM = 54f
        private const val TEXT_SIZE = 29f
        /** A line never stretches past this, so a wide line still reads as the same hand. */
        private const val SCALE_MAX = 1.02f
        private const val SCALE_MIN = 0.92f
        /** The word gap may open this much over a normal space, and no more. */
        private const val GAP_MAX = 6f
        /** The frame the print gives the two opening pages. */
        private const val FRAME_INSET = 14f
        // His frame's own proportions at the page's width: 532 across wants 59 down, and the
        // slot keeps a hair of clearance, so the ornament is not stretched sideways.
        private const val BAND_H = 57f
        /** The proportions of the three ornament frames, measured from the images themselves. */
        private const val HEADER_ASPECT = 98f / 1600f
        private const val BAND_ASPECT = 160f / 1437f
        /** The basmala as the print writes it, in the page's own orthography. */
        private const val BASMALA = "بِسۡمِ ٱللَّهِ ٱلرَّحۡمَٰنِ ٱلرَّحِيمِ"
        private const val BASMALA_SIZE = 28f
        private const val MIN_SCALE = 0.80f
        private const val MAX_SCALE = 1.22f
        private const val PINCH_MAX = 3.0f
    }

    var ink: Int = Color.WHITE
        set(value) { field = value; invalidate() }
    var accent: Int = Color.WHITE
        set(value) { field = value; invalidate() }
    var muted: Int = Color.GRAY
        set(value) { field = value; invalidate() }
    var outline: Int = Color.DKGRAY
        set(value) { field = value; invalidate() }
    var face: Typeface? = null
        set(value) { field = value; body.typeface = value; invalidate() }
    var sizePercent: Int = 100
        set(value) { field = value.coerceIn(10, 200); clampPan(); invalidate() }
    var pageNumber: Int = 1
        set(value) { field = value; page = null; panX = 0f; panY = 0f; pinch = 1f; invalidate() }

    /** Every word the page has drawn since the last reset, for the check against the source text. */
    val drawnWords = mutableListOf<String>()

    /** A tap on an ayah: the surah and the ayah. */
    var onAyahTap: ((Int, Int) -> Unit)? = null

    /** A long press on an ayah: the surah and the ayah. */
    var onAyahLongPress: ((Int, Int) -> Unit)? = null

    var selSurah: Int = -1
        set(value) { field = value; invalidate() }
    var selFrom: Int = -1
        set(value) { field = value; invalidate() }
    var selTo: Int = -1
        set(value) { field = value; invalidate() }

    private var page: MushafLayout.Page? = null
    private var ayahs: List<IntArray> = emptyList()
    private var pinch = 1f
    private var panX = 0f
    private var panY = 0f

    /** Where the page was actually drawn, so a touch can be turned back into page coordinates. */
    private var drawZoom = 1f

    /** The height's own scale, which carries the extra tenth and the size, so a touch maps back. */
    private var drawZoomY = 1f

    /**
     * The printed page's height against its printed proportions: a tenth taller, same width, while
     * the phone is on gesture navigation. A three-button navigation bar takes that room off the
     * screen, so the tenth comes off with it and the last line is not cut behind the tab bar.
     */
    var tallerFactor: Float = 1.10f
    private var drawDx = 0f
    private var drawDy = 0f

    private val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = TEXT_SIZE }
    private val bandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val smallPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val marginPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val highlight = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rosette = Path()

    /** The page's margins and bands take the face the reader chose, the same one as its text. */
    /**
     * The chip's own face: the app font, in the printed page as in the free one, whatever the
     * mushaf body is set in. Set by the caller; the body face is the fallback.
     */
    var chipFace: Typeface? = null
    private val nameFace: Typeface? get() = chipFace ?: face

    /** The face whose U+06DD carries the ornate ayah number: the medallion of the printed page. */
    private val rosetteFace: Typeface? by lazy { ResourcesCompat.getFont(context, R.font.uthmanic_hafs) }

    /**
     * The accent the ayah number is drawn in, resolved from the app's own accent for the theme in
     * force: #D7AA77 on the dark theme with the gold accent, #B57F3D on the light one, and whatever
     * the chosen accent is otherwise. Never a fixed pair and never the caller's leftover value.
     */
    private val accentInk: Int
        get() = com.abobakerahmed.rafiq.ui.Ui.accentThemed(
            context, com.abobakerahmed.rafiq.core.Prefs(context).accent
        )

    /** Whether this page is drawn in the Hafs face, which needs the two substitutions. */
    private val hafsFace: Boolean get() = face != null && face == rosetteFace

    /**
     * The three ornament frames of the printed page, as he drew them: the head of every page, its
     * foot, and the band that opens a surah. The images are white line on black; their black was
     * keyed to transparency, so the frame takes whatever colour it is drawn in and the page shows
     * through the spaces between the lines.
     */
    private val headerFrame: Bitmap? by lazy { BitmapFactory.decodeResource(resources, R.drawable.mushaf_frame_header) }
    private val footerFrame: Bitmap? by lazy { BitmapFactory.decodeResource(resources, R.drawable.mushaf_frame_footer) }
    // The band that opens a surah is the chip's own frame, the one he drew for it, so the page
    // and the free mode's chip are the same shape and not two drawings of it.
    private val bandFrame: Bitmap? by lazy { BitmapFactory.decodeResource(resources, R.drawable.mushaf_band_chip) }
    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val frameRect = RectF()

    /**
     * Draws one frame into the given box, in one colour. False when the image did not load.
     *
     * [passes] lays the drawing down more than once. The frames are fine white line on nothing, and
     * one pass leaves the thinnest of those lines short of the colour they are drawn in: the band
     * came out a darker gold than the text inside it. Laid down the number of times [ChipSpec] names,
     * the lines reach the accent and the chip is one colour.
     */
    private fun drawFrame(
        canvas: Canvas, frame: Bitmap?, left: Float, top: Float, right: Float, bottom: Float, tint: Int,
        passes: Int = 1
    ): Boolean {
        if (frame == null || frame.isRecycled) return false
        framePaint.colorFilter = PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN)
        frameRect.set(left, top, right, bottom)
        repeat(passes) { canvas.drawBitmap(frame, null, frameRect, framePaint) }
        return true
    }

    /**
     * One piece of text inside one empty panel of a frame, given as fractions of the frame's own
     * width and height. The size shrinks rather than letting the text spill over the panel's line.
     */
    private fun drawInPanel(
        canvas: Canvas,
        frameLeft: Float, frameTop: Float, frameW: Float, frameH: Float,
        x0: Float, x1: Float, y0: Float, y1: Float,
        text: String, size: Float, color: Int, bold: Boolean = false
    ) {
        if (text.isEmpty()) return
        val left = frameLeft + frameW * x0
        val right = frameLeft + frameW * x1
        val top = frameTop + frameH * y0
        val bottom = frameTop + frameH * y1
        // One face for every chip: the app's own font, in both modes, on all three frames.
        smallPaint.typeface = nameFace
        smallPaint.isFakeBoldText = bold
        smallPaint.color = color
        smallPaint.textAlign = Paint.Align.CENTER
        var point = size
        smallPaint.textSize = point
        val measured = smallPaint.measureText(text)
        val room = (right - left) * ChipSpec.FIT
        if (measured > room && measured > 0f) {
            point *= room / measured
            smallPaint.textSize = point
        }
        val metrics = smallPaint.fontMetrics
        val baseline = (top + bottom) / 2f - (metrics.ascent + metrics.descent) / 2f
        canvas.drawText(text, (left + right) / 2f, baseline, smallPaint)
    }

    /** One word where it was drawn, with the ayah it belongs to. */
    private class Hit(
        val left: Float,
        val right: Float,
        val top: Float,
        val bottom: Float,
        val surah: Int,
        val ayah: Int,
        val text: String
    )

    private val hits = ArrayList<Hit>()

    /** The word selection: two word indices into [hits], and whether it is being dragged. */
    private var selA = -1
    private var selB = -1
    private var draggingHandle = 0
    private val handleR = 14f

    /** Called when a selection starts or changes, so the screen can show its copy action. */
    var onWordSelection: ((String) -> Unit)? = null
    var onSelectionCleared: (() -> Unit)? = null

    /** Exactly the selected text, words joined the way the page reads them. */
    fun selectedText(): String {
        if (selA < 0 || selB < 0 || hits.isEmpty()) return ""
        val from = minOf(selA, selB).coerceIn(0, hits.size - 1)
        val to = maxOf(selA, selB).coerceIn(0, hits.size - 1)
        return (from..to).joinToString(" ") { hits[it].text }
    }

    /** The whole page as one selection. */
    fun selectAll() {
        if (hits.isEmpty()) return
        selA = 0
        selB = hits.size - 1
        invalidate()
        onWordSelection?.invoke(selectedText())
    }

    fun clearSelection() {
        if (selA < 0) return
        selA = -1
        selB = -1
        draggingHandle = 0
        invalidate()
        onSelectionCleared?.invoke()
    }

    /**
     * The selection as a text editor draws it: the range filled behind the words, and a handle at
     * each end, filled with the accent and ringed so they read on the ink of the page.
     */
    private fun drawSelection(canvas: Canvas) {
        if (selA < 0 || selB < 0 || hits.isEmpty()) return
        val from = minOf(selA, selB).coerceIn(0, hits.size - 1)
        val to = maxOf(selA, selB).coerceIn(0, hits.size - 1)
        fill.color = withAlpha(accent, 0x66)
        for (i in from..to) {
            val hit = hits[i]
            canvas.drawRect(hit.left, hit.top, hit.right, hit.bottom, fill)
        }
        val first = hits[from]
        val last = hits[to]
        val y = maxOf(first.bottom, last.bottom)
        for ((x, start) in listOf(first.right to true, last.left to false)) {
            canvas.drawCircle(x, y, handleR * 0.55f, fill)
            fill.color = accent
            canvas.drawCircle(x, y, handleR * 0.55f, fill)
            fill.color = withAlpha(accent, 0x66)
            stroke.color = accent
            stroke.strokeWidth = 2f
            canvas.drawCircle(x, y, handleR * 0.55f, stroke)
            if (start) canvas.drawRect(x - 1.5f, y - handleR * 1.6f, x + 1.5f, y, fill)
            else canvas.drawRect(x - 1.5f, y - handleR * 1.6f, x + 1.5f, y, fill)
        }
    }

    /** The word under a touch, in page coordinates. */
    private fun wordAt(x: Float, y: Float): Int {
        if (drawZoom <= 0f) return -1
        val px = (x - drawDx) / drawZoom
        val py = (y - drawDy) / drawZoomY
        var best = -1
        var bestDistance = Float.MAX_VALUE
        for (i in hits.indices) {
            val hit = hits[i]
            if (py < hit.top - 10f || py > hit.bottom + 10f) continue
            val distance = when {
                px < hit.left -> hit.left - px
                px > hit.right -> px - hit.right
                else -> 0f
            }
            if (distance < bestDistance) {
                bestDistance = distance
                best = i
            }
        }
        return best
    }

    /** The measured scale each line needed, for the checks that compare against the print. */
    val lineScales = ArrayList<Float>()

    /** One glyph scale for the whole page, so no line is stretched against another. */
    private var pageGlyph = 1f

    /** How far the text block is pulled in from the margins on a page that needs it. */
    private var blockInset = 0f

    /** Al-Fatiha and the opening of Al-Baqarah set every line centred on the page's axis. */
    private var centredPage = false

    /** How many kashidas each line took, for the checks that measure the page. */
    val lineTatweels = ArrayList<Int>()

    /** What each text line actually came out as, for the checks that measure the page. */
    val lineWidths = ArrayList<Float>()
    val lineScaleXes = ArrayList<Float>()
    val lineGapRatios = ArrayList<Float>()

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            pinch = (pinch * detector.scaleFactor).coerceIn(1f, PINCH_MAX)
            clampPan()
            invalidate()
            return true
        }
    })

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            val hit = ayahAt(e.x, e.y) ?: return false
            onAyahTap?.invoke(hit[0], hit[1])
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            // A long press on a verse opens its own sheet: copy, share, tafsir and the bookmark.
            // The word-level selection stays for a press that lands off the verses themselves.
            val verse = ayahAt(e.x, e.y)
            if (verse != null && onAyahLongPress != null) {
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                onAyahLongPress?.invoke(verse[0], verse[1])
                return
            }
            val word = wordAt(e.x, e.y)
            if (word < 0) return
            selA = word
            selB = word
            draggingHandle = 2
            invalidate()
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            onWordSelection?.invoke(selectedText())
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            if (selA >= 0 && e2 != null) {
                // Dragging with a selection up extends it word by word, across lines and across
                // the page, the way a text editor does.
                val word = wordAt(e2.x, e2.y)
                if (word >= 0 && word != selB) {
                    selB = word
                    invalidate()
                    onWordSelection?.invoke(selectedText())
                }
                return true
            }
            if (scaleDetector.isInProgress || !canPan()) return false
            panX -= distanceX
            panY -= distanceY
            clampPan()
            invalidate()
            return true
        }
    })

    fun reload() {
        page = null
        invalidate()
    }

    /** True when the page is bigger than the window, so dragging it means something. */
    private fun canPan(): Boolean {
        val zoom = width / PAGE_W * (sizePercent / 100f) * pinch
        return PAGE_W * zoom > width + 1f || PAGE_H * zoom > height + 1f
    }

    private fun clampPan() {
        val zoom = if (width > 0 && height > 0) {
            minOf(width / PAGE_W, height / PAGE_H) * (sizePercent / 100f) * pinch
        } else 0f
        if (zoom <= 0f) return
        val pageW = PAGE_W * zoom
        val pageH = PAGE_H * zoom
        panX = if (pageW <= width) 0f else panX.coerceIn(width - pageW, 0f)
        panY = if (pageH <= height) 0f else panY.coerceIn(height - pageH, 0f)
    }

    override fun onDraw(canvas: Canvas) {
        val data = page ?: MushafLayout.page(context, pageNumber)?.also {
            page = it
            ayahs = ayahMap(it)
        } ?: return
        // The page takes the whole box it is given: whichever of width or height runs out first
        // sets the size, so it fills the space between the header and the tab bar without cropping.
        val fit = minOf(width / PAGE_W, height / PAGE_H)
        // The size spends itself on the height and never on the width: the page keeps the width the
        // box gives it, so a bigger size makes it taller and does not stretch it across.
        val sizeFactor = sizePercent / 100f
        val zoom = fit * pinch
        val pageW = PAGE_W * zoom
        // The printed page stands a tenth taller than its own printed proportions, and no wider:
        // the width is exactly what it was, only the height grows, so nothing is stretched across.
        val pageH = PAGE_H * zoom * tallerFactor * sizeFactor
        val dx = if (pageW <= width) (width - pageW) / 2f else 0f
        val dy = if (pageH <= height) (height - pageH) / 2f else 0f
        drawZoom = zoom
        drawZoomY = zoom * tallerFactor * sizeFactor
        drawDx = dx + panX
        drawDy = dy + panY
        canvas.save()
        canvas.translate(drawDx, drawDy)
        canvas.scale(zoom, zoom * tallerFactor * sizeFactor)
        hits.clear()
        drawPage(canvas, data)
        drawSelection(canvas)
        canvas.restore()
    }

    /**
     * The ayah each word belongs to. Walking the page backwards assigns every word the number of
     * the rosette that closes its verse, which is how the printed page marks it.
     */
    private fun ayahMap(data: MushafLayout.Page): List<IntArray> {
        val out = ArrayList<IntArray>(data.lines.size)
        var current = -1
        for (i in data.lines.indices.reversed()) {
            val line = data.lines[i]
            val numbers = IntArray(line.words.size) { -1 }
            for (j in line.words.indices.reversed()) {
                val token = line.words[j]
                if (token.startsWith("^")) {
                    current = token.substring(1).toIntOrNull() ?: current
                    numbers[j] = current
                } else {
                    numbers[j] = current
                }
            }
            out.add(numbers)
        }
        out.reverse()
        return out
    }

    /** The ornament at the head of every page: the surah's name in the middle, the juz beside it. */
    private fun drawHeaderFrame(canvas: Canvas, data: MushafLayout.Page) {
        val left = MARGIN_X
        val right = PAGE_W - MARGIN_X
        val w = right - left
        val h = w * HEADER_ASPECT
        val top = 2f
        val bottom = top + h
        if (!drawFrame(canvas, headerFrame, left, top, right, bottom, ink)) {
            marginPaint.textSize = 17f
            marginPaint.typeface = nameFace
            marginPaint.color = muted
            marginPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(
                com.abobakerahmed.rafiq.core.Quran.surahName(context, data.firstSurah), MARGIN_X, HEADER_Y, marginPaint
            )
            marginPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText(
                "الجزء " + data.juz, PAGE_W - MARGIN_X, HEADER_Y, marginPaint
            )
            return
        }
        // The frame has a panel at each end: the surah's number before its name on the right, the
        // juz on the left, as he wrote both.
        val n = ChipSpec.HEAD_NAME
        drawInPanel(
            canvas, left, top, w, h, n[0], n[1], n[2], n[3],
            data.firstSurah.toString() + " - " +
                com.abobakerahmed.rafiq.core.Quran.surahName(context, data.firstSurah),
            PAGE_W * ChipSpec.TEXT, ink
        )
        val j = ChipSpec.HEAD_JUZ
        drawInPanel(
            canvas, left, top, w, h, j[0], j[1], j[2], j[3],
            context.getString(
                R.string.mushaf_juz_number, data.juz.toString()
            ), PAGE_W * ChipSpec.TEXT, ink
        )
    }

    private fun drawPage(canvas: Canvas, data: MushafLayout.Page) {
        // Al-Fatiha and the opening of Al-Baqarah are the print's two framed pages: the text sits
        // inside a decorated border and is pulled in from the margins to clear it.
        // The two opening pages are the print's centred pages: the text block is the full width and
        // every line sits on the page's own axis, ragged on both sides, with no frame.
        centredPage = data.number == 1 || data.number == 2
        blockInset = 0f
        val textTop = TEXT_TOP
        val textBottom = TEXT_BOTTOM
        // A page that opens a surah carries its band as an extra line, so the lines on the page
        // set the step: the fifteen text lines stay where the print puts them.
        val step = (PAGE_H - textTop - textBottom) / data.lines.size.coerceAtLeast(1)

        // The head of the page: his frame, the surah in its central medallion and the juz in the
        // small panel beside it, both in the accent the frame is drawn in.
        drawHeaderFrame(canvas, data)

        lineScales.clear()
        lineTatweels.clear()
        lineWidths.clear()
        lineScaleXes.clear()
        lineGapRatios.clear()
        // One glyph scale for the whole page: the size that lets the widest line sit inside the
        // block, and never larger than the type's own. No line is ever stretched to reach a margin.
        body.typeface = face
        body.textSize = TEXT_SIZE
        var widest = 0f
        for (line in data.lines) {
            if (line.kind != "text" || line.words.isEmpty()) continue
            var w = 0f
            for (token in line.words) {
                w += if (token.startsWith("^")) TEXT_SIZE * 0.52f * (2.8f + 0.68f) else body.measureText(token)
            }
            w += body.measureText(" ") * (line.words.size - 1).coerceAtLeast(0)
            if (w > widest) widest = w
        }
        val blockW = PAGE_W - 2 * (MARGIN_X + blockInset)
        pageGlyph = if (widest > blockW && widest > 0f) blockW / widest else 1f
        for ((index, line) in data.lines.withIndex()) {
            val top = textTop + (line.number - 1) * step
            when {
                // A band that opens the page is pulled towards the head, because the gap between
                // the header ornament and it was wider than the print's. A band inside the page
                // sits lower instead, so the last line of the surah above it does not touch it.
                line.kind == "surah" -> drawSurahBand(
                    canvas, top + step / 2f + (if (line.number == 1) -7f else 6f), line.surah
                )
                line.kind == "basmala" || isBasmalaLine(line) ->
                    drawBasmala(canvas, top + step / 2f)
                else -> drawTextLine(canvas, top + step / 2f, line, ayahs.getOrNull(index), closesSurah(data, index, line))
            }
        }
        drawPageNumber(canvas)
    }

    /** Al-Fatiha's basmala is a text line in the layout data, not a basmala line: catch it. */
    private fun isBasmalaLine(line: MushafLayout.Line): Boolean {
        if (line.kind != "text" || line.words.size < 4) return false
        val words = line.words.filter { !it.startsWith("^") }
        return words.size == 4 && words.joinToString(" ") == BASMALA
    }

    /**
     * The decorated border the print gives Al-Fatiha and the opening of Al-Baqarah: two rules with
     * a medallion in each corner and a small finial at the head of the page. Only those two pages
     * carry it.
     */
    private fun drawFrame(canvas: Canvas) {
        val left = MARGIN_X - 12f
        val right = PAGE_W - MARGIN_X + 12f
        val top = TEXT_TOP - 16f
        val bottom = PAGE_H - TEXT_BOTTOM + 16f
        val accent = com.abobakerahmed.rafiq.ui.Ui.primary(context)
        stroke.color = withAlpha(accent, 0xB0)
        stroke.strokeWidth = 2.6f
        val outer = RectF(left, top, right, bottom)
        canvas.drawRoundRect(outer, 26f, 26f, stroke)
        stroke.color = withAlpha(accent, 0x70)
        stroke.strokeWidth = 1.1f
        canvas.drawRoundRect(
            RectF(left + 7f, top + 7f, right - 7f, bottom - 7f), 20f, 20f, stroke
        )
        fill.color = withAlpha(accent, 0x88)
        for ((cx, cy) in listOf(
            left + 7f to top + 7f, right - 7f to top + 7f,
            left + 7f to bottom - 7f, right - 7f to bottom - 7f
        )) {
            val path = Path()
            path.moveTo(cx, cy - 7f)
            path.lineTo(cx + 7f, cy)
            path.lineTo(cx, cy + 7f)
            path.lineTo(cx - 7f, cy)
            path.close()
            canvas.drawPath(path, fill)
            fill.color = withAlpha(accent, 0x88)
            canvas.drawCircle(cx, cy, 2.4f, fill)
        }
        // A small finial at the head of the frame, the way the print tops its page.
        val fx = (left + right) / 2f
        val path = Path()
        path.moveTo(fx, top - 9f)
        path.lineTo(fx + 5f, top - 1f)
        path.lineTo(fx - 5f, top - 1f)
        path.close()
        canvas.drawPath(path, fill)
    }

    /**
     * The surah's card, drawn in the line the print gives the surah band, so the fifteen text
     * lines never move: the name in the middle, the ayah count and the surah number on its right,
     * مكية or مدنية and the juz on its left. The page number stays in the margin below the text.
     */
    private fun drawSurahBand(canvas: Canvas, centreY: Float, surah: Int) {
        val entry = runCatching {
            com.abobakerahmed.rafiq.core.Quran.surahs(context).firstOrNull { it.index == surah }
        }.getOrNull()
        // His band, fitted to the one line the print gives a surah: the name in the wide panel,
        // then its ayah count, its place in the book, its type and its juz in the four small ones.
        val left = MARGIN_X
        val right = PAGE_W - MARGIN_X
        val w = right - left
        val h = minOf(w * BAND_ASPECT, BAND_H)
        val top = centreY - h / 2f
        val bottom = centreY + h / 2f
        if (drawFrame(canvas, bandFrame, left, top, right, bottom, accent, ChipSpec.FRAME_PASSES)) {
            // His three panels, the chip's own: the name in the wide middle field, carrying its
            // number before it, the ayah count alone in the right cartouche, the type alone in the
            // left one.
            // The name alone in the middle field: the number belongs to the page's header, not here.
            val name = ChipSpec.BAND_NAME
            drawInPanel(
                canvas, left, top, w, h, name[0], name[1], name[2], name[3],
                com.abobakerahmed.rafiq.core.Quran.surahName(context, surah), PAGE_W * ChipSpec.TEXT, accent
            )
            if (entry != null) {
                val place = context.getString(
                    if (entry.revelation.startsWith("Mecc")) R.string.revelation_meccan else R.string.revelation_medinan
                )
                // The count alone: a number in the cartouche, no medallion and no word. It follows
                // the app's own numbering, as every other number on the page does.
                val count = ChipSpec.BAND_COUNT
                drawInPanel(
                    canvas, left, top, w, h, count[0], count[1], count[2], count[3],
                    com.abobakerahmed.rafiq.core.TimeFmt.digits(entry.ayahs.toString()),
                    PAGE_W * ChipSpec.TEXT, accent
                )
                val p = ChipSpec.BAND_PLACE
                drawInPanel(canvas, left, top, w, h, p[0], p[1], p[2], p[3], place, PAGE_W * ChipSpec.TEXT, accent)
            }
            return
        }
        val rect = RectF(MARGIN_X, centreY - BAND_H / 2f, PAGE_W - MARGIN_X, centreY + BAND_H / 2f)
        // The card takes the chosen accent, and its ink follows it so the name still reads.
        fill.color = accent
        canvas.drawRoundRect(rect, 12f, 12f, fill)
        stroke.color = withAlpha(accent, 0x66)
        stroke.strokeWidth = 1.2f
        canvas.drawRoundRect(rect, 12f, 12f, stroke)
        val bandInk = onColor(accent)
        val bandMuted = withAlpha(bandInk, 0xCC)

        bandPaint.typeface = nameFace
        // Regular weight: the frame chips carried the same fake bold the ayah numbers inherited,
        // and he wants all of them even. Size, colour and position are unchanged.
        bandPaint.isFakeBoldText = false
        bandPaint.textSize = 23f
        bandPaint.color = bandInk
        bandPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(
            com.abobakerahmed.rafiq.core.Quran.surahName(context, surah),
            PAGE_W / 2f, centreY + 8.5f, bandPaint
        )

        if (entry != null) {
            bandPaint.textSize = 11.5f
            bandPaint.color = bandMuted
            bandPaint.textAlign = Paint.Align.RIGHT
            val rightX = PAGE_W - MARGIN_X - 14f
            canvas.drawText(entry.ayahs.toString() + " آية", rightX, centreY - 5f, bandPaint)
            canvas.drawText("السورة " + entry.index, rightX, centreY + 12f, bandPaint)

            bandPaint.textAlign = Paint.Align.LEFT
            val leftX = MARGIN_X + 14f
            val place = context.getString(
                if (entry.revelation.startsWith("Mecc")) R.string.revelation_meccan else R.string.revelation_medinan
            )
            canvas.drawText(place, leftX, centreY - 5f, bandPaint)
            val juz = (MushafLayout.page(context, pageNumber)?.juz ?: 1).toString()
            canvas.drawText("الجزء " + juz, leftX, centreY + 12f, bandPaint)
        }
        bandPaint.textAlign = Paint.Align.CENTER
    }

    /** True when this line ends its surah, which the print leaves short and centred. */
    private fun closesSurah(data: MushafLayout.Page, index: Int, line: MushafLayout.Line): Boolean {
        val next = data.lines.getOrNull(index + 1)
        if (next != null && next.kind == "surah") return true
        val last = line.words.lastOrNull { it.startsWith("^") }?.substring(1)?.toIntOrNull() ?: return false
        val total = runCatching {
            com.abobakerahmed.rafiq.core.Quran.surahs(context).firstOrNull { it.index == line.surah }?.ayahs
        }.getOrNull() ?: return false
        return last >= total
    }

    /** The basmala as the print sets it: the written line, not the single ligature glyph. */
    private fun drawBasmala(canvas: Canvas, centreY: Float) {
        body.typeface = face
        body.textSize = BASMALA_SIZE
        body.color = ink
        val width = body.measureText(BASMALA)
        val metrics = body.fontMetrics
        val baseline = centreY - (metrics.ascent + metrics.descent) / 2f
        canvas.drawText(BASMALA, (PAGE_W - width) / 2f, baseline, body)
    }

    /**
     * One printed line. Every line fills the text block exactly, as the printed page does: the
     * word gaps open first and the glyphs take up the rest, so no line comes out shorter than the
     * one above it. A line that closes a surah keeps the print's own short measure.
     */
    private fun drawTextLine(
        canvas: Canvas,
        centreY: Float,
        line: MushafLayout.Line,
        ayahNumbers: IntArray?,
        closing: Boolean
    ) {
        body.typeface = face
        body.textSize = TEXT_SIZE
        body.color = ink
        val space = body.measureText(" ")
        // The medallion is one glyph: its height grows with its width, so it can only be as wide as
        // the line is tall before it starts to touch the lines above and below it. This is that
        // limit: about one and a half times the old mark, not the double that was asked for.
        val rosetteR = TEXT_SIZE * 0.78f
        // The mark never touches the words either side of it, and nothing more: the reserve is the
        // medallion's own width plus this one small gap on each side, so the number sits close to
        // the words instead of inside a wide empty slot.
        val markPad = rosetteR * 0.07f

        var words = 0f
        var count = 0
        for (token in line.words) {
            words += if (token.startsWith("^")) {
                medallionWidth(token.substring(1).toIntOrNull() ?: 0, rosetteR) + 2 * markPad
            } else {
                body.measureText(token)
            }
            count++
        }
        if (count == 0 || words <= 0f) return
        val gaps = (count - 1).coerceAtLeast(1)

        // Every line reaches both margins, and the only thing that moves is the space between the
        // words: no character is inserted, no letter is stretched, nothing is joined or split.
        // He settled the trade: equality wins and the spaces may open as far as they must. Every
        // line is stretched to the margin, however few its words. The only lines left centred are
        // the page's own centred lines (the basmala and the sura headings), which are not justified
        // lines at all.
        val glyph = pageGlyph
        val block = PAGE_W - 2 * (MARGIN_X + blockInset)
        val room = block / glyph
        val wantGap = if (gaps > 0) (room - words) / gaps else 0f
        if (centredPage) {
            val centredWords = if (hafsFace) line.words.map { com.abobakerahmed.rafiq.core.ArabicText.forHafs(it) } else line.words
            for (word in centredWords) if (!word.startsWith("^")) drawnWords.add(word)
            // Centred, ragged on both sides: natural spacing, no kashida, no stretch, the line
            // placed about the page's own axis.
            val width = words + space * (count - 1).coerceAtLeast(0)
            val metricsC = body.fontMetrics
            val baselineC = centreY - (metricsC.ascent + metricsC.descent) / 2f
            val rightC = (PAGE_W + width) / 2f
            lineScales.add(pageGlyph)
            lineWidths.add(width * pageGlyph)
            lineScaleXes.add(1f)
            lineGapRatios.add(1f)
            lineTatweels.add(0)
            canvas.save()
            canvas.translate(rightC, baselineC)
            canvas.scale(pageGlyph, 1f)
            var xc = 0f
            val lowC = minOf(selFrom, selTo)
            val highC = maxOf(selFrom, selTo)
            for ((index, token) in centredWords.withIndex()) {
                val ayah = ayahNumbers?.getOrNull(index) ?: -1
                val selected = selSurah > 0 && selFrom > 0 && line.surah == selSurah && ayah >= lowC && ayah <= highC
                if (token.startsWith("^")) {
                    val number = token.substring(1).toIntOrNull() ?: 0
                    val markW = medallionWidth(number, rosetteR) + 2 * markPad
                    xc -= markW
                    if (selected) {
                        highlight.color = withAlpha(accent, 0x5E)
                        canvas.drawRect(xc, -TEXT_SIZE * 0.86f, xc + markW, TEXT_SIZE * 0.30f, highlight)
                    }
                    drawRosette(canvas, xc + markPad + (markW - 2 * markPad) / 2f, -TEXT_SIZE * 0.34f, rosetteR, number)
                } else {
                    val w = body.measureText(token)
                    xc -= w
                    if (selected) {
                        highlight.color = withAlpha(accent, 0x5E)
                        canvas.drawRect(xc, -TEXT_SIZE * 0.86f, xc + w, TEXT_SIZE * 0.30f, highlight)
                    }
                    drawWord(canvas, token, xc, w)
                    if (line.surah > 0 && ayah > 0) {
                        hits.add(
                            Hit(
                                left = rightC + xc * pageGlyph,
                                right = rightC + (xc + w) * pageGlyph,
                                top = baselineC + metricsC.ascent,
                                bottom = baselineC + metricsC.descent,
                                surah = line.surah,
                                ayah = ayah,
                                text = token
                            )
                        )
                    }
                }
                xc -= space
            }
            canvas.restore()
            return
        }
        // The line is drawn exactly as the mushaf writes it: no tatweel is inserted, no character
        // is swapped, nothing is joined or split. The justification below only moves the word gaps
        // and stretches the whole line horizontally, and neither touches the text.
        // The Hafs face needs its two substitutions; every other face takes the text as stored.
        val drawn = if (hafsFace) line.words.map { com.abobakerahmed.rafiq.core.ArabicText.forHafs(it) } else line.words
        for (word in drawn) if (!word.startsWith("^")) drawnWords.add(word)
        lineTatweels.add(0)
        var gap: Float
        var scaleX = 1f
        if (words >= room) {
            // Already wider than the block with no gaps at all: close the gaps and squeeze the
            // hand a touch, no further than the floor.
            gap = 0f
            scaleX = (room / words).coerceIn(SCALE_MIN, 1f)
        } else {
            // The gaps take whatever is missing, so the line lands on the margin.
            gap = wantGap
        }
        lineScales.add(glyph)
        lineWidths.add((words + gap * gaps) * glyph * scaleX)
        lineScaleXes.add(scaleX)
        lineGapRatios.add(if (space > 0f) gap / space else 0f)

        val metrics = body.fontMetrics
        val baseline = centreY - (metrics.ascent + metrics.descent) / 2f
        // A line that justifies to the block starts at the right margin. One that cannot reach the
        // far margin is centred on the page's own axis instead of hugging the right side, so the
        // last ayah of a surah sits in the middle of the page.
        val drawnWidth = (words + gap * gaps) * glyph * scaleX
        val startX = if (drawnWidth >= block - 0.5f) PAGE_W - MARGIN_X - blockInset
        else (PAGE_W + drawnWidth) / 2f

        canvas.save()
        canvas.translate(startX, baseline)
        canvas.scale(glyph * scaleX, 1f)
        var x = 0f
        val low = minOf(selFrom, selTo)
        val high = maxOf(selFrom, selTo)
        for ((index, token) in drawn.withIndex()) {
            val ayah = ayahNumbers?.getOrNull(index) ?: -1
            val selected = selSurah > 0 && selFrom > 0 && line.surah == selSurah && ayah >= low && ayah <= high
            if (token.startsWith("^")) {
                val number = token.substring(1).toIntOrNull() ?: 0
                val markW = medallionWidth(number, rosetteR) + 2 * markPad
                x -= markW
                if (selected) {
                    highlight.color = withAlpha(accent, 0x5E)
                    canvas.drawRect(x, -TEXT_SIZE * 0.86f, x + markW, TEXT_SIZE * 0.30f, highlight)
                }
                drawRosette(canvas, x + markPad + (markW - 2 * markPad) / 2f, -TEXT_SIZE * 0.34f, rosetteR, number)
            } else {
                val w = body.measureText(token)
                x -= w
                if (selected) {
                    highlight.color = withAlpha(accent, 0x5E)
                    canvas.drawRect(x, -TEXT_SIZE * 0.86f, x + w, TEXT_SIZE * 0.30f, highlight)
                }
                drawWord(canvas, token, x, w)
                if (line.surah > 0 && ayah > 0) {
                    hits.add(
                        Hit(
                            left = startX + x * glyph * scaleX,
                            right = startX + (x + w) * glyph * scaleX,
                            top = baseline + metrics.ascent,
                            bottom = baseline + metrics.descent,
                            surah = line.surah,
                            ayah = ayah,
                            text = token
                        )
                    )
                }
            }
            x -= gap
        }
        canvas.restore()
    }

    /** The mushaf's page marks: the rub el hizb and the sajda, each at an edge of its word. */
    private val markChars = charArrayOf('\u06DE', '\u06E9')

    private val markPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.LEFT
        isSubpixelText = true
        isFakeBoldText = false
    }

    /**
     * One word of the page. The hizb and sajda marks inside it are drawn in the accent the rest
     * of the page's marks use; the letters keep the page's ink. The runs are laid from the word's
     * right edge, which is where the line starts, so the word keeps its shape and its width.
     */
    private fun drawWord(canvas: Canvas, token: String, x: Float, width: Float) {
        if (token.none { it in markChars }) {
            canvas.drawText(token, x, 0f, body)
            return
        }
        markPaint.typeface = body.typeface
        markPaint.textSize = body.textSize
        markPaint.color = accentInk
        val runs = ArrayList<Pair<String, Boolean>>()
        val run = StringBuilder()
        var runIsMark = token[0] in markChars
        for (ch in token) {
            val isMark = ch in markChars
            if (isMark != runIsMark && run.isNotEmpty()) {
                runs.add(run.toString() to runIsMark)
                run.setLength(0)
            }
            runIsMark = isMark
            run.append(ch)
        }
        if (run.isNotEmpty()) runs.add(run.toString() to runIsMark)
        var cursor = x + width
        for ((text, isMark) in runs) {
            val paint = if (isMark) markPaint else body
            cursor -= paint.measureText(text)
            canvas.drawText(text, cursor, 0f, paint)
        }
    }

    /** Dark ink on a light fill and light ink on a dark one, so text always reads on the accent. */
    private fun onColor(color: Int): Int {
        val r = (color shr 16 and 0xFF) / 255f
        val g = (color shr 8 and 0xFF) / 255f
        val b = (color and 0xFF) / 255f
        val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
        return if (luma > 0.62f) 0xFF1B1B1B.toInt() else 0xFFFFFBF5.toInt()
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or ((alpha and 0xFF) shl 24)

    /**
     * The end-of-ayah marker the print uses: a ring with the ayah number inside it, eight petals
     * around the ring, and a long tapering point above and below, the two points leaning the way
     * the line reads. Drawn from one set of proportions so it stays crisp at any page size.
     */
    /**
     * The end-of-ayah marker. The path below is his own drawing, traced from the file he sent
     * (8PNG-e03e1b52.jpg): the open ring, the eight petals and the two long horns, kept exactly as
     * they are. It is drawn once on the right of the number and once mirrored on its left, so the
     * pair closes round the number like a bracket.
     */
    /** The digits the Uthmani face turns into its own ornate medallion, in the order it reads them. */
    private fun markOf(number: Int): String {
        val hindi = com.abobakerahmed.rafiq.core.TimeFmt.hindi(number)
        return hindi.reversed()
    }

    /**
     * How wide the medallion for one ayah number actually is at [r]. The page used to reserve a
     * fixed slot nearly twice that wide, which left a visible gap either side of every number; the
     * line now reserves the medallion itself and a hair of padding.
     */
    private fun medallionWidth(number: Int, r: Float): Float {
        smallPaint.typeface = rosetteFace
        smallPaint.textSize = r * 2.1f
        val slot = r * 3.28f
        val measured = smallPaint.measureText(markOf(number))
        return if (measured > slot) slot else measured
    }

    private fun drawRosette(canvas: Canvas, cx: Float, cy: Float, r: Float, number: Int) {
        // His rule, tested with the digits this face actually keys on (Hindi, U+0660–U+0669) and
        // not with ASCII ones: the Uthmanic Hafs face ligates the Hindi digits into its own ornate
        // ayah medallion. Two digits it takes in the order given; a three-digit number it builds by
        // consuming them from the far end, so above 99 the digits are handed over reversed and the
        // medallion comes out reading the real number — ١٠٥ fed as ٥٠١ draws one medallion reading
        // ١٠٥. Fed in order, three digits break into three separate medallions instead. The ayah's
        // own number is never touched; only the order of the characters given to the face.
        // The app draws no brackets on this page any more: the medallion is the face's.
        // The ayah number is the Uthmani face's own medallion, whatever face the page is set in:
        // its shape never changes with the font setting.
        smallPaint.typeface = rosetteFace
        // The number is drawn at its normal weight. The paint is shared with the surah chip, which
        // sets a fake bold on it, and the medallions inherited it: the numeral filled in and read
        // smudged inside its ring. Size, colour and the medallion itself are untouched.
        smallPaint.isFakeBoldText = false
        // The ayah number carries the accent again, as it always did — read from the app's own
        // token for the theme in force, not from the value the caller happened to pass, so the
        // number and the surah chip above it are one colour in both themes.
        smallPaint.color = accentInk
        smallPaint.textAlign = Paint.Align.CENTER
        smallPaint.textSize = r * 2.1f
        val mark = markOf(number)
        val slot = r * 3.28f
        val measured = smallPaint.measureText(mark)
        if (measured > slot) smallPaint.textSize = smallPaint.textSize * (slot / measured)
        val metrics = smallPaint.fontMetrics
        val base = cy - (metrics.ascent + metrics.descent) / 2f
        canvas.drawText(mark, cx, base, smallPaint)
    }

    /** One half of the pair: his traced path, scaled to [height], mirrored when asked. */
    private fun drawOrnamentHalf(canvas: Canvas, cx: Float, cy: Float, height: Float, mirrored: Boolean) {
        val scale = height / Ornament.ORNAMENT_H
        canvas.save()
        canvas.translate(cx, cy)
        if (mirrored) canvas.scale(-1f, 1f)
        canvas.scale(scale, scale)
        canvas.translate(-Ornament.ORNAMENT_W / 2f, -Ornament.ORNAMENT_H / 2f)
        fill.color = accent
        fill.style = Paint.Style.FILL
        canvas.drawPath(Ornament.path, fill)
        canvas.restore()
    }

    /** The ornament at the foot of every page: the page's own number in its single middle panel. */
    private fun drawPageNumber(canvas: Canvas) {
        val number = pageNumber.toString()
        val left = MARGIN_X
        val right = PAGE_W - MARGIN_X
        val w = right - left
        val h = w * HEADER_ASPECT
        val bottom = PAGE_H - 2f
        val top = bottom - h
        if (drawFrame(canvas, footerFrame, left, top, right, bottom, ink)) {
            val f = ChipSpec.FOOT_NUMBER
            drawInPanel(
                canvas, left, top, w, h, f[0], f[1], f[2], f[3], number, PAGE_W * ChipSpec.TEXT, ink
            )
            return
        }
        val cy = PAGE_H - TEXT_BOTTOM / 2f - 4f
        val r = 15f
        fill.color = Color.TRANSPARENT
        stroke.color = outline
        stroke.strokeWidth = 1.1f
        canvas.drawCircle(PAGE_W / 2f, cy, r, stroke)
        smallPaint.typeface = nameFace
        smallPaint.textSize = 15f
        smallPaint.color = muted
        val metrics = smallPaint.fontMetrics
        canvas.drawText(number, PAGE_W / 2f, cy - (metrics.ascent + metrics.descent) / 2f, smallPaint)
    }

    /** The ayah under a touch, or null when the touch misses the text. */
    private fun ayahAt(x: Float, y: Float): IntArray? {
        if (drawZoom <= 0f) return null
        val px = (x - drawDx) / drawZoom
        val py = (y - drawDy) / drawZoomY
        var best: Hit? = null
        var bestDistance = Float.MAX_VALUE
        for (hit in hits) {
            if (py < hit.top - 6f || py > hit.bottom + 6f) continue
            val distance = when {
                px < hit.left -> hit.left - px
                px > hit.right -> px - hit.right
                else -> 0f
            }
            if (distance < bestDistance) {
                bestDistance = distance
                best = hit
            }
        }
        val found = best ?: return null
        return intArrayOf(found.surah, found.ayah)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = (w * PAGE_H / PAGE_W).toInt()
        setMeasuredDimension(w, if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
            MeasureSpec.getSize(heightMeasureSpec)
        } else h)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        if (gestureDetector.onTouchEvent(event)) return true
        if (event.actionMasked == MotionEvent.ACTION_DOWN) return true
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    object Ornament {
        /** The traced box: his drawing is 46.98 wide by 100 tall in these coordinates. */
        const val ORNAMENT_W = 46.98f
        const val ORNAMENT_H = 100f

        /** His file, traced to an even-odd path. Do not redraw or simplify it. */
        private const val ORNAMENT_DATA = "M 1.18 0 L 2.8 0 L 3.68 0.59 L 4.71 0.74 L 5.45 1.47 L 6.48 1.91 L 6.92 2.5 L 7.51 2.65 L 7.95 3.24 L 8.69 3.53 L 17.38 12.22 L 17.82 13.25 L 19.29 14.87 L 19.29 15.17 L 21.06 17.53 L 21.21 18.11 L 21.94 18.85 L 22.24 19.88 L 22.83 20.32 L 23.12 21.5 L 23.71 22.09 L 23.71 22.53 L 24.3 23.71 L 24.59 23.86 L 24.89 25.18 L 25.48 25.92 L 25.63 26.95 L 26.22 27.69 L 26.8 30.04 L 27.25 30.49 L 32.4 30.93 L 32.84 31.37 L 34.17 31.66 L 36.23 32.84 L 36.23 34.32 L 33.73 36.82 L 33.43 37.56 L 32.7 38.14 L 32.7 38.44 L 31.22 40.35 L 30.93 41.53 L 30.34 42.56 L 30.63 43.3 L 31.96 43.15 L 32.11 42.86 L 34.46 41.53 L 38 38 L 38 37.7 L 38.88 36.97 L 39.18 36.38 L 40.06 36.38 L 41.38 37.7 L 41.53 38.44 L 41.97 39.03 L 44.04 39.18 L 44.77 39.62 L 45.8 39.62 L 46.98 40.65 L 46.98 41.68 L 46.54 42.56 L 46.24 42.71 L 45.95 43.45 L 45.36 44.04 L 45.07 44.04 L 44.18 45.07 L 44.18 47.28 L 43.74 48.16 L 43 48.45 L 39.18 48.45 L 38.59 48.75 L 36.97 48.75 L 33.73 49.63 L 33.73 50.37 L 34.46 50.81 L 35.94 50.96 L 36.38 51.25 L 39.62 51.4 L 40.06 51.69 L 42.56 51.69 L 43.74 51.99 L 44.18 52.72 L 44.18 55.23 L 44.92 55.67 L 46.69 57.58 L 46.98 58.62 L 46.83 59.65 L 45.36 60.68 L 41.97 61.12 L 41.53 61.71 L 41.53 62.15 L 40.65 62.89 L 40.35 63.48 L 39.18 63.62 L 38.88 63.03 L 38.29 62.74 L 38 62.15 L 37.11 61.41 L 37.11 61.12 L 36.52 60.82 L 36.23 60.24 L 35.49 59.79 L 35.35 59.35 L 34.17 58.32 L 32.11 57.14 L 30.63 56.85 L 30.34 57.44 L 31.22 59.79 L 31.81 60.24 L 31.81 60.68 L 32.11 60.82 L 32.7 62 L 33.73 62.89 L 34.17 63.77 L 34.9 64.51 L 35.2 64.51 L 35.64 65.39 L 36.23 65.68 L 36.38 66.86 L 35.49 67.75 L 33.14 68.78 L 31.22 69.07 L 29.6 69.66 L 27.25 69.66 L 26.66 70.4 L 26.66 70.99 L 25.77 72.9 L 25.63 73.93 L 25.04 74.67 L 24.74 75.7 L 24.01 76.73 L 22.53 80.12 L 21.35 81.74 L 21.06 82.62 L 20.32 83.21 L 19.88 84.39 L 18.56 85.86 L 18.26 86.6 L 17.67 87.04 L 16.94 88.37 L 9.28 96.02 L 7.66 97.05 L 6.92 97.94 L 6.04 98.23 L 5.89 98.53 L 4.27 99.26 L 3.83 99.71 L 2.65 100 L 0.44 99.85 L 0 99.26 L 0.29 98.23 L 1.03 97.94 L 1.47 97.2 L 4.27 94.7 L 4.27 94.4 L 5.3 93.52 L 5.6 92.78 L 6.33 92.34 L 7.22 90.87 L 8.54 89.4 L 8.84 88.51 L 9.72 87.63 L 9.87 86.89 L 10.46 86.45 L 11.63 83.95 L 12.22 83.36 L 15.02 77.47 L 15.17 76.44 L 15.61 75.85 L 16.05 73.93 L 16.79 72.31 L 17.08 70.25 L 17.53 69.51 L 17.53 68.48 L 16.94 68.04 L 15.32 67.89 L 13.7 67.16 L 13.4 66.86 L 13.4 66.13 L 16.64 62.59 L 16.79 62 L 17.67 61.27 L 17.97 60.38 L 18.41 60.09 L 18.56 59.35 L 19.44 58.03 L 19.44 57.14 L 19.15 56.85 L 18.41 56.85 L 18.11 57.14 L 16.94 57.44 L 15.46 58.76 L 15.17 58.76 L 14.29 59.79 L 13.99 59.79 L 12.37 61.56 L 12.22 62.15 L 10.46 63.77 L 9.87 63.77 L 8.84 62.74 L 7.81 61.12 L 6.33 60.97 L 5.89 60.68 L 4.57 60.68 L 3.98 60.09 L 2.8 59.65 L 2.8 58.47 L 3.53 57.58 L 3.83 56.7 L 5.74 54.93 L 5.74 52.58 L 6.33 51.84 L 12.96 51.25 L 15.02 50.81 L 16.05 50.22 L 16.05 49.78 L 15.46 49.34 L 14.73 49.34 L 12.96 48.75 L 6.33 48.31 L 5.74 47.13 L 5.74 45.21 L 4.86 44.18 L 4.12 43.74 L 4.12 43.45 L 3.53 42.86 L 3.24 41.97 L 2.8 41.53 L 2.8 40.65 L 3.98 39.62 L 5.15 39.62 L 6.48 39.03 L 7.66 39.18 L 8.54 38.14 L 8.98 37.11 L 9.43 36.97 L 9.72 36.38 L 10.31 36.23 L 12.08 37.85 L 12.08 38.14 L 12.96 38.88 L 12.96 39.18 L 16.35 42.27 L 17.08 42.42 L 18.41 43.3 L 19.15 43.3 L 19.44 43 L 19.44 42.12 L 18.7 41.09 L 18.56 40.06 L 17.67 39.32 L 17.53 38.59 L 16.94 38.14 L 16.64 37.41 L 15.91 36.97 L 15.76 36.52 L 14.87 35.79 L 14.43 34.9 L 13.4 34.02 L 13.4 33.28 L 13.99 32.7 L 16.79 31.96 L 17.53 31.52 L 17.53 30.49 L 17.08 29.9 L 16.94 28.28 L 15.91 25.63 L 15.76 24.45 L 15.17 23.71 L 14.87 22.09 L 14.43 21.65 L 13.99 20.18 L 13.7 20.03 L 12.81 17.97 L 12.52 17.82 L 12.22 16.64 L 11.63 16.05 L 10.31 13.4 L 9.87 13.11 L 9.72 12.52 L 8.98 11.78 L 8.69 10.9 L 8.1 10.46 L 7.66 9.43 L 5.6 7.22 L 5.45 6.63 L 3.53 4.86 L 3.53 4.57 L 2.95 4.27 L 2.36 3.39 L 2.06 3.39 L 0.15 1.62 L 0.15 0.59 Z M 27.69 58.03 L 27.1 58.32 L 25.48 58.47 L 23.56 58.47 L 22.83 58.17 L 21.5 58.32 L 21.21 59.35 L 20.47 60.24 L 20.32 61.12 L 19.59 62 L 19.44 62.59 L 18.85 63.03 L 18.56 63.77 L 17.08 65.24 L 16.64 65.39 L 16.49 66.27 L 16.94 66.72 L 19.59 67.16 L 19.29 70.1 L 18.7 71.28 L 18.7 72.16 L 18.41 72.61 L 18.26 74.08 L 17.67 75.11 L 17.67 75.85 L 16.79 77.61 L 16.64 78.5 L 16.05 79.38 L 15.91 80.41 L 15.17 81.3 L 15.02 82.33 L 14.29 83.21 L 13.84 84.54 L 13.4 84.83 L 12.22 87.19 L 10.9 88.81 L 9.72 90.87 L 8.98 91.46 L 8.98 91.75 L 8.25 92.34 L 7.95 93.08 L 6.77 94.11 L 6.77 94.4 L 5.3 95.73 L 5.3 96.02 L 6.19 96.02 L 7.36 94.85 L 7.66 94.85 L 8.69 93.81 L 9.57 93.37 L 9.57 93.08 L 10.16 92.49 L 10.46 92.49 L 14.43 88.22 L 14.87 88.07 L 16.05 86.16 L 17.23 84.98 L 17.67 83.95 L 18.26 83.51 L 18.56 82.62 L 20.03 80.71 L 20.62 79.23 L 21.06 78.94 L 21.5 77.76 L 22.09 77.03 L 22.24 76.14 L 22.97 75.26 L 23.12 74.37 L 23.71 73.49 L 24.74 70.4 L 25.33 69.51 L 25.63 68.04 L 25.92 67.75 L 29.46 67.89 L 31.81 67.01 L 32.99 66.86 L 33.43 66.42 L 33.43 65.68 L 31.81 63.92 L 31.08 63.48 L 30.93 62.89 L 30.19 62.15 L 29.16 59.79 L 28.57 59.2 L 28.42 58.47 Z M 5.45 3.83 L 5.3 4.12 L 5.6 4.27 L 5.89 5.01 L 9.13 8.39 L 9.87 9.72 L 10.46 10.16 L 10.75 11.05 L 11.49 11.63 L 11.63 12.22 L 12.22 12.81 L 12.52 13.7 L 13.25 14.58 L 13.4 15.32 L 13.84 15.61 L 14.29 16.79 L 14.87 17.38 L 15.02 18.26 L 15.76 19.29 L 15.91 20.32 L 17.38 23.42 L 17.67 25.04 L 18.56 27.25 L 18.85 29.31 L 19.29 30.19 L 19.44 32.84 L 19.29 33.14 L 18.41 33.43 L 16.79 33.43 L 16.35 33.73 L 16.35 34.17 L 19.15 37.11 L 19.73 38.44 L 20.18 38.73 L 20.62 40.21 L 21.06 40.5 L 21.21 41.24 L 21.8 41.97 L 22.68 41.97 L 23.56 41.53 L 25.92 41.53 L 27.98 42.12 L 28.72 41.09 L 30.19 37.85 L 30.63 37.56 L 30.93 36.82 L 33.43 34.46 L 33.43 33.58 L 30.34 32.4 L 27.39 32.25 L 26.22 32.55 L 25.77 32.25 L 24.74 29.6 L 24.74 29.01 L 24.01 27.84 L 23.86 26.8 L 22.97 25.48 L 22.97 24.89 L 22.53 24.45 L 22.24 23.42 L 21.21 21.8 L 21.21 21.35 L 20.62 20.77 L 20.18 19.59 L 19.44 18.85 L 19.29 18.11 L 18.26 16.94 L 17.53 15.46 L 16.94 15.02 L 16.05 13.55 L 15.02 12.67 L 15.02 12.37 L 13.4 10.9 L 13.11 10.16 L 12.22 9.43 L 11.93 8.84 L 11.63 8.84 L 10.9 7.95 L 10.16 7.66 L 9.87 7.07 L 9.43 6.92 L 8.69 6.04 L 8.39 6.04 L 7.66 5.15 Z M 23.12 44.04 L 21.21 44.92 L 19.44 46.83 L 19.44 47.28 L 18.7 48.6 L 18.7 51.55 L 19.44 52.87 L 19.44 53.31 L 21.5 55.38 L 22.53 55.67 L 23.42 56.26 L 26.22 56.26 L 28.13 55.52 L 28.57 54.93 L 28.87 54.93 L 29.9 54.05 L 30.04 53.46 L 30.78 52.72 L 30.93 50.96 L 31.22 50.37 L 30.78 47.42 L 28.72 44.92 L 27.84 44.62 L 27.39 44.18 Z M 33.43 51.99 L 32.84 52.43 L 32.7 53.61 L 32.11 54.34 L 31.96 55.08 L 32.4 55.52 L 32.84 55.52 L 34.02 56.41 L 34.61 56.55 L 35.35 57.29 L 35.94 57.44 L 38.29 59.94 L 38.73 60.09 L 39.18 60.82 L 40.06 60.82 L 40.5 60.38 L 40.8 59.5 L 41.24 59.2 L 43.59 59.35 L 44.77 58.62 L 44.48 57.58 L 42.42 55.67 L 42.56 53.9 L 42.27 53.31 L 35.94 52.72 L 34.9 52.14 Z M 10.01 39.18 L 8.84 40.8 L 6.04 40.8 L 5.15 41.38 L 5.15 42.27 L 6.63 43.74 L 7.51 44.18 L 7.22 46.39 L 7.66 46.83 L 11.63 46.98 L 12.52 47.42 L 14.58 47.57 L 15.61 48.16 L 16.64 48.16 L 16.94 46.98 L 17.53 46.39 L 17.82 45.66 L 17.67 44.92 L 16.79 44.18 L 15.76 43.89 L 15.46 43.45 L 14.29 42.86 L 10.6 39.18 Z M 39.32 39.32 L 38.88 39.47 L 38.88 39.76 L 35.64 42.86 L 31.96 45.07 L 31.96 45.8 L 32.55 46.24 L 33.28 48.01 L 34.32 48.16 L 35.49 47.57 L 38.73 46.98 L 41.38 46.98 L 42.42 46.54 L 42.42 44.33 L 44.62 42.42 L 44.77 41.53 L 43.89 40.8 L 41.38 40.94 L 40.65 40.35 L 40.5 39.76 L 40.06 39.32 Z M 15.61 51.99 L 14.14 52.58 L 12.37 52.72 L 11.63 53.02 L 7.81 53.17 L 7.36 53.61 L 7.51 55.67 L 5.89 57.29 L 5.3 57.58 L 5.3 58.91 L 6.77 59.35 L 8.39 59.06 L 9.28 59.79 L 9.87 60.82 L 10.6 60.82 L 14.14 57.29 L 15.02 57 L 15.46 56.41 L 17.38 55.52 L 17.82 55.08 L 17.67 54.05 L 16.94 53.02 L 16.79 52.14 Z"

        val path: Path by lazy {
            val path = Path()
            path.fillType = Path.FillType.EVEN_ODD
            var i = 0
            val d = ORNAMENT_DATA
            while (i < d.length) {
                when (d[i]) {
                    'M', 'L' -> {
                        val end = d.indexOf(' ', i + 2).let { if (it < 0) d.length else it }
                        var j = i + 2
                        val xEnd = d.indexOf(' ', j)
                        val x = d.substring(j, xEnd).toFloat()
                        val yEnd = d.indexOf(' ', xEnd + 1).let { if (it < 0) d.length else it }
                        val y = d.substring(xEnd + 1, yEnd).toFloat()
                        if (d[i] == 'M') path.moveTo(x, y) else path.lineTo(x, y)
                        i = yEnd
                    }
                    'Z' -> { path.close(); i++ }
                    else -> i++
                }
            }
            path
        }
    }
}
