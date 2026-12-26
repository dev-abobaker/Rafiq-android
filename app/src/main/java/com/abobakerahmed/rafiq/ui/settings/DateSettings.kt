package com.abobakerahmed.rafiq.ui.settings

import android.content.Context
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.core.Dates
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.ui.Ui
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * The three date settings, in one place. The home screen's calendar button and the settings page
 * both open these, so there is one implementation and one piece of state behind both of them: a
 * change from either screen is the same change, never a second copy that can drift.
 */
object DateSettings {

    /** The Gregorian date format, with the custom pattern at the end of the list. */
    fun gregPattern(context: Context, prefs: Prefs, onChanged: () -> Unit) {
        // Every line is today's date printed in that format, never a fixed sample, so the list
        // shows what he will actually get.
        val labels = (0..CUSTOM).map { style ->
            if (style == CUSTOM) {
                // The custom row names the choice only: its sample belongs in the pattern dialog,
                // not beside the option.
                context.getString(R.string.fmt_custom)
            } else {
                Dates.sampleGregorian(style, prefs.gregCustom)
            }
        }
        com.abobakerahmed.rafiq.ui.Dialogs.builder(context)
            .setTitle(R.string.date_format_greg)
            .setSingleChoiceItems(labels.toTypedArray(), prefs.gregFormat.coerceIn(0, 6)) { dialog, which ->
                dialog.dismiss()
                if (which == CUSTOM) askPattern(context, prefs, hijri = false, onChanged = onChanged)
                else apply(context, prefs, which, onChanged)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** The Hijri date format, with the same custom pattern the Gregorian side has. */
    fun hijriFormat(context: Context, prefs: Prefs, onChanged: () -> Unit) {
        val labels = (0..CUSTOM).map { style ->
            if (style == CUSTOM) {
                context.getString(R.string.fmt_custom)
            } else {
                Dates.sampleHijri(style, prefs.hijriCustom, prefs.hijriOffset)
            }
        }
        com.abobakerahmed.rafiq.ui.Dialogs.builder(context)
            .setTitle(R.string.date_format_hijri)
            .setSingleChoiceItems(labels.toTypedArray(), prefs.hijriFormat.coerceIn(0, 6)) { dialog, which ->
                dialog.dismiss()
                if (which == CUSTOM) askPattern(context, prefs, hijri = true, onChanged = onChanged)
                else {
                    prefs.hijriFormat = which
                    Dates.hijriStyle = which
                    onChanged()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** Which calendar the screen shows: both with either first, or one alone. */
    fun calendarMode(context: Context, prefs: Prefs, onChanged: () -> Unit) {
        val options = arrayOf(
            context.getString(R.string.calendar_mode_greg_first),
            context.getString(R.string.calendar_mode_hijri_first),
            context.getString(R.string.calendar_mode_hijri_only),
            context.getString(R.string.calendar_mode_greg_only)
        )
        com.abobakerahmed.rafiq.ui.Dialogs.builder(context)
            .setTitle(R.string.calendar_display)
            .setSingleChoiceItems(options, prefs.calendarMode.coerceIn(0, 3)) { dialog, which ->
                prefs.calendarMode = which
                dialog.dismiss()
                onChanged()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** How many days the Hijri date is moved, from -2 to +2. */
    fun hijriOffset(context: Context, prefs: Prefs, onChanged: () -> Unit) {
        val options = listOf("-2", "-1", context.getString(R.string.calendar_none), "+1", "+2")
        com.abobakerahmed.rafiq.ui.Dialogs.builder(context)
            .setTitle(R.string.settings_hijri_offset)
            .setSingleChoiceItems(options.toTypedArray(), prefs.hijriOffset + 2) { dialog, which ->
                prefs.hijriOffset = which - 2
                dialog.dismiss()
                onChanged()
            }
            .show()
    }

    private const val CUSTOM = 6

    private fun apply(context: Context, prefs: Prefs, which: Int, onChanged: () -> Unit) {
        prefs.gregFormat = which
        Dates.gregPattern = which
        Dates.gregCustom = prefs.gregCustom
        onChanged()
    }

    /**
     * The pattern the user types, saved and applied as the chosen format on that side.
     *
     * The pattern is his own text and nothing is added to it: the weekday appears only if he writes
     * it, and the preview under the field is the date printed by the very same filler the app uses,
     * so what he sees is exactly what he gets.
     */
    private fun askPattern(context: Context, prefs: Prefs, hijri: Boolean, onChanged: () -> Unit) {
        val current = if (hijri) prefs.hijriCustom else prefs.gregCustom
        val field = EditText(context).apply {
            setText(current)
            setSingleLine()
            imeOptions = EditorInfo.IME_ACTION_DONE
            hint = context.getString(R.string.custom_pattern_hint)
            // The pattern he types has to be readable on the dark surface, not just editable.
            setTextColor(Ui.onSurface(context))
        }
        val preview = TextView(context).apply {
            textSize = 13f
            setTextColor(Ui.primary(context))
            setPadding(0, Ui.dp(context, 10f), 0, 0)
        }
        fun refresh() {
            val pattern = field.text.toString().ifBlank { "dd/MM/yyyy" }
            preview.text = context.getString(
                R.string.custom_pattern_preview,
                if (hijri) Dates.previewHijri(pattern, prefs.hijriOffset) else Dates.previewGregorian(pattern)
            )
        }
        field.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: android.text.Editable?) = refresh()
        })
        refresh()
        val note = TextView(context).apply {
            text = context.getString(R.string.custom_pattern_note)
            textSize = 10.5f
            setTextColor(Ui.onSurfaceVariant(context))
            setPadding(0, Ui.dp(context, 8f), 0, 0)
        }
        // The pieces he can put in the pattern, the weekday among them, so he chooses what appears.
        val piecesLabel = TextView(context).apply {
            setText(R.string.custom_pattern_pieces)
            textSize = 11f
            setTextColor(Ui.onSurfaceVariant(context))
            setPadding(0, Ui.dp(context, 12f), 0, Ui.dp(context, 4f))
        }
        val pieces = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        for (row in listOf(listOf("dd", "MM", "MMMM"), listOf("yyyy", "dddd", "ddd"))) {
            val line = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            for (token in row) {
                line.addView(TextView(context).apply {
                    text = token
                    textSize = 12.5f
                    typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(context)
                    setTextColor(Ui.primary(context))
                    gravity = android.view.Gravity.CENTER
                    setPadding(Ui.dp(context, 8f), Ui.dp(context, 5f), Ui.dp(context, 8f), Ui.dp(context, 5f))
                    background = Ui.rounded(Ui.chipSurface(context), 14f, context)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = Ui.dp(context, 6f)
                    }
                    isClickable = true
                    setOnClickListener {
                        field.text.insert(field.selectionStart.coerceAtLeast(0), token)
                        refresh()
                    }
                })
            }
            pieces.addView(line)
        }
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(context, 20f), Ui.dp(context, 8f), Ui.dp(context, 20f), 0)
            addView(field)
            addView(preview)
            addView(note)
            addView(piecesLabel)
            addView(pieces)
        }
        com.abobakerahmed.rafiq.ui.Dialogs.builder(context)
            .setTitle(R.string.fmt_custom)
            .setView(box)
            .setPositiveButton(R.string.reminder_save) { _, _ ->
                val pattern = field.text.toString().ifBlank { "dd/MM/yyyy" }
                if (hijri) {
                    prefs.hijriCustom = pattern
                    Dates.hijriCustom = pattern
                    prefs.hijriFormat = CUSTOM
                    Dates.hijriStyle = CUSTOM
                } else {
                    prefs.gregCustom = pattern
                    apply(context, prefs, CUSTOM, onChanged)
                }
                onChanged()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
