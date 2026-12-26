package com.abobakerahmed.rafiq.core

import android.content.Context
import android.content.SharedPreferences

/** Everything the app remembers, in one place. */
class Prefs(context: Context) {

    private val app: Context = context.applicationContext

    val sp: SharedPreferences =
        app.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /**
     * The app's accent as the theme draws it: the light shade on a light theme, the dark one on a
     * dark theme. One place resolves it, so nothing has to carry a hardcoded gold.
     */
    /** The accent the widget paints: its own gold when the app accent is gold, the accent otherwise. */
    fun widgetAccentColour(dark: Boolean): Int =
        if (accent == Accent.GOLD) WidgetColours.gold(app, dark) else accentColour(dark)

    fun accentColour(dark: Boolean): Int = androidx.core.content.ContextCompat.getColor(
        app, if (dark) accent.colorResDark else accent.colorRes
    )

    init {
        // A position written as 0/0 by an older import is cleared here, so the app falls back to
        // the city instead of showing 0.0000 for ever.
        if (latitude == 0f && longitude == 0f) {
            sp.edit().remove("lat").remove("lon").apply()
        }
        // The widget's automatic colours keep their own values: the accent, the text and the frame
        // resolve one way and the background the other, as he set out. Nothing is migrated here.
        // First run, and after the app's data is cleared: the defaults are his own settings, taken
        // from the backup he sent, not whatever the code happened to start with.
        // Only a file with nothing in it is a first run. A phone that already holds his settings
        // never has the Cairo default written over its own position.
        val firstRun = sp.all.isEmpty() && !sp.getBoolean(KEY_DEFAULTS_APPLIED, false)
        if (firstRun) {
            val json = runCatching {
                context.applicationContext.assets.open("defaults.json")
                    .bufferedReader().use { it.readText() }
            }.getOrNull()
            if (json != null && SettingsBackup.apply(this, json)) {
                sp.edit().putBoolean(KEY_DEFAULTS_APPLIED, true).apply()
            }
        }
    }

    var theme: ThemeMode
        get() = enumOf(sp.getString(KEY_THEME, null), ThemeMode.SYSTEM)
        set(v) = sp.edit().putString(KEY_THEME, v.name).apply()

    var accent: Accent
        get() = enumOf(sp.getString(KEY_ACCENT, null), Accent.GOLD)
        set(v) = sp.edit().putString(KEY_ACCENT, v.name).apply()

    /** The id Android's DownloadManager gave the update download, or -1 when there is none. */
    var updateDownloadId: Long
        get() = sp.getLong("update_download_id", -1L)
        set(v) = sp.edit().putLong("update_download_id", v).apply()

    /** The accent name exactly as it was saved, even if the palette no longer offers it. */
    val accentName: String?
        get() = sp.getString(KEY_ACCENT, null)

    var lang: AppLang
        get() = enumOf(sp.getString(KEY_LANG, null), AppLang.ARABIC)
        set(v) = sp.edit().putString(KEY_LANG, v.name).apply()

    /** One numeral system for the whole app; eastern digits by default in Arabic. */
    var numeralsWestern: Boolean
        get() = sp.getBoolean(KEY_NUMERALS_WESTERN, true)
        set(v) = sp.edit().putBoolean(KEY_NUMERALS_WESTERN, v).apply()

    /** Display density: 0 device default, 1 expanded, 2 medium, 3 compact. */
    var density: Int
        get() = sp.getInt(KEY_DENSITY, 0)
        set(v) = sp.edit().putInt(KEY_DENSITY, v).apply()

    var compact: Boolean
        get() = density == 3
        set(v) { density = if (v) 3 else 2 }

    var method: CalcMethod
        get() = CalcMethod.from(sp.getString(KEY_METHOD, null))
        set(v) = sp.edit().putString(KEY_METHOD, v.name).apply()

    var madhab: Madhab
        get() = enumOf(sp.getString(KEY_MADHAB, null), Madhab.SHAFI)
        set(v) = sp.edit().putString(KEY_MADHAB, v.name).apply()

    var highLat: HighLat
        get() = enumOf(sp.getString(KEY_HIGHLAT, null), HighLat.NONE)
        set(v) = sp.edit().putString(KEY_HIGHLAT, v.name).apply()

    /** The ground the place stands on, in metres above sea level: it moves sunrise and sunset. */
    var elevation: Int
        get() = sp.getInt("elevation", 0).coerceIn(0, 4000)
        set(v) = sp.edit().putInt("elevation", v.coerceIn(0, 4000)).apply()

    var hijriOffset: Int
        get() = sp.getInt(KEY_HIJRI_OFFSET, 0)
        set(v) = sp.edit().putInt(KEY_HIJRI_OFFSET, v).apply()

    var timeFormat24: Boolean
        get() = sp.getBoolean(KEY_TIME_24, false)
        set(v) = sp.edit().putBoolean(KEY_TIME_24, v).apply()

    var gregFormat: Int
        get() = sp.getInt(KEY_GREG_FORMAT, 0)
        set(v) = sp.edit().putInt(KEY_GREG_FORMAT, v).apply()

    var hijriFormat: Int
        get() = sp.getInt(KEY_HIJRI_FORMAT, 0)
        set(v) = sp.edit().putInt(KEY_HIJRI_FORMAT, v).apply()

    /** Which calendar leads the calendar card: 0 Gregorian first, 1 Hijri first, 2 Hijri only, 3 Gregorian only. */
    var calendarMode: Int
        get() = sp.getInt(KEY_CALENDAR_MODE, 0)
        set(v) = sp.edit().putInt(KEY_CALENDAR_MODE, v).apply()

    /** The look of one full-screen scope, read by [ScreenStyle]: "adhan" or "alarm". */
    fun screenInt(scope: String, key: String, fallback: Int): Int =
        sp.getInt("screen_" + scope + "_" + key, fallback)

    fun setScreenInt(scope: String, key: String, value: Int) {
        sp.edit().putInt("screen_" + scope + "_" + key, value).apply()
    }

    fun screenBool(scope: String, key: String, fallback: Boolean): Boolean =
        sp.getBoolean("screen_" + scope + "_" + key, fallback)

    fun setScreenBool(scope: String, key: String, value: Boolean) {
        sp.edit().putBoolean("screen_" + scope + "_" + key, value).apply()
    }

