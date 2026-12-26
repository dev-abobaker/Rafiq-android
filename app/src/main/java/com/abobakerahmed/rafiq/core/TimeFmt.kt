package com.abobakerahmed.rafiq.core

import java.util.Calendar
import java.util.Locale

/** Clock and countdown text with western digits, the way Egyptian phone screens read. */
object TimeFmt {

    /** Set from the settings so every number in the app follows one system. */
    @Volatile
    var westernNumerals: Boolean = false

    /** Set from the settings so the clock follows the chosen system. */
    @Volatile
    var use24Hour: Boolean = false

    private val arabicIndic = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')

    /** Arabic-Indic digits in Arabic, Latin digits in English, everywhere. */
    fun digits(text: String): String {
        if (!Dates.isArabic()) return text
        if (westernNumerals) return text
        val out = StringBuilder(text.length)
        for (c in text) out.append(if (c in '0'..'9') arabicIndic[c - '0'] else c)
        return out.toString()
    }

    /** Numbers that go into a formatted string, in the chosen system. */
    fun digits(value: Int): String = digits(value.toString())

    /**
     * Arabic-Indic digits whatever the numeral setting says. The mushaf's medallion is built from
     * these: the Uthmani face only closes its ring round Hindi digits, so an ayah number written in
     * Latin digits leaves the ring empty beside the number.
     */
    /** The same, for a number already written as text. */
    fun hindi(text: String): String {
        val out = StringBuilder(text.length)
        for (c in text) out.append(if (c in '0'..'9') arabicIndic[c - '0'] else c)
        return out.toString()
    }

    fun hindi(value: Int): String {
        val out = StringBuilder()
        for (c in value.toString()) out.append(if (c in '0'..'9') arabicIndic[c - '0'] else c)
        return out.toString()
    }

    fun clock(minutesOfDay: Int): String {
        if (minutesOfDay < 0) return "—"
        val m = ((minutesOfDay % 1440) + 1440) % 1440
        val h24 = m / 60
        val min = m % 60
        if (use24Hour) return digits(String.format(Locale.US, "%02d:%02d", h24, min))
        val h12 = if (h24 % 12 == 0) 12 else h24 % 12
        val suffix = if (h24 < 12) {
            if (Dates.isArabic()) "ص" else "AM"
        } else {
            if (Dates.isArabic()) "م" else "PM"
        }
        // Two digits for the hour everywhere: 05:00, not 5:00.
        return digits(String.format(Locale.US, "%02d:%02d %s", h12, min, suffix))
    }

    /**
     * The clock as the widget and the location page show it: his 12/24 choice, and in 12-hour form
     * without ص/م, so a time never takes two lines.
     */
    fun clockCompact(minutesOfDay: Int): String {
        if (minutesOfDay < 0) return "—"
        val m = ((minutesOfDay % 1440) + 1440) % 1440
        val h24 = m / 60
        val h = if (use24Hour) h24 else (if (h24 % 12 == 0) 12 else h24 % 12)
        return digits(String.format(Locale.US, "%02d:%02d", h, m % 60))
    }

    fun clock(cal: Calendar): String =
        clock(cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE))

    fun countdown(millis: Long): String {
        val total = (millis / 1000L).coerceAtLeast(0L)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return digits(
            if (h > 0) String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
            else String.format(Locale.US, "%02d:%02d", m, s)
        )
    }

    /** Minutes after midnight at the instant, in the place the app is following. */
    fun minutesInZone(prefs: Prefs, epochMillis: Long): Int {
        val zone = java.util.TimeZone.getDefault()
        val cal = java.util.Calendar.getInstance(zone).apply { timeInMillis = epochMillis }
        return cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
    }

    fun dateTime(epochMillis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = epochMillis }
        return clock(cal)
    }
}
