package com.abobakerahmed.rafiq.core

import androidx.annotation.StringRes
import com.abobakerahmed.rafiq.R

/** The five prayers plus sunrise, which is shown for reference and has no adhan. */
enum class Prayer(@StringRes val label: Int) {
    FAJR(R.string.prayer_fajr),
    SUNRISE(R.string.prayer_sunrise),
    DHUHR(R.string.prayer_dhuhr),
    ASR(R.string.prayer_asr),
    MAGHRIB(R.string.prayer_maghrib),
    ISHA(R.string.prayer_isha);

    val hasAdhan: Boolean get() = this != SUNRISE

    companion object {
        /**
         * The name a prayer is shown under on a given day: on Friday, Dhuhr is «الجمعة». Only the
         * name changes; the time is Dhuhr's own.
         */
        fun displayLabel(
            context: android.content.Context,
            prayer: Prayer,
            day: java.util.Calendar = java.util.Calendar.getInstance()
        ): String = if (prayer == DHUHR && day.get(java.util.Calendar.DAY_OF_WEEK) == java.util.Calendar.FRIDAY) {
            context.getString(com.abobakerahmed.rafiq.R.string.prayer_jumuah)
        } else {
            context.getString(prayer.label)
        }
    }
}

enum class ThemeMode { SYSTEM, LIGHT, CHARCOAL, AMOLED }

enum class Accent(
    @StringRes val label: Int,
    /** The accent on a light surface: the same hue, darkened until it carries white text. */
    val colorRes: Int,
    /** The accent on a dark surface: the exact colour of the palette. */
    val colorResDark: Int,
    /** The foreground that sits on the light-mode accent. */
    val onRes: Int,
    /** The foreground that sits on the dark-mode accent. */
    val onResDark: Int
) {
    GOLD(R.string.accent_gold, R.color.gold, R.color.gold_dark, R.color.gold_on, R.color.gold_on_dark),
    CREAM(R.string.accent_cream, R.color.cream, R.color.cream_dark, R.color.cream_on, R.color.cream_on_dark),
    TEAL(R.string.accent_teal, R.color.teal, R.color.teal_dark, R.color.teal_on, R.color.teal_on_dark),
    JADE(R.string.accent_jade, R.color.jade, R.color.jade_dark, R.color.jade_on, R.color.jade_on_dark),
    SCIENCE_BLUE(
        R.string.accent_science_blue, R.color.science_blue, R.color.science_blue_dark,
        R.color.science_blue_on, R.color.science_blue_on_dark
    ),
    FIREBRICK(
        R.string.accent_firebrick, R.color.firebrick, R.color.firebrick_dark,
        R.color.firebrick_on, R.color.firebrick_on_dark
    ),
    /** The neutral entry: charcoal on a light theme, silver on a dark one, named for its own mode. */
    NEUTRAL(R.string.accent_charcoal, R.color.neutral, R.color.neutral_dark, R.color.neutral_on, R.color.neutral_on_dark),
    DEEP_SKY_BLUE(
        R.string.accent_deep_sky_blue, R.color.deep_sky_blue, R.color.deep_sky_blue_dark,
        R.color.deep_sky_blue_on, R.color.deep_sky_blue_on_dark
    )
}

enum class AppLang { SYSTEM, ARABIC, ENGLISH }

enum class Madhab { SHAFI, HANAFI }

enum class HighLat { NONE, MIDDLE_OF_NIGHT, ONE_SEVENTH }

/** Calculation methods, following the widely used PrayTimes parameter set. */
enum class CalcMethod(
    @StringRes val label: Int,
    val fajrAngle: Double,
    val ishaAngle: Double,
    val ishaMinutes: Int = 0,
    val maghribMinutes: Int = 0
) {
    MWL(R.string.method_mwl, 18.0, 17.0),
    ISNA(R.string.method_isna, 15.0, 15.0),
    EGYPT(R.string.method_egypt, 19.5, 17.5),
    MAKKAH(R.string.method_makkah, 18.5, 0.0, ishaMinutes = 90),
    KARACHI(R.string.method_karachi, 18.0, 18.0),
    DUBAI(R.string.method_dubai, 18.2, 18.2),
    KUWAIT(R.string.method_kuwait, 18.0, 17.5),
    QATAR(R.string.method_qatar, 18.0, 0.0, ishaMinutes = 90),
    SINGAPORE(R.string.method_singapore, 20.0, 18.0),
    TURKEY(R.string.method_turkey, 18.0, 17.0),
    TEHRAN(R.string.method_tehran, 17.7, 14.0, maghribMinutes = 4),
    JAFARI(R.string.method_jafari, 16.0, 14.0, maghribMinutes = 4),
    FRANCE(R.string.method_france, 12.0, 12.0),
    RUSSIA(R.string.method_russia, 16.0, 15.0),
    MOONSIGHTING(R.string.method_moonsighting, 18.0, 18.0);

    companion object {
        fun from(name: String?): CalcMethod = entries.firstOrNull { it.name == name } ?: EGYPT
    }
}
