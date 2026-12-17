package com.abobakerahmed.rafiq.core

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.abobakerahmed.rafiq.R

object ThemeManager {

    // Expanded makes every element larger (a higher dpi packs fewer dp on the screen);
    // compact shrinks the space as far as it goes.
    private const val DENSITY_EXPANDED = 1.14f
    private const val DENSITY_MEDIUM = 1.07f
    private const val DENSITY_COMPACT = 0.86f

    fun applyLanguage(prefs: Prefs) {
        // The numbering system travels with the locale, so every formatted number in the
        // app follows the same choice as the text around it.
        val numbers = if (prefs.numeralsWestern) "u-nu-latn" else "u-nu-arab"
        val tags = when (prefs.lang) {
            AppLang.ARABIC -> "ar-$numbers"
            AppLang.ENGLISH -> "en-u-nu-latn"
            AppLang.SYSTEM -> ""
        }
        if (AppCompatDelegate.getApplicationLocales().toLanguageTags() != tags) {
            AppCompatDelegate.setApplicationLocales(
                if (tags.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tags)
            )
        }
    }

    fun applyNightMode(prefs: Prefs) {
        val mode = when (prefs.theme) {
            ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            ThemeMode.CHARCOAL, ThemeMode.AMOLED -> AppCompatDelegate.MODE_NIGHT_YES
        }
        if (AppCompatDelegate.getDefaultNightMode() != mode) AppCompatDelegate.setDefaultNightMode(mode)
    }

    fun isDark(prefs: Prefs, current: Boolean): Boolean = when (prefs.theme) {
        ThemeMode.LIGHT -> false
        ThemeMode.CHARCOAL, ThemeMode.AMOLED -> true
        ThemeMode.SYSTEM -> current
    }

    fun applyTheme(activity: AppCompatActivity) {
        val prefs = Prefs(activity)
        activity.setTheme(R.style.Theme_Rafiq)
        val dark = isDark(prefs, (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES)
        if (dark) {
            when (prefs.theme) {
                ThemeMode.AMOLED -> activity.theme.applyStyle(R.style.ThemeOverlay_Rafiq_Amoled, true)
                else -> activity.theme.applyStyle(R.style.ThemeOverlay_Rafiq_Charcoal, true)
            }
        }
        val accent = when (prefs.accent) {
            Accent.GOLD -> if (dark) R.style.ThemeOverlay_Rafiq_Accent_Gold_Dark else R.style.ThemeOverlay_Rafiq_Accent_Gold
            Accent.EMERALD -> if (dark) R.style.ThemeOverlay_Rafiq_Accent_Emerald_Dark else R.style.ThemeOverlay_Rafiq_Accent_Emerald
            Accent.YELLOW -> if (dark) R.style.ThemeOverlay_Rafiq_Accent_Yellow_Dark else R.style.ThemeOverlay_Rafiq_Accent_Yellow
            Accent.RED -> if (dark) R.style.ThemeOverlay_Rafiq_Accent_Red_Dark else R.style.ThemeOverlay_Rafiq_Accent_Red
            Accent.BLUE -> if (dark) R.style.ThemeOverlay_Rafiq_Accent_Blue_Dark else R.style.ThemeOverlay_Rafiq_Accent_Blue
            Accent.SILVER -> if (dark) R.style.ThemeOverlay_Rafiq_Accent_Silver_Dark else R.style.ThemeOverlay_Rafiq_Accent_Silver
            Accent.TEAL -> if (dark) R.style.ThemeOverlay_Rafiq_Accent_Teal_Dark else R.style.ThemeOverlay_Rafiq_Accent_Teal
        }
        activity.theme.applyStyle(accent, true)
    }

    /** Applies the compact-density preference to an activity's resources. */
    fun wrap(base: Context): Context {
        val prefs = Prefs(base)
        val factor = when (prefs.density) {
            1 -> DENSITY_EXPANDED
            2 -> DENSITY_MEDIUM
            3 -> DENSITY_COMPACT
            else -> 1f
        }
        val scale = (prefs.appTextScale.coerceIn(50, 150)) / 100f
        if (factor == 1f && scale == 1f) return base
        val config = Configuration(base.resources.configuration)
        if (factor != 1f) config.densityDpi = (config.densityDpi * factor).toInt()
        config.fontScale = scale
        return base.createConfigurationContext(config)
    }
}
