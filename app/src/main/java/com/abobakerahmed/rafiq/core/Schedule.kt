package com.abobakerahmed.rafiq.core

import java.util.Calendar

enum class EventKind { PRE, ADHAN, IQAMA }

data class PrayerEvent(val prayer: Prayer, val kind: EventKind, val at: Long)

/**
 * Turns the astronomy into concrete wall-clock events: the adhan, the reminder before it
 * and the iqama after it, for the days ahead.
 */
object Schedule {

    fun calculator(prefs: Prefs) =
        PrayerTimesCalculator(prefs.method, prefs.madhab, prefs.highLat, prefs.elevation.toDouble())

    fun place(context: android.content.Context, prefs: Prefs): Place = Places.resolve(context, prefs)

    fun timesForDay(context: android.content.Context, prefs: Prefs, day: Calendar): Map<Prayer, Int>? {
        val place = place(context, prefs)
        if (!place.valid) return null
        val zone = place.timezone
        val local = Calendar.getInstance(zone).apply { timeInMillis = day.timeInMillis }
        val tz = zone.getOffset(local.timeInMillis) / 3_600_000.0
        return calculator(prefs).timesFor(
            local.get(Calendar.YEAR),
            local.get(Calendar.MONTH) + 1,
            local.get(Calendar.DAY_OF_MONTH),
            place.latitude,
            place.longitude,
            tz
        )
    }

    /** Adhan instants for one day, in local time. */
    fun adhanInstants(context: android.content.Context, prefs: Prefs, day: Calendar): Map<Prayer, Long> {
        val times = timesForDay(context, prefs, day) ?: return emptyMap()
        val zone = place(context, prefs).timezone
        val out = mutableMapOf<Prayer, Long>()
        for (p in Prayer.entries) {
            val minutes = (times[p] ?: continue) + prefs.prayerOffset(p)
            if (minutes < 0) continue
            val cal = Calendar.getInstance(zone).apply {
                timeInMillis = day.timeInMillis
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.MINUTE, minutes)
            }
            out[p] = cal.timeInMillis
        }
        return out
    }

    fun events(context: android.content.Context, prefs: Prefs, from: Long, days: Int = 7): List<PrayerEvent> {
        if (!place(context, prefs).valid) return emptyList()
        val base = Calendar.getInstance().apply {
            timeInMillis = from
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val out = mutableListOf<PrayerEvent>()
        for (d in -1..days) {
            val day = (base.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, d) }
            val instants = adhanInstants(context, prefs, day)
            for (p in Prayer.entries) {
                if (!p.hasAdhan || !prefs.prayerEnabled(p)) continue
                val at = instants[p] ?: continue
                if (at <= from) continue
                if (prefs.preAdhanEnabled) {
                    val pre = at - prefs.preAdhanMinutes * 60_000L
                    if (pre > from) out += PrayerEvent(p, EventKind.PRE, pre)
                }
                out += PrayerEvent(p, EventKind.ADHAN, at)
                if (prefs.iqamaEnabled) {
                    out += PrayerEvent(p, EventKind.IQAMA, at + prefs.iqamaMinutes * 60_000L)
                }
            }
        }
        return out.sortedBy { it.at }
    }

    fun nextPrayer(context: android.content.Context, prefs: Prefs, now: Long): Pair<Prayer, Long>? {
        if (!place(context, prefs).valid) return null
        for (e in events(context, prefs, now, days = 2)) {
            if (e.kind == EventKind.ADHAN) return e.prayer to e.at
        }
        return null
    }

    /** The adhan that closed the current interval, for the progress bar. */
    fun previousPrayer(context: android.content.Context, prefs: Prefs, now: Long): Pair<Prayer, Long>? {
        if (!place(context, prefs).valid) return null
        val zone = place(context, prefs).timezone
        val today = Calendar.getInstance(zone).apply { timeInMillis = now }
        val yesterday = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        // Two days kept apart, not merged: after midnight today's map would overwrite yesterday's
        // evening prayer and the whole night would look like it had no prayer behind it.
        val all = adhanInstants(context, prefs, yesterday).entries.toList() +
            adhanInstants(context, prefs, today).entries.toList()
        return all.filter { it.value <= now && it.key.hasAdhan }
            .maxByOrNull { it.value }
            ?.let { it.key to it.value }
    }
}
