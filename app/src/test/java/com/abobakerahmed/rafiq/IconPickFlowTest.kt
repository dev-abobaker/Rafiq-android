package com.abobakerahmed.rafiq

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.abobakerahmed.rafiq.core.AppIcon
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.ThemeMode
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** His flow, end to end: open the appearance page, tap the icon row, tap a variant, read it back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class IconPickFlowTest {

    @Test
    fun theChoiceTakes() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        Prefs(ctx).apply { theme = ThemeMode.CHARCOAL; appIcon = 0 }
        AppIcon.apply(ctx, 0)
        val activity = org.robolectric.Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.MainActivity::class.java
        ).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(4)
        ShadowLooper.idleMainLooper()
        val f = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "appearance") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, f, "sec-appearance").commitNow()
        ShadowLooper.idleMainLooper()

        val row = findRow(activity.window.decorView, "أيقونة التطبيق")
        org.junit.Assert.assertNotNull("the icon row exists", row)
        println("ICON row summary=" + summary(row!!))
        row.performClick()
        ShadowLooper.idleMainLooper()

        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        org.junit.Assert.assertNotNull("tapping the row opens a dialog", dialog)
        val entries = ArrayList<View>()
        walk(dialog!!.window!!.decorView) { v ->
            if (v.isClickable && v is ViewGroup && hasLabel(v)) entries.add(v)
        }
        println("ICON entries found=" + entries.size)
        org.junit.Assert.assertEquals("ten variants are listed", 10, entries.size)
        entries[2].performClick()
        ShadowLooper.idleMainLooper()
        org.junit.Assert.assertEquals("the choice is stored", 2, Prefs(ctx).appIcon)
        org.junit.Assert.assertEquals("and the launcher alias followed", 2, AppIcon.enabled(ctx))

        val after = findRow(activity.window.decorView, "أيقونة التطبيق")
        println("ICON row summary after=" + summary(after!!))
    }

    private fun hasLabel(v: ViewGroup): Boolean {
        var found = false
        walk(v) { if (it is TextView && it.text?.toString()?.isNotBlank() == true) found = true }
        return found
    }

    private fun summary(row: View): String {
        var text = ""
        walk(row) { if (it is TextView && it.text?.toString() != "أيقونة التطبيق") text += it.text.toString() + "|" }
        return text
    }

    private fun findRow(root: View, label: String): View? {
        var found: View? = null
        walk(root) { v ->
            if (found == null && v is TextView && v.text?.toString() == label && v.parent is ViewGroup) {
                found = v.parent as View
            }
        }
        return found
    }

    private fun walk(v: View, visit: (View) -> Unit) {
        visit(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i), visit)
    }
}
