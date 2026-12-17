package com.abobakerahmed.rafiq.ui.calendar

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.fragment.app.Fragment
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.core.Dates
import com.abobakerahmed.rafiq.core.Occasions
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.TimeFmt
import com.abobakerahmed.rafiq.ui.MainActivity
import com.abobakerahmed.rafiq.ui.Ui
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Calendar

/**
 * The calendar page: one card holding one grid, where the leading calendar's number is the large
 * one and the other sits small under it, then the month's occasions on their own cards.
 */
class CalendarFragment : Fragment() {

    private lateinit var prefs: Prefs
    private lateinit var column: LinearLayout
    private lateinit var header: LinearLayout

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        prefs = Prefs(requireContext())
        val ctx = requireContext()
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.color(ctx, android.R.attr.colorBackground))
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 10f), Ui.dp(ctx, 12f), 0)
        }
        header = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        root.addView(header)
        val scroll = ScrollView(ctx).apply {
            isFillViewport = true
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            setPadding(0, Ui.dp(ctx, 2f), 0, Ui.dp(ctx, 8f))
        }
        column = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(column)
        root.addView(scroll)
        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        render()
    }

    private fun render() {
        column.removeAllViews()
        header.removeAllViews()
        header.addView(headerCard())
        column.addView(calendarCard())
        column.addView(occasionsHeaderCard())
        if (!prefs.occasionsCollapsed) for (card in occasionCards()) column.addView(card)
    }

    // ---------- the pieces ----------

    private fun card(topMargin: Int = 8): Pair<MaterialCardView, LinearLayout> {
        val ctx = requireContext()
        val card = MaterialCardView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { this.topMargin = Ui.dp(ctx, topMargin.toFloat()) }
            radius = Ui.dp(ctx, 20f).toFloat()
            strokeWidth = Ui.dp(ctx, 1f)
            strokeColor = Ui.outline(ctx)
            setCardBackgroundColor(Ui.color(ctx, com.google.android.material.R.attr.colorSurfaceContainer))
            cardElevation = 0f
        }
        val inner = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 14f), Ui.dp(ctx, 10f), Ui.dp(ctx, 14f), Ui.dp(ctx, 10f))
        }
        card.addView(inner)
        return card to inner
    }

    private fun icon(res: Int, size: Int = 20, tint: Int = Ui.primary(requireContext())): ImageView {
        val ctx = requireContext()
        return ImageView(ctx).apply {
            setImageResource(res)
            imageTintList = android.content.res.ColorStateList.valueOf(tint)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, size.toFloat()), Ui.dp(ctx, size.toFloat()))
        }
    }

    private fun headerCard(): View {
        val ctx = requireContext()
        return com.abobakerahmed.rafiq.ui.Headers.build(
            ctx, R.string.calendar_title, R.drawable.ic_calendar,
            trailing = listOf(
                com.abobakerahmed.rafiq.ui.Headers.control(ctx, R.drawable.ic_more) { showCalendarMenu(it) }
            )
        )
    }

    /** One cell of the single grid: the leading number, and the other calendar's day under it. */
    private data class Cell(val primary: String, val secondary: String, val today: Boolean, val date: Long = 0L)

    /** How many months the card is showing away from this one: 0 is this month. */
    private var monthShift = 0

    /** The day he tapped, shown inline under the grid as if it were today. Null means today. */
    private var selectedDay: Long? = null

    /**
     * The cells as they were drawn. Tapping a day repaints these and the panel under the grid
     * instead of rebuilding the page, which is what made the whole grid jitter on every tap.
     */
    private class CellRef(
        val date: Long,
        val box: LinearLayout,
        val number: TextView,
        val sub: TextView,
        val today: Boolean,
        val plainTypeface: android.graphics.Typeface?
    )

    private val cellRefs = ArrayList<CellRef>()
    private var detailsHost: LinearLayout? = null

    /** True when the two times fall on the same calendar day. */
    private fun sameDay(a: Long, b: Long): Boolean {
        val x = Calendar.getInstance().apply { timeInMillis = a }
        val y = Calendar.getInstance().apply { timeInMillis = b }
        return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) &&
            x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)
    }

    /**
     * One card, one grid. The leading calendar decides which month is drawn and which number is
     * the large one; the other calendar's day for that same day sits small beneath it.
     */
    private fun calendarCard(): View {
        val ctx = requireContext()
        val (card, inner) = card()
        // Narrower side margins around the month pair, as he asked.
        card.setContentPadding(Ui.dp(ctx, 8f), Ui.dp(ctx, 10f), Ui.dp(ctx, 8f), Ui.dp(ctx, 10f))
        inner.setPadding(0, 0, 0, 0)
        val today = Calendar.getInstance().apply { add(Calendar.MONTH, monthShift) }
        val thisMonth = monthShift == 0
        val shift = prefs.hijriOffset * 86_400_000L
        val parts = Dates.hijriParts(today.timeInMillis + shift)

        val hijriLabel = Dates.hijriMonthName(parts.second, Dates.isArabic()) + " " +
            TimeFmt.digits(parts.first.toString()) + if (Dates.isArabic()) " هـ" else " AH"
        val gregLabel = Dates.gregorianMonthName(today.get(Calendar.MONTH)) + " " +
            TimeFmt.digits(today.get(Calendar.YEAR).toString()) + if (Dates.isArabic()) " م" else ""

        val mode = prefs.calendarMode
        // "Hijri only" is the Hijri month on its own, so it lays out like the Hijri-first month
        // without the Gregorian day beside it.
        val hijriFirst = mode == 1 || mode == 2
        val onlyHijri = mode == 2
        val onlyGreg = mode == 3

        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, Ui.dp(ctx, 8f))
        }
        fun headLabel(text: String, leading: Boolean): TextView = TextView(ctx).apply {
            this.text = text
            // One step down: the month pair is a heading, not the page's title, and the two lines
            // stay a step apart from each other so they still read as a pair.
            textSize = if (leading) 13f else 12f
            typeface = ResourcesCompat.getFont(ctx, if (leading) R.font.readex_pro else R.font.readex_pro)
            setTextColor(if (leading) Ui.onSurface(ctx) else Ui.onSurfaceVariant(ctx))
            gravity = if (leading) Gravity.START else Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        // The month arrows sit at the two ends of the card's own header.
        head.addView(monthArrow(R.drawable.ic_chevron, false) {
            monthShift -= 1
            render()
        })
        if (onlyHijri) {
            head.addView(headLabel(hijriLabel, true))
        } else if (onlyGreg) {
            head.addView(headLabel(gregLabel, true))
        } else {
            head.addView(headLabel(if (hijriFirst) hijriLabel else gregLabel, true))
            head.addView(View(ctx).apply {
                setBackgroundColor(Ui.outline(ctx))
                layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 1f), Ui.dp(ctx, 16f)).apply {
                    marginStart = Ui.dp(ctx, 10f)
                    marginEnd = Ui.dp(ctx, 10f)
                }
            })
            head.addView(headLabel(if (hijriFirst) gregLabel else hijriLabel, false))
        }
        head.addView(monthArrow(R.drawable.ic_chevron, true) {
            monthShift += 1
            render()
        })
        inner.addView(head)

        val (cells, firstWeekday) = monthCells(today, hijriFirst, onlyHijri, onlyGreg)
        inner.addView(grid(cells, firstWeekday))
        val host = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        detailsHost = host
        inner.addView(host)
        paintDetails()
        return card
    }

    /**
     * The chosen day's own panel, inline under the grid: only what falls on it. A day with nothing
     * on it gets no panel at all.
     */
    private fun dayDetails(millis: Long): View? {
        val ctx = requireContext()
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, Ui.dp(ctx, 10f), 0, Ui.dp(ctx, 2f))
        }
        box.addView(View(ctx).apply {
            setBackgroundColor(Ui.outline(ctx))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 1f)
            ).apply { bottomMargin = Ui.dp(ctx, 10f) }
        })
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        // The two dates are gone: they are already on the page, and a day with nothing on it does
        // not grow a panel to say so. Only the day's occasions are listed here.
        val days = Occasions.month(cal, prefs.hijriOffset).filter { sameDay(it.millis, millis) }
        if (days.isEmpty()) return null
        for (day in days) {
            box.addView(TextView(ctx).apply {
                setText(day.occasion.titleRes)
                textSize = 13f
                setTextColor(Ui.primary(ctx))
                setPadding(0, Ui.dp(ctx, 6f), 0, 0)
            })
        }
        return box
    }

    /** One month arrow, drawn as the app's chevron turned the way it points. */
    private fun monthArrow(icon: Int, forward: Boolean, onClick: () -> Unit): View {
        val ctx = requireContext()
        return ImageView(ctx).apply {
            setImageResource(icon)
            setColorFilter(Ui.primary(ctx))
            // The chevron face points right; previous turns it to point right, next to point left.
            rotation = if (forward) 0f else 180f
            val pad = Ui.dp(ctx, 6f)
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 34f), Ui.dp(ctx, 34f))
            isClickable = true
            setOnClickListener { onClick() }
        }
    }

    /** The days of the leading calendar's month, each with the other calendar's day beside it. */
    private fun monthCells(
        today: Calendar,
        hijriFirst: Boolean,
        onlyHijri: Boolean,
        onlyGreg: Boolean
    ): Pair<List<Cell>, Int> {
        val shift = prefs.hijriOffset * 86_400_000L
        val cells = ArrayList<Cell>()
        if (!hijriFirst) {
            val year = today.get(Calendar.YEAR)
            val month = today.get(Calendar.MONTH)
            val todayDay = today.get(Calendar.DAY_OF_MONTH)
            val first = Calendar.getInstance().apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month)
                set(Calendar.DAY_OF_MONTH, 1)
            }
            val firstWeekday = (first.get(Calendar.DAY_OF_WEEK) + 6) % 7
            for (day in 1..today.getActualMaximum(Calendar.DAY_OF_MONTH)) {
                val cal = Calendar.getInstance().apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, day)
                }
                val hijriDay = Dates.hijriParts(cal.timeInMillis + shift).third
                cells.add(
                    Cell(
                        primary = TimeFmt.digits(day.toString()),
                        secondary = if (onlyGreg) "" else TimeFmt.digits(hijriDay.toString()),
                        today = day == todayDay && monthShift == 0,
                        date = cal.timeInMillis
                    )
                )
            }
            return cells to firstWeekday
        }
        val todayParts = Dates.hijriParts(today.timeInMillis + shift)
        val cursor = Calendar.getInstance().apply {
            timeInMillis = today.timeInMillis
            add(Calendar.DAY_OF_MONTH, -(todayParts.third - 1))
        }
        val firstWeekday = (cursor.get(Calendar.DAY_OF_WEEK) + 6) % 7
        var guard = 0
        while (guard < 31) {
            val p = Dates.hijriParts(cursor.timeInMillis + shift)
            if (p.second != todayParts.second) break
            cells.add(
                Cell(
                    primary = TimeFmt.digits(p.third.toString()),
                    secondary = if (onlyHijri) "" else TimeFmt.digits(cursor.get(Calendar.DAY_OF_MONTH).toString()),
                    today = p.third == todayParts.third && monthShift == 0,
                    date = cursor.timeInMillis
                )
            )
            cursor.add(Calendar.DAY_OF_MONTH, 1)
            guard++
        }
        return cells to firstWeekday
    }

    /** Dark ink on a light accent and light ink on a dark one, so the cell's text always reads. */
    private fun onColor(color: Int): Int {
        val r = (color shr 16 and 0xFF) / 255f
        val g = (color shr 8 and 0xFF) / 255f
        val b = (color and 0xFF) / 255f
        val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
        return if (luma > 0.62f) 0xFF1B1B1B.toInt() else 0xFFFFFBF5.toInt()
    }

    /** Seven columns; each cell carries the leading day large and the other one small. */
    private fun grid(cells: List<Cell>, firstWeekday: Int): View {
        cellRefs.clear()
        val ctx = requireContext()
        val box = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val headerRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in 0..6) {
            headerRow.addView(TextView(ctx).apply {
                text = Dates.weekdayShort((i + 6) % 7)
                textSize = 10f
                gravity = Gravity.CENTER
                setTextColor(Ui.onSurfaceVariant(ctx))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
        }
        box.addView(headerRow)
        val flat = ArrayList<Cell?>()
        repeat(firstWeekday) { flat.add(null) }
        flat.addAll(cells)
        while (flat.size % 7 != 0) flat.add(null)
        var index = 0
        while (index < flat.size) {
            val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            for (col in 0 until 7) {
                val cell = flat.getOrNull(index)
                val isToday = cell?.today == true
                val isSelected = cell != null && selectedDay != null && sameDay(cell.date, selectedDay!!)
                val accent = Ui.primary(ctx)
                val onAccent = onColor(accent)
                val cellBox = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    setPadding(0, Ui.dp(ctx, 4f), 0, Ui.dp(ctx, 4f))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (isToday) {
                            marginStart = Ui.dp(ctx, 2f)
                            marginEnd = Ui.dp(ctx, 2f)
                        }
                    }
                    isClickable = cell != null
                    setOnClickListener { cell?.let { selectDay(it.date) } }
                }
                val number = TextView(ctx).apply {
                    text = cell?.primary ?: ""
                    textSize = 13f
                    gravity = Gravity.CENTER
                }
                val sub = TextView(ctx).apply {
                    text = cell?.secondary ?: ""
                    textSize = 9f
                    gravity = Gravity.CENTER
                }
                cellBox.addView(number)
                cellBox.addView(sub)
                if (cell != null) {
                    val ref = CellRef(cell.date, cellBox, number, sub, isToday, number.typeface)
                    cellRefs.add(ref)
                    paintCell(ref)
                }
                row.addView(cellBox)
                index++
            }
            box.addView(row)
        }
        return box
    }

    /**
     * A tapped day changes two frames and the panel under the grid. Nothing else is touched: the
     * page is not rebuilt, so the grid cannot jump or jitter under the finger.
     */
    private fun selectDay(date: Long) {
        selectedDay = date
        for (ref in cellRefs) paintCell(ref)
        paintDetails()
    }

    private fun paintDetails() {
        val host = detailsHost ?: return
        host.removeAllViews()
        dayDetails(selectedDay ?: System.currentTimeMillis())?.let { host.addView(it) }
    }

    /** Today's cell keeps its accent fill; the chosen one gets the accent frame; the rest plain. */
    private fun paintCell(ref: CellRef) {
        val ctx = requireContext()
        val accent = Ui.primary(ctx)
        val chosen = selectedDay != null && sameDay(ref.date, selectedDay!!)
        when {
            ref.today -> {
                ref.box.setBackground(Ui.rounded(accent, 9f, ctx))
                ref.number.setTextColor(onColor(accent))
                ref.sub.setTextColor((onColor(accent) and 0x00FFFFFF) or (0xCC shl 24))
                ref.number.typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
            }
            chosen -> {
                ref.box.setBackground(
                    android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = Ui.dp(ctx, 9f).toFloat()
                        setColor(android.graphics.Color.TRANSPARENT)
                        setStroke(Ui.dp(ctx, 1.5f), accent)
                    }
                )
                ref.number.setTextColor(accent)
                ref.sub.setTextColor(Ui.onSurfaceVariant(ctx))
                ref.number.typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
            }
            else -> {
                ref.box.setBackground(null)
                ref.number.setTextColor(Ui.onSurface(ctx))
                ref.sub.setTextColor(Ui.onSurfaceVariant(ctx))
                ref.number.typeface = ref.plainTypeface
            }
        }
    }

    private fun occasionsHeaderCard(): View {
        val ctx = requireContext()
        val (card, inner) = card()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(icon(R.drawable.ic_star, 18))
        row.addView(TextView(ctx).apply {
            setText(R.string.calendar_occasions)
            textSize = 14f
            typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
            setTextColor(Ui.onSurface(ctx))
            setPaddingRelative(Ui.dp(ctx, 10f), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(icon(R.drawable.ic_chevron, 18, Ui.onSurfaceVariant(ctx)).apply {
            rotation = if (prefs.occasionsCollapsed) 90f else -90f
            setPadding(Ui.dp(ctx, 2f), Ui.dp(ctx, 2f), Ui.dp(ctx, 2f), Ui.dp(ctx, 2f))
            setOnClickListener {
                prefs.occasionsCollapsed = !prefs.occasionsCollapsed
                render()
            }
        })
        inner.addView(row)
        return card
    }

    private fun occasionCards(): List<View> {
        val ctx = requireContext()
        val today = Calendar.getInstance()
        val days = Occasions.month(today, prefs.hijriOffset)
        if (days.isEmpty()) {
            val (card, inner) = card()
            inner.addView(TextView(ctx).apply {
                setText(R.string.calendar_no_occasions)
                textSize = 12f
                setTextColor(Ui.onSurfaceVariant(ctx))
            })
            return listOf(card)
        }
        val hijriFirst = prefs.calendarMode == 1
        val out = ArrayList<View>()
        for (day in days) {
            val (card, inner) = card()
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row.addView(View(ctx).apply {
                setBackground(Ui.rounded(tintColor(day.occasion.tint), 2f, ctx))
                layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 4f), Ui.dp(ctx, 34f)).apply {
                    marginEnd = Ui.dp(ctx, 12f)
                }
            })
            val texts = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(TextView(ctx).apply {
                setText(day.occasion.titleRes)
                textSize = 14f
                typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
                setTextColor(Ui.onSurface(ctx))
            })
            texts.addView(TextView(ctx).apply {
                text = Occasions.dayLabel(ctx, day, hijriFirst, prefs.hijriOffset)
                textSize = 11f
                setTextColor(Ui.onSurfaceVariant(ctx))
                setPadding(0, Ui.dp(ctx, 2f), 0, 0)
            })
            row.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            inner.addView(row)
            out.add(card)
        }
        return out
    }

    /** The occasion's border colour, lightened when the surface behind it is dark. */
    private fun tintColor(tint: Int): Int {
        val ctx = requireContext()
        val dark = isDarkSurface()
        val id = when (tint) {
            Occasions.TINT_GOLD -> if (dark) R.color.gold_light else R.color.gold
            Occasions.TINT_EMERALD -> if (dark) R.color.emerald_light else R.color.emerald
            Occasions.TINT_BLUE -> if (dark) R.color.blue_light else R.color.blue
            Occasions.TINT_RED -> if (dark) R.color.red_light else R.color.red
            Occasions.TINT_SILVER -> if (dark) R.color.silver_light else R.color.silver
            else -> if (dark) R.color.yellow_light else R.color.yellow
        }
        return androidx.core.content.ContextCompat.getColor(ctx, id)
    }

    private fun isDarkSurface(): Boolean {
        val bg = Ui.color(requireContext(), android.R.attr.colorBackground)
        val luminance = (0.299 * Color.red(bg) + 0.587 * Color.green(bg) + 0.114 * Color.blue(bg)) / 255.0
        return luminance < 0.5
    }

    // ---------- the three-dot menu: the calendar's settings and preferences ----------

    private fun showCalendarMenu(anchor: View) {
        val popup = PopupMenu(requireContext(), anchor)
        popup.menu.add(0, 1, 0, getString(R.string.calendar_display))
        popup.menu.add(0, 2, 1, getString(R.string.settings_hijri_offset))
        popup.menu.add(0, 3, 2, getString(R.string.settings_greg_pattern))
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> pickCalendarMode()
                2 -> pickHijriOffset()
                else -> pickGregFormat()
            }
            true
        }
        popup.show()
    }

    private fun pickCalendarMode() {
        val ctx = requireContext()
        val options = arrayOf(
            getString(R.string.calendar_mode_greg_first),
            getString(R.string.calendar_mode_hijri_first),
            getString(R.string.calendar_mode_hijri_only),
            getString(R.string.calendar_mode_greg_only)
        )
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.calendar_display)
            .setSingleChoiceItems(options, prefs.calendarMode.coerceIn(0, 3)) { dialog, which ->
                prefs.calendarMode = which
                dialog.dismiss()
                render()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun pickHijriOffset() {
        val options = listOf("-2", "-1", getString(R.string.calendar_none), "+1", "+2")
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.settings_hijri_offset)
            .setSingleChoiceItems(options.toTypedArray(), prefs.hijriOffset + 2) { dialog, which ->
                prefs.hijriOffset = which - 2
                dialog.dismiss()
                render()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun pickGregFormat() {
        val options = arrayOf(getString(R.string.greg_written), getString(R.string.greg_numeric))
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.settings_greg_pattern)
            .setSingleChoiceItems(options, prefs.gregFormat.coerceIn(0, 1)) { dialog, which ->
                prefs.gregFormat = which
                Dates.gregPattern = which
                dialog.dismiss()
                render()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
