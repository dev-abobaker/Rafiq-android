package com.abobakerahmed.rafiq.core

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.PI

/**
 * Offline prayer-time astronomy, the standard PrayTimes parameterisation.
 * No network, no library: solar declination and equation of time give every angle.
 */
class PrayerTimesCalculator(
    private val method: CalcMethod,
    private val madhab: Madhab,
    private val highLat: HighLat,
    private val elevation: Double = 0.0
) {
    private val riseSetAngle: Double = 0.833 + 0.0347 * sqrt(maxOf(0.0, elevation))
    private val asrFactor: Double = if (madhab == Madhab.HANAFI) 2.0 else 1.0

    /** Times in minutes after local midnight for one calendar day. */
    fun timesFor(
        year: Int,
        month: Int,
        day: Int,
        latitude: Double,
        longitude: Double,
        tzHours: Double
    ): Map<Prayer, Int> {
        val jd = julian(year, month, day)
        var t = mutableMapOf(
            Prayer.FAJR to 5.0,
            Prayer.SUNRISE to 6.0,
            Prayer.DHUHR to 12.0,
            Prayer.ASR to 13.0,
            Prayer.MAGHRIB to 18.0,
            Prayer.ISHA to 18.0
        )
        repeat(3) { t = computeTimes(jd, latitude, longitude, t) }

        val shift = tzHours - longitude / 15.0
        val local = t.mapValues { (_, v) -> v + shift }

        val sunset = local[Prayer.MAGHRIB]!!
        val sunrise = local[Prayer.SUNRISE]!!
        var maghrib = sunset + method.maghribMinutes / 60.0
        var isha = if (method.ishaMinutes > 0) maghrib + method.ishaMinutes / 60.0 else local[Prayer.ISHA]!!
        var fajr = local[Prayer.FAJR]!!

        if (highLat != HighLat.NONE) {
            val night = timeDiff(sunset, sunrise)
            val portionFajr = nightPortion(method.fajrAngle, night)
            val portionIsha = nightPortion(method.ishaAngle, night)
            val fajrDiff = timeDiff(fajr, sunrise)
            if (fajrDiff > portionFajr || fajr.isNaN()) fajr = sunrise - portionFajr
            if (method.ishaMinutes == 0) {
                val ishaDiff = timeDiff(sunset, isha)
                if (ishaDiff > portionIsha || isha.isNaN()) isha = sunset + portionIsha
            }
            maghrib = sunset + method.maghribMinutes / 60.0
        }

        val out = mutableMapOf(
            Prayer.FAJR to fajr,
            Prayer.SUNRISE to sunrise,
            Prayer.DHUHR to local[Prayer.DHUHR]!!,
            Prayer.ASR to local[Prayer.ASR]!!,
            Prayer.MAGHRIB to maghrib,
            Prayer.ISHA to isha
        )
        return out.mapValues { (_, v) -> toMinutes(v) }
    }

    private fun computeTimes(
        jd: Double,
        latitude: Double,
        longitude: Double,
        previous: Map<Prayer, Double>
    ): MutableMap<Prayer, Double> {
        fun dayFraction(p: Prayer) = previous[p]!! / 24.0
        val out = mutableMapOf<Prayer, Double>()
        out[Prayer.FAJR] = sunAngleTime(jd, latitude, method.fajrAngle, dayFraction(Prayer.FAJR), true)
        out[Prayer.SUNRISE] = sunAngleTime(jd, latitude, riseSetAngle, dayFraction(Prayer.SUNRISE), true)
        out[Prayer.DHUHR] = midDay(jd, dayFraction(Prayer.DHUHR))
        out[Prayer.ASR] = asrTime(jd, latitude, dayFraction(Prayer.ASR))
        out[Prayer.MAGHRIB] = sunAngleTime(jd, latitude, riseSetAngle, dayFraction(Prayer.MAGHRIB), false)
        out[Prayer.ISHA] = sunAngleTime(jd, latitude, method.ishaAngle, dayFraction(Prayer.ISHA), false)
        return out
    }

    private fun sunAngleTime(jd: Double, lat: Double, angle: Double, t: Double, ccw: Boolean): Double {
        val decl = sunPosition(jd + t).second
        val noon = midDay(jd, t)
        val cosArg = (-sin(deg(angle)) - sin(deg(decl)) * sin(deg(lat))) /
            (cos(deg(decl)) * cos(deg(lat)))
        if (cosArg.isNaN() || abs(cosArg) > 1.0) return Double.NaN
        val t2 = rad(acos(cosArg)) / 15.0
        return noon + if (ccw) -t2 else t2
    }

    private fun asrTime(jd: Double, lat: Double, t: Double): Double {
        val decl = sunPosition(jd + t).second
        val angle = -rad(arccot(asrFactor + tan(deg(abs(lat - decl)))))
        return sunAngleTime(jd, lat, angle, t, false)
    }

    private fun midDay(jd: Double, t: Double): Double {
        val eqt = sunPosition(jd + t).first
        return fixHour(12.0 - eqt)
    }

    /** Returns (equation of time in hours, declination in degrees). */
    private fun sunPosition(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sin(deg(g)) + 0.020 * sin(deg(2 * g)))
        val e = 23.439 - 0.00000036 * d
        val ra = fixHour(rad(atan2(cos(deg(e)) * sin(deg(l)), cos(deg(l)))) / 15.0)
        val eqt = q / 15.0 - ra
        val decl = rad(asin(sin(deg(e)) * sin(deg(l))))
        return eqt to decl
    }

    private fun nightPortion(angle: Double, night: Double): Double = when (highLat) {
        HighLat.MIDDLE_OF_NIGHT -> night / 2.0
        HighLat.ONE_SEVENTH -> night / 7.0
        HighLat.NONE -> 0.0
    }.let { if (highLat == HighLat.NONE) night / 2.0 else it }

    private fun julian(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private fun toMinutes(hours: Double): Int {
        if (hours.isNaN()) return -1
        val m = (fixHour(hours) * 60.0).roundToInt()
        return ((m % 1440) + 1440) % 1440
    }

    private fun timeDiff(a: Double, b: Double): Double = fixHour(a - b)
    private fun fixHour(h: Double): Double = h - 24.0 * floor(h / 24.0)
    private fun fixAngle(a: Double): Double = a - 360.0 * floor(a / 360.0)
    /** degrees to radians */
    private fun deg(d: Double) = d * PI / 180.0

    /** radians to degrees */
    private fun rad(r: Double) = r * 180.0 / PI
    private fun arccot(x: Double) = PI / 2.0 - kotlin.math.atan(x)
}