    /** What the volume keys do on the adhan and alarm screens: 0 nothing, 1 stop, 2 mute, 3 snooze, 4 ignore. */
    var volumeAction: Int
        get() = sp.getInt("volume_action", 0)
        set(v) = sp.edit().putInt("volume_action", v).apply()

    /** Whether the per-phone instructions are open. Folded by default. */
    var oemOpen: Boolean
        get() = sp.getBoolean("oem_open", false)
        set(v) = sp.edit().putBoolean("oem_open", v).apply()

    /** Whether the selected day's occasions are open under their own header. */
    /**
     * Which occasions the calendar's own card shows: 0 hides them all, 1 today's, 2 the weekly ones,
     * 3 the monthly ones, 4 the yearly ones, 5 all of them. Hidden by default, as he asked.
     */
    var calendarOccasionFilter: Int
        get() = sp.getInt("calendar_occasion_filter", 0)
        set(v) = sp.edit().putInt("calendar_occasion_filter", v).apply()

    /** The tab he was on, and where the settings page was scrolled: both survive the process. */
    var lastTabId: Int
        get() = sp.getInt("last_tab_id", 0)
        set(v) = sp.edit().putInt("last_tab_id", v).apply()

    var lastSettingsScroll: Int
        get() = sp.getInt("last_settings_scroll", 0)
        set(v) = sp.edit().putInt("last_settings_scroll", v).apply()

    /** Whether the month's occasions are folded under their header. Folded to begin with. */
    var occasionsCollapsed: Boolean
        get() = sp.getBoolean(KEY_OCCASIONS_COLLAPSED, true)
        set(v) = sp.edit().putBoolean(KEY_OCCASIONS_COLLAPSED, v).apply()

    /** When on, turning a prayer's alert off asks first, so a stray tap cannot silence a prayer. */
    var confirmAlertOff: Boolean
        get() = sp.getBoolean(KEY_CONFIRM_ALERT_OFF, false)
        set(v) = sp.edit().putBoolean(KEY_CONFIRM_ALERT_OFF, v).apply()

    fun adhkarFavourites(): Set<String> =
        sp.getStringSet(KEY_ADHKAR_FAVOURITES, emptySet()) ?: emptySet()

    /** Returns the new state of the dhikr: true when it is now a favourite. */
    fun toggleAdhkarFavourite(id: String): Boolean {
        val current = adhkarFavourites().toMutableSet()
        val now = if (current.remove(id)) false else {
            current.add(id)
            true
        }
        sp.edit().putStringSet(KEY_ADHKAR_FAVOURITES, current).apply()
        return now
    }

    /** The adhkar page shows only the favourites. */
    var adhkarFavouritesOnly: Boolean
        get() = sp.getBoolean(KEY_ADHKAR_FAVOURITES_ONLY, false)
        set(v) = sp.edit().putBoolean(KEY_ADHKAR_FAVOURITES_ONLY, v).apply()

    var appFont: Int
        // The app's own face list is the same six as every other setting, so «خط أميري قرآن» and
        // «خط التطبيق» must survive the read-back too. Clamping at the fourth turned both into
        // «ريدكس برو» the moment the page reloaded.
        get() = sp.getInt(KEY_APP_FONT, 0).let {
            if (it in 0..com.abobakerahmed.rafiq.ui.Fonts.FONT_LAST) it else 0
        }
        set(v) = sp.edit().putInt(KEY_APP_FONT, v).apply()

    /** A font file the user brought from the phone, copied into app storage. */
    var fontFile: String
        get() = sp.getString(KEY_FONT_FILE, "") ?: ""
        set(v) = sp.edit().putString(KEY_FONT_FILE, v).apply()

    var soundDua: String
        get() = sp.getString(KEY_SOUND_DUA, SoundStore.BUNDLED_DUA_AFTER_ADHAN)!!
        set(v) = sp.edit().putString(KEY_SOUND_DUA, v).apply()

    var soundSalawat: String
        get() = sp.getString(KEY_SOUND_SALAWAT, SoundStore.BUNDLED_SALAWAT)!!
        set(v) = sp.edit().putString(KEY_SOUND_SALAWAT, v).apply()

    var soundQiyam: String
        get() = sp.getString(KEY_SOUND_QIYAM, SoundStore.BUNDLED_QIYAM)!!
        set(v) = sp.edit().putString(KEY_SOUND_QIYAM, v).apply()

    var salawatEnabled: Boolean
        get() = sp.getBoolean(KEY_SALAWAT_ON, false)
        set(v) = sp.edit().putBoolean(KEY_SALAWAT_ON, v).apply()

    /** How many times the salawat is said in a day, 1 to 24: the picker's own range. */
    var salawatTimes: Int
        get() = sp.getInt(KEY_SALAWAT_TIMES, 1).coerceIn(1, 24)
        set(v) = sp.edit().putInt(KEY_SALAWAT_TIMES, v.coerceIn(1, 24)).apply()

    /** A window the salawat stays silent in, in minutes from midnight; it may cross midnight. */
    var salawatQuietOn: Boolean
        get() = sp.getBoolean(KEY_SALAWAT_QUIET_ON, false)
        set(v) = sp.edit().putBoolean(KEY_SALAWAT_QUIET_ON, v).apply()

    var salawatQuietFrom: Int
        get() = sp.getInt(KEY_SALAWAT_QUIET_FROM, 22 * 60).coerceIn(0, 1439)
        set(v) = sp.edit().putInt(KEY_SALAWAT_QUIET_FROM, v.coerceIn(0, 1439)).apply()

    var salawatQuietTo: Int
        get() = sp.getInt(KEY_SALAWAT_QUIET_TO, 8 * 60).coerceIn(0, 1439)
        set(v) = sp.edit().putInt(KEY_SALAWAT_QUIET_TO, v.coerceIn(0, 1439)).apply()

    /** True when that minute of the day falls inside the silent window, midnight included. */
    fun salawatQuiet(minuteOfDay: Int): Boolean {
        if (!salawatQuietOn) return false
        val from = salawatQuietFrom
        val to = salawatQuietTo
        if (from == to) return false
        return if (from < to) minuteOfDay in from until to else minuteOfDay >= from || minuteOfDay < to
    }

