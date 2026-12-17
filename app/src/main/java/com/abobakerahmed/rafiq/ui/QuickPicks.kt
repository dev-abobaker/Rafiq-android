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
        MaterialAlertDialogBuilder(context)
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
        MaterialAlertDialogBuilder(context)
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
        val prayers = listOf(
            Prayer.FAJR to R.string.prayer_fajr, Prayer.DHUHR to R.string.prayer_dhuhr,
            Prayer.ASR to R.string.prayer_asr, Prayer.MAGHRIB to R.string.prayer_maghrib,
            Prayer.ISHA to R.string.prayer_isha
        )
        val labels = prayers.map { context.getString(it.second) }.toTypedArray()
        val checked = prayers.map { prefs.prayerEnabled(it.first) }.toBooleanArray()
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.menu_alerts)
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                prefs.setPrayerEnabled(prayers[which].first, isChecked)
                PrayerScheduler.arm(context)
            }
            .setPositiveButton(R.string.save) { _, _ -> onDone() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
