package com.abobakerahmed.rafiq.core

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.abobakerahmed.rafiq.ui.alarm.AlarmActivity

/** Arms one exact alarm per reminder on the same stack the prayers use. */
object ReminderScheduler {

    const val EXTRA_ID = "reminder_id"
    private const val BASE_REQUEST = 6000

    private fun intent(context: Context, id: Long): PendingIntent {
        val i = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION
            putExtra(EXTRA_ID, id)
        }
        return PendingIntent.getBroadcast(
            context, BASE_REQUEST + (id % 1000).toInt(), i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun showIntent(context: Context, id: Long): PendingIntent =
        PendingIntent.getActivity(
            context, BASE_REQUEST + 500 + (id % 1000).toInt(),
            com.abobakerahmed.rafiq.ui.MainActivity.intent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    fun arm(context: Context): Int {
        val prefs = Prefs(context)
        val am = context.getSystemService(AlarmManager::class.java) ?: return 0
        val now = System.currentTimeMillis()
        Reminders.dropDuhaDefault(prefs)
        // No default reminder is ever added: he asked for none.
        var count = 0
        for (reminder in Reminders.all(prefs)) {
            val pi = intent(context, reminder.id)
            runCatching { am.cancel(pi) }
            val at = Reminders.nextAt(context, prefs, reminder, now) ?: continue
            val placed = try {
                if (PrayerScheduler.canScheduleExact(context)) {
                    am.setAlarmClock(AlarmManager.AlarmClockInfo(at, showIntent(context, reminder.id)), pi)
                } else {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                    } else {
                        am.setExact(AlarmManager.RTC_WAKEUP, at, pi)
                    }
                }
                true
            } catch (se: SecurityException) {
                runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) }.isSuccess
            }
            if (placed) count++
        }
        return count
    }

    /** Rings the same reminder again after [minutes], leaving its own schedule untouched. */
    fun snooze(context: Context, id: Long, minutes: Int) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val at = System.currentTimeMillis() + minutes.coerceIn(1, 60) * 60_000L
        val i = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION
            putExtra(EXTRA_ID, id)
            putExtra(ReminderReceiver.EXTRA_SNOOZED, true)
        }
        val pi = PendingIntent.getBroadcast(
            context, BASE_REQUEST + 2000 + (id % 1000).toInt(), i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            if (PrayerScheduler.canScheduleExact(context)) {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(at, showIntent(context, id)), pi)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (se: SecurityException) {
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) }
        }
    }
}

/** Fires one reminder: the full-screen alarm, its notification, and its next occurrence. */
class ReminderReceiver : android.content.BroadcastReceiver() {

    /** While the adhan sounds, this alert posts without a sound and does not interrupt it. */
    private fun quiet(): Boolean = AdhanPlaying.on


    companion object {
        const val ACTION = "com.abobakerahmed.rafiq.REMINDER_ALARM"
        const val EXTRA_SNOOZED = "snoozed"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(ReminderScheduler.EXTRA_ID, -1L)
        val snoozed = intent.getBooleanExtra(EXTRA_SNOOZED, false)
        val prefs = Prefs(context)
        if (!prefs.notificationsEnabled) return
        val reminder = Reminders.all(prefs).firstOrNull { it.id == id }
        val label = reminder?.label?.takeIf { it.isNotBlank() }
            ?: context.getString(com.abobakerahmed.rafiq.R.string.reminder_default_label)
        val tone = if (reminder?.prayer == Reminders.LAST_THIRD && prefs.soundQiyam.isNotBlank()) {
            prefs.soundQiyam
        } else {
            reminder?.tone?.ifBlank { prefs.soundGeneral } ?: prefs.soundGeneral
        }
        val now = System.currentTimeMillis()
        val at = reminder?.let { Reminders.nextAt(context, prefs, it.copy(enabled = true), now - 120_000L) } ?: now
        val timeText = TimeFmt.clock(TimeFmt.minutesInZone(prefs, at))
        val alarm = AlarmActivity.intent(
            context, id, label, timeText, tone,
            reminder?.snooze ?: 10, reminder?.volume ?: Reminders.VOLUME_NOTHING
        )
        if (AdhanPlaying.on) {
            // The adhan is sounding: this alert goes out silently instead of talking over it.
            runCatching {
                val manager = context.getSystemService(android.app.NotificationManager::class.java)
                manager?.notify(
                    500 + (id % 100).toInt(),
                    Notifications.alertNotification(
                        context, 500 + (id % 100).toInt(),
                        Notifications.channelWhileAdhan(context, Notifications.CH_REMINDERS),
                        Notifications.line(context, label, context.getString(com.abobakerahmed.rafiq.R.string.notif_now), timeText)
                    )
                )
            }
            ReminderScheduler.arm(context)
            return
        }
        val fullScreen = PendingIntent.getActivity(
            context, 90 + (id % 100).toInt(), alarm,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        Notifications.alarmNotification(
            context,
            Notifications.ID_REMINDER + (id % 100).toInt(),
            Notifications.line(context, label, context.getString(com.abobakerahmed.rafiq.R.string.notif_now), timeText),
            fullScreen
        )
        runCatching { context.startActivity(alarm) }
        // A one-off reminder is spent; a repeating one rolls to its next day.
        if (!snoozed && reminder != null && !reminder.isRepeating) Reminders.remove(prefs, reminder.id)
        ReminderScheduler.arm(context)
    }
}
