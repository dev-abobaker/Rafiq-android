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
            Notifications.simpleNotification(
                context,
                Notifications.channelFor(context, Notifications.CH_ADHAN, prefs.soundOther),
                Notifications.ID_LEAD,
                context.getString(R.string.notif_lead_title, context.getString(prayer.label), TimeFmt.digits(prefs.notifLeadMinutes)),
                context.getString(R.string.notif_lead_text),
                null,
                ends
            )
            return
        }
        val kind = EventKind.entries.firstOrNull { it.name == intent.getStringExtra(PrayerScheduler.EXTRA_KIND) } ?: EventKind.ADHAN
        val prefs = Prefs(context)
        val name = context.getString(prayer.label)
        val atText = TimeFmt.clock(TimeFmt.minutesInZone(prefs, System.currentTimeMillis()))

        when (kind) {
            EventKind.ADHAN -> {
                prefs.lastAdhanAt = System.currentTimeMillis()
                val sound = if (prayer == Prayer.FAJR) prefs.soundFajr else prefs.soundOther
                AdhanService.start(context, prayer, atText, sound)
                if (prefs.duaAfterAdhan) {
                    Notifications.simpleNotification(
                        context, Notifications.channelFor(context, Notifications.CH_DUA, prefs.soundDua), Notifications.ID_ADHKAR,
                        context.getString(R.string.dua_after_adhan),
                        context.getString(R.string.dua_after_adhan_text),
                        null
                    )
                }
            }
            EventKind.PRE -> com.abobakerahmed.rafiq.audio.AlertService.start(
                context, prefs.soundPrePrayer, Notifications.ID_REMINDER,
                context.getString(R.string.notif_reminder_title, name),
                context.getString(R.string.notif_reminder_text, TimeFmt.digits(prefs.preAdhanMinutes)),
                Notifications.channelFor(context, Notifications.CH_SALLATI, prefs.soundPrePrayer)
            )
            EventKind.IQAMA -> com.abobakerahmed.rafiq.audio.AlertService.start(
                context, prefs.soundIqama, Notifications.ID_IQAMA,
                context.getString(R.string.notif_iqama_title, name),
                context.getString(R.string.notif_iqama_text),
                Notifications.channelFor(context, Notifications.CH_IQAMA, prefs.soundIqama)
            )
        }
        // The alarm that just fired is spent: place the next one straight away.
        PrayerScheduler.arm(context)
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
                context.getString(R.string.salawat_notif_title),
                context.getString(R.string.salawat_notif_text),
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
    }
}
