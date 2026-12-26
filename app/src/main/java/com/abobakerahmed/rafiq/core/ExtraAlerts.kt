package com.abobakerahmed.rafiq.core

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.abobakerahmed.rafiq.R
import java.util.Calendar

/**
 * The adhkar and fasting alerts. Each one is an ordinary alarm: it rings at the moment worked out
 * here, posts a notification with its own sound, and arms the next one. Nothing is polled.
 */
object ExtraAlerts {

    const val ACTION = "com.abobakerahmed.rafiq.EXTRA_ALERT"
    const val KIND_ADHKAR = "adhkar"
    const val KIND_FAST = "fast"

    /** The four adhkar alerts, in the order the settings list them. */
    val ADHKAR = listOf("morning", "evening", "wake", "sleep")

    /** The five fasts, in the order the settings list them. */
    val FASTS = listOf("mon_thu", "white_days", "dhul_hijjah", "arafah", "ramadan")

    // Modes for an adhkar alert.
    const val MODE_OFF = 0
    const val MODE_TIME = 1
    const val MODE_AFTER = 2
    const val MODE_BEFORE = 3

    // Modes for a fast.
    const val FAST_OFF = 0
    /** «ليلة الصيام»: the evening before, a set number of minutes after that night's Isha. */
    const val FAST_NIGHT = 1
    /** «قبل الفجر بـ»: a set number of minutes before the fast day's Fajr. */
    const val FAST_BEFORE_FAJR = 2
    /** The old name for the second one, kept so a stored value still means the same thing. */
    const val FAST_SUHOOR = FAST_BEFORE_FAJR

    // The four the fasting popup offers now, the same four the adhkar alerts offer.
    const val FAST_TIME = 3
    const val FAST_AFTER = 4
    const val FAST_BEFORE = 5

    private const val BASE_REQUEST = 12_000

    private fun pending(context: Context, kind: String, key: String): PendingIntent {
        val i = Intent(context, ExtraAlertReceiver::class.java).apply {
            action = ACTION
            putExtra("kind", kind)
            putExtra("key", key)
        }
        val id = BASE_REQUEST + (kind + ":" + key).hashCode().let { if (it < 0) -it else it } % 500
        return PendingIntent.getBroadcast(
            context, id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun set(am: AlarmManager, at: Long, pi: PendingIntent) {
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        }
    }

    /** Arms every alert that is switched on, and clears the ones that are not. */
    /** Tomorrow's Fajr in minutes of today, for the two night targets. */
    private fun nextFajr(context: Context, prefs: Prefs, day: Calendar): Int? = runCatching {
        val tomorrow = (day.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
        Schedule.timesForDay(context, prefs, tomorrow)?.get(Prayer.FAJR)
    }.getOrNull()

    fun arm(context: Context) {
        val prefs = Prefs(context)
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        for (group in ADHKAR) {
            val pi = pending(context, KIND_ADHKAR, group)
            runCatching { am.cancel(pi) }
            if (!prefs.adhkarAlertsOn || prefs.adhkarMode(group) == MODE_OFF) continue
            val at = nextAdhkar(context, prefs, group) ?: continue
            set(am, at, pi)
        }
        for (key in FASTS) {
            val pi = pending(context, KIND_FAST, key)
            runCatching { am.cancel(pi) }
            if (!prefs.fastingAlertsOn || prefs.fastingMode(key) == FAST_OFF) continue
            val at = nextFast(context, prefs, key) ?: continue
            set(am, at, pi)
        }
    }

    /** When one adhkar alert next falls due, in the way its mode asks for. */
    fun nextAdhkar(context: Context, prefs: Prefs, group: String): Long? {
        val now = System.currentTimeMillis()
        val mode = prefs.adhkarMode(group)
        val minute = prefs.adhkarMinute(group)
        if (mode == MODE_TIME) {
            val today = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, minute / 60)
                set(Calendar.MINUTE, minute % 60)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (today.timeInMillis > now) return today.timeInMillis
            today.add(Calendar.DAY_OF_YEAR, 1)
            return today.timeInMillis
        }
        // Before or after a prayer: the next moment of the one he picked, moved by the offset.
        val offset = prefs.adhkarOffset(group).toLong() * 60_000L
        val sign = if (mode == MODE_AFTER) 1L else -1L
        val target = prefs.adhkarTarget(group)
        for (day in 0..1) {
            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, day) }
            val times = runCatching { Schedule.timesForDay(context, prefs, cal) }.getOrNull() ?: continue
            val moments = when (target) {
                // Every prayer, as before.
                "all" -> Prayer.entries.mapNotNull { times[it] }.sorted()
                // Sunrise is its own moment; duha is a little after it.
                "sunrise" -> listOfNotNull(times[Prayer.SUNRISE])
                "duha" -> listOfNotNull(times[Prayer.SUNRISE]?.plus(20))
                // The Islamic midnight and the last third of the night, between Maghrib and Fajr.
                "MIDNIGHT", "midnight" -> {
                    val maghrib = times[Prayer.MAGHRIB]
                    val fajr = nextFajr(context, prefs, cal)
                    if (maghrib != null && fajr != null) listOf(maghrib + (fajr + 1440 - maghrib) / 2)
                    else emptyList()
                }
                "LASTTHIRD", "lastthird" -> {
                    val maghrib = times[Prayer.MAGHRIB]
                    val fajr = nextFajr(context, prefs, cal)
                    if (maghrib != null && fajr != null) listOf(maghrib + (fajr + 1440 - maghrib) * 2 / 3)
                    else emptyList()
                }
                else -> listOfNotNull(
                    Prayer.entries.firstOrNull { it.name.equals(target, true) }?.let { times[it] }
                )
            }
            for (minutes in moments) {
                val base = Calendar.getInstance().apply {
                    timeInMillis = cal.timeInMillis
                    set(Calendar.HOUR_OF_DAY, minutes / 60)
                    set(Calendar.MINUTE, minutes % 60)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                val at = base + sign * offset
                if (at > now) return at
            }
        }
        return null
    }

