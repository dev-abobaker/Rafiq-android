package com.abobakerahmed.rafiq.core

/**
 * What he types into a number window, turned into a value the app can use. Kept apart from the
 * dialogs so the rule is the same everywhere and can be checked on its own: digits in either set,
 * a value that must land inside a real range, and a day clamped to the month it lands in.
 */
object TypedEntry {

    /** Western digits, whatever set he typed in. */
    fun digits(text: String): String = text.map { c ->
        if (c in '\u0660'..'\u0669') ('0' + (c - '\u0660')) else c
    }.joinToString("")

    /** One number, inside its range, or null. */
    fun number(text: String, min: Int, max: Int): Int? =
        digits(text).trim().toIntOrNull()?.takeIf { it in min..max }

    /**
     * The day he typed, as a real date. «٥» keeps the month and the year the card already has,
     * «٥/٣» takes the month too, and «٥/٣/٢٠٢٧» takes all three. The day is clamped to the month
     * it lands in, so «٣١/٢» becomes the last day of February rather than a date that does not exist.
     */
    fun day(text: String, year: Int, month: Int, day: Int): Triple<Int, Int, Int>? {
        val parts = digits(text).split(Regex("[^0-9]+")).filter { it.isNotBlank() }.mapNotNull { it.toIntOrNull() }
        if (parts.isEmpty()) return null
        var y = year
        var m = month
        if (parts.size >= 2 && parts[1] in 1..12) m = parts[1] - 1
        if (parts.size >= 3 && parts[2] in 1900..2200) y = parts[2]
        val last = java.util.Calendar.getInstance().apply {
            clear()
            set(y, m, 1, 12, 0, 0)
        }.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
        return Triple(y, m, parts[0].coerceIn(1, last))
    }

    /**
     * The hour he typed, as a 24-hour value. In 24-hour form it is the number itself; in 12-hour
     * form the number is 1..12 and the half of the day he already had is kept, so typing 7 at
     * three in the afternoon stays in the afternoon.
     */
    fun hour(text: String, is24Hour: Boolean, currentHour: Int): Int? {
        val typed = number(text, if (is24Hour) 0 else 1, if (is24Hour) 23 else 12) ?: return null
        if (is24Hour) return typed
        return (typed % 12) + (if (currentHour < 12) 0 else 12)
    }

    /** The minutes he typed, 0 to 59. */
    fun minute(text: String): Int? = number(text, 0, 59)
}
