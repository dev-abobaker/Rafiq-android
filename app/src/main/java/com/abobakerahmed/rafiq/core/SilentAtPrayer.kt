package com.abobakerahmed.rafiq.core

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager

/**
 * Silent at prayer: the phone goes silent at the prayer he chose, for the length he chose, inside
 * the window he chose, and it goes back to the ringer it was on before.
 *
 * Two rules decide everything here:
 *  - The ringer the phone was on is written down before the app touches it, so a phone can never be
 *    left silent because the app was closed, killed or restarted mid-window.
 *  - The app only ever undoes its own silence. If the phone is not silent when the window ends, he
 *    changed it himself and the app leaves it exactly as he left it.
 */
object SilentAtPrayer {

    /** The prayers the app can silence for, in the order of the day. */
    val PRAYER_KEYS = listOf("fajr", "dhuhr", "asr", "maghrib", "isha")

    /** Whether this prayer is one he chose. */
    fun chosen(prefs: Prefs, prayerKey: String): Boolean = prefs.silentPrayers.contains(prayerKey)

    /** Whether this prayer is silenced at all: the master switch, and this prayer's own switch. */
    fun applies(prefs: Prefs, prayerKey: String): Boolean =
        prefs.silentEnabled && chosen(prefs, prayerKey)

    /** How long this prayer's silence lasts, counted from its own adhan. */
    fun minutesFor(prefs: Prefs, prayerKey: String): Int = prefs.silentMinutesFor(prayerKey)

    /**
     * Places the alarm that ends the silence, [minutes] from now, and replaces any earlier one: the
     * silence must always have an end waiting for it, or the phone could stay quiet.
     */
    fun armEnd(context: Context, minutes: Int) {
        val at = System.currentTimeMillis() + minutes.coerceIn(1, 180) * 60_000L
        Prefs(context).silentEndsAt = at
        armEndAt(context, at)
    }

    /** Places the end alarm for a moment already decided: used by the recovery paths. */
    fun armEndAt(context: Context, at: Long) {
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager ?: return
        runCatching { alarms.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, at, endIntent(context)) }
    }

    fun cancelEnd(context: Context) {
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager ?: return
        runCatching { alarms.cancel(endIntent(context)) }
    }

    private fun endIntent(context: Context): android.app.PendingIntent {
        val intent = android.content.Intent(context, SilentEndReceiver::class.java).apply {
            action = SilentEndReceiver.ACTION
        }
        return android.app.PendingIntent.getBroadcast(
            context, 7711, intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Whether the phone lets the app change the ringer at all. */
    fun granted(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        return nm?.isNotificationPolicyAccessGranted == true
    }

    /**
     * Silences the phone and remembers the ringer it found. Returns false when nothing was changed:
     * no permission, or the app is already silencing, in which case the ringer it saved the first
     * time is the one that is kept.
     */
    fun engage(context: Context, prefs: Prefs): Boolean {
        if (!granted(context)) return false
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        // The ringer is recorded once, before the app touches it. A second prayer arriving inside a
        // silence the app already set does not record again: what it would find is the silence the app
        // itself put there, and restoring to that would leave the phone muted for good.
        if (prefs.silentSavedRinger < 0) prefs.silentSavedRinger = audio.ringerMode
        return runCatching {
            if (audio.ringerMode != AudioManager.RINGER_MODE_SILENT) {
                audio.ringerMode = AudioManager.RINGER_MODE_SILENT
            }
            true
        }.getOrElse { error ->
            // A silence that could not be set is worth knowing about, not worth hiding.
            report(context, error, "silent: could not silence the phone")
            false
        }
    }

    /**
     * Puts the phone back on the ringer it was on before. Returns false when there is nothing to
     * restore, and it never touches a phone he silenced himself.
     */
    fun restore(context: Context, prefs: Prefs): Boolean {
        val saved = prefs.silentSavedRinger
        if (saved < 0) {
            prefs.silentEndsAt = 0L
            return false
        }
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audio == null) {
            report(context, IllegalStateException("no audio service"), "silent: could not restore the ringer")
            return false
        }
        // Without the phone's permission the ringer cannot be put back. The record is kept, so the
        // next start tries again, and the failure is written down instead of disappearing.
        if (!granted(context)) {
            report(context, SecurityException("notification policy access is not granted"),
                "silent: could not restore the ringer")
            return false
        }
        // He changed the ringer himself: the app's silence is already gone, so it leaves the phone
        // alone and only forgets what it saved.
        if (audio.ringerMode != AudioManager.RINGER_MODE_SILENT) {
            prefs.silentSavedRinger = -1
            return false
        }
        val done = runCatching { audio.ringerMode = saved }
        if (done.isSuccess) {
            prefs.silentSavedRinger = -1
            prefs.silentEndsAt = 0L
            return true
        }
        report(context, done.exceptionOrNull() ?: IllegalStateException("restore failed"),
            "silent: could not restore the ringer")
        return false
    }

    /**
     * Runs on every start and after a reboot: if the app silenced the phone and the silence has run
     * out, it is undone now; if it is still running, the alarm that ends it is placed again, because a
     * reboot or a force-stop takes the alarm with it and the phone would stay silent.
     */
    fun recover(context: Context, prefs: Prefs) {
        if (prefs.silentSavedRinger < 0) return
        val ends = prefs.silentEndsAt
        val now = System.currentTimeMillis()
        if (ends <= 0L || now >= ends) {
            restore(context, prefs)
        } else {
            armEndAt(context, ends)
        }
    }

    /** A failure of the silence is written to the app's own crash record, where he can see and send it. */
    private fun report(context: Context, error: Throwable, what: String) {
        runCatching { CrashLog.record(context, Thread.currentThread(), IllegalStateException(what, error)) }
    }
}
