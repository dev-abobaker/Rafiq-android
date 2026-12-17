package com.abobakerahmed.rafiq

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.abobakerahmed.rafiq.core.Prayer
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.Schedule
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The card must leave a prayer behind the moment its time has passed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrayerAdvanceTest {

    @Test
    fun advancesOneMinuteAfterFajr() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = Prefs(ctx)
        prefs.latitude = 30.0444f
        prefs.longitude = 31.2357f
        prefs.locationMode = Prefs.MODE_MANUAL
        val now = System.currentTimeMillis()
        val fajr = Schedule.adhanInstants(ctx, prefs, java.util.Calendar.getInstance().apply { timeInMillis = now })[Prayer.FAJR]
        assertTrue("fajr computed", fajr != null)

        val justBefore = Schedule.nextPrayer(ctx, prefs, fajr!! - 60_000L)
        val justAfter = Schedule.nextPrayer(ctx, prefs, fajr + 60_000L)
        assertTrue("before the adhan Fajr is next", justBefore?.first == Prayer.FAJR)
        assertNotEquals("one minute later Fajr is no longer next", Prayer.FAJR, justAfter?.first)
    }
}
