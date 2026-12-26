package com.abobakerahmed.rafiq.core

import java.util.Calendar
import java.util.Locale

/** Gregorian and Hijri formatting with fixed month and weekday names, so the text never depends on ICU data. */
object Dates {

    private val hijriAr = arrayOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
        "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة"
    )
    private val hijriEn = arrayOf(
        "Muharram", "Safar", "Rabi' al-Awwal", "Rabi' al-Thani", "Jumada al-Ula", "Jumada al-Akhirah",
        "Rajab", "Sha'ban", "Ramadan", "Shawwal", "Dhu al-Qi'dah", "Dhu al-Hijjah"
    )
    private val gregAr = arrayOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )
    private val gregEn = arrayOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )
    private val daysAr = arrayOf("الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")
    private val daysTinyAr = arrayOf("أحد", "اثن", "ثلا", "أرب", "خمي", "جمع", "سبت")
    private val daysTinyEn = arrayOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    private val daysEn = arrayOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

    /** Set from the app's language preference so text does not depend on the system locale. */
    @Volatile
    var forceArabic: Boolean? = null

    /** Gregorian date style: 0 written month, 1 d/m/y, 2 ISO, 3 month first, 4 the user's pattern. */
    @Volatile
    var gregPattern: Int = 0

    /** The user's own Gregorian pattern: dd, MM, MMMM and yyyy. */
    @Volatile
    var gregCustom: String = "dd/MM/yyyy"

    /** The Hijri side gets the same custom pattern the Gregorian side has. */
    var hijriCustom: String = "dd/MM/yyyy"

    /** Hijri date style: 0 "5 رجب 1448 هـ", 1 "5/5/1448 هـ", 2 "5 رجب". */
    @Volatile
    var hijriStyle: Int = 0

    fun isArabic(): Boolean = forceArabic ?: (Locale.getDefault().language == "ar")

    /** The list separator the language uses: an Arabic comma, or a plain one in English. */
    fun separator(): String = if (isArabic()) "، " else ", "

    /** Hijri date, shifted by [offsetDays] so the user can match his local sighting. */
    fun hijri(now: Calendar, offsetDays: Int): String {
        val shifted = now.timeInMillis + offsetDays * 86_400_000L
        val shiftedCal = Calendar.getInstance().apply { timeInMillis = shifted }
        // Umm al-Qura, from the bundled month table, on every phone. The platform calendar is the
        // astronomical variant and the old arithmetic ran a day behind, which is the missing day.
        val parts: Triple<Int, Int, Int> = partsFor(shiftedCal)
        val year = parts.first
        val month = parts.second
        val day = parts.third
        val weekday = (shiftedCal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)
        val dayName = if (isArabic()) daysAr[weekday] else daysEn[weekday]
        val monthName = if (isArabic()) hijriAr[month] else hijriEn[month]
        val ah = if (isArabic()) " هـ" else " AH"
        fun digits(v: String) = if (isArabic()) TimeFmt.digits(v) else v
        return when (hijriStyle) {
            1 -> digits("$day/${month + 1}/$year") + ah
            2 -> digits("$day $monthName")
            3 -> digits("$monthName $year") + ah
            4 -> dayName
            5 -> dayName + (if (isArabic()) "، " else ", ") + digits("$day $monthName $year") + ah
            // The custom pattern is his own text: nothing is appended to it, and the weekday shows
            // only when he writes dddd or ddd in it.
            6 -> digits(
                customHijriPattern(
                    hijriCustom, day, month, year, monthName,
                    dayName, if (isArabic()) daysTinyAr[weekday] else daysTinyEn[weekday]
                )
            )
            else -> digits("$day $monthName $year") + ah
        }
    }

    /** Hijri year, month and day for a local moment, from the Umm al-Qura table. */
    private fun partsFor(cal: Calendar): Triple<Int, Int, Int> {
        val jdn = UmmAlQura.jdnOf(
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)
        )
        return UmmAlQura.partsFor(jdn) ?: arithmeticHijri(cal.timeInMillis)
    }

    private fun arithmeticHijri(millis: Long): Triple<Int, Int, Int> {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        val a = (14 - m) / 12
        val y2 = y + 4800 - a
        val m2 = m + 12 * a - 3
        val jd = d + (153 * m2 + 2) / 5 + 365 * y2 + y2 / 4 - y2 / 100 + y2 / 400 - 32045
        var l = jd - 1948440 + 10632
        val n = (l - 1) / 10631
        l = l - 10631 * n + 354
        val j = ((10985 - l) / 5316) * ((50 * l) / 17719) + (l / 5670) * ((43 * l) / 15238)
        l = l - ((30 - j) / 15) * ((17719 * j) / 50) - (j / 16) * ((15238 * j) / 43) + 29
        val month = (24 * l / 709).toInt()
        val day = (l - (709 * month / 24)).toInt()
        val year = (30 * n + j - 30).toInt()
        return Triple(year, (month - 1).coerceIn(0, 11), day)
    }

    /** Hijri day, month and year for a moment. */
    fun hijriParts(millis: Long): Triple<Int, Int, Int> =
        partsFor(Calendar.getInstance().apply { timeInMillis = millis })

    fun hijriMonthName(month: Int, arabic: Boolean): String =
        if (arabic) hijriAr[month.coerceIn(0, 11)] else hijriEn[month.coerceIn(0, 11)]

    fun gregorianMonthName(month: Int): String =
        if (isArabic()) gregAr[month.coerceIn(0, 11)] else gregEn[month.coerceIn(0, 11)]

    /**
     * The pieces a user pattern can be made of, longest first so "dddd" is never read as "dd" and
     * a weekday name is never read as a day number. The weekday is one piece among them: it appears
     * only where he writes it, and nothing is added to the pattern behind his back.
     */
    private val patternTokens = Regex("yyyy|MMMM|dddd|ddd|MM|dd|M|d")

    private fun fillPattern(pattern: String, values: Map<String, String>): String =
        patternTokens.replace(pattern) { match -> values[match.value] ?: match.value }

    /** The same pattern language as the Gregorian side, filled from the Hijri day, month and year. */
    private fun customHijriPattern(
        pattern: String, day: Int, monthIndex: Int, year: Int, monthName: String,
        dayName: String, dayShort: String
    ): String = fillPattern(
        pattern,
        mapOf(
            "yyyy" to year.toString(),
            "MMMM" to monthName,
            "dddd" to dayName,
            "ddd" to dayShort,
            "MM" to String.format(Locale.US, "%02d", monthIndex + 1),
            "dd" to String.format(Locale.US, "%02d", day),
            "M" to (monthIndex + 1).toString(),
            "d" to day.toString()
        )
    )

    private fun customPattern(
        pattern: String, day: Int, month: Int, year: Int, dayName: String, dayShort: String
    ): String {
        val monthName = if (isArabic()) gregAr[month.coerceIn(0, 11)] else gregEn[month.coerceIn(0, 11)]
        return fillPattern(
            pattern,
            mapOf(
                "yyyy" to year.toString(),
                "MMMM" to monthName,
                "dddd" to dayName,
                "ddd" to dayShort,
                "MM" to String.format(Locale.US, "%02d", month + 1),
                "dd" to String.format(Locale.US, "%02d", day),
                "M" to (month + 1).toString(),
                "d" to day.toString()
            )
        )
    }

    /**
     * The Gregorian date in the pattern the user picked, in his own list: the written date, the
     * numeric one, day and month, month and year, the weekday alone, or the weekday with the
     * whole date.
     */
    fun gregorian(now: Calendar): String {
        val d = now.get(Calendar.DAY_OF_MONTH)
        val m = now.get(Calendar.MONTH).coerceIn(0, 11)
        val y = now.get(Calendar.YEAR)
        val weekday = now.get(Calendar.DAY_OF_WEEK) - 1
        val dayName = if (isArabic()) daysAr[weekday.coerceIn(0, 6)] else daysEn[weekday.coerceIn(0, 6)]
        val monthName = if (isArabic()) gregAr[m] else gregEn[m]
        val ad = if (isArabic()) " م" else ""
        fun digits(v: String) = if (isArabic()) TimeFmt.digits(v) else v
        return when (gregPattern) {
            0 -> digits("$d $monthName $y") + ad
            1 -> digits("$d/${m + 1}/$y") + ad
            2 -> digits("$d $monthName")
            3 -> digits("$monthName $y") + ad
            4 -> dayName
            5 -> dayName + (if (isArabic()) "، " else ", ") + digits("$d $monthName $y") + ad
            // His own pattern, exactly as he wrote it: the weekday only if the pattern names it.
            else -> digits(
                customPattern(
                    gregCustom, d, m, y, dayName, if (isArabic()) daysTinyAr[weekday] else daysTinyEn[weekday]
                )
            )
        }
    }

    /**
     * What a custom Gregorian pattern produces today, through the very filler the date itself uses,
     * so the builder's preview can never show something the app will not print.
     */
    fun previewGregorian(pattern: String): String {
        val now = Calendar.getInstance()
        val weekday = (now.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)
        val text = customPattern(
            pattern, now.get(Calendar.DAY_OF_MONTH), now.get(Calendar.MONTH), now.get(Calendar.YEAR),
            if (isArabic()) daysAr[weekday] else daysEn[weekday],
            if (isArabic()) daysTinyAr[weekday] else daysTinyEn[weekday]
        )
        return if (isArabic()) TimeFmt.digits(text) else text
    }

    /** The same preview for the Hijri side, with the sighting offset he chose. */
    fun previewHijri(pattern: String, offsetDays: Int): String {
        val shifted = Calendar.getInstance().apply {
            timeInMillis = System.currentTimeMillis() + offsetDays * 86_400_000L
        }
        val parts = partsFor(shifted)
        val weekday = (shifted.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)
        val text = customHijriPattern(
            pattern, parts.third, parts.second, parts.first,
            if (isArabic()) hijriAr[parts.second] else hijriEn[parts.second],
            if (isArabic()) daysAr[weekday] else daysEn[weekday],
            if (isArabic()) daysTinyAr[weekday] else daysTinyEn[weekday]
        )
        return if (isArabic()) TimeFmt.digits(text) else text
    }

    /** Today printed through one of the listed Gregorian styles, for the chooser's own labels. */
    fun sampleGregorian(style: Int, custom: String): String {
        val savedStyle = gregPattern
        val savedCustom = gregCustom
        gregPattern = style
        gregCustom = custom
        val text = gregorian(Calendar.getInstance())
        gregPattern = savedStyle
        gregCustom = savedCustom
        return text
    }

    /** The same for the Hijri styles, with the sighting offset he chose. */
    fun sampleHijri(style: Int, custom: String, offsetDays: Int): String {
        val savedStyle = hijriStyle
        val savedCustom = hijriCustom
        hijriStyle = style
        hijriCustom = custom
        val text = hijri(Calendar.getInstance(), offsetDays)
        hijriStyle = savedStyle
        hijriCustom = savedCustom
        return text
    }

    /** Monday-based index (0) to Sunday (6). */
    fun weekdayShort(index: Int): String {
        val i = ((index + 1) % 7).coerceIn(0, 6)
        return if (isArabic()) daysAr[i] else daysEn[i]
    }

    fun weekdayTiny(index: Int): String {
        val i = ((index + 1) % 7).coerceIn(0, 6)
        return if (isArabic()) daysTinyAr[i] else daysTinyEn[i]
    }

    /** The Gregorian month and year, as a heading: «ديسمبر 2026». */
    fun gregorianMonthYear(cal: java.util.Calendar): String {
        val m = cal.get(java.util.Calendar.MONTH).coerceIn(0, 11)
        val name = if (isArabic()) gregAr[m] else gregEn[m]
        val y = cal.get(java.util.Calendar.YEAR).toString()
        return if (isArabic()) TimeFmt.digits("$name $y") else "$name $y"
    }

    /** The Gregorian date as day, month and year, whatever the user's own date style is. */
    fun gregorianDayMonthYear(now: Calendar): String {
        val d = now.get(Calendar.DAY_OF_MONTH)
        val m = now.get(Calendar.MONTH).coerceIn(0, 11)
        val y = now.get(Calendar.YEAR)
        val monthName = if (isArabic()) gregAr[m] else gregEn[m]
        val text = "$d $monthName $y"
        return if (isArabic()) TimeFmt.digits(text) else text
    }

    fun weekday(now: Calendar): String {
        val i = (now.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)
        return if (isArabic()) daysAr[i] else daysEn[i]
    }
}
