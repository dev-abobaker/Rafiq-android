package com.abobakerahmed.rafiq.core

import android.content.Context
import com.abobakerahmed.rafiq.R
import java.util.Calendar

/**
 * One occasion. A Hijri occasion is fixed to a Hijri month and day, a national one to a
 * Gregorian date; [tint] picks the colour of its side border.
 */
data class Occasion(
    val key: String,
    val titleRes: Int,
    val hijriMonth: Int,
    val hijriDay: Int,
    val gregMonth: Int,
    val gregDay: Int,
    val tint: Int
)

/** An occasion on a particular day. */
data class OccasionDay(val occasion: Occasion, val millis: Long)

/**
 * The month's occasions, worked out on the phone from the app's own list: no network call and no
 * third-party dataset, so nothing here carries a licence of its own. The Hijri entries are the
 * well-known dates of the Islamic year and follow the same sighting adjustment as the rest of the
 * app; the national ones are Egypt's fixed public holidays.
 */
object Occasions {

    const val TINT_GOLD = 0
    const val TINT_EMERALD = 1
    const val TINT_BLUE = 2
    const val TINT_RED = 3
    const val TINT_SILVER = 4
    const val TINT_YELLOW = 5

    private const val NONE = -1

    private val all = listOf(
        Occasion("new_year", R.string.occasion_hijri_new_year, 0, 1, NONE, 0, TINT_SILVER),
        Occasion("ashura", R.string.occasion_ashura, 0, 10, NONE, 0, TINT_BLUE),
        Occasion("mawlid", R.string.occasion_mawlid, 2, 12, NONE, 0, TINT_EMERALD),
        Occasion("isra", R.string.occasion_isra, 6, 27, NONE, 0, TINT_BLUE),
        Occasion("mid_shaban", R.string.occasion_mid_shaban, 7, 15, NONE, 0, TINT_SILVER),
        Occasion("ramadan", R.string.occasion_ramadan, 8, 1, NONE, 0, TINT_EMERALD),
        Occasion("qadr", R.string.occasion_laylat_qadr, 8, 27, NONE, 0, TINT_YELLOW),
        Occasion("eid_fitr", R.string.occasion_eid_fitr, 9, 1, NONE, 0, TINT_GOLD),
        Occasion("arafah", R.string.occasion_arafah, 11, 9, NONE, 0, TINT_EMERALD),
        Occasion("eid_adha", R.string.occasion_eid_adha, 11, 10, NONE, 0, TINT_GOLD),
        Occasion("jan25", R.string.occasion_jan25, NONE, 0, 0, 25, TINT_RED),
        Occasion("jul23", R.string.occasion_jul23, NONE, 0, 6, 23, TINT_RED),
        Occasion("oct6", R.string.occasion_oct6, NONE, 0, 9, 6, TINT_RED)
    )

    /** The Hijri month the calendar card is showing for [millis], honouring the sighting offset. */
    fun hijriMonthOf(millis: Long, offsetDays: Int): Int =
        Dates.hijriParts(millis + offsetDays * 86_400_000L).second

    /**
     * The occasions that fall in the month the calendar page is showing: the Hijri month it
     * displays and the Gregorian month it displays, each on its real date.
     */
    fun month(now: Calendar, offsetDays: Int): List<OccasionDay> {
        val shift = offsetDays * 86_400_000L
        val hijriMonth = Dates.hijriParts(now.timeInMillis + shift).second
        val gregMonth = now.get(Calendar.MONTH)
        val found = ArrayList<OccasionDay>()
        val cursor = Calendar.getInstance().apply {
            timeInMillis = now.timeInMillis
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -40)
        }
        for (i in 0 until 81) {
            val parts = Dates.hijriParts(cursor.timeInMillis + shift)
            val gregDay = cursor.get(Calendar.DAY_OF_MONTH)
            for (occasion in all) {
                val hit = if (occasion.hijriMonth != NONE) {
                    parts.second == occasion.hijriMonth && parts.third == occasion.hijriDay &&
                        parts.second == hijriMonth
                } else {
                    // The cursor's own month, not the shown month: comparing the shown month here
                    // matched every 25th in the eighty-one day window, so a national occasion on
                    // 25 January came out three times, on 25 November, 25 December and 25 January.
                    cursor.get(Calendar.MONTH) == occasion.gregMonth &&
                        gregMonth == occasion.gregMonth && gregDay == occasion.gregDay
                }
                if (hit) found.add(OccasionDay(occasion, cursor.timeInMillis))
            }
            cursor.add(Calendar.DAY_OF_YEAR, 1)
        }
        return found.distinctBy { it.occasion.key + ":" + it.millis }.sortedBy { it.millis }
    }

    /** "الجمعة ١٨ ديسمبر ٢٠٢٦" for an occasion's day, in the calendar the card leads with. */
    fun dayLabel(context: Context, day: OccasionDay, hijriFirst: Boolean, offsetDays: Int): String {
        val cal = Calendar.getInstance().apply { timeInMillis = day.millis }
        val weekday = Dates.weekday(cal)
        val separator = if (Dates.isArabic()) "، " else ", "
        val greg = TimeFmt.digits(
            cal.get(Calendar.DAY_OF_MONTH).toString() + " " +
                Dates.gregorianMonthName(cal.get(Calendar.MONTH)) + " " + cal.get(Calendar.YEAR)
        )
        val parts = Dates.hijriParts(day.millis + offsetDays * 86_400_000L)
        val hijri = TimeFmt.digits(
            parts.third.toString() + " " + Dates.hijriMonthName(parts.second, Dates.isArabic()) + " " + parts.first
        ) + if (Dates.isArabic()) " هـ" else " AH"
        val main = if (hijriFirst) hijri else greg
        val other = if (hijriFirst) greg else hijri
        // A right-to-left mark keeps the two dates in the order they were written.
        return "‏" + weekday + separator + main + " · " + other
    }
}
