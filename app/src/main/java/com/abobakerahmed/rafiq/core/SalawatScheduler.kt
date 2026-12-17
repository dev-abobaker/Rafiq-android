package com.abobakerahmed.rafiq.core

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

/**
 * The salawat reminder on its own: a chosen number of times a day, spread evenly between Fajr and
 * Isha, on every day or only on the weekdays the user picked. It is not tied to the adhan any more.
 */
object SalawatScheduler {

    private const val BASE = 7000
    private const val SLOTS = 24

    private fun intent(context: Context, index: Int): Intent =
        Intent(context, SalawatReceiver::class.java).apply {
            action = SalawatReceiver.ACTION
            putExtra("index", index)
        }

    private fun pending(context: Context, index: Int): PendingIntent = PendingIntent.getBroadcast(
        context, BASE + index, intent(context, index),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /** Which of the seven days a calendar day is, with Monday as bit 0 and Sunday as bit 6. */
    private fun bitOf(day: Calendar): Int = (day.get(Calendar.DAY_OF_WEEK) + 5) % 7

    fun arm(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        for (i in 0 until SLOTS) runCatching { am.cancel(pending(context, i)) }

        val prefs = Prefs(context)
        if (!prefs.salawatEnabled || prefs.salawatDays == 0) return

        val now = System.currentTimeMillis()
        val times = prefs.salawatTimes
        val zone = Schedule.place(context, prefs).timezone
        var day = Calendar.getInstance(zone).apply { timeInMillis = now }
        var placed = 0
        var guard = 0
        while (placed < times && guard < 10) {
            val runs = (prefs.salawatDays shr bitOf(day)) and 1 == 1
            if (runs) {
                val minutes = Schedule.timesForDay(context, prefs, day)
                val fajr = minutes?.get(Prayer.FAJR)
                val isha = minutes?.get(Prayer.ISHA)
                if (fajr != null && isha != null && isha > fajr) {
                    for (i in 0 until times) {
                        val minute = fajr + ((isha - fajr) * (i + 0.5) / times).toInt()
                        // The silent window is his: no salawat is placed inside it.
                        if (prefs.salawatQuiet(minute)) continue
                        val at = instant(day, minute, zone)
                        if (at <= now + 30_000L) continue
                        if (placed >= SLOTS) break
                        place(am, context, placed, at)
                        placed++
                    }
                }
            }
            day = (day.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
            guard++
        }
    }

    private fun instant(day: Calendar, minutes: Int, zone: java.util.TimeZone): Long {
        val at = Calendar.getInstance(zone).apply {
            timeInMillis = day.timeInMillis
            set(Calendar.HOUR_OF_DAY, (minutes / 60) % 24)
            set(Calendar.MINUTE, minutes % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return at.timeInMillis
    }

    private fun place(am: AlarmManager, context: Context, index: Int, at: Long) {
        val pi = pending(context, index)
        try {
            if (PrayerScheduler.canScheduleExact(context)) {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(at, null), pi)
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
