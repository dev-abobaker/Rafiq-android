package com.abobakerahmed.rafiq

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast

/**
 * Back goes one step, and leaves the app only on a second press inside the window — his rule since
 * December 15. The first press must say so, or he is pressing twice blind.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class BackExitTest {

    private fun activity(): com.abobakerahmed.rafiq.ui.MainActivity {
        val a = Robolectric.buildActivity(com.abobakerahmed.rafiq.ui.MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        return a
    }

    private fun pressBack(a: com.abobakerahmed.rafiq.ui.MainActivity) {
        a.onBackPressedDispatcher.onBackPressed()
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun twoPressesOnTheHomeScreenLeaveTheApp() {
        val a = activity()
        pressBack(a)
        assertFalse("the first press does not leave", a.isFinishing)
        assertNotNull("and it tells him to press again", ShadowToast.getTextOfLatestToast())
        pressBack(a)
        assertTrue("the second press leaves", a.isFinishing)
    }

    @Test
    fun twoPressesInARowLeaveTheAppFromAnyTab() {
        val a = activity()
        a.selectTab(4)
        ShadowLooper.idleMainLooper()
        pressBack(a)
        assertFalse("the first press does not leave", a.isFinishing)
        pressBack(a)
        assertTrue("the second press leaves, from a tab too", a.isFinishing)
    }

    @Test
    fun aSectionStillStepsBackOnOnePress() {
        val a = activity()
        a.selectTab(4)
        ShadowLooper.idleMainLooper()
        pressBack(a)
        assertFalse("stepping back from a section does not leave", a.isFinishing)
    }
}
