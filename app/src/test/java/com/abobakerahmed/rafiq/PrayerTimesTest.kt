package com.abobakerahmed.rafiq

import com.abobakerahmed.rafiq.core.CalcMethod
import com.abobakerahmed.rafiq.core.HighLat
import com.abobakerahmed.rafiq.core.Madhab
import com.abobakerahmed.rafiq.core.Prayer
import com.abobakerahmed.rafiq.core.PrayerTimesCalculator
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerTimesTest {
    @Test
    fun cairoDecember() {
        val calc = PrayerTimesCalculator(CalcMethod.EGYPT, Madhab.SHAFI, HighLat.NONE)
        val times = calc.timesFor(2026, 12, 14, 30.0444, 31.2357, 2.0)
        for (p in Prayer.entries) println("${p.name} = ${times[p]}  (${times[p]!! / 60}:${(times[p]!! % 60).toString().padStart(2, '0')})")
        val fajr = times[Prayer.FAJR]!!
        assertTrue("fajr $fajr", fajr in 240..390)
    }
}