    /** The days it runs: bit 0 is Monday and bit 6 is Sunday, so 127 is every day. */
    var salawatDays: Int
        get() = sp.getInt(KEY_SALAWAT_DAYS, 0x7F) and 0x7F
        set(v) = sp.edit().putInt(KEY_SALAWAT_DAYS, v and 0x7F).apply()

    /** The tafsir's face: the same four choices the other font settings offer, Uthmani first. */
    var tafsirFace: Int
        get() = sp.getInt(KEY_TAFSIR_FACE, 1)
        set(v) = sp.edit().putInt(KEY_TAFSIR_FACE, v).apply()

    /** Text size percentage for the tafsir page, 100 = the size it ships with. */
    var tafsirTextScale: Int
        get() = sp.getInt(KEY_TAFSIR_SCALE, 100)
        set(v) = sp.edit().putInt(KEY_TAFSIR_SCALE, v).apply()

    /** The adhkar alerts: one master switch, then a mode and a time for each of the four groups. */
    var adhkarAlertsOn: Boolean
        get() = sp.getBoolean("adhkar_alerts_on", false)
        set(v) = sp.edit().putBoolean("adhkar_alerts_on", v).apply()

    fun adhkarMode(group: String): Int = sp.getInt("adhkar_mode_" + group, 0)
    fun setAdhkarMode(group: String, value: Int) = sp.edit().putInt("adhkar_mode_" + group, value).apply()
    fun adhkarMinute(group: String): Int = sp.getInt("adhkar_minute_" + group, 6 * 60 + 30)
    fun setAdhkarMinute(group: String, value: Int) = sp.edit().putInt("adhkar_minute_" + group, value).apply()
    fun adhkarOffset(group: String): Int = sp.getInt("adhkar_offset_" + group, 30)
    fun setAdhkarOffset(group: String, value: Int) = sp.edit().putInt("adhkar_offset_" + group, value).apply()

    /** Which prayer, or sun event, an adhkar alert hangs off: «all», a prayer name, «sunrise» or «duha». */
    fun adhkarTarget(group: String): String = sp.getString("adhkar_target_" + group, "all") ?: "all"
    fun setAdhkarTarget(group: String, value: String) =
        sp.edit().putString("adhkar_target_" + group, value).apply()

    /** The fasting alerts: one master switch, then a mode and a time for each of the five fasts. */
    var fastingAlertsOn: Boolean
        get() = sp.getBoolean("fasting_alerts_on", false)
        set(v) = sp.edit().putBoolean("fasting_alerts_on", v).apply()

    fun fastingMode(key: String): Int = sp.getInt("fasting_mode_" + key, 0)
    fun setFastingMode(key: String, value: Int) = sp.edit().putInt("fasting_mode_" + key, value).apply()
    fun fastingMinute(key: String): Int = sp.getInt("fasting_minute_" + key, 60)
    fun setFastingMinute(key: String, value: Int) = sp.edit().putInt("fasting_minute_" + key, value).apply()

    /** Which prayer a fasting alert follows, when it follows one. */
    fun fastingTarget(key: String): String = sp.getString("fasting_target_" + key, "isha") ?: "isha"
    fun setFastingTarget(key: String, value: String) = sp.edit().putString("fasting_target_" + key, value).apply()

    /** How many minutes from that prayer the fasting alert rings. */
    fun fastingOffset(key: String): Int = sp.getInt("fasting_offset_" + key, 60)
    fun setFastingOffset(key: String, value: Int) = sp.edit().putInt("fasting_offset_" + key, value).apply()

    /** The sound the fasting alert rings with: the suhoor tone until he picks another. */
    var soundFasting: String
        get() = sp.getString(KEY_SOUND_FASTING, SoundStore.BUNDLED_SUHOOR)!!
        set(v) = sp.edit().putString(KEY_SOUND_FASTING, v).apply()

    var mushafFont: Int
        get() = sp.getInt(KEY_MUSHAF_FONT, 0)
        set(v) = sp.edit().putInt(KEY_MUSHAF_FONT, v).apply()

    /** The adhkar face, independent of the app and the mushaf. */
    var adhkarFont: Int
        // The adhkar face accepts «خط التطبيق» as well as the four faces, so the range runs to the
        // app-font id. Clamping it at the fourth was why that choice never stuck: it was written and
        // then read back as «العثماني».
        get() = sp.getInt(KEY_ADHKAR_FONT, 1).let {
            if (it in 0..com.abobakerahmed.rafiq.ui.Fonts.FONT_LAST) it else 1
        }
        set(v) = sp.edit().putInt(KEY_ADHKAR_FONT, v).apply()

    /** Text size percentages, 100 = the size the app ships with. */
    var appTextScale: Int
        get() = sp.getInt(KEY_APP_TEXT_SCALE, 100).coerceIn(80, 130)
        set(v) = sp.edit().putInt(KEY_APP_TEXT_SCALE, v.coerceIn(80, 130)).apply()

    var mushafTextScale: Int
        get() = sp.getInt(KEY_MUSHAF_TEXT_SCALE, 100)
        set(v) = sp.edit().putInt(KEY_MUSHAF_TEXT_SCALE, v).apply()

    /**
     * The printed page's own size. It is a separate number on purpose: he set 120% in the free
     * view, switched to the printed mushaf and found the printed page carrying that zoom and
     * stretched, so the two modes now keep their own value and print starts at its normal 100%.
     */
    var mushafPrintScale: Int
        get() = sp.getInt(KEY_MUSHAF_PRINT_SCALE, 100)
        set(v) = sp.edit().putInt(KEY_MUSHAF_PRINT_SCALE, v).apply()

    var adhkarTextScale: Int
        get() = sp.getInt(KEY_ADHKAR_TEXT_SCALE, 100)
        set(v) = sp.edit().putInt(KEY_ADHKAR_TEXT_SCALE, v).apply()

    /** The widget's own display choices, independent of the app screens. */
    var widgetShowRemaining: Boolean
        get() = sp.getBoolean(KEY_WIDGET_REMAINING, true)
        set(v) = sp.edit().putBoolean(KEY_WIDGET_REMAINING, v).apply()

    var widgetShowDate: Boolean
        get() = sp.getBoolean(KEY_WIDGET_DATE, true)
        set(v) = sp.edit().putBoolean(KEY_WIDGET_DATE, v).apply()

