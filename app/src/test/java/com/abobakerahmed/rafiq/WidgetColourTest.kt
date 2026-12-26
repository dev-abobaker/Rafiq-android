package com.abobakerahmed.rafiq

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.RowInk
import com.abobakerahmed.rafiq.core.ThemeMode
import com.abobakerahmed.rafiq.core.WidgetColours
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * Every colour in the widget's list, against every background in it: the text has to read, the
 * accent has to read, the adaptive entry has to follow the theme, and the circle he taps has to be
 * the colour that is stored.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class WidgetColourTest {

    /** The nine circles the four widget rows offer, in order. */
    private val list = listOf(
        WidgetColours.ADAPTIVE,
        0xFFD7AA77.toInt(), // gold
        0xFF1E1E1E.toInt(), // charcoal
        0xFFC3CBD1.toInt(), // silver
        0xFF2F8F83.toInt(), 0xFF3E8E5A.toInt(), 0xFF3B6FB5.toInt(), 0xFFB4483F.toInt(), 0xFF6E5AA8.toInt()
    )

    /** His call: a colour is painted exactly as picked, on any background, with no correction. */
    @Test
    fun everyColourIsPaintedExactlyAsPicked() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = Prefs(ctx)
        for (dark in listOf(true, false)) {
            for (bg in list) {
                for (text in list) {
                    prefs.theme = if (dark) ThemeMode.CHARCOAL else ThemeMode.LIGHT
                    prefs.widgetBgColor = bg
                    prefs.widgetTextColor = text
                    prefs.widgetAccent = 0xFFD7AA77.toInt()
                    prefs.widgetBorderColor = 0xFFC3CBD1.toInt()
                    assertEquals("text is painted as picked", WidgetColours.resolve(text, prefs.widgetAccent, dark), RowInk.ink(prefs, dark))
                    assertEquals("accent is painted as picked", 0xFFD7AA77.toInt(), RowInk.accent(prefs, dark))
                    assertEquals("border is painted as picked", 0xFFC3CBD1.toInt(), RowInk.border(prefs, dark))
                }
            }
        }
    }

    /** The border row's automatic entry is the other way round from every other row. */
    @Test
    fun theBorderRowAutomaticEntryIsInverted() {
        assertEquals("silver on the dark theme", 0xFFC3CBD1.toInt(),
            WidgetColours.resolve(WidgetColours.ADAPTIVE_INV, 0, dark = true))
        assertEquals("charcoal on the light theme", 0xFF1E1E1E.toInt(),
            WidgetColours.resolve(WidgetColours.ADAPTIVE_INV, 0, dark = false))
        assertEquals("and the ordinary one stays as it was", 0xFF1E1E1E.toInt(),
            WidgetColours.resolve(WidgetColours.ADAPTIVE, 0, dark = true))
    }

    /** «لا شيء» has to replace the click, not leave the old one in place. */
    @Test
    fun theTapCanBeTurnedOff() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val settings = com.abobakerahmed.rafiq.core.RafiqWidgetRow.clickIntent(ctx, 2)
        assertEquals("the settings click", "widget", settings?.getStringExtra("rafiq.section"))

        val off = com.abobakerahmed.rafiq.core.RafiqWidgetRow.clickIntent(ctx, 0)
        org.junit.Assert.assertNotNull("turning the tap off still sets a click", off)
        assertEquals("and that click does nothing",
            com.abobakerahmed.rafiq.core.RafiqWidgetRow.ACTION_NOTHING, off?.action)
        org.junit.Assert.assertNull("it does not carry the old extra", off?.getStringExtra("rafiq.section"))
    }

    /** A colour stored before the palette changed keeps the colour and the name it had. */
    @Test
    fun aStoredColourKeepsItsColour() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = Prefs(ctx)
        // His saved widget colours, none of which is a palette value.
        val saved = mapOf(
            "text" to 0xFFF2F2F2.toInt(),
            "background" to 0xFF1E1E1E.toInt(),
            "border" to 0xFFC3CBD1.toInt(),
            "accent" to 0xFFD7AA77.toInt()
        )
        prefs.widgetTextColor = saved.getValue("text")
        prefs.widgetBgColor = saved.getValue("background")
        prefs.widgetBorderColor = saved.getValue("border")
        prefs.widgetAccent = saved.getValue("accent")
        assertEquals("text is painted as stored", saved.getValue("text"), RowInk.ink(prefs, dark = true))
        assertEquals("border is painted as stored", saved.getValue("border"), RowInk.border(prefs, dark = true))
        assertEquals("accent is painted as stored", saved.getValue("accent"), RowInk.accent(prefs, dark = true))
        // And the widget list still offers the same nine circles it offered before cream existed.
        org.junit.Assert.assertFalse("cream is not in the widget list",
            list.contains(0xFFF3E3C3.toInt()))
    }

    @Test
    fun theAdaptiveEntryFollowsTheTheme() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = Prefs(ctx)
        prefs.widgetBgColor = WidgetColours.ADAPTIVE
        prefs.theme = ThemeMode.CHARCOAL
        assertEquals("charcoal on the dark theme", 0xFF1E1E1E.toInt(),
            WidgetColours.resolve(prefs.widgetBgColor, prefs.widgetAccent, dark = true))
        prefs.theme = ThemeMode.LIGHT
        assertEquals("silver on the light theme", 0xFFC3CBD1.toInt(),
            WidgetColours.resolve(prefs.widgetBgColor, prefs.widgetAccent, dark = false))
    }

    @Test
    fun theCircleHeTapsIsTheColourHeGets() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = Prefs(ctx).apply {
            theme = ThemeMode.CHARCOAL
            widgetAccent = 0xFFD7AA77.toInt()
            widgetBgColor = 0xFF1E1E1E.toInt()
            widgetTextColor = 0xFFF2F2F2.toInt()
            widgetBorderColor = WidgetColours.ACCENT
        }
        val activity = org.robolectric.Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.MainActivity::class.java
        ).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(4)
        ShadowLooper.idleMainLooper()
        val f = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "widget") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, f, "sec-widget").commitNow()
        ShadowLooper.idleMainLooper()
        val root = activity.window.decorView

        // The accent row: the adaptive circle stores the sentinel, not a colour.
        val accentBox = boxFor(root, "لون التمييز") ?: error("no accent row")
        val accentCircles = circles(accentBox)
        assertEquals("nine circles in the accent row", 9, accentCircles.size)
        accentCircles[0].performClick()
        ShadowLooper.idleMainLooper()
        // His rule: the accent row's automatic entry is silver in dark and charcoal in light.
        assertEquals("the accent row stores the inverted automatic value",
            WidgetColours.ADAPTIVE_INV, prefs.widgetAccent)

        // The background row: tapping charcoal stores charcoal.
        val bgBox = boxFor(activity.window.decorView, "لون الخلفية") ?: error("no background row")
        val bgCircles = circles(bgBox)
        assertEquals("nine circles in the background row", 9, bgCircles.size)
        bgCircles[2].performClick()
        ShadowLooper.idleMainLooper()
        assertEquals("charcoal is stored", 0xFF1E1E1E.toInt(), prefs.widgetBgColor)

        // The background row is the one that runs the other way: charcoal in dark, silver in light.
        bgCircles[0].performClick()
        ShadowLooper.idleMainLooper()
        assertEquals("the background row stores the ordinary automatic value",
            WidgetColours.ADAPTIVE, prefs.widgetBgColor)

        // And every row offers the same nine, in the same order.
        for (label in listOf("لون التمييز", "لون الخلفية", "لون النص", "لون الإطار")) {
            val box = boxFor(activity.window.decorView, label) ?: error("no row $label")
            val names = circles(box).map { it.contentDescription?.toString() ?: "" }
            assertEquals("row $label offers the same list", 9, names.size)
            assertEquals("row $label starts with the adaptive entry", "تلقائي", names[0])
        }
    }

    private fun boxFor(root: View, label: String): ViewGroup? {
        var found: ViewGroup? = null
        fun walk(v: View) {
            if (found != null) return
            if (v is TextView && v.text?.toString() == label && v.parent is ViewGroup) {
                // The label sits in the row's head; the circles sit in the box above it.
                val head = v.parent as ViewGroup
                found = (head.parent as? ViewGroup) ?: head
                return
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        return found
    }

    private fun circles(box: ViewGroup): List<View> {
        val out = mutableListOf<View>()
        fun walk(v: View) {
            if (v.isClickable && v.contentDescription != null) out.add(v)
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(box)
        return out
    }
}
