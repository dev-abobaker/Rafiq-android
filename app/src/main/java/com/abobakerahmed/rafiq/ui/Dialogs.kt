package com.abobakerahmed.rafiq.ui

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.abobakerahmed.rafiq.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * One shape for every pop-up in the app: the title band filled with the accent and the title in
 * the colour that reads on it, and the confirm button in the accent — set in the theme for the
 * button, and filled here for the band, because the library's dialog draws its title panel with
 * the surface colour and ignores the panel style for it.
 */
class RafiqBuilder(context: Context) : MaterialAlertDialogBuilder(context) {

    private var titleText: CharSequence? = null

    /** The band's own text view, kept once the dialog is up so its title can be rewritten. */
    private var titleView: TextView? = null

    /**
     * The band, for a screen that wants the band itself to be a control: the date picker turns the
     * year it prints there into the way the year is typed.
     */
    val band: TextView?
        get() = titleView

    /** Rewrites the title of a dialog that is already showing, band and all. */
    fun updateTitle(title: CharSequence) {
        titleText = title
        titleView?.text = title
    }

    override fun setTitle(title: CharSequence?): MaterialAlertDialogBuilder {
        titleText = title
        return super.setTitle(title)
    }

    override fun setTitle(titleId: Int): MaterialAlertDialogBuilder {
        titleText = context.getText(titleId)
        return super.setTitle(titleId)
    }

    override fun create(): AlertDialog {
        val dialog = super.create()
        // The views exist only once the dialog is shown, and some screens create the dialog
        // themselves and call show() on it, so the band is painted from the show callback too.
        dialog.setOnShowListener { runCatching { paintBand(dialog) } }
        return dialog
    }

    override fun show(): AlertDialog {
        val dialog = super.show()
        runCatching { paintBand(dialog) }
        return dialog
    }

    private fun paintBand(dialog: AlertDialog) {
        val context = dialog.context
        // His standing rule for pop-ups: centred, and never wider than 90% of the screen, in every
        // density. At the expanded density the platform's own width ran the dialog off to one side.
        runCatching {
            val metrics = context.resources.displayMetrics
            dialog.window?.setLayout((metrics.widthPixels * 0.90f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
            dialog.window?.setGravity(android.view.Gravity.CENTER)
        }
        val accent = Ui.primary(context)
        val onAccent = Ui.color(context, com.google.android.material.R.attr.colorOnPrimary)
        // A dialog with no title still gets its pills apart; the time picker is one of those,
        // because its own band carries the time.
        val wanted = titleText
        if (wanted == null) {
            spaceButtons(dialog)
            return
        }
        val title = findTitle(dialog.window?.decorView, wanted) ?: return
        titleView = title
        // A title may carry two lines — the date picker puts the year over the day — so the band
        // lets it wrap instead of folding the newline into the line.
        title.maxLines = 3
        title.isSingleLine = false
        title.ellipsize = null
        title.setTextColor(onAccent)
        // The panel is the title's own parent: filling it paints the whole band across the dialog.
        val panel = title.parent as? View ?: title
        // The band takes the dialog's own top corners, so it sits inside the rounded shape
        // instead of squaring it off.
        val radius = Ui.dp(context, 18f).toFloat()
        panel.background = android.graphics.drawable.GradientDrawable().apply {
            setColor(accent)
            cornerRadii = floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f)
        }
        panel.setPadding(
            Ui.dp(context, 12f), Ui.dp(context, 8f), Ui.dp(context, 12f), Ui.dp(context, 8f)
        )
        spaceButtons(dialog)
    }

    /** Two pills with a gap between them: the buttons are never stuck together. */
    private fun spaceButtons(dialog: AlertDialog) {
        val ctx = dialog.context
        val bar = dialog.window?.decorView?.findViewById<View>(android.R.id.button1)?.parent as? ViewGroup
            ?: return
        // At the expanded density the platform stacked the two buttons on top of each other. They
        // sit side by side at every density, as he asked.
        (bar as? android.widget.LinearLayout)?.orientation = android.widget.LinearLayout.HORIZONTAL
        val gap = Ui.dp(ctx, 14f)
        // The bar itself keeps a little air at both ends, so the pills never run into the frame.
        bar.setPadding(Ui.dp(ctx, 6f), bar.paddingTop, Ui.dp(ctx, 6f), bar.paddingBottom)
        for (i in 0 until bar.childCount) {
            val child = bar.getChildAt(i)
            val lp = child.layoutParams as? ViewGroup.MarginLayoutParams ?: continue
            if (lp.marginStart == gap && lp.marginEnd == gap) continue
            lp.marginStart = gap
            lp.marginEnd = gap
            child.layoutParams = lp
        }
    }

    /** The title is the one text in the dialog that is exactly the title. */
    private fun findTitle(root: View?, wanted: CharSequence): TextView? {
        if (root == null) return null
        if (root is TextView && root.text?.toString() == wanted.toString()) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) findTitle(root.getChildAt(i), wanted)?.let { return it }
        }
        return null
    }

    private fun isLight(color: Int): Boolean =
        0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color) > 160
}