    var widgetShowHijri: Boolean
        get() = sp.getBoolean(KEY_WIDGET_HIJRI, true)
        set(v) = sp.edit().putBoolean(KEY_WIDGET_HIJRI, v).apply()

    var widgetShowCountdown: Boolean
        get() = sp.getBoolean(KEY_WIDGET_COUNTDOWN, true)
        set(v) = sp.edit().putBoolean(KEY_WIDGET_COUNTDOWN, v).apply()

    var widgetShowLocation: Boolean
        get() = sp.getBoolean(KEY_WIDGET_LOCATION, true)
        set(v) = sp.edit().putBoolean(KEY_WIDGET_LOCATION, v).apply()

    var widgetShowProgress: Boolean
        get() = sp.getBoolean(KEY_WIDGET_PROGRESS, true)
        set(v) = sp.edit().putBoolean(KEY_WIDGET_PROGRESS, v).apply()

    var widgetShowPrayers: Boolean
        get() = sp.getBoolean(KEY_WIDGET_PRAYERS, true)
        set(v) = sp.edit().putBoolean(KEY_WIDGET_PRAYERS, v).apply()

    /** The widget's own colours, independent of the app theme. */
    var widgetTextColor: Int
        get() = sp.getInt(KEY_WIDGET_TEXT_COLOR, 0xFFF2F2F2.toInt())
        set(v) = sp.edit().putInt(KEY_WIDGET_TEXT_COLOR, v).apply()

    var widgetBgColor: Int
        get() = sp.getInt(KEY_WIDGET_BG_COLOR, 0xFF1A1A1A.toInt())
        set(v) = sp.edit().putInt(KEY_WIDGET_BG_COLOR, v).apply()

    /** How transparent the widget's own background is: 0 is solid, 100 is invisible. */
    var widgetOpacity: Int
        get() = sp.getInt(KEY_WIDGET_OPACITY, 100).coerceIn(0, 100)
        set(v) = sp.edit().putInt(KEY_WIDGET_OPACITY, v.coerceIn(0, 100)).apply()

    var widgetBlur: Boolean
        get() = sp.getBoolean(KEY_WIDGET_BLUR, false)
        set(v) = sp.edit().putBoolean(KEY_WIDGET_BLUR, v).apply()

    var widgetBorder: Boolean
        get() = sp.getBoolean(KEY_WIDGET_BORDER, true)
        set(v) = sp.edit().putBoolean(KEY_WIDGET_BORDER, v).apply()

    /** The widget card's corner radius as a percent of half the shorter side, 0 to 100. */
    var widgetRadiusPct: Int
        get() = sp.getInt("widget_radius_pct", 22)
        set(value) = sp.edit().putInt("widget_radius_pct", value.coerceIn(0, 100)).apply()

    /** The colour of the card's border, alpha included. */
    var widgetBorderColor: Int
        get() = sp.getInt("widget_border_color", 0x40FFFFFF)
        set(value) = sp.edit().putInt("widget_border_color", value).apply()

    /** The card's border thickness as a percent of the old 1dp line, 0 to 100. */
    var widgetBorderPct: Int
        get() = sp.getInt("widget_border_pct", 30)
        set(value) = sp.edit().putInt("widget_border_pct", value.coerceIn(0, 100)).apply()

    /** What a tap on the widget does: 0 nothing, 1 the app, 2 the widget settings, 3 refresh. */
    var widgetTapAction: Int
        get() = sp.getInt("widget_tap_action", 1).coerceIn(0, 3)
        set(value) = sp.edit().putInt("widget_tap_action", value.coerceIn(0, 3)).apply()

    /** The colour the widget marks the current prayer with. */
    var widgetAccent: Int
        get() = sp.getInt("widget_accent", WidgetColours.ACCENT)
        set(value) = sp.edit().putInt("widget_accent", value).apply()

    /** Text size in percent of the widget's own default. */
    var widgetTextScale: Int
        get() = sp.getInt(KEY_WIDGET_TEXT_SCALE, 100).coerceIn(70, 140)
        set(v) = sp.edit().putInt(KEY_WIDGET_TEXT_SCALE, v.coerceIn(70, 140)).apply()

    /** The widget's face: 0 is the app's own Readex Pro, 1 is the phone's font. */
    /** The last failure inside a widget update, shown in the widget settings for diagnosis. */
    var lastWidgetError: String
        get() = sp.getString("widget_error", "") ?: ""
        set(v) = sp.edit().putString("widget_error", v).apply()

    /** What the last widget update actually sent, and when: the phone's own answer to «is it alive». */
    var widgetLastUpdate: String
        get() = sp.getString("widget_last_update", "") ?: ""
        set(v) = sp.edit().putString("widget_last_update", v).apply()

    /** The launcher icon he chose: an index into [AppIcon.VARIANTS]. */
    /** What the last icon switch said, empty when it took: the phone's own answer, kept for me. */
    var iconSwitchError: String
        get() = sp.getString("icon_switch_error", "") ?: ""
        set(v) = sp.edit().putString("icon_switch_error", v).apply()

    var appIcon: Int
        get() = sp.getInt("app_icon", 0)
        set(value) = sp.edit().putInt("app_icon", value).apply()

    /** How often the widget redraws itself, in hours. */
    var widgetRefreshHours: Int
        get() = sp.getInt(KEY_WIDGET_REFRESH, 12).coerceIn(1, 24)
        set(v) = sp.edit().putInt(KEY_WIDGET_REFRESH, v.coerceIn(1, 24)).apply()

    /** A custom Gregorian pattern, used when gregFormat is 4. */
    var hijriCustom: String
        get() = sp.getString("hijri_custom", "dd/MM/yyyy") ?: "dd/MM/yyyy"
        set(v) = sp.edit().putString("hijri_custom", v).apply()

    var gregCustom: String
        get() = sp.getString(KEY_GREG_CUSTOM, "dd/MM/yyyy") ?: "dd/MM/yyyy"
        set(v) = sp.edit().putString(KEY_GREG_CUSTOM, v).apply()

    /** The mushaf face: 0 Uthmani (Amiri Quran), 1 the app font, 2 the device font. */
    var mushafFace: Int
        get() = sp.getInt(KEY_MUSHAF_FACE, 1)
        set(v) = sp.edit().putInt(KEY_MUSHAF_FACE, v).apply()

