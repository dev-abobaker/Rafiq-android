package com.abobakerahmed.rafiq

import android.app.Application
import com.abobakerahmed.rafiq.core.Notifications
import com.abobakerahmed.rafiq.core.PrayerScheduler
import com.abobakerahmed.rafiq.core.AppLang
import com.abobakerahmed.rafiq.core.Dates
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.TimeFmt
import com.abobakerahmed.rafiq.core.ThemeManager

class RafiqApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val prefs = Prefs(this)
        Dates.forceArabic = when (prefs.lang) {
            AppLang.ARABIC -> true
            AppLang.ENGLISH -> false
            AppLang.SYSTEM -> null
        }
        TimeFmt.westernNumerals = prefs.numeralsWestern
        TimeFmt.use24Hour = prefs.timeFormat24
        Dates.gregPattern = prefs.gregFormat
        Dates.gregCustom = prefs.gregCustom
        Dates.hijriStyle = prefs.hijriFormat
        ThemeManager.applyLanguage(prefs)
        ThemeManager.applyNightMode(Prefs(this))
        // 2.9: the alert tone default is the رفيق tone. An install still carrying the old default
        // chime is moved once; a tone he picked himself is left alone.
        if (!prefs.sp.getBoolean("tone_default_29", false)) {
            prefs.sp.edit().putBoolean("tone_default_29", true).apply()
        }
        // 3.0.3: his own recordings are the defaults for these three slots. An install still
        // carrying the old default is moved once; a sound he picked himself is left alone.
        if (!prefs.sp.getBoolean("sounds_default_303", false)) {
            val store = com.abobakerahmed.rafiq.core.SoundStore
            if (prefs.soundPrePrayer == "bundled:chime" || prefs.soundPrePrayer == "bundled:pre_prayer") prefs.soundPrePrayer = store.BUNDLED_PRE_SALLATI
            if (prefs.soundIqama == "bundled:iqama") prefs.soundIqama = store.BUNDLED_IQAMA_HUSARY
            if (prefs.soundAdhkar == "bundled:adhkar") prefs.soundAdhkar = store.BUNDLED_ADHKAR_ALERT
            prefs.sp.edit().putBoolean("sounds_default_303", true).apply()
        }
        // 3.1: the bundled set was cut to his own list, so an install still pointing at a sound
        // that no longer ships is moved to the sound that took its place.
        if (!prefs.sp.getBoolean("sounds_pruned_31", false)) {
            val store = com.abobakerahmed.rafiq.core.SoundStore
            val moved = mapOf(
                "bundled:chime" to store.BUNDLED_RAFIQ,
                "bundled:pre_prayer" to store.BUNDLED_PRE_SALLATI,
                "bundled:adhkar" to store.BUNDLED_ADHKAR_ALERT,
                "bundled:iqama" to store.BUNDLED_IQAMA_HUSARY,
                "bundled:afasy_fajr" to store.BUNDLED_FAJR_ALAFASY,
                "bundled:hamathani" to store.BUNDLED_QATAMI
            )
            for ((from, to) in moved) {
                if (prefs.soundGeneral == from) prefs.soundGeneral = to
                if (prefs.soundFajr == from) prefs.soundFajr = to
                if (prefs.soundOther == from) prefs.soundOther = to
                if (prefs.soundPrePrayer == from) prefs.soundPrePrayer = to
                if (prefs.soundIqama == from) prefs.soundIqama = to
                if (prefs.soundAdhkar == from) prefs.soundAdhkar = to
                if (prefs.soundDua == from) prefs.soundDua = to
                if (prefs.soundSalawat == from) prefs.soundSalawat = to
                if (prefs.soundQiyam == from) prefs.soundQiyam = to
            }
            prefs.sp.edit().putBoolean("sounds_pruned_31", true).apply()
        }
        // 2.9: the transparency percentage now means how much shows through, so a stored value is
        // flipped once to keep the screen looking the way it did before the fix.
        if (!prefs.sp.getBoolean("opacity_flipped_29", false)) {
            for (scope in listOf("adhan", "alarm")) {
                val key = "screen_" + scope + "_opacity"
                if (prefs.sp.contains(key)) {
                    prefs.sp.edit().putInt(key, 100 - prefs.sp.getInt(key, 100)).apply()
                }
            }
            prefs.sp.edit().putBoolean("opacity_flipped_29", true).apply()
        }
        Notifications.ensureChannels(this)
        PrayerScheduler.arm(this)
    }
}