    /** True when that day is one of the fasts he asked to be reminded of. */
    private fun isFastDay(prefs: Prefs, key: String, cal: Calendar): Boolean {
        val hijri = Dates.hijriParts(cal.timeInMillis + prefs.hijriOffset * 86_400_000L)
        val month = hijri.second
        val day = hijri.third
        return when (key) {
            "mon_thu" -> cal.get(Calendar.DAY_OF_WEEK) == Calendar.MONDAY ||
                cal.get(Calendar.DAY_OF_WEEK) == Calendar.THURSDAY
            "white_days" -> day in 13..15
            "dhul_hijjah" -> month == 11 && day in 1..9
            "arafah" -> month == 11 && day == 9
            "ramadan" -> month == 8
            else -> false
        }
    }

    /**
     * When the next reminder for one fast falls due.
     *
     * Both modes hang off a real prayer time now, not a clock hour: «ليلة الصيام» rings the evening
     * before, that many minutes after Isha, and «قبل الفجر بـ» rings that many minutes before the
     * fast day's own Fajr. The minutes come from his setting; the default is sixty.
     */
    fun nextFast(context: Context, prefs: Prefs, key: String): Long? {
        val now = System.currentTimeMillis()
        val mode = prefs.fastingMode(key)
        if (mode == FAST_OFF) return null
        val offset = prefs.fastingMinute(key)
        for (dayOffset in 0..400) {
            val day = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, dayOffset) }
            if (!isFastDay(prefs, key, day)) continue
            val target = if (mode == FAST_TIME) {
                instantOf(day, prefs.fastingMinute(key))
            } else if (mode == FAST_AFTER || mode == FAST_BEFORE) {
                val prayer = Prayer.entries.firstOrNull { it.name.equals(prefs.fastingTarget(key), true) }
                    ?: Prayer.ISHA
                val minute = Schedule.timesForDay(context, prefs, day)?.get(prayer) ?: continue
                val offset2 = prefs.fastingOffset(key)
                instantOf(day, if (mode == FAST_AFTER) minute + offset2 else minute - offset2)
            } else if (mode == FAST_NIGHT) {
                val eve = Calendar.getInstance().apply {
                    timeInMillis = day.timeInMillis
                    add(Calendar.DAY_OF_YEAR, -1)
                }
                val isha = Schedule.timesForDay(context, prefs, eve)?.get(Prayer.ISHA) ?: continue
                instantOf(eve, isha + offset)
            } else {
                val fajr = Schedule.timesForDay(context, prefs, day)?.get(Prayer.FAJR) ?: continue
                instantOf(day, fajr - offset)
            }
            if (target > now) return target
        }
        return null
    }

    /** A minute of a day as an instant, rolling into the neighbouring day when it runs past either end. */
    private fun instantOf(day: Calendar, minute: Int): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = day.timeInMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MINUTE, minute)
        }
        return cal.timeInMillis
    }

    /** The notification one alert posts, with the sound its settings give it. */
    fun notify(context: Context, kind: String, key: String) {
        val prefs = Prefs(context)
        val (title, text, sound) = when (kind) {
            KIND_ADHKAR -> Triple(adhkarTitle(context, key), context.getString(R.string.adhkar_alert_text), prefs.soundAdhkar)
            else -> Triple(fastTitle(context, key), context.getString(R.string.fasting_alert_text), prefs.soundFasting)
        }
        // The sound is played by the app itself, on its own player, with a silent notification.
        // A sound the notification channel plays is the system's: no volume key of ours can mute or
        // stop it, and the phone shows its own volume panel because the app is not the thing making
        // the noise. Playing it here is what makes these two alerts answer the keys at all.
        val channel = Notifications.channelFor(context, "extra", sound)
        com.abobakerahmed.rafiq.audio.AlertService.start(
            context, sound, 9000 + (kind + key).hashCode() % 500,
            Notifications.line(context, title, text), channel
        )
    }

    fun adhkarTitle(context: Context, key: String): String = context.getString(
        when (key) {
            "morning" -> R.string.adhkar_morning_alert
            "evening" -> R.string.adhkar_evening_alert
            "wake" -> R.string.adhkar_wake_alert
            else -> R.string.adhkar_sleep_alert
        }
    )

    fun fastTitle(context: Context, key: String): String = context.getString(
        when (key) {
            "mon_thu" -> R.string.fast_mon_thu
            "white_days" -> R.string.fast_white_days
            "dhul_hijjah" -> R.string.fast_dhul_hijjah
            "arafah" -> R.string.fast_arafah
            else -> R.string.fast_ramadan
        }
    )
}

/** Fires one adhkar or fasting alert, then arms the next one of its kind. */
class ExtraAlertReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val kind = intent.getStringExtra("kind") ?: return
        val key = intent.getStringExtra("key") ?: return
        val prefs = Prefs(context)
        if (!prefs.notificationsEnabled) return
        if (kind == ExtraAlerts.KIND_ADHKAR && !prefs.adhkarAlertsOn) return
        if (kind == ExtraAlerts.KIND_FAST && !prefs.fastingAlertsOn) return
        runCatching { ExtraAlerts.notify(context, kind, key) }
        ExtraAlerts.arm(context)
    }
}
