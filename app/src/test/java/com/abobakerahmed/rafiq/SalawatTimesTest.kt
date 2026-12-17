package com.abobakerahmed.rafiq

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.abobakerahmed.rafiq.core.Prefs
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The salawat count used to be stored in a range of 1..10 while the picker offered 1..24, so every
 * choice above ten came back as ten and the row looked stuck. These are the values he would pick.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SalawatTimesTest {

    @Test
    fun theChosenCountIsTheStoredCount() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val prefs = Prefs(app)
        for (count in listOf(1, 5, 10, 11, 15, 24)) {
            prefs.salawatTimes = count
            assertEquals("count $count must read back as itself", count, prefs.salawatTimes)
        }
        prefs.salawatTimes = 0
        assertEquals(1, prefs.salawatTimes)
        prefs.salawatTimes = 99
        assertEquals(24, prefs.salawatTimes)
    }
}