object Dialogs {

    /**
     * The three-dot menus: built on a theme overlay that puts the app's own surface behind them and
     * the app's own ink on them. Without it the platform drew them from the base theme, which left
     * charcoal text on the light theme's menu.
     */
    fun menu(context: Context, anchor: View): androidx.appcompat.widget.PopupMenu =
        androidx.appcompat.widget.PopupMenu(
            android.view.ContextThemeWrapper(context, R.style.RafiqPopupMenu), anchor
        )

    /** The builder every pop-up in the app uses, so they all come out in the same shape. */
    /**
     * Paints the platform calendar's own text in the ink of the surface it sits on: the day numbers
     * and the month in the body ink, the selected day in the accent. The platform widget takes its
     * colours from a theme attribute this app does not set, so without this it draws black on both
     * themes — invisible on charcoal.
     */
    private fun inkCalendar(context: Context, picker: View) {
        val body = Ui.onSurface(context)
        val quiet = Ui.onSurfaceVariant(context)
        val accent = Ui.primary(context)
        fun walk(view: View, isHeader: Boolean) {
            if (view is android.widget.TextView) {
                val selected = view.isSelected || view.hasSelection()
                view.setTextColor(when {
                    selected -> accent
                    isHeader -> quiet
                    else -> body
                })
            }
            if (view is android.view.ViewGroup) {
                for (i in 0 until view.childCount) walk(view.getChildAt(i), isHeader)
            }
        }
        walk(picker, false)
    }

    fun builder(context: Context) = RafiqBuilder(context)

    /**
     * A date, picked in the app's own pop-up: the band carries the date — the year on its own line,
     * then the day with its weekday — the calendar sits under it, and the button is the accent. The
     * platform's own header is taken out, so nothing repeats and nothing has to scroll.
     */
    /**
     * The date card, after it is open: what it shows, and what typing into it does. The windows call
     * these same two methods when he presses موافق, so driving them here is driving the hand-off.
     */
    class DateCard(
        private val stamp: () -> String,
        private val applyYear: (Int) -> Unit,
        private val applyDay: (String) -> Boolean
    ) {
        /** The card's own line: the year, then the day with its weekday. */
        fun title(): String = stamp()

        /** The year he typed, or false when it is not a year. */
        fun typeYear(text: String): Boolean {
            val year = com.abobakerahmed.rafiq.core.TypedEntry.number(text, 1900, 2200) ?: return false
            applyYear(year)
            return true
        }

        /** The day he typed: a day, a day and month, or a whole date. */
        fun typeDay(text: String): Boolean = applyDay(text)
    }

    /**
     * The time card, after it is open: the two numbers it shows and what typing into them does.
     */
    class TimeCard(
        private val hourShown: () -> String,
        private val minuteShown: () -> String,
        private val applyHour: (String) -> Boolean,
        private val applyMinute: (String) -> Boolean
    ) {
        fun hour(): String = hourShown()
        fun minute(): String = minuteShown()
        fun typeHour(text: String): Boolean = applyHour(text)
        fun typeMinute(text: String): Boolean = applyMinute(text)
    }

