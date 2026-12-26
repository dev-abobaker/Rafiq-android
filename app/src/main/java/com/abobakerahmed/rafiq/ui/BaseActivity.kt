package com.abobakerahmed.rafiq.ui

import android.content.Context
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.abobakerahmed.rafiq.core.ThemeManager

abstract class BaseActivity : AppCompatActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(ThemeManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Keep text language in step with the preference even when only the activity restarts.
        val prefs = com.abobakerahmed.rafiq.core.Prefs(this)
        com.abobakerahmed.rafiq.core.Dates.forceArabic = when (prefs.lang) {
            com.abobakerahmed.rafiq.core.AppLang.ARABIC -> true
            com.abobakerahmed.rafiq.core.AppLang.ENGLISH -> false
            com.abobakerahmed.rafiq.core.AppLang.SYSTEM -> null
        }
        com.abobakerahmed.rafiq.core.TimeFmt.westernNumerals = prefs.numeralsWestern
        com.abobakerahmed.rafiq.core.TimeFmt.use24Hour = prefs.timeFormat24
        com.abobakerahmed.rafiq.core.Dates.gregPattern = prefs.gregFormat
        com.abobakerahmed.rafiq.core.Dates.gregCustom = prefs.gregCustom
        com.abobakerahmed.rafiq.core.Dates.hijriStyle = prefs.hijriFormat
        ThemeManager.applyTheme(this)
        super.onCreate(savedInstanceState)
        // The two system bars follow the theme he chose, on every screen of the app.
        ThemeManager.paintSystemBars(this)
    }

    /** The user asked for no shake on a tap or a toggle, so every screen turns haptics off. */
    override fun onContentChanged() {
        super.onContentChanged()
        window?.decorView?.let { com.abobakerahmed.rafiq.ui.Haptics.offLater(it) }
    }

    /**
     * The volume keys, for every screen: the action he chose runs for whatever is sounding, not
     * only on the alarm screen.
     */
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        if (com.abobakerahmed.rafiq.core.VolumeActions.handle(this, keyCode)) return true
        return super.onKeyDown(keyCode, event)
    }
}
