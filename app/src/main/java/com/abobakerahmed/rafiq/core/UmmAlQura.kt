package com.abobakerahmed.rafiq.core

/**
 * The Umm al-Qura month lengths, year by year, from 1400 to 1500 AH.
 *
 * The app used to convert with an arithmetic approximation, which runs a day behind Umm al-Qura
 * in some months, and the platform's own Hijri calendar is the astronomical variant rather than
 * Umm al-Qura. Both could print a date one day short, so the dates come from this table now and
 * every phone shows the same day.
 */
object UmmAlQura {

    const val FIRST_YEAR = 1400

    /** Julian day number of 1 Muharram for each year, starting at [FIRST_YEAR]. */
    private val STARTS = intArrayOf(
        2444199, 2444553, 2444907, 2445261, 2445616, 2445970, 2446325, 2446680, 2447034, 2447388,
        2447742, 2448096, 2448451, 2448806, 2449160, 2449515, 2449869, 2450223, 2450577, 2450932,
        2451286, 2451641, 2451995, 2452349, 2452703, 2453057, 2453412, 2453767, 2454121, 2454476,
        2454830, 2455184, 2455538, 2455892, 2456247, 2456601, 2456956, 2457310, 2457664, 2458018,
        2458373, 2458727, 2459082, 2459436, 2459791, 2460145, 2460499, 2460853, 2461208, 2461563,
        2461917, 2462271, 2462626, 2462980, 2463334, 2463689, 2464044, 2464398, 2464753, 2465107,
        2465461, 2465815, 2466169, 2466524, 2466879, 2467233, 2467587, 2467941, 2468296, 2468650,
        2469005, 2469359, 2469714, 2470068, 2470422, 2470776, 2471130, 2471485, 2471840, 2472194,
        2472548, 2472902, 2473256, 2473611, 2473966, 2474320, 2474675, 2475029, 2475383, 2475737,
        2476092, 2476446, 2476801, 2477155, 2477510, 2477864, 2478218, 2478572, 2478927, 2479281,
        2479636
    )

    /** One bit per month, most significant bit is Muharram; a set bit means 30 days. */
    private val MASKS = intArrayOf(
        2645, 3365, 3730, 3785, 1748, 2793, 2411, 1195, 2707, 3401, 3492, 3506, 2745, 1210, 2651,
        1323, 2709, 2858, 2901, 1372, 1213, 573, 2333, 2709, 2890, 2906, 1389, 694, 2363, 1179,
        1621, 1705, 1876, 2922, 1388, 2733, 1365, 2857, 2962, 2985, 1492, 2778, 1370, 2731, 1429,
        1865, 1892, 2986, 1461, 694, 2646, 3661, 2853, 2898, 2922, 1453, 686, 2351, 1175, 1611,
        1701, 1708, 2774, 1373, 1181, 2637, 3350, 3477, 1450, 1461, 730, 2395, 1197, 1429, 1738,
        1764, 2794, 1269, 694, 2390, 2730, 2900, 3026, 1497, 746, 2413, 1197, 2709, 2890, 2981,
        1458, 2485, 1238, 2711, 1351, 1683, 1865, 2901, 1386, 2667, 1323
    )

    /** Julian day number of a Gregorian date. */
    fun jdnOf(year: Int, month: Int, day: Int): Int {
        val a = (14 - month) / 12
        val y = year + 4800 - a
        val m = month + 12 * a - 3
        return day + (153 * m + 2) / 5 + 365 * y + y / 4 - y / 100 + y / 400 - 32045
    }

    /** Hijri year, month (0-11) and day for a Julian day number, or null outside the table. */
    fun partsFor(jdn: Int): Triple<Int, Int, Int>? {
        if (jdn < STARTS[0] || jdn >= STARTS[STARTS.size - 1] + 355) return null
        var lo = 0
        var hi = STARTS.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (STARTS[mid] <= jdn) lo = mid else hi = mid - 1
        }
        var day = jdn - STARTS[lo]
        val mask = MASKS[lo]
        for (month in 0 until 12) {
            val length = if ((mask shr (11 - month)) and 1 == 1) 30 else 29
            if (day < length) return Triple(FIRST_YEAR + lo, month, day + 1)
            day -= length
        }
        return null
    }
}
