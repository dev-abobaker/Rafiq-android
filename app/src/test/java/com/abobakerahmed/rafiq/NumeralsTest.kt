package com.abobakerahmed.rafiq

import com.abobakerahmed.rafiq.core.Dates
import com.abobakerahmed.rafiq.core.TimeFmt
import org.junit.Assert.assertFalse
import org.junit.Test
import java.util.Calendar

class NumeralsTest {
    @Test
    fun arabicHasNoWesternDigits() {
        Dates.forceArabic = true
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 15, 5, 11)
        }
        val greg = Dates.gregorian(cal)
        val hijri = Dates.hijri(cal, 0)
        val clock = TimeFmt.clock(311)
        println("greg=$greg")
        println("hijri=$hijri")
        println("clock=$clock")
        assertFalse("greg has western digits: $greg", greg.any { it in '0'..'9' })
        assertFalse("hijri has western digits: $hijri", hijri.any { it in '0'..'9' })
        assertFalse("clock has western digits: $clock", clock.any { it in '0'..'9' })
    }
}
