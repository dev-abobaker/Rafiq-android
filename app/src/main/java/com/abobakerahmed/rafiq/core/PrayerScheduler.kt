package com.abobakerahmed.rafiq.core

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import com.abobakerahmed.rafiq.core.PrayerAlarmReceiver

/**
 * Keeps one exact alarm per prayer and kind. Each fire re-arms the next one, boot and
 * package-replace re-arm everything, and the state is written down so the user can see it.
 */
object PrayerScheduler {

    const val EXTRA_PRAYER = "prayer"
    const val EXTRA_KIND = "kind"

    /** The alarm that puts the coming prayer's notification on the shade before it is due. */
    const val ACTION_LEAD = "com.abobakerahmed.rafiq.PRAYER_LEAD"

    /** The smart wake: three seconds before the adhan, only so the process is alive when it comes. */
    const val ACTION_WAKE = "com.abobakerahmed.rafiq.PRAYER_WAKE"

    private fun requestCode(prayer: Prayer, kind: EventKind) = prayer.ordinal * 10 + kind.ordinal

    private fun alarmIntent(context: Context, prayer: Prayer, kind: EventKind): PendingIntent {
        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            action = PrayerAlarmReceiver.ACTION
            putExtra(EXTRA_PRAYER, prayer.name)
            putExtra(EXTRA_KIND, kind.name)
        }
        return PendingIntent.getBroadcast(
            context, requestCode(prayer, kind), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun leadIntent(context: Context, prayer: Prayer): PendingIntent {
        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            action = ACTION_LEAD
            putExtra(EXTRA_PRAYER, prayer.name)
        }
        return PendingIntent.getBroadcast(
            context, 200 + prayer.ordinal, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun wakeIntent(context: Context, prayer: Prayer): PendingIntent {
        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            action = ACTION_WAKE
            putExtra(EXTRA_PRAYER, prayer.name)
        }
        return PendingIntent.getBroadcast(
            context, 300 + prayer.ordinal, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        return am.canScheduleExactAlarms()
    }

    /** Arms the next occurrence of every prayer and kind; returns how many alarms are live. */
    fun arm(context: Context): Int {
        // His occasions ride the same arming pass.
        runCatching { OccasionScheduler.arm(context) }
        runCatching { WidgetRender.refresh(context) }
        val prefs = Prefs(context)
        val am = context.getSystemService(AlarmManager::class.java) ?: return 0
        val now = System.currentTimeMillis()

        cancelAll(context)

        if (!prefs.notificationsEnabled) {
            prefs.armedCount = 0
            prefs.lastArmAt = now
            prefs.armVerified = false
            return 0
        }

        val upcoming = Schedule.events(context, prefs, now, days = 8)
        val first = LinkedHashMap<Pair<Prayer, EventKind>, PrayerEvent>()
        for (e in upcoming) {
            val key = e.prayer to e.kind
            if (!first.containsKey(key)) first[key] = e
        }

        var count = 0
        for ((key, event) in first) {
            val pi = alarmIntent(context, key.first, key.second)
            val placed = try {
                if (canScheduleExact(context)) {
                    val show = PendingIntent.getActivity(
                        context, 900 + requestCode(key.first, key.second),
                        com.abobakerahmed.rafiq.ui.MainActivity.intent(context),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    am.setAlarmClock(AlarmManager.AlarmClockInfo(event.at, show), pi)
                } else {
                    setInexact(am, event.at, pi)
                }
                true
            } catch (se: SecurityException) {
                runCatching { setInexact(am, event.at, pi) }.isSuccess
            }
            if (placed) count++
        }

        // The coming adhan's notification appears the number of minutes he chose before it is due.
        val lead = prefs.notifLeadMinutes
        if (lead > 0) {
            val nextAdhan = first.entries.firstOrNull { it.key.second == EventKind.ADHAN }?.value
            val at = nextAdhan?.let { it.at - lead * 60_000L }
            if (nextAdhan != null && at != null && at > now) {
                runCatching {
                    if (canScheduleExact(context)) {
                        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, leadIntent(context, nextAdhan.prayer))
                    } else {
                        setInexact(am, at, leadIntent(context, nextAdhan.prayer))
                    }
                }
            }
        }

        // The smart wake: three seconds early, so the app is not killed the moment its alarm comes.
        if (prefs.smartWake) {
            val nextAdhan = first.entries.firstOrNull { it.key.second == EventKind.ADHAN }?.value
            val at = nextAdhan?.let { it.at - 3_000L }
            if (nextAdhan != null && at != null && at > now) {
                runCatching {
                    if (canScheduleExact(context)) {
                        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, wakeIntent(context, nextAdhan.prayer))
                    } else {
                        setInexact(am, at, wakeIntent(context, nextAdhan.prayer))
                    }
                }
            }
        }

        ReminderScheduler.arm(context)
        SalawatScheduler.arm(context)
        prefs.armedCount = count
        prefs.lastArmAt = now
        prefs.armVerified = verifyArmed(context, am)
        return count
    }

    /** Android 5.0 has no doze-aware API; setExact is the best that level offers. */
    private fun setInexact(am: AlarmManager, at: Long, pi: PendingIntent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            am.setExact(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    /** Reads the platform back instead of assuming the alarms landed. */
    private fun verifyArmed(context: Context, am: AlarmManager): Boolean {
        val next = runCatching { am.nextAlarmClock }.getOrNull() ?: return false
        return next.triggerTime > System.currentTimeMillis() - 60_000L
    }

    fun cancelAll(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        for (p in Prayer.entries) {
            runCatching { am.cancel(leadIntent(context, p)) }
            runCatching { am.cancel(wakeIntent(context, p)) }
            for (k in EventKind.entries) {
                runCatching { am.cancel(alarmIntent(context, p, k)) }
            }
        }
    }

    fun rearmSoon(context: Context) {
        // Cheap guard against arming twice inside the same second from two entry points.
        val prefs = Prefs(context)
        if (SystemClock.elapsedRealtime() - lastArmElapsed < 2000L) return
        lastArmElapsed = SystemClock.elapsedRealtime()
        arm(context)
    }

    private var lastArmElapsed = 0L
}
