package com.abobakerahmed.rafiq.core

import android.content.Context
import com.abobakerahmed.rafiq.R
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/**
 * The user's own reminders. A reminder is either a clock time, or an offset from one prayer, so
 * "an hour before Fajr" follows the prayer through the year instead of drifting.
 */
data class Reminder(
    val id: Long,
    val hour: Int,
    val minute: Int,
    val label: String,
    val days: Int = 0,          // bit 0 = Monday ... bit 6 = Sunday; 0 means a single occurrence
    val at: Long = 0L,          // the instant for a single clock reminder
    val enabled: Boolean = true,
    val kind: Int = Reminders.KIND_TIME,
    val prayer: String = "",    // Prayer name when the reminder hangs off a prayer
    val offset: Int = 0,        // minutes before or after that prayer
    val tone: String = "",      // sound id; empty means the general alert tone
    val suhoor: Boolean = false,
    val snooze: Int = 10,       // minutes the snooze button adds on the alarm screen
    val volume: Int = 0         // what a volume key does while the alarm is ringing
) {
    val isRepeating: Boolean get() = days != 0
    val isPrayerRelative: Boolean get() = kind != Reminders.KIND_TIME && prayer.isNotEmpty()
    val prayerValue: Prayer? get() = Prayer.entries.firstOrNull { it.name == prayer }
}

object Reminders {

    const val KIND_TIME = 0
    const val KIND_BEFORE = 1
    const val KIND_AFTER = 2

    // What the volume keys do while an alarm is ringing.
    const val VOLUME_NOTHING = 0
    const val VOLUME_MUTE = 1
    const val VOLUME_SNOOZE = 2
    const val VOLUME_STOP = 3
    /** The press is left alone: the phone's own volume changes and the alert does nothing. */
    const val VOLUME_IGNORE = 4
    /** The keys change the alarm's own volume, which is what they do on any other alarm. */
    const val VOLUME_LEVEL = 5

    const val SUHOOR_ID = 1L
    const val LAST_THIRD = "LASTTHIRD"
    /** Duha and the Islamic midnight are times of the day, not prayers, but they alert like one. */
    const val DUHA = "DUHA"
    const val MIDNIGHT = "MIDNIGHT"
    /** «كل الصلوات»: one reminder that comes back at every prayer, not five separate ones. */
    const val ALL = "all"
    private const val KEY = "reminders_json"
    private const val SEEDED = "suhoor_seeded"
    private const val DUHA_DROPPED = "duha_default_dropped"