    /**
     * A number he types, in a window of its own: the value he has now, the range it must land in,
     * and a refusal that says so rather than a silent clamp.
     */
    fun numberEntry(
        context: Context,
        titleRes: Int,
        value: Int,
        min: Int,
        max: Int,
        onSet: (Int) -> Unit
    ) {
        val field = android.widget.EditText(context).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText(value.toString())
            setSelection(text.length)
            setPadding(
                Ui.dp(context, 16f), Ui.dp(context, 8f), Ui.dp(context, 16f), Ui.dp(context, 8f)
            )
        }
        builder(context)
            .setTitle(titleRes)
            .setView(field)
            .setPositiveButton(R.string.dlg_ok) { _, _ ->
                val typed = com.abobakerahmed.rafiq.core.TypedEntry.number(field.text.toString(), min, max)
                if (typed != null) {
                    onSet(typed)
                } else {
                    android.widget.Toast.makeText(
                        context, R.string.number_bad, android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun datePicker(
        context: Context,
        year: Int,
        month: Int,
        day: Int,
        onSet: (year: Int, month: Int, day: Int) -> Unit
    ): DateCard {
        // The app's own month grid. The platform DatePicker was drawing an empty body on his phone:
        // its header row and chevrons appeared, the cells did not, and it took its text colour from
        // a theme attribute this app does not set, so on charcoal it drew black on black. A grid of
        // the app's own views is drawn with the ink of the surface it sits on, in both themes.
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(context, 12f), Ui.dp(context, 4f), Ui.dp(context, 12f), 0)
        }
        val shown = java.util.Calendar.getInstance().apply {
            set(year, month, 1, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        var pickedYear = year
        var pickedMonth = month
        var pickedDay = day
        var builderRef: RafiqBuilder? = null

        fun stamp(): CharSequence {
            val cal = java.util.Calendar.getInstance().apply {
                set(pickedYear, pickedMonth, pickedDay, 12, 0, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }
            val y = com.abobakerahmed.rafiq.core.TimeFmt.digits(
                cal.get(java.util.Calendar.YEAR).toString()
            )
            val line = com.abobakerahmed.rafiq.core.Dates.weekday(cal) + " - " +
                com.abobakerahmed.rafiq.core.Dates.gregorianDayMonthYear(cal)
            return y + "\n" + line
        }

        // The month and the year, between two chevrons.
        val head = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(context, 2f), 0, Ui.dp(context, 6f))
        }
        val monthLabel = TextView(context).apply {
            textSize = 15f
            typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(context)
            setTextColor(Ui.onSurface(context))
            gravity = Gravity.CENTER
        }
        fun arrow(back: Boolean) = ImageView(context).apply {
            setImageResource(R.drawable.ic_chevron)
            rotation = if (back) 180f else 0f
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.onSurface(context))
            setPadding(Ui.dp(context, 10f), Ui.dp(context, 10f), Ui.dp(context, 10f), Ui.dp(context, 10f))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(context, 42f), Ui.dp(context, 42f))
        }
        val back = arrow(true)
        val forward = arrow(false)
        head.addView(back)
        head.addView(monthLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(forward)
        body.addView(head)

        // The seven day names, in the same order the grid runs.
        val names = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in 0..6) {
            names.addView(TextView(context).apply {
                // The full name, not an abbreviation: he reads the header, and خمي is not Thursday.
                // Seven columns share the row, so the size is set to hold the longest of them.
                // Saturday first, in the order the grid below runs.
                text = com.abobakerahmed.rafiq.core.Dates.weekdayShort((5 + i) % 7)
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 8.5f)
                maxLines = 1
                isSingleLine = true
                includeFontPadding = false
                gravity = Gravity.CENTER
                setTextColor(Ui.onSurfaceVariant(context))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
        }
        body.addView(names)

        val grid = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        body.addView(grid)

        val accent = Ui.primary(context)
        val onAccent = Ui.onAccent(context)
        val bodyInk = Ui.onSurface(context)
        val quietInk = Ui.onSurfaceVariant(context)

        fun rebuild() {
            val cal = java.util.Calendar.getInstance().apply {
                timeInMillis = shown.timeInMillis
                set(java.util.Calendar.DAY_OF_MONTH, 1)
            }
            monthLabel.text = com.abobakerahmed.rafiq.core.Dates.gregorianMonthYear(cal)
            grid.removeAllViews()
            // The grid starts on the first day of the week the app uses (Saturday).
            val firstColumn = cal.get(java.util.Calendar.DAY_OF_WEEK) % 7
            val daysInMonth = cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
            val start = (cal.clone() as java.util.Calendar).apply {
                add(java.util.Calendar.DAY_OF_MONTH, -firstColumn)
            }
            val today = java.util.Calendar.getInstance()
            for (row in 0..5) {
                val line = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                for (col in 0..6) {
                    val cellDay = start.get(java.util.Calendar.DAY_OF_MONTH)
                    val inMonth = start.get(java.util.Calendar.MONTH) == cal.get(java.util.Calendar.MONTH)
                    val cellYear = start.get(java.util.Calendar.YEAR)
                    val cellMonth = start.get(java.util.Calendar.MONTH)
                    val isPicked = inMonth && cellDay == pickedDay && cellMonth == pickedMonth &&
                        cellYear == pickedYear
                    val isToday = cellDay == today.get(java.util.Calendar.DAY_OF_MONTH) &&
                        cellMonth == today.get(java.util.Calendar.MONTH) &&
                        cellYear == today.get(java.util.Calendar.YEAR)
                    val cell = TextView(context).apply {
                        // Only the displayed month's own days: a day from the month before or after
                        // is an empty cell, with no number and nothing to tap.
                        text = if (inMonth) com.abobakerahmed.rafiq.core.TimeFmt.digits(cellDay.toString()) else ""
                        textSize = 13f
                        gravity = Gravity.CENTER
                        setTextColor(
                            when {
                                isPicked -> onAccent
                                !inMonth -> quietInk
                                else -> bodyInk
                            }
                        )
                        background = when {
                            isPicked -> Ui.swatchPlain(accent)
                            isToday -> Ui.swatchMarked(
                                context, Ui.swatchPlain(0x00000000), true, accent
                            )
                            else -> null
                        }
                        layoutParams = LinearLayout.LayoutParams(0, Ui.dp(context, 38f), 1f)
                        isClickable = inMonth
                        if (inMonth) setOnClickListener {
                            pickedYear = cellYear
                            pickedMonth = cellMonth
                            pickedDay = cellDay
                            builderRef?.updateTitle(stamp())
                            rebuild()
                        }
                    }
                    line.addView(cell)
                    start.add(java.util.Calendar.DAY_OF_MONTH, 1)
                }
                grid.addView(line)
            }
        }
        back.setOnClickListener {
            shown.add(java.util.Calendar.MONTH, -1)
            rebuild()
        }
        forward.setOnClickListener {
            shown.add(java.util.Calendar.MONTH, 1)
            rebuild()
        }
        rebuild()

        val builder = builder(context)
        builderRef = builder
        val dialog = builder
            .setTitle(stamp())
            .setView(body)
            .setPositiveButton(R.string.dlg_ok) { _, _ -> onSet(pickedYear, pickedMonth, pickedDay) }
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.show()

        // The band prints the year on its own line, and the band is the control that sets it.
        val bandTap = {
            val field = android.widget.EditText(context).apply {
                inputType = android.text.InputType.TYPE_CLASS_NUMBER
                setText(pickedYear.toString())
                setSelection(text.length)
                setPadding(
                    Ui.dp(context, 16f), Ui.dp(context, 8f),
                    Ui.dp(context, 16f), Ui.dp(context, 8f)
                )
            }
            builder(context)
                .setTitle(context.getString(R.string.year_title))
                .setView(field)
                .setPositiveButton(R.string.dlg_ok) { _, _ ->
                    val typed = field.text.toString().trim().toIntOrNull()
                    if (typed != null && typed in 1900..2200) {
                        pickedYear = typed
                        shown.set(java.util.Calendar.YEAR, typed)
                        builderRef?.updateTitle(stamp())
                        rebuild()
                    } else {
                        android.widget.Toast.makeText(
                            context, R.string.year_bad, android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
        val bandView = dialog.findViewById<TextView>(androidx.appcompat.R.id.alertTitle) ?: builder.band
        var dayTapAction: (() -> Unit)? = null
        // The hand-off the day window's موافق performs: the typed text becomes the card's date, the
        // band and the grid follow, and the answer says whether it was a date at all.
        fun applyTypedDay(text: String): Boolean {
            val typed = com.abobakerahmed.rafiq.core.TypedEntry.day(
                text, pickedYear, pickedMonth, pickedDay
            ) ?: return false
            val (year, month, day) = typed
            pickedYear = year
            pickedMonth = month
            pickedDay = day
            shown.set(year, month, 1)
            builderRef?.updateTitle(stamp())
            bandView?.text = stamp()
            rebuild()
            return true
        }
        // Two lines, two controls: the year on the first, the day on the second. Both are typed,
        // and the band's own format does not change.
        dayTapAction = {
            val field = android.widget.EditText(context).apply {
                inputType = android.text.InputType.TYPE_CLASS_TEXT
                setText(
                    com.abobakerahmed.rafiq.core.TimeFmt.digits(
                        pickedDay.toString() + "/" + (pickedMonth + 1).toString() + "/" + pickedYear.toString()
                    )
                )
                setSelection(text.length)
                setPadding(
                    Ui.dp(context, 16f), Ui.dp(context, 8f), Ui.dp(context, 16f), Ui.dp(context, 8f)
                )
            }
            builder(context)
                .setTitle(context.getString(R.string.day_title))
                .setView(field)
                .setPositiveButton(R.string.dlg_ok) { _, _ ->
                    applyTypedDay(field.text.toString())
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
        // Two lines, two controls: the year on the first line, the day on the second, decided by
        // which line the touch landed on. The title stays a plain string, because a title drawn
        // with clickable spans came out blank.
        bandView?.text = stamp()
        bandView?.setOnTouchListener { view, event ->
            if (event.action == android.view.MotionEvent.ACTION_UP) {
                val line = (view as? TextView)?.layout?.getLineForVertical(event.y.toInt()) ?: 0
                if (line == 0) bandTap() else dayTapAction?.invoke()
            }
            true
        }
        bandView?.isClickable = true
        (bandView?.parent as? View)?.isClickable = true
        (bandView?.parent as? View)?.setOnClickListener { bandTap() }
        return DateCard(
            stamp = { stamp().toString() },
            applyYear = { typed ->
                pickedYear = typed
                shown.set(java.util.Calendar.YEAR, typed)
                builderRef?.updateTitle(stamp())
                bandView?.text = stamp()
                rebuild()
            },
            applyDay = { text -> applyTypedDay(text) }
        )
    }

    /**
     * A time, picked on the analog clock face he asked for, in the same pop-up as everything else.
     *
     * The dial is the platform's own clock, the one this window had before the typed card: the band
     * above it is filled with the accent and the hour, the separator and the minutes are drawn in
     * the colour that reads on it, and the face runs edge to edge with no side padding. The two
     * numbers above the dial are also the way in for a typed time: tapping the hour or the minutes
     * opens a window with the number in it, and what he types lands on the dial and on that band.
     */
    fun timePicker(
        context: Context,
        hour: Int,
        minute: Int,
        is24Hour: Boolean,
        onSet: (hour: Int, minute: Int) -> Unit
    ): TimeCard {
        val accent = Ui.primary(context)
        val onAccent = Ui.onAccent(context)
        val picker = android.widget.TimePicker(context).apply {
            setIs24HourView(is24Hour)
            @Suppress("DEPRECATION")
            currentHour = hour.coerceIn(0, 23)
            @Suppress("DEPRECATION")
            currentMinute = minute.coerceIn(0, 59)
            // Edge to edge: the date picker keeps its side padding at zero around the text and this
            // one used to sit inside ten dp of empty space on each side.
            setPadding(0, 0, 0, 0)
            setBackgroundColor(Color.TRANSPARENT)
        }
        fun tint(v: View) {
            when (v) {
                is TextView -> v.setTextColor(onAccent)
                is ViewGroup -> for (i in 0 until v.childCount) tint(v.getChildAt(i))
            }
        }
        val dialog = builder(context)
            .setView(picker)
            .setPositiveButton(R.string.dlg_ok) { _, _ ->
                @Suppress("DEPRECATION")
                onSet(picker.currentHour, picker.currentMinute)
            }
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.show()
        // The accent belongs behind the numbers that sit above the dial, not behind the dial
        // itself: the band is painted on the header the platform draws there, and the clock keeps
        // the dialog's own surface and its own ink.
        val header = listOf("time_header", "time_picker_header").firstNotNullOfOrNull { name ->
            val id = context.resources.getIdentifier(name, "id", "android")
            if (id == 0) null else picker.findViewById<View>(id)
        }
        if (header != null) {
            header.background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                val r = Ui.dp(context, 18f).toFloat()
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                setColor(accent)
            }
            header.setPadding(
                Ui.dp(context, 12f), Ui.dp(context, 6f), Ui.dp(context, 12f), Ui.dp(context, 6f)
            )
            tint(header)
        }
        // The keyboard toggle now sits on the dialog's own surface, so it takes that surface's ink
        // instead of staying a dark icon on a dark panel.
        val ink = Ui.color(context, com.google.android.material.R.attr.colorOnSurface)
        fun tintIcons(v: View) {
            if (v is android.widget.ImageButton) {
                v.imageTintList = android.content.res.ColorStateList.valueOf(ink)
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) tintIcons(v.getChildAt(i))
        }
        tintIcons(picker)
        // The keyboard view has its own header - the prompt «ضبط الوقت» - and it is the same band:
        // the accent behind it and the title in the colour that reads on it, so both modes of this
        // dialog look alike.
        val promptId = context.resources.getIdentifier("input_header", "id", "android")
        val prompt = if (promptId == 0) null else picker.findViewById<View>(promptId)
        if (prompt != null) {
            val radius = Ui.dp(context, 18f).toFloat()
            var painted = false
            fun paintPrompt() {
                if (painted) return
                prompt.background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                    cornerRadii = floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f)
                    setColor(accent)
                }
                prompt.setPadding(
                    Ui.dp(context, 12f), Ui.dp(context, 6f), Ui.dp(context, 12f), Ui.dp(context, 6f)
                )
                tint(prompt)
                painted = true
            }
            paintPrompt()
            prompt.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                painted = false
                paintPrompt()
            }
        }
        /** One of the platform's own views by its android id, or null when this build has none. */
        fun part(name: String): View? {
            val id = context.resources.getIdentifier(name, "id", "android")
            return if (id == 0) null else picker.findViewById(id)
        }
        /** The hour as the band shows it: 12-hour form on a 12-hour phone, the number itself on 24. */
        fun shownHour(): Int = if (is24Hour) picker.currentHour
        else (picker.currentHour % 12).let { if (it == 0) 12 else it }
        // The hand-off the two number windows' موافق perform, for the card's own hour and minutes.
        fun applyHour(text: String): Boolean {
            val next = com.abobakerahmed.rafiq.core.TypedEntry.hour(text, is24Hour, picker.currentHour)
                ?: return false
            @Suppress("DEPRECATION")
            picker.currentHour = next
            return true
        }
        fun applyMinute(text: String): Boolean {
            val next = com.abobakerahmed.rafiq.core.TypedEntry.minute(text) ?: return false
            @Suppress("DEPRECATION")
            picker.currentMinute = next
            return true
        }
        part("hours")?.apply {
            isClickable = true
            setOnClickListener {
                numberEntry(
                    context, R.string.hour_title, shownHour(),
                    if (is24Hour) 0 else 1, if (is24Hour) 23 else 12
                ) { typed -> applyHour(typed.toString()) }
            }
        }
        part("minutes")?.apply {
            isClickable = true
            setOnClickListener {
                numberEntry(context, R.string.minute_title, picker.currentMinute, 0, 59) { typed ->
                    applyMinute(typed.toString())
                }
            }
        }
        // What the band itself reads, so a test can hold the typed value to the card's own words.
        fun shown(name: String): String = (part(name) as? TextView)?.text?.toString().orEmpty()
        return TimeCard(
            hourShown = { shown("hours") },
            minuteShown = { shown("minutes") },
            applyHour = { text -> applyHour(text) },
            applyMinute = { text -> applyMinute(text) }
        )
    }
}
