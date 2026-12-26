package com.abobakerahmed.rafiq.ui

import android.app.Activity
import android.content.Context
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.core.Prayer
import com.abobakerahmed.rafiq.core.Reminders

/**
 * The app's one prayer list, and the one dialog that offers it.
 *
 * Four screens used to ask for a prayer and each had built its own list: the reminders editor
 * offered seven targets, the occasion editor five, the fasting alert five and the adhkar alert
 * eight, with two different titles and one of them not marking what was already chosen. His list is
 * now the same ten entries in the same order everywhere a before- or after-prayer option exists.
 */
object PrayerPick {

    data class Target(val key: String, val label: String)

    const val ALL = "all"
    const val DUHA = "duha"

    /**
     * His list, in his order, in his wording: كل الصلوات، الفجر، الشروق، الضحى، الظهر، العصر،
     * المغرب، العشاء، منتصف الليل الشرعي، الثلث الأخير من الليل.
     */
    fun targets(context: Context): List<Target> {
        val out = ArrayList<Target>()
        out.add(Target(ALL, context.getString(R.string.alert_target_all)))
        for (prayer in Prayer.entries) {
            out.add(Target(prayer.name, context.getString(prayer.label)))
            if (prayer == Prayer.SUNRISE) {
                out.add(Target(DUHA, context.getString(R.string.alert_target_duha)))
            }
        }
        out.add(Target(Reminders.MIDNIGHT, context.getString(R.string.midnight)))
        out.add(Target(Reminders.LAST_THIRD, context.getString(R.string.last_third)))
        return out
    }

    /** The five prayers that have an adhan, for the one screen that asks which of them alert. */
    fun adhanPrayers(context: Context): List<Target> =
        Prayer.entries.filter { it.hasAdhan }.map { Target(it.name, context.getString(it.label)) }

    /** The one dialog. [current] is matched whatever its case, so both spellings of a key work. */
    fun show(
        activity: Activity,
        title: Int,
        current: String,
        onPick: (String) -> Unit
    ) {
        val list = targets(activity)
        val checked = list.indexOfFirst { it.key.equals(current, true) }.coerceAtLeast(0)
        Dialogs.builder(activity)
            .setTitle(title)
            .setSingleChoiceItems(list.map { it.label }.toTypedArray(), checked) { dialog, which ->
                dialog.dismiss()
                onPick(list[which].key)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
