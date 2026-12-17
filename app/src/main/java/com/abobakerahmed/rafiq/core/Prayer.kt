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
}

enum class ThemeMode { SYSTEM, LIGHT, CHARCOAL, AMOLED }

enum class Accent(@StringRes val label: Int, val colorRes: Int, val colorResDark: Int) {
    GOLD(R.string.accent_gold, R.color.gold, R.color.gold_light),
    EMERALD(R.string.accent_emerald, R.color.emerald, R.color.emerald_light),
    YELLOW(R.string.accent_yellow, R.color.yellow, R.color.yellow_light),
    RED(R.string.accent_red, R.color.red, R.color.red_light),
    BLUE(R.string.accent_blue, R.color.blue, R.color.blue_light),
    SILVER(R.string.accent_silver, R.color.silver, R.color.silver_light),
    TEAL(R.string.accent_teal, R.color.teal, R.color.teal_light)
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
