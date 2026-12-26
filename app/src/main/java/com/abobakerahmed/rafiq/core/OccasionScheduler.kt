package com.abobakerahmed.rafiq.core

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.abobakerahmed.rafiq.ui.alarm.AlarmActivity
import java.util.Calendar

/**
 * His own occasions ring at their time on the same alarm stack the reminders use, with the tone the
 * occasion stores, and they repeat the way he set them.
 */
object OccasionScheduler {

    const val EXTRA_ID = "occasion_id"
    /** The moment this alarm was set for, so the screen it opens shows that day's own time. */
    const val EXTRA_AT = "occasion_at"
    private const val BASE_REQUEST = 9000

    /** One alarm slot per occasion: the second is the second prayer of a «كل الصلوات» occasion. */
    private const val SLOTS = 6

    /** How far ahead the search for the next day of a span looks: a year and a day. */
    private const val LOOKAHEAD_DAYS = 400

    private fun intent(context: Context, id: String, slot: Int = 0, at: Long = 0L): PendingIntent {
        val i = Intent(context, OccasionReceiver::class.java).apply {
            action = OccasionReceiver.ACTION
            putExtra(EXTRA_ID, id)
            putExtra(EXTRA_AT, at)
        }
        return PendingIntent.getBroadcast(
            context, BASE_REQUEST + (id.hashCode() and 0x1FF) + slot * 0x200, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** The moment the occasion starts on the day that holds [day]: its prayer when it follows one. */
    fun momentOn(context: Context, occasion: UserOccasion, day: Long): Long? {
        val cal = Calendar.getInstance().apply { timeInMillis = day }
        UserOccasion.startOf(context, occasion, cal)?.let { return it }
        val from = Calendar.getInstance().apply { timeInMillis = occasion.from }
        return UserOccasion.midnight(cal) +
            (from.get(Calendar.HOUR_OF_DAY) * 60 + from.get(Calendar.MINUTE)) * 60_000L
    }

    /**
     * The next moment this occasion falls on, from now: the next day of its span that has not
     * passed yet. A span of thirty days gives thirty moments, one day at a time, so the alarm that
     * holds it stays one — each fire arms the next day, never the whole range at once.
     */
    fun nextAt(context: Context, occasion: UserOccasion, now: Long): Long? {
        val today = UserOccasion.midnight(Calendar.getInstance().apply { timeInMillis = now })
        for (offset in 0 until LOOKAHEAD_DAYS) {
            val day = Calendar.getInstance().apply {
                timeInMillis = today
                add(Calendar.DAY_OF_YEAR, offset)
            }.timeInMillis
            if (!UserOccasion.fallsOn(occasion, day)) continue
            val at = momentOn(context, occasion, day) ?: continue
            if (at > now) return at
        }
        return null
    }

    fun arm(context: Context): Int {
        val prefs = Prefs(context)
        val am = context.getSystemService(AlarmManager::class.java) ?: return 0
        val now = System.currentTimeMillis()
        var count = 0
        for (occasion in UserOccasion.all(context)) {
            // A slot per alarm: «كل الصلوات» takes one per prayer, so each keeps its own alarm.
            for (slot in 0 until SLOTS) runCatching { am.cancel(intent(context, occasion.id, slot)) }
            for ((slot, at) in upcoming(context, occasion, now).withIndex()) {
                if (slot >= SLOTS) break
                runCatching {
                    val pi = intent(context, occasion.id, slot, at)
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                    } else {
                        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                    }
                    count++
                }
            }
        }
        return count
    }

    /**
     * Every alarm this occasion still owes, never more than its slots: one for a single occasion,
     * or the coming prayers of «كل الصلوات», taken from the days of its span that are still ahead.
     */
    fun upcoming(context: Context, occasion: UserOccasion, now: Long): List<Long> {
        val key = occasion.prayer
        if (key == null || !key.equals(Reminders.ALL, true)) {
            return listOfNotNull(nextAt(context, occasion, now))
        }
        val prefs = Prefs(context)
        val today = UserOccasion.midnight(Calendar.getInstance().apply { timeInMillis = now })
        val out = ArrayList<Long>()
        var offset = 0
        while (offset < LOOKAHEAD_DAYS && out.size < SLOTS) {
            val day = Calendar.getInstance().apply {
                timeInMillis = today
                add(Calendar.DAY_OF_YEAR, offset)
            }
            offset++
            if (!UserOccasion.fallsOn(occasion, day.timeInMillis)) continue
            val times = runCatching { Schedule.timesForDay(context, prefs, day) }.getOrNull() ?: continue
            val base = UserOccasion.midnight(day)
            val owed = Prayer.entries.filter { it.hasAdhan }
                .mapNotNull { times[it] }
                .map { base + (it + occasion.minutes) * 60_000L }
                .filter { it > now }
                .sorted()
            for (at in owed) {
                if (out.size >= SLOTS) break
                out.add(at)
            }
        }
        return out
    }
}

/** Fires one occasion: the same alarm screen the reminders use, with the occasion's own tone. */
class OccasionReceiver : android.content.BroadcastReceiver() {

    companion object {
        const val ACTION = "com.abobakerahmed.rafiq.OCCASION_ALARM"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(OccasionScheduler.EXTRA_ID) ?: return
        val prefs = Prefs(context)
        if (!prefs.notificationsEnabled) return
        val occasion = UserOccasion.all(context).firstOrNull { it.id == id } ?: return
        // The time this alarm was set for, not the occasion's first day: in a range the fifth day
        // rings at its own minute, and the screen says so.
        val at = intent.getLongExtra(OccasionScheduler.EXTRA_AT, 0L)
        val minutes = Calendar.getInstance().apply {
            timeInMillis = if (at > 0L) at else occasion.from
        }.let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }
        if (!occasion.soundOn) {
            // «تفعيل صوت التنبيه» is off: the occasion still shows itself, it just does not ring.
            val channel = Notifications.channelFor(context, "general", prefs.soundGeneral)
            Notifications.simpleNotification(
                context, channel, 7000 + (id.hashCode() and 0xFFF),
                Notifications.line(
                    context, occasion.title,
                    context.getString(com.abobakerahmed.rafiq.R.string.notif_now),
                    TimeFmt.clock(minutes)
                ),
                null
            )
            OccasionScheduler.arm(context)
            return
        }
        val alarm = AlarmActivity.intent(
            context, id.hashCode().toLong().let { if (it < 0) -it else it } + 100000L,
            occasion.title, TimeFmt.clock(minutes),
            occasion.tone.ifBlank { prefs.soundGeneral }, 10, Reminders.VOLUME_NOTHING
        )
        val fullScreen = PendingIntent.getActivity(
            context, 190 + (id.hashCode() and 0x3F), alarm,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching { fullScreen.send() }
        OccasionScheduler.arm(context)
    }
}
