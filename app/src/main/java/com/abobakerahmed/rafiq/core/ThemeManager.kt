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

    /**
     * Returns true when the locales actually changed. AppCompat rebuilds the running window itself
     * when they do, so the caller must not ask for a second rebuild: two rebuilds for one change is
     * how the window came down twice and the app closed.
     */
    fun applyLanguage(prefs: Prefs): Boolean {
        // The numbering system travels with the locale, so every formatted number in the
        // app follows the same choice as the text around it.
        val numbers = if (prefs.numeralsWestern) "u-nu-latn" else "u-nu-arab"
        val tags = when (prefs.lang) {
            AppLang.ARABIC -> "ar-$numbers"
            AppLang.ENGLISH -> "en-u-nu-latn"
            AppLang.SYSTEM -> ""
        }
        if (AppCompatDelegate.getApplicationLocales().toLanguageTags() == tags) return false
        AppCompatDelegate.setApplicationLocales(
            if (tags.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tags)
        )
        return true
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

    /**
     * Whether the phone itself is in night mode, read from the application's own configuration. The
     * activity's configuration has already been through this app's theme, so asking it whether the
     * system is dark can answer with our own last choice instead of the phone's.
     */
    fun systemIsDark(context: android.content.Context): Boolean {
        val mode = context.applicationContext.resources.configuration.uiMode
        return (mode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    /**
     * Sets the theme on a window that is already drawn, without tearing it down. The base theme is
     * applied with force, so nothing of the old theme is left underneath to be merged a second time
     * — merging the accent twice is what tinted every surface — and then the dark and accent
     * overlays are laid on top exactly as a launch lays them.
     */
    fun reapplyFresh(activity: AppCompatActivity) {
        val prefs = Prefs(activity)
        activity.theme.applyStyle(R.style.Theme_Rafiq, true)
        val dark = isDark(prefs, systemIsDark(activity))
        if (dark) {
            when (prefs.theme) {
                ThemeMode.AMOLED -> activity.theme.applyStyle(R.style.ThemeOverlay_Rafiq_Amoled, true)
                else -> activity.theme.applyStyle(R.style.ThemeOverlay_Rafiq_Charcoal, true)
            }
        }
        activity.theme.applyStyle(accentStyle(prefs, dark), true)
    }


    /**
     * The accent overlay for the accent that is saved. An accent saved before the palette changed
     * is no longer offered, but it still applies: it is mapped to the overlay that carries its old
     * colour, so an install never loses the colour it was set to.
     */
    private fun accentStyle(prefs: Prefs, dark: Boolean): Int {
        when (prefs.accentName) {
            "EMERALD" -> return if (dark) R.style.ThemeOverlay_Rafiq_Legacy_Emerald_Dark else R.style.ThemeOverlay_Rafiq_Legacy_Emerald
            "YELLOW" -> return if (dark) R.style.ThemeOverlay_Rafiq_Legacy_Yellow_Dark else R.style.ThemeOverlay_Rafiq_Legacy_Yellow
            "RED" -> return if (dark) R.style.ThemeOverlay_Rafiq_Legacy_Red_Dark else R.style.ThemeOverlay_Rafiq_Legacy_Red
            "BLUE" -> return if (dark) R.style.ThemeOverlay_Rafiq_Legacy_Blue_Dark else R.style.ThemeOverlay_Rafiq_Legacy_Blue
            "SILVER" -> return if (dark) R.style.ThemeOverlay_Rafiq_Legacy_Silver_Dark else R.style.ThemeOverlay_Rafiq_Legacy_Silver
        }
        return when (prefs.accent) {
            Accent.GOLD -> if (dark) R.style.ThemeOverlay_Rafiq_Accent_Gold_Dark else R.style.ThemeOverlay_Rafiq_Accent_Gold
            Accent.CREAM -> if (dark) R.style.ThemeOverlay_Rafiq_Accent_Cream_Dark else R.style.ThemeOverlay_Rafiq_Accent_Cream
            Accent.TEAL -> if (dark) R.style.ThemeOverlay_Rafiq_Accent_Teal_Dark else R.style.ThemeOverlay_Rafiq_Accent_Teal
            Accent.JADE -> if (dark) R.style.ThemeOverlay_Rafiq_Accent_Jade_Dark else R.style.ThemeOverlay_Rafiq_Accent_Jade
            Accent.SCIENCE_BLUE -> if (dark) R.style.ThemeOverlay_Rafiq_Accent_ScienceBlue_Dark else R.style.ThemeOverlay_Rafiq_Accent_ScienceBlue
            Accent.FIREBRICK -> if (dark) R.style.ThemeOverlay_Rafiq_Accent_Firebrick_Dark else R.style.ThemeOverlay_Rafiq_Accent_Firebrick
            Accent.NEUTRAL -> if (dark) R.style.ThemeOverlay_Rafiq_Accent_Neutral_Dark else R.style.ThemeOverlay_Rafiq_Accent_Neutral
            Accent.DEEP_SKY_BLUE -> if (dark) R.style.ThemeOverlay_Rafiq_Accent_DeepSkyBlue_Dark else R.style.ThemeOverlay_Rafiq_Accent_DeepSkyBlue
        }
    }

    /**
     * The two system bars in the colour of the theme he chose, named by him: silver on the light
     * theme, charcoal on the dark one, and pure black on the black one. They are the app's own
     * surfaces, not the system's default, so the bars read as part of the page.
     */
    fun paintSystemBars(activity: android.app.Activity) {
        val prefs = Prefs(activity)
        val dark = when (prefs.theme) {
            ThemeMode.LIGHT -> false
            ThemeMode.CHARCOAL, ThemeMode.AMOLED -> true
            ThemeMode.SYSTEM -> systemIsDark(activity)
        }
        val colour = when {
            prefs.theme == ThemeMode.AMOLED -> 0xFF000000.toInt()
            dark -> androidx.core.content.ContextCompat.getColor(activity, R.color.charcoal_bg)
            else -> androidx.core.content.ContextCompat.getColor(activity, R.color.paper_bg)
        }
        runCatching {
            activity.window.statusBarColor = colour
            activity.window.navigationBarColor = colour
        }
        // The icons on the bars are drawn for the surface under them: dark ink on silver, light ink
        // on charcoal and black.
        runCatching {
            val controller = androidx.core.view.WindowCompat.getInsetsController(activity.window, activity.window.decorView)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }

    fun applyTheme(activity: AppCompatActivity) {
        val prefs = Prefs(activity)
        activity.setTheme(R.style.Theme_Rafiq)
        val dark = isDark(prefs, systemIsDark(activity))
        if (dark) {
            when (prefs.theme) {
                ThemeMode.AMOLED -> activity.theme.applyStyle(R.style.ThemeOverlay_Rafiq_Amoled, true)
                else -> activity.theme.applyStyle(R.style.ThemeOverlay_Rafiq_Charcoal, true)
            }
        }
        activity.theme.applyStyle(accentStyle(prefs, dark), true)
    }

    /**
     * The page colour of the theme that is saved, read from the preference rather than from a context
     * built from it, so a window can be painted the colour it is about to become before it rebuilds.
     */
    fun pageColour(context: Context): Int {
        val prefs = Prefs(context)
        val dark = when (prefs.theme) {
            ThemeMode.LIGHT -> false
            ThemeMode.CHARCOAL, ThemeMode.AMOLED -> true
            ThemeMode.SYSTEM -> systemIsDark(context)
        }
        return androidx.core.content.ContextCompat.getColor(
            context, if (dark) R.color.charcoal_bg else R.color.paper_bg
        )
    }

    /**
     * Puts the language, the density and the text size on the activity's own resources, in place, so
     * the window can be built again from them without the activity being recreated. The base values
     * are read from the application's configuration, so a second change does not compound the first.
     */
    @Suppress("DEPRECATION")
    fun applyLiveResources(activity: AppCompatActivity) {
        val prefs = Prefs(activity)
        val base = activity.applicationContext.resources.configuration
        val config = Configuration(base)
        val locale = when (prefs.lang) {
            AppLang.ARABIC -> java.util.Locale("ar")
            AppLang.ENGLISH -> java.util.Locale.ENGLISH
            AppLang.SYSTEM -> java.util.Locale.getDefault()
        }
        config.setLocale(locale)
        val factor = when (prefs.density) {
            1 -> DENSITY_EXPANDED
            2 -> DENSITY_MEDIUM
            3 -> DENSITY_COMPACT
            else -> 1f
        }
        config.densityDpi = (base.densityDpi * factor).toInt()
        config.fontScale = (prefs.appTextScale.coerceIn(80, 130)) / 100f
        // The direction travels with the language, not with the next launch: the configuration is
        // told which way the new locale reads, and the process default follows it, so everything
        // that resolves a direction or formats a date resolves it for the language now in force.
        config.setLayoutDirection(locale)
        java.util.Locale.setDefault(locale)
        activity.resources.updateConfiguration(config, activity.resources.displayMetrics)
        // The text helpers keep their own copies of these choices; they follow the same change.
        Dates.forceArabic = when (prefs.lang) {
            AppLang.ARABIC -> true
            AppLang.ENGLISH -> false
            AppLang.SYSTEM -> null
        }
        TimeFmt.westernNumerals = prefs.numeralsWestern
        TimeFmt.use24Hour = prefs.timeFormat24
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
        val scale = (prefs.appTextScale.coerceIn(80, 130)) / 100f
        if (factor == 1f && scale == 1f) return base
        val config = Configuration(base.resources.configuration)
        if (factor != 1f) config.densityDpi = (config.densityDpi * factor).toInt()
        config.fontScale = scale
        return base.createConfigurationContext(config)
    }
}
