package com.abobakerahmed.rafiq.ui

import android.content.Context
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.core.CalcMethod
import com.abobakerahmed.rafiq.core.Prayer
import com.abobakerahmed.rafiq.core.PrayerScheduler
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.SoundStore
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * The choices the three-dot menus offer on the screen they belong to. Each one opens its own
 * dialog in place, so a menu item never throws the user into the settings screen.
 */
object QuickPicks {

    /** The calculation method, which decides every time on the screen behind the menu. */
    fun method(context: Context, onDone: () -> Unit = {}) {
        val prefs = Prefs(context)
        com.abobakerahmed.rafiq.ui.Dialogs.builder(context)
            .setTitle(R.string.settings_calc)
            .setSingleChoiceItems(
                CalcMethod.entries.map { context.getString(it.label) }.toTypedArray(),
                CalcMethod.entries.indexOf(prefs.method)
            ) { dialog, which ->
                prefs.method = CalcMethod.entries[which]
                PrayerScheduler.arm(context)
                dialog.dismiss()
                onDone()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** The alert tone, the same list the sounds section offers. */
    fun alertTone(context: Context, onDone: () -> Unit = {}) {
        val prefs = Prefs(context)
        val options = SoundStore.bundledOptions(context) + SoundStore.customOptions(context)
        if (options.isEmpty()) return
        val current = options.indexOfFirst { it.id == prefs.soundGeneral }.coerceAtLeast(0)
        com.abobakerahmed.rafiq.ui.Dialogs.builder(context)
            .setTitle(R.string.sound_general)
            .setSingleChoiceItems(options.map { it.label }.toTypedArray(), current) { dialog, which ->
                prefs.soundGeneral = options[which].id
                dialog.dismiss()
                onDone()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** Which prayers alert at all, as a checklist over the same preference the home bells set. */
    fun prayerAlerts(context: Context, onDone: () -> Unit = {}) {
        val prefs = Prefs(context)
        // The same list the prayer picker offers, minus sunrise, which has no adhan to alert.
        val prayers = PrayerPick.adhanPrayers(context)
        val labels = prayers.map { it.label }.toTypedArray()
        val checked = prayers.map {
            Prayer.entries.firstOrNull { p -> p.name == it.key }?.let { p -> prefs.prayerEnabled(p) } ?: false
        }.toBooleanArray()
        com.abobakerahmed.rafiq.ui.Dialogs.builder(context)
            .setTitle(R.string.menu_alerts)
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                Prayer.entries.firstOrNull { p -> p.name == prayers[which].key }?.let { p ->
                    prefs.setPrayerEnabled(p, isChecked)
                }
                PrayerScheduler.arm(context)
            }
            .setPositiveButton(R.string.save) { _, _ -> onDone() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
