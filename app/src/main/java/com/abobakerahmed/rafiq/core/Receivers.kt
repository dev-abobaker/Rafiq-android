package com.abobakerahmed.rafiq.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.audio.AdhanService

class PrayerAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION = "com.abobakerahmed.rafiq.PRAYER_ALARM"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val prayer = Prayer.entries.firstOrNull { it.name == intent.getStringExtra(PrayerScheduler.EXTRA_PRAYER) } ?: return

        // The smart wake asks for nothing: it exists so the process is already alive.
        if (intent.action == PrayerScheduler.ACTION_WAKE) return

        // The heads-up that comes before the prayer: its notification is taken away again once the
        // adhan has rung and his delay has passed.
        if (intent.action == PrayerScheduler.ACTION_LEAD) {
            val prefs = Prefs(context)
            val next = runCatching { Schedule.nextPrayer(context, prefs, System.currentTimeMillis()) }.getOrNull()
            val ends = (next?.second ?: System.currentTimeMillis()) + prefs.notifAfterMinutes * 60_000L
            // The prayer's own minute, which is what the lead alert is counting down to.
            val atPrayer = TimeFmt.clock(
                TimeFmt.minutesInZone(prefs, System.currentTimeMillis()) + prefs.notifLeadMinutes
            )
            Notifications.simpleNotification(
                context,
                Notifications.channelFor(context, Notifications.CH_ADHAN, prefs.soundOther),
                Notifications.ID_LEAD,
                Notifications.line(
                    context,
                    Prayer.displayLabel(context, prayer),
                    context.getString(R.string.notif_lead_now, TimeFmt.digits(prefs.notifLeadMinutes)),
                    atPrayer
                ),
                null,
                ends
            )
            return
        }
        val kind = EventKind.entries.firstOrNull { it.name == intent.getStringExtra(PrayerScheduler.EXTRA_KIND) } ?: EventKind.ADHAN
        val prefs = Prefs(context)
        val name = Prayer.displayLabel(context, prayer)
        val atText = TimeFmt.clock(TimeFmt.minutesInZone(prefs, System.currentTimeMillis()))

        when (kind) {
            EventKind.ADHAN -> {
                prefs.lastAdhanAt = System.currentTimeMillis()
                // Silent at prayer no longer starts here. Silencing the phone at the prayer's own
                // minute cut the adhan itself off, so the silence is begun by the adhan service
                // when the adhan, and the dua after it when that is on, has finished.
                val sound = if (prayer == Prayer.FAJR) prefs.soundFajr else prefs.soundOther
                AdhanService.start(context, prayer, atText, sound)
                if (prefs.duaAfterAdhan) {
                    // The whole dua is the notification's own second form: one line closed, the
                    // full text with the system's expand control when the shade is pulled open.
                    val dua = Notifications.line(
                        context, context.getString(R.string.dua_after_adhan),
                        context.getString(R.string.dua_after_adhan_text)
                    )
                    Notifications.simpleNotification(
                        context, Notifications.channelFor(context, Notifications.CH_DUA, prefs.soundDua), Notifications.ID_ADHKAR,
                        dua,
                        null,
                        expandTo = dua
                    )
                }
            }
            EventKind.PRE -> com.abobakerahmed.rafiq.audio.AlertService.start(
                context, prefs.soundPrePrayer, Notifications.ID_REMINDER,
                Notifications.line(
                    context, name,
                    context.getString(R.string.notif_reminder_text, TimeFmt.digits(prefs.preAdhanMinutes)),
                    atText
                ),
                Notifications.channelFor(context, Notifications.CH_SALLATI, prefs.soundPrePrayer)
            )
            EventKind.IQAMA -> com.abobakerahmed.rafiq.audio.AlertService.start(
                context, prefs.soundIqama, Notifications.ID_IQAMA,
                Notifications.line(
                    context, name,
                    context.getString(R.string.notif_iqama_text),
                    atText
                ),
                Notifications.channelFor(context, Notifications.CH_IQAMA, prefs.soundIqama)
            )
        }
        // The row on the home screen marks the prayer that is now in force: redraw it here, at the
        // exact instant the times change, instead of waiting for the launcher's next periodic pass.
        runCatching { RafiqWidgetRow.refresh(context) }
        // The alarm that just fired is spent: place the next one straight away.
        PrayerScheduler.arm(context)
    }
}

/**
 * The end of the silence: the phone goes back to the ringer it was on before the app silenced it,
 * and a phone he silenced himself is left exactly as he left it.
 */
class SilentEndReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION = "com.abobakerahmed.rafiq.SILENT_END"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val prefs = Prefs(context)
        runCatching { SilentAtPrayer.restore(context, prefs) }
    }
}

/** One of the salawat times came round: a notification with his salawat clip, then the next one. */
class SalawatReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION = "com.abobakerahmed.rafiq.SALAWAT"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val prefs = Prefs(context)
        val clock = java.util.Calendar.getInstance()
        val minuteOfDay = clock.get(java.util.Calendar.HOUR_OF_DAY) * 60 + clock.get(java.util.Calendar.MINUTE)
        if (prefs.salawatEnabled && !prefs.salawatQuiet(minuteOfDay)) {
            // The clip is played by the app itself, so pulling the shade down cannot cut it short.
            com.abobakerahmed.rafiq.audio.AlertService.start(
                context,
                prefs.soundSalawat,
                Notifications.ID_SALAWAT,
                Notifications.line(
                    context,
                    context.getString(R.string.salawat_notif_title),
                    context.getString(R.string.salawat_notif_text)
                ),
                Notifications.channelFor(context, Notifications.CH_SALAWAT, prefs.soundSalawat)
            )
        }
        SalawatScheduler.arm(context)
    }
}

/** Re-arms after a reboot, an app update, or a change of clock or timezone. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Notifications.ensureChannels(context)
        PrayerScheduler.arm(context)
        // A reboot takes the pending alarms with it. If the app had silenced the phone, the silence
        // is either ended now or given its end alarm again, so the phone is never left quiet.
        runCatching { SilentAtPrayer.recover(context, Prefs(context)) }
        // The icon is put right after a reboot, and its daily check is armed again.
        AppIcon.ensureOne(context)
        AppIcon.applyRamadan(context)
        AppIcon.arm(context)
    }
}