    /**
     * Bit per home row, in the order the home screen lists them now: fajr, sunrise, duha, dhuhr,
     * asr, maghrib, isha, midnight, last third. Masks stored before duha and midnight existed are
     * remapped once by row name, so his own show/hide choices survive the new order.
     */
    var shownMask: Int
        get() {
            val stored = sp.getInt(KEY_SHOWN_MASK, DEFAULT_SHOWN_MASK)
            if (sp.getInt(KEY_SHOWN_ORDER, 1) >= 2) return stored
            val mask = if (stored == 0x7F) DEFAULT_SHOWN_MASK else stored
            val oldOrder = listOf(
                "fajr", "sunrise", "dhuhr", "asr", "maghrib", "isha", "lastthird", "duha", "midnight"
            )
            var remapped = 0
            for ((i, key) in oldOrder.withIndex()) {
                if (mask and (1 shl i) == 0) continue
                val at = ROW_ORDER.indexOf(key)
                if (at >= 0) remapped = remapped or (1 shl at)
            }
            sp.edit().putInt(KEY_SHOWN_MASK, remapped).putInt(KEY_SHOWN_ORDER, 2).apply()
            return remapped
        }
        set(v) = sp.edit().putInt(KEY_SHOWN_MASK, v).putInt(KEY_SHOWN_ORDER, 2).apply()

    /** The licences card is collapsed until he opens it, and the choice is kept. */
    var licencesOpen: Boolean
        get() = sp.getBoolean("licences_open", false)
        set(v) = sp.edit().putBoolean("licences_open", v).apply()

    var vibration: Boolean
        get() = sp.getBoolean(KEY_VIBRATION, true)
        set(v) = sp.edit().putBoolean(KEY_VIBRATION, v).apply()

    var muteDuringPrayer: Boolean
        get() = sp.getBoolean(KEY_MUTE_PRAYER, false)
        set(v) = sp.edit().putBoolean(KEY_MUTE_PRAYER, v).apply()

    /** Per-prayer minute adjustments, keyed by prayer name. */
    fun prayerOffset(p: Prayer): Int = sp.getInt(KEY_PRAYER_OFFSET + p.name, 0)
    fun setPrayerOffset(p: Prayer, v: Int) = sp.edit().putInt(KEY_PRAYER_OFFSET + p.name, v).apply()

    var quranPage: Int
        get() = sp.getInt(KEY_QURAN_PAGE, 1)
        set(v) = sp.edit().putInt(KEY_QURAN_PAGE, v).apply()

    /** Bookmarks as "surah:ayah" to the kind the reader saved it under. */
    fun quranMarks(): Map<String, Int> {
        val raw = sp.getStringSet(KEY_QURAN_MARKS, emptySet()) ?: emptySet()
        val out = LinkedHashMap<String, Int>()
        for (entry in raw) {
            val parts = entry.split(":")
            if (parts.size < 2) continue
            out[parts[0] + ":" + parts[1]] = parts.getOrNull(2)?.toIntOrNull() ?: 0
        }
        return out
    }

    fun setQuranMark(key: String, kind: Int) {
        val raw = (sp.getStringSet(KEY_QURAN_MARKS, emptySet()) ?: emptySet()).toMutableSet()
        raw.removeAll { it.substringBeforeLast(":").substringBeforeLast(":") == key || it == key || it.startsWith(key + ":") }
        raw.add(key + ":" + kind)
        sp.edit().putStringSet(KEY_QURAN_MARKS, raw).apply()
    }

    fun removeQuranMark(key: String) {
        val raw = (sp.getStringSet(KEY_QURAN_MARKS, emptySet()) ?: emptySet()).toMutableSet()
        raw.removeAll { it == key || it.startsWith(key + ":") }
        sp.edit().putStringSet(KEY_QURAN_MARKS, raw).apply()
    }

    /** Today's counts for one adhkar group, keyed by dhikr id. */
    fun adhkarProgress(group: String, day: String): MutableMap<String, Int> {
        val raw = sp.getString(KEY_ADHKAR_PROGRESS + group + "_" + day, null) ?: return mutableMapOf()
        val out = mutableMapOf<String, Int>()
        for (part in raw.split(',')) {
            val bits = part.split(':')
            if (bits.size == 2) bits[1].toIntOrNull()?.let { out[bits[0]] = it }
        }
        return out
    }

    fun setAdhkarProgress(group: String, day: String, counts: Map<String, Int>) {
        val raw = counts.entries.joinToString(",") { it.key + ":" + it.value }
        sp.edit().putString(KEY_ADHKAR_PROGRESS + group + "_" + day, raw).apply()
    }

    var notificationsEnabled: Boolean
        get() = sp.getBoolean(KEY_NOTIFICATIONS, true)
        set(v) = sp.edit().putBoolean(KEY_NOTIFICATIONS, v).apply()

    var preAdhanEnabled: Boolean
        get() = sp.getBoolean(KEY_PRE_ENABLED, false)
        set(v) = sp.edit().putBoolean(KEY_PRE_ENABLED, v).apply()

    /** The settings section he is on, or null when he is not in one. */
    var lastSettingsSection: String?
        get() = sp.getString(KEY_LAST_SECTION, null)
        set(v) = sp.edit().putString(KEY_LAST_SECTION, v).apply()

    /** The name of the font file he loaded, so the row can show it instead of the generic label. */
    var fontFileName: String
        get() = sp.getString(KEY_FONT_FILE_NAME, "") ?: ""
        set(v) = sp.edit().putString(KEY_FONT_FILE_NAME, v).apply()

    /** When the app last started with the picked font file, 0 when there is no trial running. */
    var fontTrialAt: Long
        get() = sp.getLong(KEY_FONT_TRIAL, 0L)
        set(v) = sp.edit().putLong(KEY_FONT_TRIAL, v).apply()

    /** The phone's own density, as the app found it before it scaled anything. */
    var baseDensityDpi: Int
        get() = sp.getInt(KEY_BASE_DENSITY, 0)
        set(v) = sp.edit().putInt(KEY_BASE_DENSITY, v).apply()

