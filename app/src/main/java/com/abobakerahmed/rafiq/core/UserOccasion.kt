package com.abobakerahmed.rafiq.core

import android.content.Context
import org.json.JSONObject
import java.util.Calendar

/**
 * An occasion he adds himself: a name, a span of time, how it repeats, its tone and the colour it
 * carries on the calendar. Kept beside the app's own occasions, never mixed with them.
 */
data class UserOccasion(
    val id: String,
    val title: String,
    val allDay: Boolean,
    val from: Long,
    val to: Long,
    val repeat: Int,
    val tone: String,
    val colour: String,
    /** Whether the alert rings with its tone, or only shows its notification. */
    val soundOn: Boolean = true,
    /**
     * The prayer this occasion follows, by name, when it follows one — «dhuhr» for the seeded
     * Friday prayer, which is Dhuhr less [minutes]. Empty for an occasion he adds himself, and the
     * editor never sets it, so editing a seeded occasion takes it off the prayer and it keeps the
     * time he typed.
     */
    val prayer: String? = null,
    /** Minutes from that prayer: negative before it, positive after. */
    val minutes: Int = 0
) {
    companion object {
        const val ONCE = 0
        const val WEEKLY = 1
        const val MONTHLY = 2
        const val YEARLY = 3

        /** Every day, from «من» to «إلى»: the same span, restarted each day. */
        const val DAILY = 4

        private const val FILE = "user_occasions"
        private const val KEY = "items"

        private fun sp(context: Context) =
            context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

        fun all(context: Context): List<UserOccasion> =
            (sp(context).getStringSet(KEY, emptySet()) ?: emptySet()).mapNotNull { line ->
                runCatching {
                    val o = JSONObject(line)
                    UserOccasion(
                        o.getString("id"), o.getString("title"), o.optBoolean("allDay", false),
                        o.optLong("from"), o.optLong("to"), o.optInt("repeat", ONCE),
                        o.optString("tone"), o.optString("colour", Accent.GOLD.name),
                        o.optBoolean("soundOn", true),
                        o.optString("prayer", "").ifBlank { null }, o.optInt("minutes", 0)
                    )
                }.getOrNull()
            // One line per occasion, even if the store ever holds two for the same id: the list is
            // what the calendar draws, and a repeated id would draw the same occasion twice.
            }.distinctBy { it.id }.sortedBy { it.from }

        /**
         * Whether this occasion falls anywhere inside the month shown: a one-off inside its days, a
         * daily or weekly or monthly recurrence that has already started, or a yearly one whose
         * own month is this one. The month filter is about the month the date card shows, so the
         * answer is about the whole month and not about one day in it.
         */
        fun fallsInMonth(occasion: UserOccasion, month: java.util.Calendar): Boolean {
            val start = (month.clone() as java.util.Calendar).apply {
                set(java.util.Calendar.DAY_OF_MONTH, 1)
                set(java.util.Calendar.HOUR_OF_DAY, 0)
                set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }
            val from = start.timeInMillis
            val to = (start.clone() as java.util.Calendar).apply {
                add(java.util.Calendar.MONTH, 1)
            }.timeInMillis
            if (occasion.from >= to) return false
            return when (occasion.repeat) {
                // A one-off is inside the month only when its own day is.
                ONCE -> occasion.from >= from
                // A daily span, a weekly rhythm and a monthly rhythm all land in every month after
                // the one they start in.
                DAILY -> occasion.to >= from
                WEEKLY, MONTHLY -> true
                // A yearly one comes back in its own month.
                YEARLY -> (java.util.Calendar.getInstance().apply {
                    timeInMillis = occasion.from
                }.get(java.util.Calendar.MONTH)) == start.get(java.util.Calendar.MONTH)
                else -> occasion.from >= from
            }
        }

        fun save(context: Context, occasion: UserOccasion) {
            val kept = all(context).filterNot { it.id == occasion.id }
            val line = JSONObject().apply {
                put("id", occasion.id)
                put("title", occasion.title)
                put("allDay", occasion.allDay)
                put("from", occasion.from)
                put("to", occasion.to)
                put("repeat", occasion.repeat)
                put("tone", occasion.tone)
                put("colour", occasion.colour)
                put("soundOn", occasion.soundOn)
                occasion.prayer?.let { put("prayer", it) }
                put("minutes", occasion.minutes)
            }.toString()
            sp(context).edit().putStringSet(KEY, (kept + occasion).map { it.toLine() }.toSet() + line).apply()
        }

        fun delete(context: Context, id: String) {
            val kept = all(context).filterNot { it.id == id }
            sp(context).edit().putStringSet(KEY, kept.map { it.toLine() }.toSet()).apply()
        }

        private fun UserOccasion.toLine(): String = JSONObject().apply {
            put("id", id); put("title", title); put("allDay", allDay)
            put("from", from); put("to", to); put("repeat", repeat)
            put("tone", tone); put("colour", colour); put("soundOn", soundOn)
            prayer?.let { put("prayer", it) }
            put("minutes", minutes)
        }.toString()


        /** Midnight of the day [day] belongs to, in the phone's own time. */
        fun midnight(day: Calendar): Long = Calendar.getInstance().apply {
            timeInMillis = day.timeInMillis
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        /**
         * The moment a prayer-tied occasion starts on [day], or null when it follows no prayer (the
         * stored time is then the answer).
         */
        fun startOf(context: Context, occasion: UserOccasion, day: Calendar): Long? {
            val key = occasion.prayer ?: return null
            // «كل الصلوات» has no single prayer: the earliest of the day is what the row shows and
            // what the occasion is stored at. The scheduler arms every prayer on top of this.
            if (key.equals(Reminders.ALL, true)) {
                val prefs = Prefs(context)
                val times = runCatching { Schedule.timesForDay(context, prefs, day) }.getOrNull() ?: return null
                val first = Prayer.entries.filter { it.hasAdhan }.mapNotNull { times[it] }.minOrNull() ?: return null
                return midnight(day) + (first + occasion.minutes) * 60_000L
            }
            val prayer = Prayer.entries.firstOrNull { it.name.equals(key, true) } ?: return null
            val prefs = Prefs(context)
            val minute = runCatching { Schedule.timesForDay(context, prefs, day)?.get(prayer) }.getOrNull()
                ?: return null
            return midnight(day) + (minute + occasion.minutes) * 60_000L
        }

        /**
         * The Friday prayer, seeded once as an ordinary weekly occasion: Dhuhr less an hour, taken
         * from the week's own prayer times rather than a clock hour, so it never drifts. It is his
         * to edit or delete like any occasion he adds, and once edited it stops following the prayer.
         */
        fun seedFriday(context: Context) {
            val flag = context.applicationContext.getSharedPreferences("rafiq_seeded", Context.MODE_PRIVATE)
            if (flag.getBoolean("friday_occasion", false)) return
            val day = Calendar.getInstance().apply {
                while (get(Calendar.DAY_OF_WEEK) != Calendar.FRIDAY) add(Calendar.DAY_OF_YEAR, 1)
            }
            val prefs = Prefs(context)
            val dhuhr = runCatching { Schedule.timesForDay(context, prefs, day)?.get(Prayer.DHUHR) }.getOrNull()
            val from = midnight(day) + ((dhuhr ?: 720) - 60) * 60_000L
            save(context, UserOccasion(
                id = "friday-prayer",
                title = context.getString(com.abobakerahmed.rafiq.R.string.occasion_friday),
                allDay = false,
                from = from,
                to = from + 60 * 60_000L,
                repeat = WEEKLY,
                tone = "",
                colour = Accent.GOLD.name,
                soundOn = true,
                prayer = "dhuhr",
                minutes = -60
            ))
            flag.edit().putBoolean("friday_occasion", true).apply()
        }

        /** Keeps a prayer-tied occasion on the coming week's own prayer time, span unchanged. */
        fun refreshPrayerTied(context: Context) {
            for (occasion in all(context)) {
                if (occasion.prayer == null) continue
                val day = Calendar.getInstance().apply {
                    if (occasion.repeat == WEEKLY) {
                        val wanted = Calendar.getInstance().apply { timeInMillis = occasion.from }
                            .get(Calendar.DAY_OF_WEEK)
                        var guard = 0
                        while (get(Calendar.DAY_OF_WEEK) != wanted && guard < 8) {
                            add(Calendar.DAY_OF_YEAR, 1); guard++
                        }
                    }
                }
                val span = (occasion.to - occasion.from).coerceAtLeast(0)
                val from = startOf(context, occasion, day) ?: continue
                if (from != occasion.from) save(context, occasion.copy(from = from, to = from + span))
            }
        }

        /**
         * How many days the occasion covers, «من» and «إلى» both included, for any span he types.
         * Walked a day at a time rather than divided by 86,400,000, because an hour gained or lost
         * to the clock change is not a day and must not shorten a range.
         */
        fun spanDays(occasion: UserOccasion): Int {
            val to = midnight(Calendar.getInstance().apply { timeInMillis = occasion.to })
            val walk = Calendar.getInstance().apply {
                timeInMillis = midnight(Calendar.getInstance().apply { timeInMillis = occasion.from })
            }
            var days = 1
            while (walk.timeInMillis < to && days < 3660) {
                walk.add(Calendar.DAY_OF_YEAR, 1)
                days++
            }
            return days
        }

        /**
         * The day the occasion last began on, on or before [day], or null when it never has: the
         * week, month or year it repeats by, and the first day of its span.
         */
        private fun startOnOrBefore(occasion: UserOccasion, day: Long): Long? {
            val first = midnight(Calendar.getInstance().apply { timeInMillis = occasion.from })
            if (day < first) return null
            val walk = Calendar.getInstance().apply { timeInMillis = day }
            when (occasion.repeat) {
                // Every day is its own beginning.
                DAILY -> walk.timeInMillis = day
                WEEKLY -> {
                    val wanted = Calendar.getInstance().apply { timeInMillis = first }
                        .get(Calendar.DAY_OF_WEEK)
                    var guard = 0
                    while (walk.get(Calendar.DAY_OF_WEEK) != wanted && guard < 7) {
                        walk.add(Calendar.DAY_OF_YEAR, -1); guard++
                    }
                }
                MONTHLY -> {
                    val wanted = Calendar.getInstance().apply { timeInMillis = first }
                        .get(Calendar.DAY_OF_MONTH)
                    var guard = 0
                    while (walk.get(Calendar.DAY_OF_MONTH) != wanted && guard < 62) {
                        walk.add(Calendar.DAY_OF_MONTH, -1); guard++
                    }
                }
                YEARLY -> {
                    val f = Calendar.getInstance().apply { timeInMillis = first }
                    val wantedDay = f.get(Calendar.DAY_OF_MONTH)
                    val wantedMonth = f.get(Calendar.MONTH)
                    var guard = 0
                    while ((walk.get(Calendar.DAY_OF_MONTH) != wantedDay ||
                            walk.get(Calendar.MONTH) != wantedMonth) && guard < 1500
                    ) {
                        walk.add(Calendar.DAY_OF_YEAR, -1); guard++
                    }
                }
                else -> walk.timeInMillis = first
            }
            val anchor = midnight(walk)
            return if (anchor < first) null else anchor
        }

        /**
         * Whether this occasion falls on the day that holds [millis]. An occasion covers every day
         * of its span, whatever it repeats by: a week's occasion from Saturday to Monday is on all
         * three days of every week, and a one-time one is on every day from «من» to «إلى».
         */
        fun fallsOn(occasion: UserOccasion, millis: Long): Boolean {
            val day = midnight(Calendar.getInstance().apply { timeInMillis = millis })
            val anchor = startOnOrBefore(occasion, day) ?: return false
            // Each option keeps to its own day. A weekly occasion is its chosen weekday once a
            // week, a monthly one its day of the month, a yearly one its day of the year: the
            // span he types only stretches an every-day occasion, which is the only one that has
            // a range to stretch. It used to stretch all of them, which is what made a weekly
            // occasion come back on every day of the week.
            if (occasion.repeat != DAILY) return day == anchor
            val last = midnight(Calendar.getInstance().apply {
                timeInMillis = anchor
                add(Calendar.DAY_OF_YEAR, spanDays(occasion) - 1)
            })
            return day in anchor..last
        }

        private fun sameDay(a: Long, b: Long): Boolean {
            val ca = Calendar.getInstance().apply { timeInMillis = a }
            val cb = Calendar.getInstance().apply { timeInMillis = b }
            return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) &&
                ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
        }
    }
}
