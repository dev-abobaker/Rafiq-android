package com.abobakerahmed.rafiq.ui

import android.content.Context
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.core.Reminders

/**
 * The option lists that more than one screen offers, kept in one place.
 *
 * Two screens each had their own copy of the same minutes list, and two more each had their own
 * copy of the four volume-key actions. Identical copies are not a feature: they are a second thing
 * to change and forget. An option that genuinely belongs to one screen stays on that screen.
 */
object Choices {

    /** How far from a prayer a reminder or an occasion sits, in minutes: his list, from 10 up. */
    val MINUTES = listOf(10, 15, 20, 30, 45, 60, 90, 120)

    /** The custom entry that opens a field of his own instead of a listed number. */
    const val CUSTOM = -1

    /** "١٠ دقائق" up to ten, "١٥ دقيقة" above it: the Arabic plural, not one form for both. */
    fun minuteLabel(context: Context, minutes: Int): String = context.getString(
        if (minutes in 3..10) R.string.minutes_few else R.string.minutes,
        com.abobakerahmed.rafiq.core.TimeFmt.digits(minutes.toString())
    )

    /**
     * The one minutes dialog: «وقت مخصص» first, then the list. Every screen that asks how far from
     * a prayer something sits opens this, so the wording and the numbers cannot drift apart.
     */
    fun pickMinutes(
        context: Context,
        title: Int,
        current: Int,
        onPick: (Int) -> Unit
    ) {
        val labels = ArrayList<String>()
        labels.add(context.getString(R.string.custom_time))
        for (m in MINUTES) labels.add(minuteLabel(context, m))
        val checked = if (current in MINUTES) MINUTES.indexOf(current) + 1 else 0
        Dialogs.builder(context)
            .setTitle(title)
            .setSingleChoiceItems(labels.toTypedArray(), checked) { dialog, which ->
                dialog.dismiss()
                if (which == 0) askMinutes(context, current, onPick) else onPick(MINUTES[which - 1])
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** A number of minutes typed by hand, for the custom entry. */
    private fun askMinutes(context: Context, current: Int, onPick: (Int) -> Unit) {
        val field = android.widget.EditText(context).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText(com.abobakerahmed.rafiq.core.TimeFmt.digits(current.coerceAtLeast(1).toString()))
            setSelectAllOnFocus(true)
            setPadding(48, 32, 48, 16)
        }
        Dialogs.builder(context)
            .setTitle(R.string.custom_time)
            .setView(field)
            .setPositiveButton(R.string.save) { _, _ ->
                // The field may hold Arabic-Indic digits, so both ranges are read.
                val digits = StringBuilder()
                for (c in field.text.toString()) {
                    when {
                        c in '0'..'9' -> digits.append(c)
                        c in '\u0660'..'\u0669' -> digits.append(('0' + (c - '\u0660')))
                        c in '\u06F0'..'\u06F9' -> digits.append(('0' + (c - '\u06F0')))
                    }
                }
                val value = digits.toString().toIntOrNull()
                if (value != null && value in 1..1440) onPick(value)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** The four things a volume key can do while an alert rings, in his order. */
    val VOLUME_ACTIONS = listOf(
        Reminders.VOLUME_NOTHING,
        Reminders.VOLUME_SNOOZE,
        Reminders.VOLUME_STOP,
        Reminders.VOLUME_LEVEL
    )

    fun volumeLabels(context: Context): Array<String> = arrayOf(
        context.getString(R.string.volume_nothing),
        context.getString(R.string.volume_snooze),
        context.getString(R.string.volume_stop),
        context.getString(R.string.volume_level)
    )

    /** The label for a volume action, wherever it is shown. */
    fun volumeLabel(context: Context, action: Int): String = when (action) {
        Reminders.VOLUME_MUTE -> context.getString(R.string.volume_mute)
        Reminders.VOLUME_SNOOZE -> context.getString(R.string.volume_snooze)
        Reminders.VOLUME_STOP -> context.getString(R.string.volume_stop)
        Reminders.VOLUME_IGNORE -> context.getString(R.string.volume_ignore)
        Reminders.VOLUME_LEVEL -> context.getString(R.string.volume_level)
        else -> context.getString(R.string.volume_nothing)
    }
}
