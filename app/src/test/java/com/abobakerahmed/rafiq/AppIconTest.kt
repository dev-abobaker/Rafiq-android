package com.abobakerahmed.rafiq

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.abobakerahmed.rafiq.core.AppIcon
import com.abobakerahmed.rafiq.core.Prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * One launcher entry, always: switching variants leaves exactly the chosen alias enabled, and the
 * Ramadan icon only ever moves the default.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class AppIconTest {

    @Test
    fun switchingLeavesExactlyOneEntry() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        for (index in AppIcon.VARIANTS.indices) {
            AppIcon.apply(ctx, index)
            assertEquals("variant $index is the one showing", index, AppIcon.enabled(ctx))
            val pm = ctx.packageManager
            // "On" is ENABLED, or DEFAULT for the one alias the manifest declares enabled.
            val enabled = AppIcon.VARIANTS.withIndex().count { (i, pair) ->
                val state = pm.getComponentEnabledSetting(
                    android.content.ComponentName(ctx, ctx.packageName + pair.second)
                )
                state == android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                    (state == android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && i == 0)
            }
            assertEquals("exactly one launcher entry after choosing $index", 1, enabled)
        }
    }

    /**
     * The whole component name, compared as a string, against the package the phone reports for
     * this app. The namespace in the build file is not the applicationId, so a relative alias name
     * expands to a component that does not exist at runtime — that is exactly what broke the first
     * picker.
     */
    @Test
    fun everyAliasExistsUnderTheInstalledPackage() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val pm = ctx.packageManager
        for ((_, alias) in AppIcon.VARIANTS) {
            val name = ctx.packageName + alias
            println("ICON component=$name")
            val found = runCatching {
                pm.getActivityInfo(
                    android.content.ComponentName(ctx, name),
                    android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS
                )
            }
            org.junit.Assert.assertTrue("$name is not a component of the installed app", found.isSuccess)
        }
    }

    @Test
    fun ramadanMovesOnlyTheDefault() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = Prefs(ctx)
        // a moment inside Ramadan, found by asking the app's own conversion
        var day = System.currentTimeMillis()
        var guard = 0
        while (!AppIcon.inRamadan(day) && guard < 800) {
            day += 24L * 60 * 60 * 1000
            guard++
        }
        org.junit.Assert.assertTrue("found a Ramadan day", AppIcon.inRamadan(day))

        prefs.appIcon = AppIcon.DEFAULT
        AppIcon.apply(ctx, AppIcon.DEFAULT)
        AppIcon.applyRamadan(ctx, day)
        assertEquals("the default becomes the lantern in Ramadan", AppIcon.LANTERN, AppIcon.enabled(ctx))

        AppIcon.applyRamadan(ctx, day + 40L * 24 * 60 * 60 * 1000)
        assertEquals("and goes back after it", AppIcon.DEFAULT, AppIcon.enabled(ctx))

        // His own choice is never touched.
        prefs.appIcon = 2
        AppIcon.apply(ctx, 2)
        AppIcon.applyRamadan(ctx, day)
        assertEquals("his choice survives Ramadan", 2, AppIcon.enabled(ctx))
    }

    @Test
    fun anOldChoiceKeepsTheSamePictureUnderItsNewNumber() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = Prefs(ctx)
        // The old list, before the ten styles: 2 was «فحمي على ذهبي», 5 was the lantern, 6 the mono.
        val expected = mapOf(0 to 0, 1 to 1, 2 to 0, 3 to 0, 4 to 1, 5 to 8, 6 to 9)
        for ((old, now) in expected) {
            prefs.sp.edit().putInt("app_icon", old).putInt("app_icon_scheme", 1).apply()
            AppIcon.migrate(ctx)
            assertEquals("old $old keeps its picture as $now", now, prefs.appIcon)
        }
    }

    @Test
    fun theListStartsOnTheDefaultAndRunsOneToTen() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(10, AppIcon.VARIANTS.size)
        assertEquals("the default is first", 0, AppIcon.DEFAULT)
        assertEquals((0 until 10).toList(), AppIcon.order())
        val first = AppIcon.label(ctx, 0)
        assertTrue("the first row is «أيقونة 1»", first.contains("1"))
        val ninth = AppIcon.label(ctx, 8)
        assertTrue("style 9 is the Ramadan one", ninth.contains("9"))
    }
}