    /** Silent at prayer: off until he turns it on. */
    var silentEnabled: Boolean
        get() = sp.getBoolean(KEY_SILENT_ON, false)
        set(v) = sp.edit().putBoolean(KEY_SILENT_ON, v).apply()

    /** The prayers the silence applies to, by the app's own prayer keys. All of them by default. */
    var silentPrayers: Set<String>
        get() = sp.getStringSet(KEY_SILENT_PRAYERS, setOf("fajr", "dhuhr", "asr", "maghrib", "isha")) ?: emptySet()
        set(v) = sp.edit().putStringSet(KEY_SILENT_PRAYERS, v).apply()

    /**
     * How long the silence lasts after this prayer's own adhan. It belongs to the prayer, so each one
     * can have its own length: a short silence after الظهر and a longer one after العشاء.
     */
    fun silentMinutesFor(prayerKey: String): Int = sp.getInt(KEY_SILENT_MINUTES + "_" + prayerKey, 20)

    fun setSilentMinutesFor(prayerKey: String, minutes: Int) =
        sp.edit().putInt(KEY_SILENT_MINUTES + "_" + prayerKey, minutes.coerceIn(1, 180)).apply()

    /** The ringer the phone was on before the app silenced it, or -1 when it is not silencing. */
    var silentSavedRinger: Int
        get() = sp.getInt(KEY_SILENT_SAVED_RINGER, -1)
        set(v) = sp.edit().putInt(KEY_SILENT_SAVED_RINGER, v).apply()

    /** When the silence the app set ends, in wall-clock milliseconds; 0 when nothing is silenced. */
    var silentEndsAt: Long
        get() = sp.getLong(KEY_SILENT_ENDS_AT, 0L)
        set(v) = sp.edit().putLong(KEY_SILENT_ENDS_AT, v).apply()

    var preAdhanMinutes: Int
        get() = sp.getInt(KEY_PRE_MINUTES, 15)
        set(v) = sp.edit().putInt(KEY_PRE_MINUTES, v).apply()

    /** A notification carrying the dua after the adhan, once each prayer is called. */
    var duaAfterAdhan: Boolean
        get() = sp.getBoolean(KEY_DUA_AFTER, false)
        set(v) = sp.edit().putBoolean(KEY_DUA_AFTER, v).apply()

    var iqamaEnabled: Boolean
        get() = sp.getBoolean(KEY_IQAMA_ENABLED, false)
        set(v) = sp.edit().putBoolean(KEY_IQAMA_ENABLED, v).apply()

    var iqamaMinutes: Int
        get() = sp.getInt(KEY_IQAMA_MINUTES, 20)
        set(v) = sp.edit().putInt(KEY_IQAMA_MINUTES, v).apply()

    /** How long before a prayer or an alert its notification appears. 15 minutes unless he changes it. */
    var notifLeadMinutes: Int
        get() = sp.getInt(KEY_NOTIF_LEAD, 15)
        set(v) = sp.edit().putInt(KEY_NOTIF_LEAD, v.coerceIn(0, 60)).apply()

    /** How long after the adhan, alarm or alert has rung its notification goes away. */
    var notifAfterMinutes: Int
        get() = sp.getInt(KEY_NOTIF_AFTER, 2)
        set(v) = sp.edit().putInt(KEY_NOTIF_AFTER, v.coerceIn(0, 30)).apply()

    /** Whether the notification refuses to be swiped away. Off unless he turns it on himself. */
    var notifLockDismiss: Boolean
        get() = sp.getBoolean(KEY_NOTIF_LOCK, false)
        set(v) = sp.edit().putBoolean(KEY_NOTIF_LOCK, v).apply()

    /** Wake the app a few seconds before the adhan or the alert, then let it go again. */
    var smartWake: Boolean
        get() = sp.getBoolean(KEY_SMART_WAKE, false)
        set(v) = sp.edit().putBoolean(KEY_SMART_WAKE, v).apply()

    fun prayerEnabled(p: Prayer): Boolean = sp.getBoolean(KEY_PRAYER + p.name, true)
    fun setPrayerEnabled(p: Prayer, v: Boolean) = sp.edit().putBoolean(KEY_PRAYER + p.name, v).apply()

    var latitude: Float
        get() = sp.getFloat(KEY_LAT, Float.NaN)
        set(v) = sp.edit().putFloat(KEY_LAT, v).apply()

    var longitude: Float
        get() = sp.getFloat(KEY_LON, Float.NaN)
        set(v) = sp.edit().putFloat(KEY_LON, v).apply()

    var locationLabel: String?
        get() = sp.getString(KEY_LOCATION_LABEL, null)
        set(v) = sp.edit().putString(KEY_LOCATION_LABEL, v).apply()

    var locationLabelEn: String?
        get() = sp.getString(KEY_LOCATION_LABEL_EN, null)
        set(v) = sp.edit().putString(KEY_LOCATION_LABEL_EN, v).apply()

    var cityNameEn: String?
        get() = sp.getString(KEY_CITY_NAME_EN, null)
        set(v) = sp.edit().putString(KEY_CITY_NAME_EN, v).apply()

    /** The place name in the language the interface is using. */
    fun placeLabel(arabic: Boolean): String? = if (arabic) locationLabel ?: locationLabelEn else locationLabelEn ?: locationLabel

    /**
     * A real position, not just two numbers: an old settings file could leave 0/0 here, and that
     * is the null island, not a place on earth. Both zeros are treated as no location at all.
     */
    val hasLocation: Boolean
        get() = !latitude.isNaN() && !longitude.isNaN() && !(latitude == 0f && longitude == 0f)

    /** "device", "city" or "manual". */
    var locationMode: String
        get() = sp.getString(KEY_LOCATION_MODE, MODE_DEVICE) ?: MODE_DEVICE
        set(v) = sp.edit().putString(KEY_LOCATION_MODE, v).apply()

    var cityName: String?
        get() = sp.getString(KEY_CITY_NAME, null)
        set(v) = sp.edit().putString(KEY_CITY_NAME, v).apply()

    var cityLat: Float
        get() = sp.getFloat(KEY_CITY_LAT, Float.NaN)
        set(v) = sp.edit().putFloat(KEY_CITY_LAT, v).apply()

