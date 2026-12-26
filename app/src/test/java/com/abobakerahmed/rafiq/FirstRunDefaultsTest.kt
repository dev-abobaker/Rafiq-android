package com.abobakerahmed.rafiq

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.abobakerahmed.rafiq.core.Accent
import com.abobakerahmed.rafiq.core.AppLang
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.Reminders
import com.abobakerahmed.rafiq.core.ThemeMode
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What a fresh install opens with.
 *
 * The table is his own: it is the set of values the app starts on, and every one of them stays
 * changeable in settings. So this test does not check a policy, it checks the first run: an empty
 * settings file must land on every value he wrote, and nothing here may overwrite a value that is
 * already stored.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class FirstRunDefaultsTest {

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    /** A phone that has never had the app: the settings file is emptied, then read again. */
    private fun freshInstall(): Prefs {
        ctx.getSharedPreferences("rafiq", Context.MODE_PRIVATE).edit().clear().commit()
        return Prefs(ctx)
    }

    @Test
    fun aFreshInstallLandsOnEveryValueInHisTable() {
        val prefs = freshInstall()
        val json = JSONObject(
            ctx.assets.open("defaults.json").bufferedReader().use { it.readText() }
        )
        val table = json.getJSONObject("prefs")
        assertTrue("his table is the first-run table", table.length() >= 60)
        val sp = prefs.sp
        for (key in table.keys()) {
            val entry = table.getJSONObject(key)
            val value = entry.get("v")
            when (entry.getString("t")) {
                "b" -> assertEquals("$key", value as Boolean, sp.getBoolean(key, !(value as Boolean)))
                "i" -> assertEquals("$key", (value as Number).toInt(), sp.getInt(key, Int.MIN_VALUE))
                "l" -> assertEquals("$key", (value as Number).toLong(), sp.getLong(key, Long.MIN_VALUE))
                "s" -> assertEquals("$key", value as String, sp.getString(key, null))
            }
        }
    }

    @Test
    fun theValuesHeNamedReadBackFromTheApp() {
        val prefs = freshInstall()
        assertEquals(ThemeMode.SYSTEM, prefs.theme)
        assertEquals(Accent.GOLD, prefs.accent)
        assertEquals(AppLang.SYSTEM, prefs.lang)
        assertEquals(Reminders.VOLUME_STOP, prefs.volumeAction)
        assertEquals("صوت الإشعارات is the notification stream", 3, prefs.alertStream)
        assertEquals(15, prefs.preAdhanMinutes)
        assertEquals(15, prefs.notifLeadMinutes)
        assertEquals(1, prefs.notifAfterMinutes)
        assertTrue("the pre-adhan alert is on", prefs.preAdhanEnabled)
        assertTrue("the duʿa after the adhan is on", prefs.duaAfterAdhan)
        assertTrue("adhkar alerts are on", prefs.adhkarAlertsOn)
        assertTrue("fasting alerts are off", !prefs.fastingAlertsOn)
        assertTrue("the salawat alert is off", !prefs.salawatEnabled)
        assertTrue("iqama is off", !prefs.iqamaEnabled)
    }

    @Test
    fun aStoredChoiceIsNeverOverwritten() {
        val prefs = freshInstall()
        prefs.accent = Accent.TEAL
        prefs.volumeAction = Reminders.VOLUME_LEVEL
        // Reading again, as every screen does, must leave his choice alone.
        val again = Prefs(ctx)
        assertEquals(Accent.TEAL, again.accent)
        assertEquals(Reminders.VOLUME_LEVEL, again.volumeAction)
    }
}
