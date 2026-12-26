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
class CalendarFragment : Fragment(), com.abobakerahmed.rafiq.ui.PageRebuild {
    /** Builds this page again where it stands, from the resources as they are now. */
    override fun rebuildPage() {
        runCatching { onViewCreated(requireView(), null) }
    }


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

    /**
     * Every time this page comes back it is rebuilt from the settings and his occasions as they are
     * now, so an occasion added, saved or deleted on another screen shows without leaving the app.
     */
    override fun onResume() {
        super.onResume()
        if (::prefs.isInitialized && ::column.isInitialized) render()
    }

    private fun render() {
        column.removeAllViews()
        header.removeAllViews()
        header.addView(headerCard())
        column.addView(calendarCard())
        column.addView(occasionsFilterCard())
        for (view in occasionCards()) column.addView(view)
    }

    /**
     * He leaves the calendar tab and comes back, and the page opens on today: the tab keeps this
     * page alive behind the others, so the month and the day it was left on are dropped here
     * rather than carried back in.
     */
    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden && ::prefs.isInitialized && ::column.isInitialized) {
            monthShift = 0
            selectedDay = null
            render()
        }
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
                // Back to today, from whatever month and day the page was showing.
                com.abobakerahmed.rafiq.ui.Headers.control(ctx, R.drawable.ic_refresh) { backToToday() }
                    .apply { contentDescription = getString(R.string.calendar_back_to_today) },
                // Adds an occasion on the day he has picked, or on today when none is picked.
                com.abobakerahmed.rafiq.ui.Headers.control(ctx, R.drawable.ic_plus) { addOccasion() },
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
            // The app's font, bold on the leading line: this is not one of the three surfaces that
            // carry a font setting of their own.
            typeface = if (leading) com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
            else com.abobakerahmed.rafiq.ui.Fonts.appFace(ctx, prefs.appFont)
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

    /** The «+» control opens the occasion screen on the day he picked. */
    private fun addOccasion() {
        startActivity(
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity.intent(
                requireContext(), null, selectedDay ?: System.currentTimeMillis()
            )
        )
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
            val firstWeekday = first.get(Calendar.DAY_OF_WEEK) % 7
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
        val firstWeekday = cursor.get(Calendar.DAY_OF_WEEK) % 7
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
        // Which of the days on show carry something: the app's own occasions and his own.
        val officialDays = Occasions.month(Calendar.getInstance(), prefs.hijriOffset).map { it.millis }
        val mine = com.abobakerahmed.rafiq.core.UserOccasion.all(ctx)
        fun hasOccasions(date: Long): Boolean =
            officialDays.any { sameDay(it, date) } ||
                mine.any { com.abobakerahmed.rafiq.core.UserOccasion.fallsOn(it, date) }
        val box = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val headerRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in 0..6) {
            headerRow.addView(TextView(ctx).apply {
                // Saturday first: column 0 is Saturday, and in the RTL row it sits rightmost.
                text = Dates.weekdayShort((5 + i) % 7)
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
                // The number, and beside it a faint dot when that day carries an occasion.
                cellBox.addView(LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                    addView(number)
                    if (cell != null && hasOccasions(cell.date)) {
                        // On the accent-filled cell the faint accent dot would vanish, so there it
                        // takes the ink that reads on the fill.
                        val dot = if (isToday) (onColor(accent) and 0x00FFFFFF) or (0xCC shl 24)
                        else (accent and 0x00FFFFFF) or (0xB0 shl 24)
                        addView(View(ctx).apply {
                            setBackground(Ui.rounded(dot, 2f, ctx))
                            layoutParams = LinearLayout.LayoutParams(
                                Ui.dp(ctx, 4f), Ui.dp(ctx, 4f)
                            ).apply { marginStart = Ui.dp(ctx, 3f) }
                        })
                    }
                })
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
     * A tapped day redraws the page, so everything that depends on the chosen day follows it at
     * once: the accent frame on the cell, the panel under the grid and «مناسبات هذا اليوم».
     */
    private fun selectDay(date: Long) {
        selectedDay = date
        render()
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
                // Friday is his day off, so its number carries the accent in the grid. Today keeps
                // its filled circle, and a Friday that is today reads its ink on that fill.
                val friday = Calendar.getInstance().apply { timeInMillis = ref.date }
                    .get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
                ref.number.setTextColor(if (friday) accent else Ui.onSurface(ctx))
                ref.sub.setTextColor(Ui.onSurfaceVariant(ctx))
                ref.number.typeface = ref.plainTypeface
            }
        }
    }

    /**
     * «مناسبات هذا اليوم»: the fold's own header card, then one card per occasion on the selected
     * day — its name, how it repeats and at what time, and its Gregorian and Hijri dates. The month
     * card keeps its own separate fold.
     */
    /**
     * The filter: one card, the name of what it is showing. «مناسبات هذا اليوم» used to be a fold
     * and the month had a card of its own; both are one choice now, and hiding everything is the
     * default, so the calendar is a calendar until he asks for more.
     */
    private fun occasionsFilterCard(): View {
        val ctx = requireContext()
        val (card, inner) = card()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 9f), Ui.dp(ctx, 12f), Ui.dp(ctx, 9f))
            isClickable = true
            setOnClickListener { pickOccasionFilter() }
        }
        row.addView(icon(R.drawable.ic_calendar, 18))
        row.addView(TextView(ctx).apply {
            text = occasionFilterLabel()
            textSize = 14f
            typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
            setTextColor(Ui.onSurface(ctx))
            setPaddingRelative(Ui.dp(ctx, 10f), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(icon(R.drawable.ic_chevron, 18, Ui.onSurfaceVariant(ctx)))
        inner.addView(row)
        return card
    }

    /**
     * The name of the chosen filter, which is the card's own line. The month filter carries the
     * month the date card is showing, so the card says which month it is about.
     */
    private fun occasionFilterLabel(): String = when (prefs.calendarOccasionFilter) {
        1 -> getString(R.string.occasion_filter_today)
        2 -> getString(R.string.occasion_filter_weekly)
        3 -> getString(R.string.occasion_filter_monthly)
        4 -> getString(R.string.occasion_filter_yearly)
        // «الجميع» is the whole year on show, so the year is printed beside the filter's name.
        5 -> getString(R.string.occasion_filter_all) + " · " +
            TimeFmt.digits(shownMonth().get(Calendar.YEAR).toString())
        6 -> getString(R.string.occasion_filter_month, shownMonthName())
        else -> getString(R.string.occasion_filter_none)
    }

    /** The month the date card is showing, which is what the month filter is about. */
    private fun shownMonth(): Calendar = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
        add(Calendar.MONTH, monthShift)
    }

    /** That month's name, in the calendar his date card leads with. */
    private fun shownMonthName(): String {
        val cal = shownMonth()
        val hijriFirst = prefs.calendarMode == 1 || prefs.calendarMode == 2
        if (!hijriFirst) return Dates.gregorianMonthName(cal.get(Calendar.MONTH))
        val parts = Dates.hijriParts(cal.timeInMillis + prefs.hijriOffset * 86_400_000L)
        return Dates.hijriMonthName(parts.second, Dates.isArabic())
    }

    /** The six filters, in the order he listed them, and their own names. */
    private fun filterLabels(): Array<String> = arrayOf(
        getString(R.string.occasion_filter_none),
        getString(R.string.occasion_filter_today),
        getString(R.string.occasion_filter_weekly),
        getString(R.string.occasion_filter_monthly),
        getString(R.string.occasion_filter_yearly),
        getString(R.string.occasion_filter_all),
        getString(R.string.occasion_filter_month, shownMonthName())
    )

    private fun pickOccasionFilter() {
        val labels = filterLabels()
        com.abobakerahmed.rafiq.ui.Dialogs.builder(requireContext())
            .setTitle(R.string.occasion_filter_title)
            .setSingleChoiceItems(labels, prefs.calendarOccasionFilter) { dialog, which ->
                prefs.calendarOccasionFilter = which
                dialog.dismiss()
                render()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /**
     * The occasions of the day on show, one compact card each, straight under the filter card.
     * «مناسبات هذا اليوم» was a fold of its own above them and he asked for it gone: the filter
     * card is the header of this list now. With the filter on «إخفاء جميع المناسبات» nothing is
     * drawn at all, so a hidden calendar is a calendar.
     */
    private fun occasionCards(): List<View> {
        if (prefs.calendarOccasionFilter == 0) return emptyList()
        val items = itemsForFilter()
        // The filter can be on and still have nothing to list: the message sits in a card of its
        // own, centred and faded, the way every empty list in the app says it.
        if (items.isEmpty()) {
            val message = if (prefs.calendarOccasionFilter == 1) getString(R.string.calendar_day_none)
            else getString(R.string.no_occasions)
            return listOf(Ui.emptyCard(requireContext(), message))
        }
        return items.map { occasionCard(it) }
    }

    /** The page back to today: this month, no day picked, and today's cell in its filled circle. */
    private fun backToToday() {
        monthShift = 0
        selectedDay = null
        render()
    }

    /** One occasion of the selected day, ready to be drawn on a card of its own. */
    private class DayItem(
        val title: String,
        val repeat: String,
        val time: String,
        val dates: String,
        val colour: Int,
        val onClick: (() -> Unit)?
    )

    /**
     * The list the chosen filter asks for, each filter meaning what its own name says.
     *
     * «مناسبات اليوم فقط» is the day picked in the date card. The weekly, monthly and yearly ones
     * are every occasion of that kind he has, wherever it falls. «الجميع» is everything he has,
     * with the app's own occasions for the month on show. «مناسبات شهر … فقط» is everything that
     * falls anywhere inside the month the date card is showing, whatever its kind.
     */
    private fun itemsForFilter(): List<DayItem> {
        val ctx = requireContext()
        val filter = prefs.calendarOccasionFilter
        val out = ArrayList<DayItem>()
        if (filter == 0) return out
        val day = selectedDay ?: System.currentTimeMillis()
        val dayCal = Calendar.getInstance().apply { timeInMillis = day }
        val shown = shownMonth()
        val mine = com.abobakerahmed.rafiq.core.UserOccasion.all(ctx)

        fun addOfficial(on: Calendar, onlyDay: Boolean) {
            for (official in Occasions.month(on, prefs.hijriOffset)) {
                if (onlyDay && !sameDay(official.millis, day)) continue
                out.add(
                    DayItem(
                        title = ctx.getString(official.occasion.titleRes),
                        // The app's own occasions come back every year on the same day.
                        repeat = getString(R.string.occasion_yearly),
                        time = getString(R.string.occasion_all_day),
                        dates = dayDates(official.millis),
                        colour = tintColor(official.occasion.tint),
                        onClick = null
                    )
                )
            }
        }

        fun addMine(list: List<com.abobakerahmed.rafiq.core.UserOccasion>) {
            for (occasion in list) {
                val occasionColour = com.abobakerahmed.rafiq.core.ScreenStyle.occasionColour(ctx, occasion.colour)
                val from = Calendar.getInstance().apply { timeInMillis = occasion.from }
                val to = Calendar.getInstance().apply { timeInMillis = occasion.to }
                out.add(
                    DayItem(
                        title = occasion.title,
                        repeat = when (occasion.repeat) {
                            com.abobakerahmed.rafiq.core.UserOccasion.WEEKLY -> getString(R.string.occasion_weekly)
                            com.abobakerahmed.rafiq.core.UserOccasion.MONTHLY -> getString(R.string.occasion_monthly)
                            com.abobakerahmed.rafiq.core.UserOccasion.DAILY -> getString(R.string.occasion_daily)
                            com.abobakerahmed.rafiq.core.UserOccasion.YEARLY -> getString(R.string.occasion_yearly)
                            else -> getString(R.string.occasion_once)
                        },
                        time = if (occasion.allDay) getString(R.string.occasion_all_day)
                        else TimeFmt.clock(from) + " - " + TimeFmt.clock(to),
                        // Each card carries the occasion's own day, not the day the page is on.
                        dates = dayDates(occasion.from),
                        colour = occasionColour,
                        onClick = {
                            startActivity(
                                com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity.intent(
                                    ctx, occasion.id, occasion.from
                                )
                            )
                        }
                    )
                )
            }
        }

        when (filter) {
            // The day picked in the date card, or today when none is picked.
            1 -> {
                addOfficial(dayCal, onlyDay = true)
                addMine(mine.filter { com.abobakerahmed.rafiq.core.UserOccasion.fallsOn(it, day) })
            }
            2 -> addMine(mine.filter { it.repeat == com.abobakerahmed.rafiq.core.UserOccasion.WEEKLY })
            3 -> addMine(mine.filter { it.repeat == com.abobakerahmed.rafiq.core.UserOccasion.MONTHLY })
            4 -> {
                addOfficial(shown, onlyDay = false)
                addMine(mine.filter { it.repeat == com.abobakerahmed.rafiq.core.UserOccasion.YEARLY })
            }
            // Every occasion of the year the date card is on: the app's own ones month by month
            // across the whole year, and all of his own.
            5 -> {
                val year = shown.get(Calendar.YEAR)
                val seen = HashSet<String>()
                for (month in 0..11) {
                    val cursor = Calendar.getInstance().apply {
                        clear()
                        set(year, month, 1, 12, 0, 0)
                    }
                    for (official in Occasions.month(cursor, prefs.hijriOffset)) {
                        if (seen.add(official.occasion.key + ":" + official.millis)) {
                            out.add(
                                DayItem(
                                    title = ctx.getString(official.occasion.titleRes),
                                    repeat = getString(R.string.occasion_yearly),
                                    time = getString(R.string.occasion_all_day),
                                    dates = dayDates(official.millis),
                                    colour = tintColor(official.occasion.tint),
                                    onClick = null
                                )
                            )
                        }
                    }
                }
                addMine(mine)
            }
            // The month on show: everything that falls inside it, whatever its kind.
            6 -> {
                addOfficial(shown, onlyDay = false)
                addMine(mine.filter { com.abobakerahmed.rafiq.core.UserOccasion.fallsInMonth(it, shown) })
            }
        }
        // One card per occasion as he sees it: the same name, repeat, time and date is one card,
        // whatever the store holds behind it.
        val seen = HashSet<String>()
        out.retainAll { seen.add(it.title + "|" + it.repeat + "|" + it.time + "|" + it.dates) }
        return out
    }

    /**
     * One occasion's card, compact, in the shape he wrote: the name with «: أسبوعياً » 10:00 ص -
     * 02:00 م» small and faint beside it, then «الجمعة - 18 ديسمبر 2026 م | 9 رجب 1448 هـ» under it,
     * and the importance colour as the card's side border.
     */
    private fun occasionCard(item: DayItem): View {
        val ctx = requireContext()
        val (card, inner) = card()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(View(ctx).apply {
            setBackground(Ui.rounded(item.colour, 2f, ctx))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 4f), LinearLayout.LayoutParams.MATCH_PARENT).apply {
                marginEnd = Ui.dp(ctx, 10f)
            }
        })
        // The name on its own line, then the repeat and the duration, then the day and the dates.
        val texts = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(ctx).apply {
            text = item.title
            textSize = 14f
            typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
            setTextColor(Ui.onSurface(ctx))
            maxLines = 1
        })
        texts.addView(TextView(ctx).apply {
            text = item.repeat + " » " + item.time
            textSize = 10.5f
            setTextColor(Ui.onSurfaceVariant(ctx))
            maxLines = 1
            setPadding(0, Ui.dp(ctx, 1f), 0, 0)
        })
        texts.addView(TextView(ctx).apply {
            text = item.dates
            textSize = 10.5f
            setTextColor(Ui.onSurfaceVariant(ctx))
            setPadding(0, Ui.dp(ctx, 1f), 0, 0)
        })
        row.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        inner.addView(row)
        item.onClick?.let { click ->
            card.isClickable = true
            card.setOnClickListener { click() }
        }
        return card
    }

    /** The day's Gregorian date and its Hijri date, one beside the other as he writes them. */
    private fun dayDates(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val greg = Dates.gregorianDayMonthYear(cal) + if (Dates.isArabic()) " م" else ""
        val parts = Dates.hijriParts(millis + prefs.hijriOffset * 86_400_000L)
        val hijri = TimeFmt.digits(
            parts.third.toString() + " " + Dates.hijriMonthName(parts.second, Dates.isArabic()) + " " + parts.first
        ) + if (Dates.isArabic()) " هـ" else " AH"
        // A right-to-left mark keeps the Gregorian date on the left of the Hijri one.
        return "\u200F" + Dates.weekday(cal) + " - " + greg + " | " + hijri
    }

    /** The occasion's border colour, lightened when the surface behind it is dark. */
    private fun tintColor(tint: Int): Int {
        val ctx = requireContext()
        val dark = isDarkSurface()
        val id = when (tint) {
            Occasions.TINT_GOLD -> if (dark) R.color.gold_dark else R.color.gold
            Occasions.TINT_EMERALD -> if (dark) R.color.jade_dark else R.color.jade
            Occasions.TINT_BLUE -> if (dark) R.color.science_blue_dark else R.color.science_blue
            Occasions.TINT_RED -> if (dark) R.color.firebrick_dark else R.color.firebrick
            Occasions.TINT_SILVER -> if (dark) R.color.teal_dark else R.color.teal
            else -> if (dark) R.color.neutral_dark else R.color.neutral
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
        val popup = com.abobakerahmed.rafiq.ui.Dialogs.menu(requireContext(), anchor)
        popup.menu.add(0, 1, 0, getString(R.string.calendar_display))
        popup.menu.add(0, 2, 1, getString(R.string.settings_hijri_offset))
        popup.menu.add(0, 3, 2, getString(R.string.go_to_date))
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> pickCalendarMode()
                3 -> pickDateToGo()
                else -> pickHijriOffset()
            }
            true
        }
        popup.show()
    }

    // The three date pickers are the settings page's own, not a second copy of them: the calendar
    // menu used to offer two Gregorian formats where the settings page offers seven, so the same
    // setting had two different lists and the calendar's could not reach the rest.
    private fun pickCalendarMode() {
        com.abobakerahmed.rafiq.ui.settings.DateSettings.calendarMode(requireContext(), prefs) { render() }
    }

    private fun pickHijriOffset() {
        com.abobakerahmed.rafiq.ui.settings.DateSettings.hijriOffset(requireContext(), prefs) { render() }
    }

    /**
     * «الذهاب لتاريخ»: one field he types the date into, in either calendar. A year past 1600 is a
     * Gregorian date and anything smaller is a Hijri one, so «15/3/2027» and «7/7/1447» both work,
     * with either «day/month/year» or «year/month/day», separated by / - . or a space.
     */
    private fun pickDateToGo() {
        val ctx = requireContext()
        val field = android.widget.EditText(ctx).apply {
            hint = getString(R.string.go_date_hint)
            inputType = android.text.InputType.TYPE_CLASS_TEXT
            setTextColor(Ui.onSurface(ctx))
            setHintTextColor(Ui.onSurfaceVariant(ctx))
            setText(com.abobakerahmed.rafiq.core.TimeFmt.digits(gregorianStamp(selectedDay)))
            setSelection(text.length)
        }
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 8f), Ui.dp(ctx, 16f), 0)
            addView(field)
        }
        val dialog = com.abobakerahmed.rafiq.ui.Dialogs.builder(ctx)
            .setTitle(R.string.go_to_date_title)
            .setView(column)
            .setPositiveButton(R.string.go_date_go, null)
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.show()
        // The window paints its own band and spaces its buttons when it shows; the listener is put
        // on the button afterwards, so the window's own show work is not replaced by it.
        dialog.findViewById<android.widget.Button>(android.R.id.button1)?.setOnClickListener {
            val millis = parseTypedDate(field.text.toString())
            if (millis == null) {
                android.widget.Toast.makeText(
                    ctx, getString(R.string.go_date_not_found), android.widget.Toast.LENGTH_LONG
                ).show()
                return@setOnClickListener
            }
            dialog.dismiss()
            goTo(millis)
        }
    }

    /** The day the field opens on, as a date he can edit. */
    private fun gregorianStamp(millis: Long?): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis ?: System.currentTimeMillis() }
        return cal.get(Calendar.DAY_OF_MONTH).toString() + "/" +
            (cal.get(Calendar.MONTH) + 1).toString() + "/" + cal.get(Calendar.YEAR).toString()
    }

    /**
     * The moment a typed date stands for, or null when it is not a date. Three numbers are read as
     * day, month, year - or as year, month, day when the first one is a year. The year decides the
     * calendar: past 1600 it is Gregorian, below it Hijri.
     */
    private fun parseTypedDate(text: String): Long? {
        val numbers = text.map { c ->
            if (c in '\u0660'..'\u0669') ('0' + (c - '\u0660')) else c
        }.joinToString("").split(Regex("[^0-9]+")).filter { it.isNotBlank() }.mapNotNull { it.toIntOrNull() }
        if (numbers.size != 3) return null
        val first = numbers[0]
        val year: Int
        val month: Int
        val day: Int
        if (first >= 1600) {
            year = first; month = numbers[1]; day = numbers[2]
        } else {
            year = numbers[2]; month = numbers[1]; day = numbers[0]
        }
        if (month !in 1..12 || day !in 1..31) return null
        if (year >= 1600) {
            val cal = Calendar.getInstance().apply {
                clear()
                set(year, month - 1, day, 12, 0, 0)
            }
            // A day the month does not have rolls into the next one: that is not the date he typed.
            if (cal.get(Calendar.MONTH) != month - 1) return null
            return cal.timeInMillis
        }
        return hijriToMillis(year, month - 1, day)
    }

    /**
     * The moment a Hijri date stands for, from the app's own Umm al-Qura table: the table runs one
     * way, so the day is found by walking the days around the year the arithmetic estimate lands on
     * and asking the table what each one is. A year and a bit covers every year the table holds.
     */
    private fun hijriToMillis(year: Int, month: Int, day: Int): Long? {
        val shift = prefs.hijriOffset * 86_400_000L
        val estimate = Calendar.getInstance().apply {
            clear()
            set((year * 0.970224 + 621.57).toInt(), Calendar.JANUARY, 1, 12, 0, 0)
        }.timeInMillis
        val step = 86_400_000L
        var probe = estimate - 220 * step
        val end = estimate + 400 * step
        while (probe <= end) {
            val p = com.abobakerahmed.rafiq.core.Dates.hijriParts(probe + shift)
            if (p.first == year && p.second == month && p.third == day) return probe
            probe += step
        }
        return null
    }

    /** Moves the page to the month that holds [millis] and marks that day. */
    private fun goTo(millis: Long) {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = millis }
        monthShift = (target.get(Calendar.YEAR) - now.get(Calendar.YEAR)) * 12 +
            (target.get(Calendar.MONTH) - now.get(Calendar.MONTH))
        selectedDay = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        render()
    }
}