    var cityLon: Float
        get() = sp.getFloat(KEY_CITY_LON, Float.NaN)
        set(v) = sp.edit().putFloat(KEY_CITY_LON, v).apply()

    var cityTimezone: String?
        get() = sp.getString(KEY_CITY_TZ, null)
        set(v) = sp.edit().putString(KEY_CITY_TZ, v).apply()

    var useCityTimezone: Boolean
        get() = sp.getBoolean(KEY_USE_CITY_TZ, true)
        set(v) = sp.edit().putBoolean(KEY_USE_CITY_TZ, v).apply()

    var soundFajr: String
        get() = sp.getString(KEY_SOUND_FAJR, SoundStore.BUNDLED_FAJR_ALAFASY)!!
        set(v) = sp.edit().putString(KEY_SOUND_FAJR, v).apply()

    var soundOther: String
        get() = sp.getString(KEY_SOUND_OTHER, SoundStore.BUNDLED_QATAMI)!!
        set(v) = sp.edit().putString(KEY_SOUND_OTHER, v).apply()

    var soundPrePrayer: String
        get() = sp.getString(KEY_SOUND_PRE, SoundStore.BUNDLED_PRE_SALLATI)!!
        set(v) = sp.edit().putString(KEY_SOUND_PRE, v).apply()

    var soundIqama: String
        get() = sp.getString(KEY_SOUND_IQAMA, SoundStore.BUNDLED_IQAMA_HUSARY)!!
        set(v) = sp.edit().putString(KEY_SOUND_IQAMA, v).apply()

    var soundGeneral: String
        get() = sp.getString(KEY_SOUND_GENERAL, SoundStore.BUNDLED_RAFIQ)!!
        set(v) = sp.edit().putString(KEY_SOUND_GENERAL, v).apply()

    var soundAdhkar: String
        get() = sp.getString(KEY_SOUND_ADHKAR, SoundStore.BUNDLED_ADHKAR_ALERT)!!
        set(v) = sp.edit().putString(KEY_SOUND_ADHKAR, v).apply()

    /**
     * Which audio stream the alert plays on: 0 ringtone, 1 alarm, 2 media, 3 notification.
     * The notification channels carry it in their id, because Android fixes a channel's sound
     * attributes when it is created and will not change them afterwards.
     */
    var alertStream: Int
        // «صوت المنبه» is where a fresh install starts; it is only the starting value, and any of
        // the four can be chosen and kept.
        get() = sp.getInt(KEY_ALERT_STREAM, 1)
        set(v) = sp.edit().putInt(KEY_ALERT_STREAM, v).apply()

    /** Epoch millis of the last successful arming pass, and how many alarms it placed. */
    var lastArmAt: Long
        get() = sp.getLong(KEY_LAST_ARM_AT, 0L)
        set(v) = sp.edit().putLong(KEY_LAST_ARM_AT, v).apply()

    var armedCount: Int
        get() = sp.getInt(KEY_ARMED_COUNT, 0)
        set(v) = sp.edit().putInt(KEY_ARMED_COUNT, v).apply()

    var armVerified: Boolean
        get() = sp.getBoolean(KEY_ARM_VERIFIED, false)
        set(v) = sp.edit().putBoolean(KEY_ARM_VERIFIED, v).apply()

    var lastAdhanAt: Long
        get() = sp.getLong(KEY_LAST_ADHAN_AT, 0L)
        set(v) = sp.edit().putLong(KEY_LAST_ADHAN_AT, v).apply()

    private inline fun <reified T : Enum<T>> enumOf(name: String?, fallback: T): T =
        if (name == null) fallback else enumValues<T>().firstOrNull { it.name == name } ?: fallback