    fun all(prefs: Prefs): List<Reminder> {
        val raw = prefs.sp.getString(KEY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Reminder(
                    id = o.getLong("id"),
                    hour = o.optInt("h", 0),
                    minute = o.optInt("m", 0),
                    label = o.optString("label"),
                    days = o.optInt("days", 0),
                    at = o.optLong("at", 0L),
                    enabled = o.optBoolean("on", true),
                    kind = o.optInt("kind", KIND_TIME),
                    prayer = o.optString("prayer"),
                    offset = o.optInt("offset", 0),
                    tone = o.optString("tone"),
                    suhoor = o.optBoolean("suhoor", false),
                    snooze = o.optInt("snooze", 10),
                    volume = o.optInt("volume", 0)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun save(prefs: Prefs, list: List<Reminder>) {
        val arr = JSONArray()
        for (r in list) {
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("h", r.hour)
                    put("m", r.minute)
                    put("label", r.label)
                    put("days", r.days)
                    put("at", r.at)
                    put("on", r.enabled)
                    put("kind", r.kind)
                    put("prayer", r.prayer)
                    put("offset", r.offset)
                    put("tone", r.tone)
                    put("suhoor", r.suhoor)
                    put("snooze", r.snooze)
                    put("volume", r.volume)
                }
            )
        }
        prefs.sp.edit().putString(KEY, arr.toString()).apply()
    }

    fun upsert(prefs: Prefs, reminder: Reminder) {
        val list = all(prefs).toMutableList()
        val index = list.indexOfFirst { it.id == reminder.id }
        if (index >= 0) list[index] = reminder else list.add(reminder)
        save(prefs, list.sortedBy { it.hour * 60 + it.minute })
    }

    fun remove(prefs: Prefs, id: Long) {
        save(prefs, all(prefs).filterNot { it.id == id })
    }

    fun newId(): Long = System.currentTimeMillis()

    /** The next instant this reminder fires, following the prayer times when it hangs off one. */
    fun nextAt(context: Context, prefs: Prefs, reminder: Reminder, now: Long): Long? {
        if (!reminder.enabled) return null
        if (!reminder.isPrayerRelative) return nextAt(reminder, now)
        val lastThird = reminder.prayer == LAST_THIRD
        val duha = reminder.prayer == DUHA
        val midnight = reminder.prayer == MIDNIGHT
        val everyPrayer = reminder.prayer.equals(ALL, true)
        val derived = lastThird || duha || midnight || everyPrayer
        val prayer = if (derived) null else reminder.prayerValue
        if (!derived && prayer == null) return null
        val delta = reminder.offset.coerceAtLeast(0) * 60_000L
        // Start from yesterday: just after midnight the night that is still running began
        // yesterday, so the last third still ahead belongs to yesterday's Maghrib.
        for (i in -1..8) {
            val day = Calendar.getInstance().apply {
                timeInMillis = now
                set(Calendar.HOUR_OF_DAY, 12)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.DAY_OF_YEAR, i)
            }
            if (reminder.days != 0) {
                val bit = (day.get(Calendar.DAY_OF_WEEK) + 5) % 7
                if (reminder.days and (1 shl bit) == 0) continue
            }
            val today = Schedule.adhanInstants(context, prefs, day)
            val instant = if (everyPrayer) {
                // The earliest prayer still ahead: the alarm re-arms from the moment it fires, so
                // the same reminder then lands on the next prayer, and so on through the day.
                Prayer.entries.filter { it.hasAdhan }.mapNotNull { today[it] }.minOrNull() ?: continue
            } else if (duha) {
                // Duha starts a quarter of an hour after sunrise, the same default the row shows.
                val sunrise = today[Prayer.SUNRISE] ?: continue
                sunrise + 15 * 60_000L
            } else if (midnight) {
                // The Islamic midnight: halfway between Maghrib and the next Fajr.
                val maghrib = today[Prayer.MAGHRIB] ?: continue
                val tomorrow = (day.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
                val fajr = Schedule.adhanInstants(context, prefs, tomorrow)[Prayer.FAJR] ?: continue
                maghrib + (fajr - maghrib) / 2
            } else if (lastThird) {
                // The last third of the night between Maghrib and the next Fajr.
                val maghrib = today[Prayer.MAGHRIB] ?: continue
                val tomorrow = (day.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
                val fajr = Schedule.adhanInstants(context, prefs, tomorrow)[Prayer.FAJR] ?: continue
                maghrib + (fajr - maghrib) * 2 / 3
            } else {
                today[prayer!!] ?: continue
            }
            val at = if (reminder.kind == KIND_BEFORE) instant - delta else instant + delta
            if (at > now) return at
        }
        return null
    }

    /** The next instant for a clock reminder, or null when it has no future occurrence. */
    fun nextAt(reminder: Reminder, now: Long): Long? {
        if (!reminder.enabled) return null
        if (!reminder.isRepeating) return reminder.at.takeIf { it > now }
        var best: Long? = null
        for (i in 0..7) {
            val day = Calendar.getInstance().apply {
                timeInMillis = now
                add(Calendar.DAY_OF_YEAR, i)
                set(Calendar.HOUR_OF_DAY, reminder.hour)
                set(Calendar.MINUTE, reminder.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (day.timeInMillis <= now) continue
            val weekdayBit = (day.get(Calendar.DAY_OF_WEEK) + 5) % 7
            if (reminder.days and (1 shl weekdayBit) == 0) continue
            if (best == null || day.timeInMillis < best) best = day.timeInMillis
        }
        return best
    }

    /** "قبل الفجر بـ ٦٠ دقيقة" for a prayer-relative reminder, or the plain clock time. */
    fun patternSummary(context: Context, reminder: Reminder): String {
        if (reminder.prayer.equals(ALL, true)) {
            val minutes = context.getString(R.string.reminder_minutes, TimeFmt.digits(reminder.offset))
            return context.getString(
                if (reminder.kind == KIND_BEFORE) R.string.reminder_before_fmt else R.string.reminder_after_fmt,
                context.getString(R.string.alert_target_all),
                minutes
            )
        }
        if (reminder.prayer == DUHA || reminder.prayer == MIDNIGHT) {
            val minutes = context.getString(R.string.reminder_minutes, TimeFmt.digits(reminder.offset))
            val name = context.getString(if (reminder.prayer == DUHA) R.string.duha else R.string.midnight)
            return context.getString(
                if (reminder.kind == KIND_BEFORE) R.string.reminder_before_fmt else R.string.reminder_after_fmt,
                name,
                minutes
            )
        }
        if (reminder.prayer == LAST_THIRD) {
            val minutes = context.getString(R.string.reminder_minutes, TimeFmt.digits(reminder.offset))
            return context.getString(
                if (reminder.kind == KIND_BEFORE) R.string.reminder_before_fmt else R.string.reminder_after_fmt,
                context.getString(R.string.last_third),
                minutes
            )
        }
        val prayer = reminder.prayerValue
        if (prayer != null) {
            val minutes = context.getString(R.string.reminder_minutes, TimeFmt.digits(reminder.offset))
            return context.getString(
                if (reminder.kind == KIND_BEFORE) R.string.reminder_before_fmt else R.string.reminder_after_fmt,
                context.getString(prayer.label),
                minutes
            )
        }
        return TimeFmt.clock(reminder.hour * 60 + reminder.minute)
    }

    /** "٣:٣٠ م، يوميًا" style summary of when a reminder repeats. */
    fun repeatSummary(context: Context, reminder: Reminder): String {
        if (!reminder.isRepeating) return context.getString(R.string.repeat_once)
        val all = (0..6).all { reminder.days and (1 shl it) != 0 }
        if (all) return context.getString(R.string.repeat_daily)
        // Saturday first, the order every week in the app is written in.
        val names = listOf(5, 6, 0, 1, 2, 3, 4).filter { reminder.days and (1 shl it) != 0 }
            .map { Dates.weekdayShort(it) }
        return names.joinToString(Dates.separator())
    }

    /**
     * Drops the duha reminder that arrives with no offset: he does not want it in the list at all.
     * Runs once, so a duha reminder he sets later stays.
     */
    fun dropDuhaDefault(prefs: Prefs) {
        if (prefs.sp.getBoolean(DUHA_DROPPED, false)) return
        prefs.sp.edit().putBoolean(DUHA_DROPPED, true).apply()
        val kept = all(prefs).filterNot { it.prayer == DUHA && it.offset == 0 }
        save(prefs, kept)
    }

    /** Seeds the suhoor reminder once: an hour before Fajr, off until the user turns it on. */
    fun seedSuhoor(context: Context, prefs: Prefs) {
        if (prefs.sp.getBoolean(SEEDED, false)) return
        prefs.sp.edit().putBoolean(SEEDED, true).apply()
        if (all(prefs).any { it.suhoor }) return
        upsert(
            prefs,
            Reminder(
                id = SUHOOR_ID,
                hour = 0,
                minute = 0,
                label = context.getString(R.string.suhoor_label),
                days = 0x7F,
                enabled = false,
                kind = KIND_BEFORE,
                prayer = Prayer.FAJR.name,
                offset = 60,
                tone = SoundStore.BUNDLED_SUHOOR,
                suhoor = true
            )
        )
    }
}