    companion object {
        private const val FILE = "rafiq"
        private const val KEY_THEME = "theme"
        private const val KEY_ACCENT = "accent"
        private const val KEY_LANG = "lang"
        private const val KEY_COMPACT = "compact"
        private const val KEY_DENSITY = "density"
        private const val KEY_NUMERALS_WESTERN = "numerals_western"
        private const val KEY_TIME_24 = "time_24"
        private const val KEY_GREG_FORMAT = "greg_format"
        private const val KEY_CALENDAR_MODE = "calendar_mode"
        private const val KEY_SCREEN_BACKGROUND = "screen_background"
        private const val KEY_SCREEN_CLEAR = "screen_clear"
        private const val KEY_SCREEN_FONT = "screen_font"
        private const val KEY_SCREEN_ACCENT = "screen_accent"
        private const val KEY_ALERT_STREAM = "alert_stream"
        private const val KEY_SCREEN_LAYOUT = "screen_layout"
        private const val KEY_SCREEN_SHAPE = "screen_shape"
        private const val KEY_OCCASIONS_COLLAPSED = "occasions_collapsed"
        private const val KEY_DEFAULTS_APPLIED = "defaults_applied"
        private const val KEY_CONFIRM_ALERT_OFF = "confirm_alert_off"
        private const val KEY_ADHKAR_FAVOURITES = "adhkar_favourites"
        private const val KEY_ADHKAR_FAVOURITES_ONLY = "adhkar_favourites_only"
        private const val KEY_HIJRI_FORMAT = "hijri_format"
        private const val KEY_APP_FONT = "app_font"
        private const val KEY_MUSHAF_FONT = "mushaf_font"
        private const val KEY_SOUND_FASTING = "sound_fasting"
        private const val KEY_TAFSIR_FACE = "tafsir_face"
        private const val KEY_TAFSIR_SCALE = "tafsir_text_scale"
        private const val KEY_MUSHAF_FACE = "mushaf_face"
        private const val KEY_ADHKAR_FONT = "adhkar_font"
        private const val KEY_SOUND_DUA = "sound_dua"
        private const val KEY_SOUND_SALAWAT = "sound_salawat"
        private const val KEY_SOUND_QIYAM = "sound_qiyam"
        private const val KEY_DUA_AFTER = "dua_after_adhan"
        private const val KEY_NOTIF_LEAD = "notif_lead_minutes"
        private const val KEY_NOTIF_AFTER = "notif_after_minutes"
        private const val KEY_NOTIF_LOCK = "notif_lock_dismiss"
        private const val KEY_SMART_WAKE = "smart_wake"
        private const val KEY_SALAWAT_ON = "salawat_on"
        private const val KEY_SALAWAT_TIMES = "salawat_times"
        private const val KEY_SALAWAT_DAYS = "salawat_days"
        private const val KEY_SALAWAT_QUIET_ON = "salawat_quiet_on"
        private const val KEY_SALAWAT_QUIET_FROM = "salawat_quiet_from"
        private const val KEY_SALAWAT_QUIET_TO = "salawat_quiet_to"
        private const val KEY_APP_TEXT_SCALE = "app_text_scale"
        private const val KEY_MUSHAF_TEXT_SCALE = "mushaf_text_scale"
        private const val KEY_MUSHAF_PRINT_SCALE = "mushaf_print_scale"
        private const val KEY_ADHKAR_TEXT_SCALE = "adhkar_text_scale"
        private const val KEY_HIJRI_CUSTOM = "hijri_custom"
        private const val KEY_GREG_CUSTOM = "greg_custom"
        private const val KEY_WIDGET_REMAINING = "widget_remaining"
        private const val KEY_WIDGET_DATE = "widget_date"
        private const val KEY_WIDGET_HIJRI = "widget_hijri"
        private const val KEY_WIDGET_COUNTDOWN = "widget_countdown"
        private const val KEY_WIDGET_LOCATION = "widget_location"
        private const val KEY_WIDGET_PROGRESS = "widget_progress"
        private const val KEY_WIDGET_PRAYERS = "widget_prayers"
        private const val KEY_WIDGET_TEXT_COLOR = "widget_text_color"
        private const val KEY_WIDGET_BG_COLOR = "widget_bg_color"
        private const val KEY_WIDGET_OPACITY = "widget_opacity"
        private const val KEY_WIDGET_BLUR = "widget_blur"
        private const val KEY_WIDGET_BORDER = "widget_border"
        private const val KEY_WIDGET_TEXT_SCALE = "widget_text_scale"
        private const val KEY_WIDGET_REFRESH = "widget_refresh"
        private const val KEY_FONT_FILE = "font_file"
        private const val KEY_SHOWN_MASK = "shown_mask"
        private const val KEY_SHOWN_ORDER = "shown_order"
        private const val DEFAULT_SHOWN_MASK = 0x1FF
        val ROW_ORDER = listOf(
            "fajr", "sunrise", "duha", "dhuhr", "asr", "maghrib", "isha", "midnight", "lastthird"
        )
        private const val KEY_VIBRATION = "vibration"
        private const val KEY_MUTE_PRAYER = "mute_prayer"
        private const val KEY_PRAYER_OFFSET = "prayer_offset_"
        private const val KEY_QURAN_PAGE = "quran_page"
        private const val KEY_ADHKAR_PROGRESS = "adhkar_"
        private const val KEY_QURAN_MARKS = "quran_bookmarks"
        private const val KEY_METHOD = "method"
        private const val KEY_MADHAB = "madhab"
        private const val KEY_HIGHLAT = "highlat"
        private const val KEY_HIJRI_OFFSET = "hijri_offset"
        private const val KEY_NOTIFICATIONS = "notifications"

        // Silent at prayer: the switch, which prayers, how long, the window it runs in, and the
        // ringer the phone was on before the app silenced it (kept across a restart, so a phone is
        // never left silent because the app was closed mid-window).
        private const val KEY_SILENT_ON = "silent_on"
        private const val KEY_SILENT_PRAYERS = "silent_prayers"
        private const val KEY_SILENT_MINUTES = "silent_minutes"
        private const val KEY_SILENT_FROM = "silent_from"
        private const val KEY_SILENT_TO = "silent_to"
        private const val KEY_SILENT_SAVED_RINGER = "silent_saved_ringer"

        // When the silence the app set ends. Written down with the saved ringer, so a silence left
        // behind by a reboot, a force-stop or an update can be recognised and undone on the next start.
        private const val KEY_SILENT_ENDS_AT = "silent_ends_at"

        // The screen's own density, written down the first time the app scales it, so a density
        // change can always be undone exactly instead of compounding.
        private const val KEY_BASE_DENSITY = "base_density_dpi"

        // Set while the app is running with a font file he picked, cleared once it has survived. If it
        // is still set on the next start, that font took the process down and is dropped.
        private const val KEY_FONT_TRIAL = "font_trial_at"

        // The settings section he was on, so any rebuild — AppCompat's own as well as ours — can put
        // him back on it instead of dropping him at the settings root.
        private const val KEY_LAST_SECTION = "last_settings_section"
        private const val KEY_FONT_FILE_NAME = "font_file_name"
        private const val KEY_PRE_ENABLED = "pre_enabled"
        private const val KEY_PRE_MINUTES = "pre_minutes"
        private const val KEY_IQAMA_ENABLED = "iqama_enabled"
        private const val KEY_IQAMA_MINUTES = "iqama_minutes"
        private const val KEY_PRAYER = "prayer_enabled_"
        private const val KEY_LAT = "lat"
        private const val KEY_LON = "lon"
        private const val KEY_LOCATION_LABEL = "location_label"
        private const val KEY_SOUND_FAJR = "sound_fajr"
        private const val KEY_SOUND_OTHER = "sound_other"
        private const val KEY_SOUND_PRE = "sound_pre"
        private const val KEY_SOUND_IQAMA = "sound_iqama"
        private const val KEY_SOUND_GENERAL = "sound_general"
        private const val KEY_SOUND_ADHKAR = "sound_adhkar"
        private const val KEY_LAST_ARM_AT = "last_arm_at"
        private const val KEY_ARMED_COUNT = "armed_count"
        private const val KEY_ARM_VERIFIED = "arm_verified"
        private const val KEY_LAST_ADHAN_AT = "last_adhan_at"
        private const val KEY_LOCATION_MODE = "location_mode"
        private const val KEY_CITY_NAME = "city_name"
        private const val KEY_CITY_LAT = "city_lat"
        private const val KEY_CITY_LON = "city_lon"
        private const val KEY_CITY_TZ = "city_tz"
        private const val KEY_USE_CITY_TZ = "use_city_tz"
        private const val KEY_LOCATION_LABEL_EN = "location_label_en"
        private const val KEY_CITY_NAME_EN = "city_name_en"

        const val MODE_DEVICE = "device"
        const val MODE_CITY = "city"
        const val MODE_MANUAL = "manual"
    }
}
