package com.abobakerahmed.rafiq.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.commit
import com.abobakerahmed.rafiq.BuildConfig
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.core.Accent
import com.abobakerahmed.rafiq.core.AppLang
import com.abobakerahmed.rafiq.core.CalcMethod
import com.abobakerahmed.rafiq.core.CityRepository
import com.abobakerahmed.rafiq.core.HighLat
import com.abobakerahmed.rafiq.core.Madhab
import com.abobakerahmed.rafiq.core.PrayerScheduler
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.SoundStore
import com.abobakerahmed.rafiq.core.ThemeMode
import com.abobakerahmed.rafiq.core.ThemeManager
import com.abobakerahmed.rafiq.ui.Ui
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import java.util.concurrent.Executors

class SettingsFragment : Fragment() {

    private lateinit var prefs: Prefs
    private lateinit var container: LinearLayout
    private lateinit var header: LinearLayout
    private var section: String? = null
    private var pendingSoundSlot: String? = null
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    /** The storage permission the direct write needs on Android 6 to 9. */
    private val askStorage = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        exportBackup()
    }

    /**
     * Writes the backup into Download/Rafiq and then says exactly where it went. The file is the
     * same JSON the import reads back.
     */
    private fun exportBackup() {
        val ctx = requireContext()
        if (android.os.Build.VERSION.SDK_INT in 23..28 &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                ctx, android.Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            askStorage.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        val json = com.abobakerahmed.rafiq.core.SettingsBackup.toJson(prefs)
        val name = com.abobakerahmed.rafiq.core.BackupFile.fileName()
        val path = com.abobakerahmed.rafiq.core.BackupFile.write(ctx, json, name)
        if (path == null) {
            Toast.makeText(ctx, getString(R.string.backup_export_failed), Toast.LENGTH_LONG).show()
            return
        }
        com.google.android.material.dialog.MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.backup_done_title)
            .setMessage(getString(R.string.backup_done_body, name, path))
            .setPositiveButton(R.string.save, null)
            .show()
    }

    private val importSettings = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        val text = runCatching {
            requireContext().contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
        val ok = text != null && com.abobakerahmed.rafiq.core.SettingsBackup.apply(prefs, text)
        if (ok) {
            Toast.makeText(requireContext(), getString(R.string.backup_imported), Toast.LENGTH_LONG).show()
            PrayerScheduler.arm(requireContext())
            restart()
        } else {
            Toast.makeText(requireContext(), getString(R.string.backup_failed), Toast.LENGTH_LONG).show()
        }
    }

    private var pendingFontFor = -1
    /** Which of the four font settings asked for a file: 0 app, 1 adhkar, 2 widget, 3 mushaf. */
    private var pendingFontTarget = 0

    private val pickFontFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = pendingFontFor
        pendingFontFor = -1
        if (uri == null || target < 0) return@registerForActivityResult
        val path = com.abobakerahmed.rafiq.ui.Fonts.importFont(requireContext(), uri)
        if (path == null) {
            Toast.makeText(requireContext(), getString(R.string.font_file_failed), Toast.LENGTH_LONG).show()
            return@registerForActivityResult
        }
        prefs.fontFile = path
        // The file becomes a face in all four settings; this is the one that chose it.
        when (pendingFontTarget) {
            1 -> prefs.adhkarFont = com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE
            2 -> {
                prefs.widgetFont = com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE
                com.abobakerahmed.rafiq.core.WidgetRender.refresh(requireContext())
            }
            3 -> prefs.mushafFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE
            else -> prefs.appFont = com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE
        }
        Toast.makeText(requireContext(), getString(R.string.font_file_ok), Toast.LENGTH_SHORT).show()
        restartForFont()
    }

    private val pickAudio = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val slot = pendingSoundSlot
        pendingSoundSlot = null
        if (uri == null || slot == null) return@registerForActivityResult
        importSound(uri, slot)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_settings, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        prefs = Prefs(requireContext())
        container = view.findViewById(R.id.settings_container)
        header = view.findViewById(R.id.settings_header)
        section = arguments?.getString(ARG_SECTION)
        build()
    }

    private fun build() {
        builtScale = prefs.appTextScale
        builtTheme = prefs.theme
        builtAccent = prefs.accent.ordinal
        container.removeAllViews()
        header.removeAllViews()
        val id = section
        if (id == null) {
            buildRoot()
            return
        }
        // The shared band is itself the card: wrapping it in another card drew two frames.
        header.addView(sectionTop(id))
        renderSections(id)
    }

    /** Groups that belong together open one screen that carries all of their cards. */
    private fun renderSections(id: String) {
        val parts = when (id) {
            "appearance" -> listOf("appearance", "language")
            "advanced" -> listOf("advanced", "times")
            "alertsAll" -> listOf("alerts", "sounds", "adhan_screen", "alarm_screen", "dua_screen")
            else -> listOf(id)
        }
        for (part in parts) renderSection(part)
    }

    private fun renderSection(id: String) {
        when (id) {
            "appearance" -> {
        // 1. Appearance
        val appearance = card()
        content(appearance).addView(row(getString(R.string.settings_theme), themeLabel()) { pickTheme() })
        content(appearance).addView(divider())
        content(appearance).addView(labelRow(getString(R.string.settings_accent), getString(prefs.accent.label)))
        content(appearance).addView(swatches())
        content(appearance).addView(divider())
        content(appearance).addView(row(getString(R.string.settings_density), densityLabel()) { pickDensity() })
        content(appearance).addView(divider())
        content(appearance).addView(row(getString(R.string.settings_app_font), appFontLabel()) { pickAppFont() })
        content(appearance).addView(divider())
        content(appearance).addView(row(getString(R.string.settings_mushaf_face), mushafFaceLabel()) { pickMushafFace() })
        content(appearance).addView(divider())
        content(appearance).addView(row(getString(R.string.settings_mushaf_font), mushafFontLabel()) { pickMushafFont() })
        if (prefs.mushafFont == 1) {
            content(appearance).addView(divider())
            content(appearance).addView(sliderWithSteppers(getString(R.string.size_mushaf), prefs.mushafTextScale, 50, 150, 5) { value ->
                prefs.mushafTextScale = value
            })
        }
        content(appearance).addView(divider())
        content(appearance).addView(row(getString(R.string.settings_adhkar_font), adhkarFontLabel()) { pickAdhkarFont() })
        container.addView(appearance)

        val sizes = card()
        content(sizes).addView(sliderWithSteppers(getString(R.string.size_app), prefs.appTextScale, 50, 150, 5) { value ->
            prefs.appTextScale = value
            restart()
        })
        content(sizes).addView(divider())
        content(sizes).addView(sliderWithSteppers(getString(R.string.size_mushaf), prefs.mushafTextScale, 50, 150, 5) { value ->
            prefs.mushafTextScale = value
        })
        content(sizes).addView(divider())
        content(sizes).addView(sliderWithSteppers(getString(R.string.size_adhkar), prefs.adhkarTextScale, 50, 150, 5) { value ->
            prefs.adhkarTextScale = value
        })
        container.addView(sizes)

            }
            "language" -> {
        // 2. Language and date
        val language = card()
        content(language).addView(row(getString(R.string.settings_language), langLabel()) { pickLanguage() })
        content(language).addView(divider())
        content(language).addView(row(
            getString(R.string.numerals),
            getString(if (prefs.numeralsWestern) R.string.numerals_western else R.string.numerals_eastern)
        ) { pickNumerals() })
        content(language).addView(divider())
        content(language).addView(row(
            getString(R.string.settings_time_format),
            getString(if (prefs.timeFormat24) R.string.time_24 else R.string.time_12)
        ) { pickTimeFormat() })
        content(language).addView(divider())
        content(language).addView(row(getString(R.string.settings_greg_pattern), gregPatternLabel()) { pickGregPattern() })
        content(language).addView(divider())
        content(language).addView(row(
            getString(R.string.settings_hijri_format),
            getString(
                when (prefs.hijriFormat) {
                    1 -> R.string.hijri_numeric
                    2 -> R.string.hijri_day_month
                    3 -> R.string.hijri_month_year
                    4 -> R.string.date_weekday_only
                    5 -> R.string.hijri_full
                    else -> R.string.hijri_written
                }
            )
        ) { pickHijriFormat() })
        container.addView(language)

            }
            "calc" -> {
        // 3. Prayer times
        val calc = card()
        content(calc).addView(row(getString(R.string.settings_calc), getString(prefs.method.label)) { pickMethod() })
        content(calc).addView(divider())
        content(calc).addView(row(getString(R.string.settings_madhab), getString(if (prefs.madhab == Madhab.HANAFI) R.string.madhab_hanafi else R.string.madhab_shafi)) { pickMadhab() })
        content(calc).addView(divider())
        content(calc).addView(row(getString(R.string.settings_highlat), highLatLabel()) { pickHighLat() })
        content(calc).addView(divider())
        content(calc).addView(row(getString(R.string.settings_hijri_offset), hijriLabel()) { pickHijriOffset() })
        content(calc).addView(divider())
        content(calc).addView(row(getString(R.string.settings_offsets), offsetsLabel()) { pickOffsets() })
        container.addView(calc)

            }
            "location" -> {
        // 4. Location
        val location = card()
        content(location).addView(row(getString(R.string.location_mode), locationModeLabel()) { pickLocationMode() })
        if (prefs.locationMode == Prefs.MODE_CITY) {
            content(location).addView(divider())
            content(location).addView(row(getString(R.string.search_city_hint), prefs.cityName ?: "—") { pickCity() })
        }
        if (prefs.locationMode == Prefs.MODE_MANUAL) {
            content(location).addView(divider())
            content(location).addView(row(getString(R.string.manual_coords), manualLabel()) { pickManualCoordinates() })
        }
        if (prefs.locationMode != Prefs.MODE_DEVICE) {
            content(location).addView(divider())
            content(location).addView(switchRow(getString(R.string.use_city_timezone), prefs.useCityTimezone) { on ->
                prefs.useCityTimezone = on
                PrayerScheduler.arm(requireContext())
                build()
            })
        }
        content(location).addView(divider())
        content(location).addView(infoRow(getString(R.string.geonames_attribution)))
        container.addView(location)

            }
            "alerts" -> {
        // 5. Alerts
        val alerts = card()
        content(alerts).addView(switchRow(getString(R.string.notifications_enabled), prefs.notificationsEnabled) { on ->
            prefs.notificationsEnabled = on
            PrayerScheduler.arm(requireContext())
        })
        content(alerts).addView(divider())
        content(alerts).addView(switchRow(getString(R.string.pre_adhan_switch), prefs.preAdhanEnabled) { on ->
            prefs.preAdhanEnabled = on
            PrayerScheduler.arm(requireContext())
        })
        content(alerts).addView(divider())
        content(alerts).addView(row(getString(R.string.pre_adhan), getString(R.string.minutes, com.abobakerahmed.rafiq.core.TimeFmt.digits(prefs.preAdhanMinutes))) { pickPreMinutes() })
        content(alerts).addView(divider())
        // When the notification appears before the prayer, and when it takes itself away after.
        content(alerts).addView(row(
            getString(R.string.notif_lead_row),
            getString(R.string.minutes, com.abobakerahmed.rafiq.core.TimeFmt.digits(prefs.notifLeadMinutes))
        ) { pickNotifLead() })
        content(alerts).addView(divider())
        content(alerts).addView(row(
            getString(R.string.notif_after_row),
            getString(R.string.minutes, com.abobakerahmed.rafiq.core.TimeFmt.digits(prefs.notifAfterMinutes))
        ) { pickNotifAfter() })
        content(alerts).addView(divider())
        // Off unless he turns it on: the notification is swipeable by default.
        content(alerts).addView(switchRow(getString(R.string.notif_lock_switch), prefs.notifLockDismiss) { on ->
            prefs.notifLockDismiss = on
            build()
        })
        content(alerts).addView(infoRow(getString(R.string.notif_lock_note), small = true))
        // If the phone itself would silence an alert, say so here rather than letting it stay quiet.
        com.abobakerahmed.rafiq.core.Notifications.mutedReason(requireContext())?.let {
            content(alerts).addView(infoRow(it))
        }
        content(alerts).addView(divider())
        content(alerts).addView(switchRow(getString(R.string.iqama_alert), prefs.iqamaEnabled) { on ->
            prefs.iqamaEnabled = on
            PrayerScheduler.arm(requireContext())
        })
        content(alerts).addView(divider())
        content(alerts).addView(row(
            getString(R.string.iqama_after),
            getString(R.string.minutes, com.abobakerahmed.rafiq.core.TimeFmt.digits(prefs.iqamaMinutes))
        ) { pickIqamaMinutes() })
        content(alerts).addView(divider())
        // Turning this on only adds a question before an alert is switched off; it never silences
        // anything by itself, and it can be turned off again from the same row.
        content(alerts).addView(switchRow(getString(R.string.confirm_alert_off), prefs.confirmAlertOff) { on ->
            prefs.confirmAlertOff = on
        })
        content(alerts).addView(divider())
        content(alerts).addView(switchRow(getString(R.string.dua_after_adhan), prefs.duaAfterAdhan) { on ->
            prefs.duaAfterAdhan = on
            PrayerScheduler.arm(requireContext())
        })
        content(alerts).addView(divider())
        content(alerts).addView(switchRow(getString(R.string.salawat_switch), prefs.salawatEnabled) { on ->
            prefs.salawatEnabled = on
            build()
        })
        content(alerts).addView(row(
            getString(R.string.salawat_times),
            getString(R.string.salawat_times_fmt, com.abobakerahmed.rafiq.core.TimeFmt.digits(prefs.salawatTimes.toString()))
        ) { pickSalawatTimes() })
        content(alerts).addView(row(getString(R.string.salawat_days), salawatDaysLabel()) { pickSalawatDays() })
        content(alerts).addView(divider())
        content(alerts).addView(switchRow(getString(R.string.salawat_quiet_switch), prefs.salawatQuietOn) { on ->
            prefs.salawatQuietOn = on
            com.abobakerahmed.rafiq.core.SalawatScheduler.arm(requireContext())
            build()
        })
        if (prefs.salawatQuietOn) {
            content(alerts).addView(row(getString(R.string.salawat_quiet_from), clockLabel(prefs.salawatQuietFrom)) {
                pickQuietHour(true)
            })
            content(alerts).addView(row(getString(R.string.salawat_quiet_to), clockLabel(prefs.salawatQuietTo)) {
                pickQuietHour(false)
            })
            content(alerts).addView(infoRow(getString(R.string.salawat_quiet_note), small = true))
        }
        container.addView(alerts)

            }
            "sounds" -> {
        // 6. Sounds
        val sounds = card()
        content(sounds).addView(row(getString(R.string.alert_type), alertStreamLabel()) { pickAlertStream() })
        content(sounds).addView(divider())
        content(sounds).addView(soundRow(getString(R.string.sound_general), prefs.soundGeneral) { pickSound(KEY_GENERAL) })
        content(sounds).addView(divider())
        content(sounds).addView(soundRow(getString(R.string.sound_fajr), prefs.soundFajr) { pickSound(KEY_FAJR) })
        content(sounds).addView(divider())
        content(sounds).addView(soundRow(getString(R.string.sound_other), prefs.soundOther) { pickSound(KEY_OTHER) })
        content(sounds).addView(divider())
        content(sounds).addView(soundRow(getString(R.string.sound_pre_prayer), prefs.soundPrePrayer) { pickSound(KEY_PRE) })
        content(sounds).addView(divider())
        content(sounds).addView(soundRow(getString(R.string.sound_iqama), prefs.soundIqama) { pickSound(KEY_IQAMA) })
        content(sounds).addView(divider())
        content(sounds).addView(soundRow(getString(R.string.sound_adhkar), prefs.soundAdhkar) { pickSound(KEY_ADHKAR) })
        content(sounds).addView(divider())
        // After the adhan: the dua, then the salawat, then the night-prayer sound with its reminder.
        content(sounds).addView(soundRow(getString(R.string.sound_dua_row), prefs.soundDua) { pickSound(KEY_DUA) })
        content(sounds).addView(divider())
        content(sounds).addView(soundRow(getString(R.string.sound_salawat_row), prefs.soundSalawat) { pickSound(KEY_SALAWAT) })
        content(sounds).addView(divider())
        content(sounds).addView(soundRow(getString(R.string.sound_qiyam_row), prefs.soundQiyam) { pickSound(KEY_QYAM) })
        // Two previews on their own rows: the dua opens its screen as well, because the dua screen
        // is one of the three that show themselves; the salawat is the sound alone.
        content(sounds).addView(divider())
        content(sounds).addView(
            previewToggleRow(
                getString(R.string.preview_dua),
                "screen:" + com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_DUA,
                com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_DUA,
                prefs.soundDua
            )
        )
        content(sounds).addView(divider())
        content(sounds).addView(
            previewToggleRow(
                getString(R.string.preview_salawat),
                "sound:salawat",
                null,
                prefs.soundSalawat
            )
        )
        container.addView(sounds)

            }
            "adhan_screen" -> screenSection(com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ADHAN)
            "alarm_screen" -> screenSection(com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ALARM)
            "dua_screen" -> screenSection(com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_DUA)
            "widget" -> {
        // The widget's own look, independent of the app: colours, transparency, border, text size,
        // the elements it shows and how often it redraws. Both widgets read these.
        val colours = card()
        content(colours).addView(accentRow())
        content(colours).addView(divider())
        content(colours).addView(colourRow(getString(R.string.widget_text_color), prefs.widgetTextColor) { colour ->
            prefs.widgetTextColor = colour
            com.abobakerahmed.rafiq.core.WidgetRender.refresh(requireContext())
            build()
        })
        content(colours).addView(divider())
        content(colours).addView(colourRow(getString(R.string.widget_bg_color), prefs.widgetBgColor) { colour ->
            prefs.widgetBgColor = colour
            com.abobakerahmed.rafiq.core.WidgetRender.refresh(requireContext())
            build()
        })
        content(colours).addView(divider())
        content(colours).addView(sliderWithSteppers(getString(R.string.widget_radius), prefs.widgetRadiusPct, 0, 100, 5) { value ->
            prefs.widgetRadiusPct = value
            com.abobakerahmed.rafiq.core.WidgetRender.refresh(requireContext())
        })
        content(colours).addView(divider())
        content(colours).addView(sliderWithSteppers(getString(R.string.widget_border_pct), prefs.widgetBorderPct, 0, 100, 5) { value ->
            prefs.widgetBorderPct = value
            com.abobakerahmed.rafiq.core.WidgetRender.refresh(requireContext())
        })
        content(colours).addView(divider())
        content(colours).addView(sliderRow(getString(R.string.widget_opacity), prefs.widgetOpacity, 0, 100) { value ->
            prefs.widgetOpacity = value
            com.abobakerahmed.rafiq.core.WidgetRender.refresh(requireContext())
        })
        content(colours).addView(divider())
        content(colours).addView(switchRow(getString(R.string.widget_border), prefs.widgetBorder) { on ->
            prefs.widgetBorder = on
            com.abobakerahmed.rafiq.core.WidgetRender.refresh(requireContext())
        })
        content(colours).addView(divider())
        content(colours).addView(row(getString(R.string.widget_font_row), fontLabel(prefs.widgetFont)) {
            pickWidgetFont()
        })
        // The widget is drawn by the launcher, so it can only carry a face that ships in the app.
        content(colours).addView(infoRow(getString(R.string.widget_font_note), small = true))
        val lastError = prefs.lastWidgetError
        if (lastError.isNotBlank()) {
            content(colours).addView(infoRow(getString(R.string.widget_error_fmt, lastError)))
        }
        content(colours).addView(divider())
        content(colours).addView(sliderWithSteppers(getString(R.string.widget_font_size), prefs.widgetTextScale, 50, 150, 5) { value ->
            prefs.widgetTextScale = value
            com.abobakerahmed.rafiq.core.WidgetRender.refresh(requireContext())
        })
        content(colours).addView(divider())
        content(colours).addView(row(
            getString(R.string.widget_refresh),
            getString(R.string.widget_refresh_fmt, com.abobakerahmed.rafiq.core.TimeFmt.digits(prefs.widgetRefreshHours.toString()))
        ) { pickWidgetRefresh() })
        container.addView(colours)

        val elements = card()
        content(elements).addView(title(getString(R.string.widget_elements), accent = true))
        content(elements).addView(switchRow(getString(R.string.widget_prayers), prefs.widgetShowPrayers) { on ->
            prefs.widgetShowPrayers = on
            com.abobakerahmed.rafiq.core.WidgetRender.refresh(requireContext())
        })
        content(elements).addView(divider())
        content(elements).addView(switchRow(getString(R.string.widget_countdown), prefs.widgetShowCountdown) { on ->
            prefs.widgetShowCountdown = on
            com.abobakerahmed.rafiq.core.WidgetRender.refresh(requireContext())
        })
        content(elements).addView(divider())
        content(elements).addView(switchRow(getString(R.string.widget_progress), prefs.widgetShowProgress) { on ->
            prefs.widgetShowProgress = on
            com.abobakerahmed.rafiq.core.WidgetRender.refresh(requireContext())
        })
        content(elements).addView(divider())
        content(elements).addView(switchRow(getString(R.string.widget_hijri), prefs.widgetShowHijri) { on ->
            prefs.widgetShowHijri = on
            com.abobakerahmed.rafiq.core.WidgetRender.refresh(requireContext())
        })
        content(elements).addView(divider())
        content(elements).addView(switchRow(getString(R.string.widget_show_date), prefs.widgetShowDate) { on ->
            prefs.widgetShowDate = on
            com.abobakerahmed.rafiq.core.WidgetRender.refresh(requireContext())
        })
        content(elements).addView(divider())
        content(elements).addView(switchRow(getString(R.string.widget_location), prefs.widgetShowLocation) { on ->
            prefs.widgetShowLocation = on
            com.abobakerahmed.rafiq.core.WidgetRender.refresh(requireContext())
        })
        content(elements).addView(infoRow(getString(R.string.widget_add_hint), small = true))
        container.addView(elements)
            }
            "about" -> {
        // The version card, in three rows: the name, the package, then installed and newest split
        // down the middle by a rule.
        val head = card()
        val nameRow = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        nameRow.addView(ImageView(requireContext()).apply {
            setImageResource(R.drawable.ic_rafiq_mark)
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.primary(requireContext()))
            layoutParams = LinearLayout.LayoutParams(
                Ui.dp(requireContext(), 20f), Ui.dp(requireContext(), 20f)
            )
        })
        nameRow.addView(TextView(requireContext()).apply {
            text = getString(R.string.app_name)
            textSize = 15f
            typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(requireContext())
            setTextColor(Ui.primary(requireContext()))
            setPadding(Ui.dp(requireContext(), 8f), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        nameRow.addView(TextView(requireContext()).apply {
            text = getString(R.string.version_edition)
            textSize = 12f
            setTextColor(Ui.primary(requireContext()))
        })
        content(head).addView(nameRow)

        val packageRow = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            // A package identifier reads left to right, so this row never follows the UI direction.
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            setPadding(0, Ui.dp(requireContext(), 8f), 0, 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        // The package, as a package: the Android mark and the identifier, left to right, nothing else.
        packageRow.addView(ImageView(requireContext()).apply {
            setImageResource(R.drawable.ic_android)
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.onSurfaceVariant(requireContext()))
            layoutParams = LinearLayout.LayoutParams(
                Ui.dp(requireContext(), 14f), Ui.dp(requireContext(), 14f)
            )
        })
        packageRow.addView(TextView(requireContext()).apply {
            text = requireContext().packageName
            textSize = 11.5f
            setTextColor(Ui.onSurfaceVariant(requireContext()))
            setPadding(Ui.dp(requireContext(), 8f), 0, 0, 0)
            textDirection = View.TEXT_DIRECTION_LTR
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        })
        content(head).addView(packageRow)

        // Installed and newest, side by side with a rule between them.
        val versions = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(requireContext(), 10f), 0, 0)
        }
        val installed = versionHalf(R.drawable.ic_shield, getString(
            R.string.version_installed_fmt, BuildConfig.VERSION_NAME
        ))
        val newest = versionHalf(R.drawable.ic_github, getString(
            R.string.version_latest_fmt, latestVersion ?: getString(R.string.version_unknown)
        ))
        versions.addView(installed)
        versions.addView(View(requireContext()).apply {
            setBackgroundColor(Ui.outline(requireContext()))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(requireContext(), 1f), Ui.dp(requireContext(), 22f))
        })
        versions.addView(newest)
        content(head).addView(versions)
        // Asked once each time this page is opened; the newest half fills in when the answer lands.
        com.abobakerahmed.rafiq.core.Updates.check { result ->
            val found = when (result) {
                is com.abobakerahmed.rafiq.core.Updates.Result.Newer -> result.version
                is com.abobakerahmed.rafiq.core.Updates.Result.Current -> result.version
                is com.abobakerahmed.rafiq.core.Updates.Result.Failed -> null
            }
            if (found != null) {
                latestVersion = found
                (newest.getChildAt(1) as? TextView)?.text =
                    getString(R.string.version_latest_fmt, found)
            }
        }

        // One line: the update check, and sharing beside it. The tall share card is gone.
        val actions = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(requireContext(), 10f) }
        }
        actions.addView(com.google.android.material.button.MaterialButton(
            requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle
        ).apply {
            text = getString(R.string.update_check)
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { checkForUpdates() }
        })
        actions.addView(com.google.android.material.button.MaterialButton(
            requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle
        ).apply {
            text = getString(R.string.share_action)
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = Ui.dp(requireContext(), 8f)
            }
            setOnClickListener { shareApp() }
        })
        content(head).addView(actions)
        container.addView(head)

        // the developer card is the same one the settings page closes with
        container.addView(footer())

        // support: the number once, a copy button, and a code to scan
        val support = card()

        content(support).addView(title(getString(R.string.donation_title), accent = true))
        val numberRow = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            setOnClickListener { copyDonation() }
        }
        numberRow.addView(TextView(requireContext()).apply {
            text = getString(R.string.donation_number)
            // Forced left-to-right as well as isolated, so the plus can never be mirrored.
            textDirection = View.TEXT_DIRECTION_LTR
            textSize = 15f
            typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(requireContext())
            // The number follows the theme's text colour, not the accent.
            setTextColor(Ui.onSurface(requireContext()))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        numberRow.addView(ImageView(requireContext()).apply {
            setImageResource(R.drawable.ic_copy)
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.primary(requireContext()))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(requireContext(), 18f), Ui.dp(requireContext(), 18f))
        })
        content(support).addView(numberRow)
        content(support).addView(LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(requireContext(), 6f), 0, 0)
            isClickable = true
            setOnClickListener { copyDonation() }
            addView(ImageView(requireContext()).apply {
                setImageResource(R.drawable.ic_hand_heart)
                imageTintList = android.content.res.ColorStateList.valueOf(Ui.primary(requireContext()))
                layoutParams = LinearLayout.LayoutParams(Ui.dp(requireContext(), 20f), Ui.dp(requireContext(), 20f))
            })
            addView(TextView(requireContext()).apply {
                text = getString(R.string.donation_how)
                textSize = 12.5f
                setTextColor(Ui.onSurfaceVariant(requireContext()))
                setPadding(Ui.dp(requireContext(), 8f), 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
        })
        container.addView(support)

        val contact = card()
        content(contact).addView(title(getString(R.string.contact_title), accent = true))
        for ((label, url) in contacts()) {
            content(contact).addView(linkRow(label, url))
            content(contact).addView(divider())
        }
        container.addView(contact)

        // The licences card collapses: its header keeps the title and takes a chevron, and the
        // terms stay folded away until he asks for them. The state is remembered.
        val lic = card()
        val licBody = content(lic)
        val licHead = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            setOnClickListener {
                prefs.licencesOpen = !prefs.licencesOpen
                build()
            }
        }
        licHead.addView(title(getString(R.string.licences_title), accent = true),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        licHead.addView(ImageView(requireContext()).apply {
            setImageResource(R.drawable.ic_chevron)
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.onSurfaceVariant(requireContext()))
            rotation = if (prefs.licencesOpen) 90f else -90f
            layoutParams = LinearLayout.LayoutParams(Ui.dp(requireContext(), 16f), Ui.dp(requireContext(), 16f))
        })
        licBody.addView(licHead)
        for ((name, terms) in if (prefs.licencesOpen) licences() else emptyList()) {
            content(lic).addView(TextView(requireContext()).apply {
                text = name
                textSize = 12.5f
                typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(requireContext())
                setTextColor(Ui.primary(requireContext()))
                setPadding(0, Ui.dp(requireContext(), 7f), 0, 0)
            })
            content(lic).addView(TextView(requireContext()).apply {
                text = terms
                textSize = 10.5f
                setTextColor(Ui.onSurfaceVariant(requireContext()))
                setPadding(0, Ui.dp(requireContext(), 1f), 0, Ui.dp(requireContext(), 3f))
            })
            content(lic).addView(divider())
        }
        container.addView(lic)
            }
            "advanced" -> {
        // 7. Advanced: reliability, backup, about
        val advanced = card()
        content(advanced).addView(row(getString(R.string.reliable_title), getString(R.string.reliable_open)) {
            parentFragmentManager.commit {
                setReorderingAllowed(true)
                hide(this@SettingsFragment)
                add(R.id.container, ReliableFragment(), "reliable")
                addToBackStack("reliable")
            }
        })
        content(advanced).addView(divider())
        content(advanced).addView(row(getString(R.string.backup_export), "") { exportBackup() })
        content(advanced).addView(divider())
        content(advanced).addView(row(getString(R.string.backup_import), "") { importSettings.launch(arrayOf("application/json", "text/plain")) })
        content(advanced).addView(divider())
        content(advanced).addView(row(getString(R.string.signing_key_owner), getString(R.string.signing_key_name)) { showSignature() })
        content(advanced).addView(divider())
        content(advanced).addView(row(getString(R.string.sign_check_row), getString(R.string.sign_check_action)) {
            showSignatureIntegrity()
        })
        content(advanced).addView(divider())
        content(advanced).addView(row(getString(R.string.permissions_granted), getString(R.string.permissions_open)) {
            openAppPermissions()
        })
        content(advanced).addView(divider())
        // Both optional, both off unless he turns them on.
        content(advanced).addView(row(
            getString(R.string.battery_row),
            if (batteryExempt()) getString(R.string.battery_granted) else getString(R.string.battery_denied)
        ) { askBatteryExemption() })
        content(advanced).addView(infoRow(getString(R.string.battery_note), small = true))
        content(advanced).addView(divider())
        content(advanced).addView(switchRow(getString(R.string.smart_wake_switch), prefs.smartWake) { on ->
            prefs.smartWake = on
            PrayerScheduler.arm(requireContext())
        })
        content(advanced).addView(infoRow(getString(R.string.smart_wake_note), small = true))
        container.addView(advanced)

            }
        }
    }

    private fun buildRoot() {
        header.addView(rootHeader())
        for (entry in sections) {
            val c = card()
            content(c).addView(sectionRow(entry.icon, entry.titleRes, entry.subRes) { openSection(entry.id) })
            container.addView(c)
        }
        container.addView(footer())
    }

    /** The page header: the settings icon, the title, and this build's own version. */
    private fun rootHeader(): View {
        val ctx = requireContext()
        // The version line is this page's own trailing control; everything else is the shared band.
        val version = TextView(ctx).apply {
            text = getString(R.string.app_version_fmt, BuildConfig.VERSION_NAME)
            textSize = 10f
            setTextColor(Ui.onSurfaceVariant(ctx))
            setPadding(Ui.dp(ctx, 6f), 0, 0, 0)
        }
        return com.abobakerahmed.rafiq.ui.Headers.build(
            ctx, R.string.tab_settings, com.abobakerahmed.rafiq.ui.Headers.SETTINGS_ICON,
            trailing = listOf(version)
        )
    }

    /** The developer's own words, exactly as he wrote them. */
    private fun footer(): View {
        val ctx = requireContext()
        val card = card()
        val inner = content(card)
        // One line, always: the name he gave for the English side is shorter than the Arabic one
        // precisely so it fits on a single line, so the text shrinks to fit rather than wrapping.
        inner.addView(TextView(ctx).apply {
            setText(R.string.footer_dev)
            textSize = 12.5f
            typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
            setTextColor(Ui.primary(ctx))
            gravity = Gravity.CENTER
            maxLines = 1
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END
            setAutoSizeTextTypeUniformWithConfiguration(7, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
            setPadding(Ui.dp(ctx, 8f), Ui.dp(ctx, 10f), Ui.dp(ctx, 8f), Ui.dp(ctx, 2f))
            isClickable = true
            isFocusable = true
            // The mark is the way to his page: tapping it opens GitHub.
            setOnClickListener {
                runCatching {
                    startActivity(android.content.Intent(
                        android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse("https://github.com/Dev-Abobaker")
                    ))
                }
            }
        })
        inner.addView(TextView(ctx).apply {
            setText(R.string.footer_dua)
            textSize = 11.5f
            setTextColor(Ui.onSurface(ctx))
            gravity = Gravity.CENTER
            setPadding(Ui.dp(ctx, 8f), Ui.dp(ctx, 4f), Ui.dp(ctx, 8f), 0)
        })
        inner.addView(TextView(ctx).apply {
            setText(R.string.footer_sadaqah)
            textSize = 11f
            setTextColor(Ui.onSurfaceVariant(ctx))
            gravity = Gravity.CENTER
            setPadding(Ui.dp(ctx, 8f), Ui.dp(ctx, 4f), Ui.dp(ctx, 8f), Ui.dp(ctx, 10f))
        })
        return card
    }

    private data class Section(val id: String, val icon: Int, val titleRes: Int, val subRes: Int)

    private val sections = listOf(
        Section("appearance", R.drawable.ic_palette_solid, R.string.section_appearance, R.string.section_appearance_sub),
        Section("alertsAll", R.drawable.ic_bell_solid, R.string.section_alerts_sounds, R.string.section_alerts_sub),
        Section("widget", R.drawable.ic_widget_solid, R.string.section_widget, R.string.section_widget_sub),
        Section("advanced", R.drawable.ic_gear_solid, R.string.section_advanced, R.string.section_advanced_sub),
        Section("about", R.drawable.ic_info_solid, R.string.section_about, R.string.section_about_sub)
    )

    fun openSection(id: String) {
        parentFragmentManager.commit {
            setReorderingAllowed(true)
            hide(this@SettingsFragment)
            add(
                R.id.container,
                SettingsFragment().apply {
                    arguments = Bundle().apply { putString(ARG_SECTION, id) }
                },
                "settings-" + id
            )
            addToBackStack("settings-" + id)
        }
    }

    /** A card row: icon, section name with its description, chevron. */
    private fun sectionRow(iconRes: Int, titleRes: Int, subRes: Int, onClick: () -> Unit): View {
        val ctx = requireContext()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 12f), Ui.dp(ctx, 12f), Ui.dp(ctx, 12f))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
        row.addView(ImageView(ctx).apply {
            setImageResource(iconRes)
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.primary(ctx))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 23f), Ui.dp(ctx, 23f))
        })
        val texts = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 12f), 0, Ui.dp(ctx, 12f), 0)
        }
        texts.addView(TextView(ctx).apply {
            setText(titleRes)
            textSize = 15f
            setTextColor(Ui.onSurface(ctx))
        })
        texts.addView(TextView(ctx).apply {
            text = getString(R.string.section_sub_fmt, getString(subRes))
            textSize = 11f
            setTextColor(Ui.onSurfaceVariant(ctx))
            setPadding(0, Ui.dp(ctx, 2f), 0, 0)
        })
        row.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(ImageView(ctx).apply {
            setImageResource(R.drawable.ic_chevron)
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.onSurfaceVariant(ctx))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 16f), Ui.dp(ctx, 16f))
        })
        return row
    }

    /** The section header: the one shared band, with the back arrow in its leading slot. */
    private fun sectionTop(id: String): View {
        val ctx = requireContext()
        val titleRes = sections.firstOrNull { it.id == id }?.titleRes
            ?: when (id) {
                "adhan_screen" -> R.string.section_adhan_screen
                "alarm_screen" -> R.string.section_alarm_screen
                "dua_screen" -> R.string.screen_header_dua
                else -> R.string.tab_settings
            }
        val iconRes = sections.firstOrNull { it.id == id }?.icon ?: R.drawable.ic_bell_solid
        val back = ImageView(ctx).apply {
            setImageResource(R.drawable.ic_chevron)
            rotation = 180f
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.onSurface(ctx))
            setPadding(Ui.dp(ctx, 3f), Ui.dp(ctx, 3f), Ui.dp(ctx, 3f), Ui.dp(ctx, 3f))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 24f), Ui.dp(ctx, 24f))
            setOnClickListener { parentFragmentManager.popBackStack() }
        }
        return com.abobakerahmed.rafiq.ui.Headers.build(ctx, titleRes, iconRes, leading = back)
    }

    // ---------- new pickers ----------

    private fun densityLabel() = getString(
        when (prefs.density) {
            1 -> R.string.density_expanded
            3 -> R.string.density_compact_label
            2 -> R.string.density_medium
            else -> R.string.density_device
        }
    )

    private fun pickDensity() = choose(
        getString(R.string.settings_density),
        listOf(
            getString(R.string.density_expanded),
            getString(R.string.density_medium),
            getString(R.string.density_compact_label),
            getString(R.string.density_device)
        ),
        when (prefs.density) { 1 -> 0; 2 -> 1; 3 -> 2; else -> 3 }
    ) { which ->
        prefs.density = when (which) { 0 -> 1; 1 -> 2; 2 -> 3; else -> 0 }
        restart()
    }

    private fun fontLabel(choice: Int) = getString(
        when (choice) {
            com.abobakerahmed.rafiq.ui.Fonts.FONT_DEVICE -> R.string.font_device
            com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE -> R.string.font_file
            com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI -> R.string.font_uthmani
            else -> R.string.font_readex
        }
    )

    private fun appFontLabel() = fontLabel(prefs.appFont)

    private fun pickAppFont() = choose(
        getString(R.string.settings_app_font),
        fontChoices(),
        prefs.appFont.coerceIn(0, com.abobakerahmed.rafiq.ui.Fonts.FONT_LAST)
    ) { which ->
        if (which == com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE) {
            pendingFontFor = com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE
            pendingFontTarget = 0
            // Any file: phones report .ttf and .otf under a dozen different types, and a narrow
            // filter hides every font. The file itself is checked once it is picked.
            pickFontFile.launch(arrayOf("*/*"))
            return@choose
        }
        prefs.appFont = which
        restartForFont()
    }

    private fun mushafFaceLabel() = fontLabel(prefs.mushafFace)

    private fun pickMushafFace() = choose(
        getString(R.string.settings_mushaf_face),
        fontChoices(),
        prefs.mushafFace.coerceIn(0, com.abobakerahmed.rafiq.ui.Fonts.FONT_LAST)
    ) { which ->
        if (which == com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE) {
            pendingFontFor = com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE
            pendingFontTarget = 3
            pickFontFile.launch(arrayOf("*/*"))
            return@choose
        }
        prefs.mushafFace = which
        restart()
    }

    /** The four faces, in his order, offered by every font setting in the app. */
    private fun fontChoices() = listOf(
        getString(R.string.font_readex),
        getString(R.string.font_uthmani),
        getString(R.string.font_device),
        getString(R.string.font_file)
    )

    private fun pickWidgetFont() = choose(
        getString(R.string.widget_font_row),
        fontChoices(),
        prefs.widgetFont.coerceIn(0, com.abobakerahmed.rafiq.ui.Fonts.FONT_LAST)
    ) { which ->
        if (which == com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE) {
            pendingFontFor = com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE
            pendingFontTarget = 2
            pickFontFile.launch(arrayOf("*/*"))
            return@choose
        }
        prefs.widgetFont = which
        com.abobakerahmed.rafiq.core.WidgetRender.refresh(requireContext())
        build()
    }

    private fun mushafFontLabel() = getString(
        when (prefs.mushafFont) {
            1 -> R.string.mushaf_size_large
            2 -> R.string.mushaf_size_larger
            else -> R.string.mushaf_size_page
        }
    )

    private fun pickMushafFont() = choose(
        getString(R.string.settings_mushaf_font),
        listOf(
            getString(R.string.mushaf_size_page),
            getString(R.string.mushaf_size_large),
            getString(R.string.mushaf_size_larger)
        ),
        prefs.mushafFont.coerceIn(0, 2)
    ) { which ->
        prefs.mushafFont = which
        build()
    }

    private fun pickIqamaMinutes() = choose(
        getString(R.string.iqama_after),
        listOf(5, 10, 15, 20, 25, 30).map { getString(R.string.minutes, com.abobakerahmed.rafiq.core.TimeFmt.digits(it)) },
        listOf(5, 10, 15, 20, 25, 30).indexOf(prefs.iqamaMinutes).coerceAtLeast(0)
    ) { which ->
        prefs.iqamaMinutes = listOf(5, 10, 15, 20, 25, 30)[which]
        PrayerScheduler.arm(requireContext())
        build()
    }

    private fun pickNumerals() = choose(
        getString(R.string.numerals),
        listOf(getString(R.string.numerals_western), getString(R.string.numerals_eastern)),
        if (prefs.numeralsWestern) 0 else 1
    ) { which ->
        prefs.numeralsWestern = which == 0
        com.abobakerahmed.rafiq.core.TimeFmt.westernNumerals = prefs.numeralsWestern
        ThemeManager.applyLanguage(prefs)
        restart()
    }

    private fun pickTimeFormat() = choose(
        getString(R.string.settings_time_format),
        listOf(getString(R.string.time_12), getString(R.string.time_24)),
        if (prefs.timeFormat24) 1 else 0
    ) { which ->
        prefs.timeFormat24 = which == 1
        com.abobakerahmed.rafiq.core.TimeFmt.use24Hour = prefs.timeFormat24
        restart()
    }

    private fun pickHijriFormat() = choose(
        getString(R.string.settings_hijri_format),
        listOf(
            getString(R.string.hijri_written),
            getString(R.string.hijri_numeric),
            getString(R.string.hijri_day_month),
            getString(R.string.hijri_month_year),
            getString(R.string.date_weekday_only),
            getString(R.string.hijri_full)
        ),
        prefs.hijriFormat.coerceIn(0, 5)
    ) { which ->
        prefs.hijriFormat = which
        com.abobakerahmed.rafiq.core.Dates.hijriStyle = which
        restart()
    }

    private fun offsetsLabel(): String {
        val changed = com.abobakerahmed.rafiq.core.Prayer.entries.count { prefs.prayerOffset(it) != 0 }
        return if (changed == 0) getString(R.string.no_adjust)
        else getString(R.string.offsets_changed, com.abobakerahmed.rafiq.core.TimeFmt.digits(changed))
    }

    private fun pickOffsets() {
        val prayers = com.abobakerahmed.rafiq.core.Prayer.entries
        choose(
            getString(R.string.offsets_pick),
            prayers.map { getString(it.label) },
            -1
        ) { which ->
            val prayer = prayers[which]
            val current = prefs.prayerOffset(prayer)
            val values = (-10..10).toList()
            choose(
                getString(prayer.label),
                values.map { v ->
                    if (v == 0) getString(R.string.no_adjust) else getString(R.string.offset_minutes, com.abobakerahmed.rafiq.core.TimeFmt.digits(if (v > 0) "+$v" else "$v"))
                },
                values.indexOf(current).coerceAtLeast(0)
            ) { pick ->
                prefs.setPrayerOffset(prayer, values[pick])
                PrayerScheduler.arm(requireContext())
                build()
            }
        }
    }

    // ---------- row builders ----------

    private fun devRow(text: String): View {
        val ctx = requireContext()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 10f), Ui.dp(ctx, 12f), Ui.dp(ctx, 10f))
        }
        row.addView(TextView(ctx).apply {
            this.text = "</>"
            textSize = 15f
            setTextColor(Ui.primary(ctx))
            setPadding(Ui.dp(ctx, 10f), 0, 0, 0)
        })
        row.addView(TextView(ctx).apply {
            this.text = text
            setTextAppearance(R.style.TextAppearance_Rafiq_Body)
            setTextColor(Ui.onSurface(ctx))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        return row
    }

    private fun title(text: String, accent: Boolean = false) = TextView(requireContext()).apply {
        this.text = text
        textSize = if (accent) 16f else 28f
        typeface = androidx.core.content.res.ResourcesCompat.getFont(requireContext(), R.font.amiri_bold)
        setTextColor(if (accent) Ui.primary(requireContext()) else Ui.onSurface(requireContext()))
        setPadding(0, 0, 0, 0)
    }

    private fun sectionHeader(textRes: Int) = TextView(requireContext()).apply {
        setText(textRes)
        setTextAppearance(R.style.TextAppearance_Rafiq_Section)
        setPadding(Ui.dp(requireContext(), 8f), Ui.dp(requireContext(), 8f), Ui.dp(requireContext(), 8f), Ui.dp(requireContext(), 6f))
    }

    private fun card() = MaterialCardView(requireContext()).apply {
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = Ui.dp(requireContext(), 8f) }
        setCardBackgroundColor(Ui.color(requireContext(), com.google.android.material.R.attr.colorSurfaceContainer))
        radius = Ui.dp(requireContext(), 20f).toFloat()
        strokeWidth = Ui.dp(requireContext(), 1f)
        strokeColor = Ui.outline(requireContext())
        cardElevation = 0f
        val inner = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(requireContext(), 12f), Ui.dp(requireContext(), 6f), Ui.dp(requireContext(), 12f), Ui.dp(requireContext(), 6f))
        }
        addView(inner)
    }

    private fun content(card: MaterialCardView) = card.getChildAt(0) as LinearLayout

    private fun divider() = View(requireContext()).apply {
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
        setBackgroundColor(Ui.outline(requireContext()))
        alpha = 0.6f
    }

    private fun row(label: String, value: String, onClick: () -> Unit): View {
        val ctx = requireContext()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = Ui.dp(ctx, 48f)
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 8f), Ui.dp(ctx, 12f), Ui.dp(ctx, 8f))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
        val title = TextView(ctx).apply {
            text = label
            setTextAppearance(R.style.TextAppearance_Rafiq_Body)
            setTextColor(Ui.onSurface(ctx))
        }
        val valueView = TextView(ctx).apply {
            text = value
            setTextAppearance(R.style.TextAppearance_Rafiq_Body)
            setTextColor(Ui.onSurfaceVariant(ctx))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            maxWidth = Ui.dp(ctx, 180f)
        }
        val chevron = ImageView(ctx).apply {
            setImageResource(R.drawable.ic_chevron)
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.onSurfaceVariant(ctx))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 18f), Ui.dp(ctx, 18f)).apply {
                marginStart = Ui.dp(ctx, 6f)
            }
        }
        row.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(valueView)
        row.addView(chevron)
        return row
    }

    private fun labelRow(label: String, value: String): View {
        val ctx = requireContext()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = Ui.dp(ctx, 44f)
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 4f), Ui.dp(ctx, 12f), 0)
        }
        row.addView(TextView(ctx).apply {
            text = label
            setTextAppearance(R.style.TextAppearance_Rafiq_Body)
            setTextColor(Ui.onSurface(ctx))
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(TextView(ctx).apply {
            text = value
            setTextAppearance(R.style.TextAppearance_Rafiq_Body)
            setTextColor(Ui.onSurfaceVariant(ctx))
        })
        return row
    }

    private fun switchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit): View {
        val ctx = requireContext()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = Ui.dp(ctx, 54f)
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 6f), Ui.dp(ctx, 12f), Ui.dp(ctx, 6f))
        }
        val title = TextView(ctx).apply {
            text = label
            setTextAppearance(R.style.TextAppearance_Rafiq_Body)
            setTextColor(Ui.onSurface(ctx))
        }
        val toggle = Ui.neutralSwitch(ctx, checked).apply {
            setOnCheckedChangeListener { _, value -> onChange(value) }
        }
        row.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(toggle)
        return row
    }

    /**
     * A note under a row. [small] is the quiet form he asked for on the advanced page: a very small
     * line in a faint ink, so a description never competes with the setting it explains.
     */
    private fun infoRow(text: String, small: Boolean = false) = TextView(requireContext()).apply {
        this.text = text
        if (small) {
            textSize = 10.5f
            setTextColor(Ui.onSurfaceVariant(requireContext()).let { c ->
                android.graphics.Color.argb(150, android.graphics.Color.red(c), android.graphics.Color.green(c), android.graphics.Color.blue(c))
            })
        } else {
            setTextAppearance(R.style.TextAppearance_Rafiq_Body)
            setTextColor(Ui.onSurfaceVariant(requireContext()))
        }
        gravity = Gravity.START
        setPadding(Ui.dp(requireContext(), 12f), Ui.dp(requireContext(), 14f), Ui.dp(requireContext(), 12f), Ui.dp(requireContext(), 14f))
    }

    private fun swatches(): View {
        val ctx = requireContext()
        // One line, never cut at either edge: every colour takes an equal share of the row and sits
        // centred in its share, so the gaps stay even and the last dot cannot fall off the card.
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(Ui.dp(ctx, 6f), Ui.dp(ctx, 10f), Ui.dp(ctx, 6f), Ui.dp(ctx, 12f))
        }
        for (accent in Accent.entries) {
            val selected = accent == prefs.accent
            val cell = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            cell.addView(MaterialCardView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 26f), Ui.dp(ctx, 26f))
                radius = Ui.dp(ctx, 13f).toFloat()
                cardElevation = 0f
                setCardBackgroundColor(accentColor(accent))
                strokeWidth = if (selected) Ui.dp(ctx, 2f) else 0
                strokeColor = Ui.onSurface(ctx)
                isClickable = true
                contentDescription = getString(accent.label)
                setOnClickListener {
                    prefs.accent = accent
                    restart()
                }
            })
            row.addView(cell)
        }
        return row
    }

    private fun accentColor(accent: Accent): Int = ContextCompat.getColor(requireContext(), accent.colorRes)

    /** A minute of the day as the clock he reads, in his own 12/24 choice. */
    private fun clockLabel(minutes: Int): String = com.abobakerahmed.rafiq.core.TimeFmt.clock(minutes)

    /** The hour the salawat goes quiet, or the hour it comes back. */
    private fun pickQuietHour(from: Boolean) {
        val current = if (from) prefs.salawatQuietFrom else prefs.salawatQuietTo
        android.app.TimePickerDialog(
            requireContext(),
            { _, hour, minute ->
                if (from) prefs.salawatQuietFrom = hour * 60 + minute else prefs.salawatQuietTo = hour * 60 + minute
                com.abobakerahmed.rafiq.core.SalawatScheduler.arm(requireContext())
                build()
            },
            (current / 60) % 24, current % 60, prefs.timeFormat24
        ).show()
    }

    /** The owner's certificate, so the installed build can be checked against it. */
    private val ownerCertSha256 = "1f6cfef90fdf3ff150a57273a9ea20c5876e3c02fd48656dc5a794be4f55bde8"

    private fun installedCertSha256(): String? = runCatching {
        val pm = requireContext().packageManager
        val pkg = requireContext().packageName
        val sigs = if (android.os.Build.VERSION.SDK_INT >= 28) {
            pm.getPackageInfo(pkg, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
                .signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, android.content.pm.PackageManager.GET_SIGNATURES).signatures
        }
        val signature = sigs?.firstOrNull() ?: return@runCatching null
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
        digest.joinToString("") { "%02x".format(it) }
    }.getOrNull()

    /** Reads the certificate this build is signed with and says whether it is the owner's. */
    private fun showSignatureIntegrity() {
        val ctx = requireContext()
        val actual = installedCertSha256()
        val body = when {
            actual == null -> getString(R.string.sign_check_fail)
            actual.equals(ownerCertSha256, ignoreCase = true) -> getString(R.string.sign_check_ok)
            else -> getString(R.string.sign_check_bad)
        }
        val detail = actual?.chunked(16)?.joinToString("\n") ?: ""
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.sign_check_title)
            .setMessage(body + if (detail.isNotEmpty()) "\n\n" + detail else "")
            .setPositiveButton(R.string.calendar_close, null)
            .show()
    }

    // ---------- labels ----------

    private fun themeLabel() = getString(
        when (prefs.theme) {
            ThemeMode.SYSTEM -> R.string.theme_system
            ThemeMode.LIGHT -> R.string.theme_light
            ThemeMode.CHARCOAL -> R.string.theme_charcoal
            ThemeMode.AMOLED -> R.string.theme_amoled
        }
    )

    private fun langLabel() = getString(
        when (prefs.lang) {
            AppLang.SYSTEM -> R.string.lang_system
            AppLang.ARABIC -> R.string.lang_ar
            AppLang.ENGLISH -> R.string.lang_en
        }
    )

    private fun highLatLabel() = getString(
        when (prefs.highLat) {
            HighLat.NONE -> R.string.highlat_none
            HighLat.MIDDLE_OF_NIGHT -> R.string.highlat_middle
            HighLat.ONE_SEVENTH -> R.string.highlat_seventh
        }
    )

    private fun hijriLabel(): String =
        if (prefs.hijriOffset == 0) getString(R.string.no_adjust)
        else getString(R.string.days_signed, com.abobakerahmed.rafiq.core.TimeFmt.digits(if (prefs.hijriOffset > 0) "+${prefs.hijriOffset}" else "${prefs.hijriOffset}"))

    // ---------- dialogs ----------

    private fun choose(title: String, labels: List<String>, selected: Int, onPick: (Int) -> Unit) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(title)
            .setSingleChoiceItems(labels.toTypedArray(), selected) { dialog, which ->
                dialog.dismiss()
                onPick(which)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun pickTheme() = choose(
        getString(R.string.settings_theme),
        ThemeMode.entries.map {
            getString(
                when (it) {
                    ThemeMode.SYSTEM -> R.string.theme_system
                    ThemeMode.LIGHT -> R.string.theme_light
                    ThemeMode.CHARCOAL -> R.string.theme_charcoal
                    ThemeMode.AMOLED -> R.string.theme_amoled
                }
            )
        },
        ThemeMode.entries.indexOf(prefs.theme)
    ) { which ->
        prefs.theme = ThemeMode.entries[which]
        ThemeManager.applyNightMode(prefs)
        restart()
    }

    private fun pickLanguage() = choose(
        getString(R.string.settings_language),
        AppLang.entries.map {
            getString(
                when (it) {
                    AppLang.SYSTEM -> R.string.lang_system
                    AppLang.ARABIC -> R.string.lang_ar
                    AppLang.ENGLISH -> R.string.lang_en
                }
            )
        },
        AppLang.entries.indexOf(prefs.lang)
    ) { which ->
        prefs.lang = AppLang.entries[which]
        com.abobakerahmed.rafiq.core.Dates.forceArabic = when (prefs.lang) {
            AppLang.ARABIC -> true
            AppLang.ENGLISH -> false
            AppLang.SYSTEM -> null
        }
        ThemeManager.applyLanguage(prefs)
        restart()
    }

    private fun pickMethod() = choose(
        getString(R.string.settings_calc),
        CalcMethod.entries.map { getString(it.label) },
        CalcMethod.entries.indexOf(prefs.method)
    ) { which ->
        prefs.method = CalcMethod.entries[which]
        PrayerScheduler.arm(requireContext())
        build()
    }

    private fun pickMadhab() = choose(
        getString(R.string.settings_madhab),
        listOf(getString(R.string.madhab_shafi), getString(R.string.madhab_hanafi)),
        if (prefs.madhab == Madhab.HANAFI) 1 else 0
    ) { which ->
        prefs.madhab = if (which == 1) Madhab.HANAFI else Madhab.SHAFI
        PrayerScheduler.arm(requireContext())
        build()
    }

    private fun pickHighLat() = choose(
        getString(R.string.settings_highlat),
        HighLat.entries.map {
            getString(
                when (it) {
                    HighLat.NONE -> R.string.highlat_none
                    HighLat.MIDDLE_OF_NIGHT -> R.string.highlat_middle
                    HighLat.ONE_SEVENTH -> R.string.highlat_seventh
                }
            )
        },
        HighLat.entries.indexOf(prefs.highLat)
    ) { which ->
        prefs.highLat = HighLat.entries[which]
        PrayerScheduler.arm(requireContext())
        build()
    }

    private fun pickHijriOffset() = choose(
        getString(R.string.settings_hijri_offset),
        (-2..2).map { d ->
            if (d == 0) getString(R.string.no_adjust) else getString(R.string.days_signed, if (d > 0) "+$d" else "$d")
        },
        2
    ) { which ->
        prefs.hijriOffset = which - 2
        build()
    }

    /** One half of the version row: its mark and its words, centred in its own half. */
    private fun versionHalf(iconRes: Int, text: String): LinearLayout =
        LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(ImageView(requireContext()).apply {
                setImageResource(iconRes)
                imageTintList = android.content.res.ColorStateList.valueOf(Ui.onSurfaceVariant(requireContext()))
                layoutParams = LinearLayout.LayoutParams(
                    Ui.dp(requireContext(), 13f), Ui.dp(requireContext(), 13f)
                )
            })
            addView(TextView(requireContext()).apply {
                setText(text)
                textSize = 11.5f
                setTextColor(Ui.onSurfaceVariant(requireContext()))
                setPadding(Ui.dp(requireContext(), 5f), 0, 0, 0)
            })
        }

    /** Whether Android is already keeping its hands off this app's background work. */
    private fun batteryExempt(): Boolean {
        val pm = requireContext().getSystemService(android.os.PowerManager::class.java) ?: return false
        return runCatching { pm.isIgnoringBatteryOptimizations(requireContext().packageName) }.getOrDefault(false)
    }

    /** Opens Android's own dialog for the exemption; nothing is granted behind his back. */
    private fun askBatteryExemption() {
        val ctx = requireContext()
        val direct = android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            .setData(android.net.Uri.parse("package:" + ctx.packageName))
        runCatching { ctx.startActivity(direct) }.onFailure {
            runCatching {
                ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
        build()
    }

    /** How long before a prayer its notification appears: 0 to 60 minutes in fives. */
    private fun pickNotifLead() = choose(
        getString(R.string.notif_lead_row),
        (0..60 step 5).map { getString(R.string.minutes, com.abobakerahmed.rafiq.core.TimeFmt.digits(it)) },
        (prefs.notifLeadMinutes / 5).coerceIn(0, 12)
    ) { which ->
        prefs.notifLeadMinutes = which * 5
        PrayerScheduler.arm(requireContext())
        build()
    }

    /** How long a notification outlasts its alert: 0 to 30 minutes in ones. */
    private fun pickNotifAfter() = choose(
        getString(R.string.notif_after_row),
        (0..30).map { getString(R.string.minutes, com.abobakerahmed.rafiq.core.TimeFmt.digits(it)) },
        prefs.notifAfterMinutes.coerceIn(0, 30)
    ) { which ->
        prefs.notifAfterMinutes = which
        build()
    }

    private fun pickPreMinutes() = choose(
        getString(R.string.pre_adhan),
        listOf(5, 10, 15, 20, 30).map { getString(R.string.minutes, com.abobakerahmed.rafiq.core.TimeFmt.digits(it)) },
        listOf(5, 10, 15, 20, 30).indexOf(prefs.preAdhanMinutes).coerceAtLeast(0)
    ) { which ->
        prefs.preAdhanMinutes = listOf(5, 10, 15, 20, 30)[which]
        PrayerScheduler.arm(requireContext())
        build()
    }


    // ---------- location ----------

    private fun locationModeLabel(): String = getString(
        when (prefs.locationMode) {
            Prefs.MODE_CITY -> R.string.location_mode_city
            Prefs.MODE_MANUAL -> R.string.location_mode_manual
            else -> R.string.location_mode_device
        }
    )

    private fun manualLabel(): String =
        if (prefs.hasLocation) String.format(java.util.Locale.US, "%.4f, %.4f", prefs.latitude, prefs.longitude)
        else "—"

    private fun pickLocationMode() = choose(
        getString(R.string.location_mode),
        listOf(
            getString(R.string.location_mode_device),
            getString(R.string.location_mode_city),
            getString(R.string.location_mode_manual)
        ),
        when (prefs.locationMode) {
            Prefs.MODE_CITY -> 1
            Prefs.MODE_MANUAL -> 2
            else -> 0
        }
    ) { which ->
        when (which) {
            0 -> {
                prefs.locationMode = Prefs.MODE_DEVICE
                (activity as? com.abobakerahmed.rafiq.ui.MainActivity)?.requestLocationPermission()
            }
            1 -> {
                prefs.locationMode = Prefs.MODE_CITY
                build()
                pickCity()
                return@choose
            }
            else -> {
                prefs.locationMode = Prefs.MODE_MANUAL
                build()
                pickManualCoordinates()
                return@choose
            }
        }
        PrayerScheduler.arm(requireContext())
        build()
    }

    private fun pickCity() {
        val ctx = requireContext()
        val list = android.widget.ListView(ctx)
        val input = android.widget.EditText(ctx).apply {
            hint = getString(R.string.search_city_hint)
            setSingleLine()
            setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 10f), Ui.dp(ctx, 16f), Ui.dp(ctx, 10f))
        }
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            addView(input)
            addView(list, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 340f)))
        }
        val adapter = android.widget.ArrayAdapter<String>(ctx, android.R.layout.simple_list_item_1, ArrayList())
        list.adapter = adapter
        val dialog = MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.search_city_hint)
            .setView(box)
            .setNegativeButton(R.string.cancel, null)
            .create()

        fun refresh() {
            val query = input.text.toString()
            val results = CityRepository.search(ctx, query)
            adapter.clear()
            adapter.addAll(results.map { city -> "${city.label(true)} — ${city.country}" })
            adapter.notifyDataSetChanged()
            list.setOnItemClickListener { _, _, position, _ ->
                val city = results.getOrNull(position) ?: return@setOnItemClickListener
                prefs.cityName = city.label(true)
                prefs.cityNameEn = city.name
                prefs.cityLat = city.latitude.toFloat()
                prefs.cityLon = city.longitude.toFloat()
                prefs.cityTimezone = city.timezone
                prefs.locationLabel = city.label(true)
                PrayerScheduler.arm(requireContext())
                dialog.dismiss()
                build()
            }
        }
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) = refresh()
        })
        refresh()
        dialog.show()
    }

    private fun pickManualCoordinates() {
        val ctx = requireContext()
        val input = android.widget.EditText(ctx).apply {
            hint = getString(R.string.manual_coords_hint)
            setSingleLine()
            setText(if (prefs.hasLocation) String.format(java.util.Locale.US, "%.4f, %.4f", prefs.latitude, prefs.longitude) else "")
        }
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 20f), Ui.dp(ctx, 8f), Ui.dp(ctx, 20f), 0)
            addView(input)
        }
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.manual_coords)
            .setView(box)
            .setPositiveButton(R.string.save) { _, _ ->
                val parts = input.text.toString().split(",").map { it.trim() }.filter { it.isNotEmpty() }
                val lat = parts.getOrNull(0)?.toDoubleOrNull()
                val lon = parts.getOrNull(1)?.toDoubleOrNull()
                if (lat == null || lon == null || lat.isNaN() || lon.isNaN() ||
                    lat < -90.0 || lat > 90.0 || lon < -180.0 || lon > 180.0
                ) {
                    Toast.makeText(ctx, getString(R.string.invalid_coords), Toast.LENGTH_LONG).show()
                } else {
                    prefs.latitude = lat.toFloat()
                    prefs.longitude = lon.toFloat()
                    prefs.locationLabel = String.format(java.util.Locale.US, "%.4f, %.4f", lat, lon)
                    PrayerScheduler.arm(ctx)
                    build()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // ---------- sounds ----------


    private fun currentSound(slot: String): String = when (slot) {
        KEY_GENERAL -> prefs.soundGeneral
        KEY_FAJR -> prefs.soundFajr
        KEY_OTHER -> prefs.soundOther
        KEY_PRE -> prefs.soundPrePrayer
        KEY_IQAMA -> prefs.soundIqama
        KEY_DUA -> prefs.soundDua
        KEY_SALAWAT -> prefs.soundSalawat
        KEY_QYAM -> prefs.soundQiyam
        else -> prefs.soundAdhkar
    }

    private fun setSound(slot: String, id: String) {
        when (slot) {
            KEY_GENERAL -> prefs.soundGeneral = id
            KEY_FAJR -> prefs.soundFajr = id
            KEY_OTHER -> prefs.soundOther = id
            KEY_PRE -> prefs.soundPrePrayer = id
            KEY_IQAMA -> prefs.soundIqama = id
            KEY_DUA -> prefs.soundDua = id
            KEY_SALAWAT -> prefs.soundSalawat = id
            KEY_QYAM -> prefs.soundQiyam = id
            else -> prefs.soundAdhkar = id
        }
    }

    private fun defaultFor(slot: String): String = when (slot) {
        KEY_GENERAL -> SoundStore.BUNDLED_RAFIQ
        KEY_FAJR -> SoundStore.BUNDLED_FAJR_ALAFASY
        KEY_OTHER -> SoundStore.BUNDLED_QATAMI
        KEY_PRE -> SoundStore.BUNDLED_PRE_SALLATI
        KEY_IQAMA -> SoundStore.BUNDLED_IQAMA_HUSARY
        KEY_DUA -> SoundStore.BUNDLED_DUA_AFTER_ADHAN
        KEY_SALAWAT -> SoundStore.BUNDLED_SALAWAT
        KEY_QYAM -> SoundStore.BUNDLED_QIYAM
        else -> SoundStore.BUNDLED_ADHKAR_ALERT
    }

    /** A row that shows a colour swatch and opens the named palette. */
    private fun colourRow(label: String, current: Int, onPick: (Int) -> Unit): View {
        val ctx = requireContext()
        // The app's own palette, named, instead of an ad-hoc swatch list: gold, emerald and the rest.
        val names = mutableListOf(R.string.color_white, R.string.color_cream)
        val values = mutableListOf(0xFFFFFFFF.toInt(), 0xFFF2EDE3.toInt())
        for (accent in com.abobakerahmed.rafiq.core.Accent.values()) {
            names.add(accent.label)
            values.add(androidx.core.content.ContextCompat.getColor(ctx, accent.colorRes))
        }
        names.add(R.string.color_charcoal); values.add(0xFF1E1E1E.toInt())
        names.add(R.string.color_black); values.add(0xFF000000.toInt())
        names.add(R.string.color_none); values.add(0x00000000)
        val index = values.indexOfFirst { it == current }.coerceAtLeast(0)
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 12f), Ui.dp(ctx, 12f), Ui.dp(ctx, 12f))
            isClickable = true
            isFocusable = true
            addView(TextView(ctx).apply {
                text = label
                textSize = 15f
                setTextColor(Ui.onSurface(ctx))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(android.view.View(ctx).apply {
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(values[index])
                    cornerRadius = Ui.dp(ctx, 8f).toFloat()
                    setStroke(Ui.dp(ctx, 1f), Ui.onSurfaceVariant(ctx))
                }
                layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 26f), Ui.dp(ctx, 26f))
            })
            addView(TextView(ctx).apply {
                text = getString(names[index])
                textSize = 13f
                setTextColor(Ui.onSurfaceVariant(ctx))
                setPadding(Ui.dp(ctx, 8f), 0, 0, 0)
            })
            setOnClickListener {
                MaterialAlertDialogBuilder(ctx)
                    .setTitle(label)
                    .setSingleChoiceItems(names.map { getString(it) }.toTypedArray(), index) { dialog, which ->
                        dialog.dismiss()
                        onPick(values[which])
                    }
                    .setNegativeButton(R.string.cancel, null)
                    .show()
            }
        }
        return box
    }

    private fun pickWidgetRefresh() = choose(
        getString(R.string.widget_refresh),
        listOf(1, 3, 6, 12, 24).map { getString(R.string.widget_refresh_fmt, com.abobakerahmed.rafiq.core.TimeFmt.digits(it.toString())) },
        listOf(1, 3, 6, 12, 24).indexOf(prefs.widgetRefreshHours).coerceAtLeast(0)
    ) { which ->
        prefs.widgetRefreshHours = listOf(1, 3, 6, 12, 24)[which]
        com.abobakerahmed.rafiq.core.WidgetRender.refresh(requireContext())
        build()
    }

    /** A row with a value slider, used for the per-thing text sizes. */
    /**
     * A slider with a minus on its left and a plus on its right: he asked for the buttons to sit on
     * either side of the bar, not around the number. The bar moves in the same steps the buttons do.
     */
    private fun sliderWithSteppers(label: String, value: Int, min: Int, max: Int, step: Int, onChange: (Int) -> Unit): View {
        val ctx = requireContext()
        var current = value.coerceIn(min, max)
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 8f), Ui.dp(ctx, 12f), Ui.dp(ctx, 6f))
        }
        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(TextView(ctx).apply {
            text = label
            setTextAppearance(R.style.TextAppearance_Rafiq_Body)
            setTextColor(Ui.onSurface(ctx))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val valueText = TextView(ctx).apply {
            text = getString(R.string.percent_fmt, com.abobakerahmed.rafiq.core.TimeFmt.digits(current))
            setTextAppearance(R.style.TextAppearance_Rafiq_Body)
            setTextColor(Ui.onSurfaceVariant(ctx))
        }
        head.addView(valueText)
        box.addView(head)

        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(ctx, 4f), 0, 0)
        }
        val bar = android.widget.SeekBar(ctx).apply {
            this.max = (max - min) / step
            progress = ((current - min) / step).coerceIn(0, this.max)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        fun setValue(next: Int, fromBar: Boolean) {
            val clamped = (next.coerceIn(min, max) / step) * step
            if (clamped == current) return
            current = clamped
            valueText.text = getString(R.string.percent_fmt, com.abobakerahmed.rafiq.core.TimeFmt.digits(current))
            if (!fromBar) bar.progress = ((current - min) / step).coerceIn(0, bar.max)
            onChange(current)
        }
        bar.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: android.widget.SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) setValue(min + progress * step, true)
            }
            override fun onStartTrackingTouch(sb: android.widget.SeekBar?) {}
            override fun onStopTrackingTouch(sb: android.widget.SeekBar?) {}
        })
        fun sideButton(text: String, delta: Int) = com.google.android.material.button.MaterialButton(ctx).apply {
            this.text = text
            textSize = 17f
            minWidth = 0
            minimumWidth = 0
            setPadding(0, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 36f), Ui.dp(ctx, 32f))
            setOnClickListener { setValue(current + delta, false) }
        }
        row.addView(sideButton("−", -step))
        row.addView(bar)
        row.addView(sideButton("+", step))
        box.addView(row)
        return box
    }

    /** A size control with a minus and a plus on either side of the value he reads. */
    private fun stepperRow(label: String, value: Int, min: Int, max: Int, step: Int, onChange: (Int) -> Unit): View {
        val ctx = requireContext()
        var current = value.coerceIn(min, max)
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 8f), Ui.dp(ctx, 12f), Ui.dp(ctx, 4f))
        }
        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(TextView(ctx).apply {
            text = label
            setTextAppearance(R.style.TextAppearance_Rafiq_Body)
            setTextColor(Ui.onSurface(ctx))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val valueText = TextView(ctx).apply {
            text = getString(R.string.percent_fmt, com.abobakerahmed.rafiq.core.TimeFmt.digits(current))
            setTextAppearance(R.style.TextAppearance_Rafiq_Body)
            setTextColor(Ui.onSurfaceVariant(ctx))
            gravity = Gravity.CENTER
            minWidth = Ui.dp(ctx, 56f)
        }
        fun apply(next: Int) {
            val clamped = next.coerceIn(min, max)
            if (clamped == current) return
            current = clamped
            valueText.text = getString(R.string.percent_fmt, com.abobakerahmed.rafiq.core.TimeFmt.digits(current))
            onChange(current)
        }
        val minus = com.google.android.material.button.MaterialButton(ctx).apply {
            text = "−"
            textSize = 17f
            minWidth = 0
            minimumWidth = 0
            setPadding(0, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 36f), Ui.dp(ctx, 32f))
            setOnClickListener { apply(current - step) }
        }
        val plus = com.google.android.material.button.MaterialButton(ctx).apply {
            text = "+"
            textSize = 17f
            minWidth = 0
            minimumWidth = 0
            setPadding(0, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 36f), Ui.dp(ctx, 32f))
            setOnClickListener { apply(current + step) }
        }
        val control = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL or Gravity.CENTER_HORIZONTAL
            setPadding(0, Ui.dp(ctx, 6f), 0, Ui.dp(ctx, 6f))
        }
        control.addView(minus)
        control.addView(valueText)
        control.addView(plus)
        box.addView(head)
        box.addView(control)
        return box
    }

    private fun sliderRow(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit): View {
        val ctx = requireContext()
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 8f), Ui.dp(ctx, 12f), Ui.dp(ctx, 4f))
        }
        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val valueText = TextView(ctx).apply {
            text = getString(R.string.percent_fmt, com.abobakerahmed.rafiq.core.TimeFmt.digits(value))
            setTextAppearance(R.style.TextAppearance_Rafiq_Body)
            setTextColor(Ui.onSurfaceVariant(ctx))
        }
        head.addView(TextView(ctx).apply {
            text = label
            setTextAppearance(R.style.TextAppearance_Rafiq_Body)
            setTextColor(Ui.onSurface(ctx))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        head.addView(valueText)
        box.addView(head)
        box.addView(android.widget.SeekBar(ctx).apply {
            this.max = max - min
            progress = (value.coerceIn(min, max)) - min
            setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: android.widget.SeekBar?, progress: Int, fromUser: Boolean) {
                    valueText.text = getString(
                        R.string.percent_fmt,
                        com.abobakerahmed.rafiq.core.TimeFmt.digits(progress + min)
                    )
                }

                override fun onStartTrackingTouch(bar: android.widget.SeekBar?) {}

                override fun onStopTrackingTouch(bar: android.widget.SeekBar?) {
                    onChange((bar?.progress ?: 0) + min)
                }
            })
        })
        return box
    }

    private fun adhkarFontLabel() = fontLabel(prefs.adhkarFont)

    private fun pickAdhkarFont() = choose(
        getString(R.string.settings_adhkar_font),
        fontChoices(),
        prefs.adhkarFont.coerceIn(0, com.abobakerahmed.rafiq.ui.Fonts.FONT_LAST)
    ) { which ->
        if (which == com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE) {
            pendingFontFor = com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE
            pendingFontTarget = 1
            // Any file: phones report .ttf and .otf under a dozen different types, and a narrow
            // filter hides every font. The file itself is checked once it is picked.
            pickFontFile.launch(arrayOf("*/*"))
            return@choose
        }
        prefs.adhkarFont = which
        build()
    }

    private fun gregPatternLabel(): String = when (prefs.gregFormat) {
        1 -> getString(R.string.greg_dmy)
        2 -> getString(R.string.greg_day_month)
        3 -> getString(R.string.greg_month_year)
        4 -> getString(R.string.date_weekday_only)
        5 -> getString(R.string.greg_full)
        6 -> prefs.gregCustom
        else -> getString(R.string.greg_written)
    }

    private fun pickGregPattern() {
        val ctx = requireContext()
        val labels = listOf(
            getString(R.string.greg_written),
            getString(R.string.greg_dmy),
            getString(R.string.greg_day_month),
            getString(R.string.greg_month_year),
            getString(R.string.date_weekday_only),
            getString(R.string.greg_full),
            getString(R.string.fmt_custom)
        )
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.settings_greg_pattern)
            .setSingleChoiceItems(labels.toTypedArray(), prefs.gregFormat.coerceIn(0, 6)) { dialog, which ->
                dialog.dismiss()
                if (which == 6) askCustomPattern() else applyGregPattern(which)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun askCustomPattern() {
        val ctx = requireContext()
        val field = EditText(ctx).apply {
            setText(prefs.gregCustom)
            setSingleLine()
            hint = getString(R.string.custom_pattern_hint)
        }
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 20f), Ui.dp(ctx, 8f), Ui.dp(ctx, 20f), 0)
            addView(field)
            addView(infoRow(getString(R.string.custom_pattern_note)))
        }
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.fmt_custom)
            .setView(box)
            .setPositiveButton(R.string.reminder_save) { _, _ ->
                val pattern = field.text.toString().ifBlank { "dd/MM/yyyy" }
                prefs.gregCustom = pattern
                applyGregPattern(4)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun applyGregPattern(which: Int) {
        prefs.gregFormat = which
        com.abobakerahmed.rafiq.core.Dates.gregPattern = which
        com.abobakerahmed.rafiq.core.Dates.gregCustom = prefs.gregCustom
        restart()
    }

    /** How many times the salawat is said in a day. */
    private fun pickSalawatTimes() = choose(
        getString(R.string.salawat_times),
        (1..24).map { getString(R.string.salawat_times_fmt, com.abobakerahmed.rafiq.core.TimeFmt.digits(it.toString())) },
        prefs.salawatTimes - 1
    ) { which ->
        prefs.salawatTimes = which + 1
        com.abobakerahmed.rafiq.core.PrayerScheduler.arm(requireContext())
        build()
    }

    private val weekdayNames = listOf(
        R.string.day_mon, R.string.day_tue, R.string.day_wed, R.string.day_thu,
        R.string.day_fri, R.string.day_sat, R.string.day_sun
    )

    private fun salawatDaysLabel(): String {
        val mask = prefs.salawatDays
        if (mask == 0x7F) return getString(R.string.salawat_every_day)
        if (mask == 0) return getString(R.string.salawat_none)
        return weekdayNames.filterIndexed { index, _ -> (mask shr index) and 1 == 1 }
            .joinToString(" · ") { getString(it) }
    }

    private fun pickSalawatDays() {
        val ctx = requireContext()
        val names = weekdayNames.map { getString(it) }.toTypedArray()
        val checked = BooleanArray(7) { (prefs.salawatDays shr it) and 1 == 1 }
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.salawat_days)
            .setMultiChoiceItems(names, checked) { _, which, on -> checked[which] = on }
            .setPositiveButton(R.string.reminder_save) { _, _ ->
                var mask = 0
                for (i in 0 until 7) if (checked[i]) mask = mask or (1 shl i)
                prefs.salawatDays = mask
                com.abobakerahmed.rafiq.core.PrayerScheduler.arm(requireContext())
                build()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun pickSound(slot: String) {
        val ctx = requireContext()
        // Each slot offers only the sounds that belong to it, plus whatever he imported himself.
        val situation = when (slot) {
            KEY_FAJR, KEY_OTHER -> SoundStore.Slot.ADHAN
            KEY_IQAMA -> SoundStore.Slot.IQAMA
            KEY_PRE -> SoundStore.Slot.PRE
            KEY_ADHKAR -> SoundStore.Slot.ADHKAR
            KEY_DUA -> SoundStore.Slot.DUA
            KEY_SALAWAT -> SoundStore.Slot.SALAWAT
            KEY_QYAM -> SoundStore.Slot.QIYAM
            else -> SoundStore.Slot.GENERAL
        }
        val options = SoundStore.options(ctx, situation)
        val labels = options.map { it.label } + listOf(
            getString(R.string.sound_pick_file),
            getString(R.string.sound_delete)
        )
        val currentId = currentSound(slot)
        val currentIndex = options.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.pick_sound_title)
            .setSingleChoiceItems(labels.toTypedArray(), currentIndex) { dialog, which ->
                dialog.dismiss()
                when {
                    which < options.size -> {
                        setSound(slot, options[which].id)
                        build()
                    }
                    which == options.size -> {
                        pendingSoundSlot = slot
                        pickAudio.launch(arrayOf("audio/*"))
                    }
                    else -> {
                        if (currentId.startsWith("custom:")) {
                            deleteCustomSound(currentId)
                        } else {
                            setSound(slot, defaultFor(slot))
                            build()
                        }
                    }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun importSound(uri: Uri, slot: String) {
        val ctx = requireContext().applicationContext
        val name = displayName(uri)
        Toast.makeText(requireContext(), getString(R.string.location_fetching), Toast.LENGTH_SHORT).show()
        worker.execute {
            val id = SoundStore.import(ctx, uri, name)
            main.post {
                if (!isAdded) return@post
                if (id == null) {
                    Toast.makeText(requireContext(), getString(R.string.sound_copy_failed), Toast.LENGTH_LONG).show()
                } else {
                    setSound(slot, id)
                    Toast.makeText(requireContext(), getString(R.string.sound_copy_ok, name), Toast.LENGTH_LONG).show()
                    build()
                }
            }
        }
    }

    private fun displayName(uri: Uri): String {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "audio"
        runCatching {
            requireContext().contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0)
            }
        }
        return name
    }

    private fun deleteCustomSound(id: String) {
        val ctx = requireContext()
        SoundStore.delete(ctx, id)
        // Any slot pointing at the deleted sound falls back to its default, and we say so.
        for (slot in listOf(KEY_FAJR, KEY_OTHER, KEY_PRE, KEY_IQAMA, KEY_ADHKAR)) {
            if (currentSound(slot) == id) setSound(slot, defaultFor(slot))
        }
        Toast.makeText(ctx, getString(R.string.sound_deleted), Toast.LENGTH_LONG).show()
        build()
    }

    // ---------- the two full-screen screens, each with its own look ----------

    private var photoScope: String? = null

    private val pickScreenPhoto = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val scope = photoScope
        photoScope = null
        if (uri == null || scope == null) return@registerForActivityResult
        val ctx = requireContext().applicationContext
        Toast.makeText(requireContext(), getString(R.string.screen_photo_loading), Toast.LENGTH_SHORT).show()
        worker.execute {
            val ok = com.abobakerahmed.rafiq.core.ScreenStyle.importPhoto(ctx, uri, scope)
            main.post {
                if (!isAdded) return@post
                if (ok) prefs.setScreenInt(scope, com.abobakerahmed.rafiq.core.ScreenStyle.KEY_BACKGROUND, com.abobakerahmed.rafiq.core.ScreenStyle.BG_PHOTO)
                Toast.makeText(
                    requireContext(),
                    getString(if (ok) R.string.screen_photo_ok else R.string.screen_photo_failed),
                    Toast.LENGTH_LONG
                ).show()
                build()
            }
        }
    }

    /** One screen's look: background, opacity, face, colour, layout, buttons, and its preview. */
    private fun screenSection(scope: String) {
        val style = com.abobakerahmed.rafiq.core.ScreenStyle
        val card = card()
        // The card carries its own name at the top, and the note that used to sit under it in a
        // second card is its second line.
        content(card).addView(screenHeader(scope))
        content(card).addView(divider())
        content(card).addView(row(getString(R.string.screen_background), screenBackgroundLabel(scope)) { pickScreenBackground(scope) })
        content(card).addView(divider())
        // One switch for the whole transparency group, then its two bars, then the card behind the
        // text: all three optional, so a plain screen is a plain screen.
        content(card).addView(
            switchRow(getString(R.string.screen_effects), prefs.screenBool(scope, style.KEY_CLEAR, false)) { on ->
                prefs.setScreenBool(scope, style.KEY_CLEAR, on)
                prefs.setScreenBool(scope, style.KEY_EFFECTS, on)
                build()
            }
        )
        if (prefs.screenBool(scope, style.KEY_CLEAR, false)) {
            content(card).addView(divider())
            content(card).addView(opacityRow(scope))
            content(card).addView(divider())
            content(card).addView(blurRow(scope))
        }
        content(card).addView(divider())
        content(card).addView(
            switchRow(getString(R.string.screen_panel), prefs.screenBool(scope, style.KEY_PANEL, true)) { on ->
                prefs.setScreenBool(scope, style.KEY_PANEL, on)
                build()
            }
        )
        content(card).addView(divider())
        content(card).addView(row(getString(R.string.screen_font), screenFontLabel(scope)) { pickScreenFont(scope) })
        content(card).addView(divider())
        content(card).addView(row(getString(R.string.screen_accent), screenAccentLabel(scope)) { pickScreenAccent(scope) })
        content(card).addView(divider())
        content(card).addView(row(getString(R.string.screen_layout), screenLayoutLabel(scope)) { pickScreenLayout(scope) })
        content(card).addView(divider())
        content(card).addView(row(getString(R.string.screen_buttons), screenShapeLabel(scope)) { pickScreenShape(scope) })
        content(card).addView(divider())
        val previewId = "screen:" + scope
        val previewPlaying = previewingId == previewId
        content(card).addView(previewButton(
            getString(if (previewPlaying) R.string.preview_stop else R.string.preview_sound_screen)
        ) {
            if (previewPlaying) {
                stopPreview()
                build()
            } else {
                startPreview(
                    previewId,
                    scope,
                    when (scope) {
                        com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ADHAN -> prefs.soundOther
                        com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_DUA -> prefs.soundDua
                        else -> prefs.soundGeneral
                    }
                )
            }
        })
        container.addView(card)
    }

    /** The full-screen card's own header: its name, and the note that explains it. */
    private fun screenHeader(scope: String): View {
        val ctx = requireContext()
        val style = com.abobakerahmed.rafiq.core.ScreenStyle
        val adhan = scope == style.SCOPE_ADHAN
        val dua = scope == style.SCOPE_DUA
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, Ui.dp(ctx, 4f), 0, Ui.dp(ctx, 6f))
        }
        box.addView(TextView(ctx).apply {
            text = getString(
                when {
                    dua -> R.string.screen_header_dua
                    adhan -> R.string.screen_header_adhan
                    else -> R.string.screen_header_alarm
                }
            )
            textSize = 15f
            typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
            setTextColor(Ui.primary(ctx))
        })
        box.addView(TextView(ctx).apply {
            text = getString(
                when {
                    dua -> R.string.screen_note_dua
                    adhan -> R.string.screen_note_adhan
                    else -> R.string.screen_note_alarm
                }
            )
            textSize = 11.5f
            setTextColor(Ui.onSurfaceVariant(ctx))
            setPadding(0, Ui.dp(ctx, 4f), 0, 0)
        })
        return box
    }

    private fun screenBackgroundLabel(scope: String): String {
        val style = com.abobakerahmed.rafiq.core.ScreenStyle
        return when (prefs.screenInt(scope, style.KEY_BACKGROUND, style.BG_BLACK)) {
            style.BG_PHOTO ->
                if (style.hasPhoto(requireContext(), scope)) getString(R.string.screen_bg_photo)
                else getString(R.string.screen_bg_black)
            style.BG_WHITE -> getString(R.string.screen_bg_white)
            style.BG_COLOR -> getString(R.string.screen_bg_color)
            else -> getString(R.string.screen_bg_black)
        }
    }

    /** A custom background colour, offered as a short palette plus the current choice. */
    private fun pickScreenColor(scope: String) {
        val style = com.abobakerahmed.rafiq.core.ScreenStyle
        val palette = intArrayOf(
            0xFF101010.toInt(), 0xFF1E2430.toInt(), 0xFF10261F.toInt(),
            0xFF2A1B12.toInt(), 0xFF241426.toInt(), 0xFF0E2233.toInt()
        )
        val names = arrayOf(
            getString(R.string.screen_color_charcoal), getString(R.string.screen_color_navy),
            getString(R.string.screen_color_forest), getString(R.string.screen_color_coffee),
            getString(R.string.screen_color_plum), getString(R.string.screen_color_deep)
        )
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.screen_bg_color)
            .setItems(names) { _, which ->
                prefs.setScreenInt(scope, style.KEY_COLOR, palette[which])
                prefs.setScreenInt(scope, style.KEY_BACKGROUND, style.BG_COLOR)
                build()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun pickScreenBackground(scope: String) {
        val ctx = requireContext()
        val style = com.abobakerahmed.rafiq.core.ScreenStyle
        val options = ArrayList<String>()
        options.add(getString(R.string.screen_bg_black))
        options.add(getString(R.string.screen_bg_white))
        options.add(getString(R.string.screen_bg_color))
        options.add(getString(R.string.screen_pick_photo))
        if (style.hasPhoto(ctx, scope)) options.add(getString(R.string.screen_remove_photo))
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.screen_background)
            .setItems(options.toTypedArray()) { _, which ->
                when (which) {
                    0 -> {
                        prefs.setScreenInt(scope, style.KEY_BACKGROUND, style.BG_BLACK)
                        build()
                    }
                    1 -> {
                        prefs.setScreenInt(scope, style.KEY_BACKGROUND, style.BG_WHITE)
                        build()
                    }
                    2 -> pickScreenColor(scope)
                    3 -> {
                        photoScope = scope
                        pickScreenPhoto.launch(arrayOf("image/*"))
                    }
                    else -> {
                        style.clearPhoto(ctx, scope)
                        prefs.setScreenInt(scope, style.KEY_BACKGROUND, style.BG_BLACK)
                        build()
                    }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun screenFontLabel(scope: String): String =
        fontLabel(prefs.screenInt(scope, com.abobakerahmed.rafiq.core.ScreenStyle.KEY_FONT, 2))

    private fun pickScreenFont(scope: String) = choose(
        getString(R.string.screen_font),
        listOf(
            getString(R.string.font_readex),
            getString(R.string.font_cairo),
            getString(R.string.font_amiri),
            getString(R.string.font_motlaq),
            getString(R.string.font_device)
        ),
        prefs.screenInt(scope, com.abobakerahmed.rafiq.core.ScreenStyle.KEY_FONT, 2).coerceIn(0, 4)
    ) { which ->
        prefs.setScreenInt(scope, com.abobakerahmed.rafiq.core.ScreenStyle.KEY_FONT, which)
        build()
    }

    private fun screenAccentLabel(scope: String): String = getString(
        when (prefs.screenInt(scope, com.abobakerahmed.rafiq.core.ScreenStyle.KEY_ACCENT, 0)) {
            1 -> R.string.screen_accent_gold
            2 -> R.string.screen_accent_emerald
            3 -> R.string.screen_accent_blue
            4 -> R.string.screen_accent_silver
            else -> R.string.screen_accent_white
        }
    )

    private fun pickScreenAccent(scope: String) = choose(
        getString(R.string.screen_accent),
        listOf(
            getString(R.string.screen_accent_white),
            getString(R.string.screen_accent_gold),
            getString(R.string.screen_accent_emerald),
            getString(R.string.screen_accent_blue),
            getString(R.string.screen_accent_silver)
        ),
        prefs.screenInt(scope, com.abobakerahmed.rafiq.core.ScreenStyle.KEY_ACCENT, 0).coerceIn(0, 4)
    ) { which ->
        prefs.setScreenInt(scope, com.abobakerahmed.rafiq.core.ScreenStyle.KEY_ACCENT, which)
        build()
    }

    /** The three text positions he named: top, middle, bottom. */
    private fun screenLayoutLabel(scope: String): String {
        val style = com.abobakerahmed.rafiq.core.ScreenStyle
        return getString(
            when (prefs.screenInt(scope, style.KEY_LAYOUT, style.LAYOUT_CENTER)) {
                style.LAYOUT_TOP -> R.string.screen_layout_top
                style.LAYOUT_BOTTOM -> R.string.screen_layout_bottom
                else -> R.string.screen_layout_center
            }
        )
    }

    private fun pickScreenLayout(scope: String) {
        val style = com.abobakerahmed.rafiq.core.ScreenStyle
        val values = listOf(style.LAYOUT_TOP, style.LAYOUT_CENTER, style.LAYOUT_BOTTOM)
        val current = prefs.screenInt(scope, style.KEY_LAYOUT, style.LAYOUT_CENTER)
        choose(
            getString(R.string.screen_layout),
            listOf(
                getString(R.string.screen_layout_top),
                getString(R.string.screen_layout_center),
                getString(R.string.screen_layout_bottom)
            ),
            values.indexOf(current).coerceAtLeast(0)
        ) { which ->
            prefs.setScreenInt(scope, style.KEY_LAYOUT, values[which])
            build()
        }
    }

    /** How much of the background shows through, as a percentage, when transparency is on. */
    /** How soft the picture behind the text is: a real blur, from clear to heavy. */
    private fun blurRow(scope: String): View {
        val ctx = requireContext()
        val style = com.abobakerahmed.rafiq.core.ScreenStyle
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, Ui.dp(ctx, 8f), 0, Ui.dp(ctx, 4f))
        }
        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(TextView(ctx).apply {
            setText(R.string.screen_blur)
            setTextAppearance(R.style.TextAppearance_Rafiq_Body)
            setTextColor(Ui.onSurface(ctx))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val value = TextView(ctx).apply {
            text = com.abobakerahmed.rafiq.core.TimeFmt.digits(prefs.screenInt(scope, style.KEY_BLUR, 0).toString()) + "%"
            textSize = 13f
            setTextColor(Ui.primary(ctx))
        }
        head.addView(value)
        column.addView(head)
        column.addView(android.widget.SeekBar(ctx).apply {
            max = 100
            progress = prefs.screenInt(scope, style.KEY_BLUR, 0)
            setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: android.widget.SeekBar?, progress: Int, fromUser: Boolean) {
                    value.text = com.abobakerahmed.rafiq.core.TimeFmt.digits(progress.toString()) + "%"
                    prefs.setScreenInt(scope, style.KEY_BLUR, progress)
                }

                override fun onStartTrackingTouch(bar: android.widget.SeekBar?) {}

                override fun onStopTrackingTouch(bar: android.widget.SeekBar?) {}
            })
        })
        return column
    }

    private fun opacityRow(scope: String): View {
        val ctx = requireContext()
        val style = com.abobakerahmed.rafiq.core.ScreenStyle
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, Ui.dp(ctx, 8f), 0, Ui.dp(ctx, 4f))
        }
        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(TextView(ctx).apply {
            setText(R.string.screen_opacity)
            setTextAppearance(R.style.TextAppearance_Rafiq_Body)
            setTextColor(Ui.onSurface(ctx))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val value = TextView(ctx).apply {
            text = com.abobakerahmed.rafiq.core.TimeFmt.digits(prefs.screenInt(scope, style.KEY_OPACITY, 20).toString()) + "%"
            textSize = 13f
            setTextColor(Ui.primary(ctx))
        }
        head.addView(value)
        column.addView(head)
        column.addView(android.widget.SeekBar(ctx).apply {
            max = 100
            progress = prefs.screenInt(scope, style.KEY_OPACITY, 20)
            isEnabled = prefs.screenBool(scope, style.KEY_CLEAR, false)
            setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: android.widget.SeekBar?, progress: Int, fromUser: Boolean) {
                    value.text = com.abobakerahmed.rafiq.core.TimeFmt.digits(progress.toString()) + "%"
                    if (!fromUser) return
                    prefs.setScreenInt(scope, style.KEY_OPACITY, progress)
                }
                override fun onStartTrackingTouch(bar: android.widget.SeekBar?) {}
                override fun onStopTrackingTouch(bar: android.widget.SeekBar?) {
                    if (prefs.screenBool(scope, style.KEY_CLEAR, false)) build()
                }
            })
        })
        return column
    }

    private fun screenShapeLabel(scope: String): String = getString(
        if (prefs.screenInt(scope, com.abobakerahmed.rafiq.core.ScreenStyle.KEY_SHAPE, 0) ==
            com.abobakerahmed.rafiq.core.ScreenStyle.SHAPE_ROUNDED
        ) R.string.screen_shape_rounded else R.string.screen_shape_pill
    )

    private fun pickScreenShape(scope: String) = choose(
        getString(R.string.screen_buttons),
        listOf(getString(R.string.screen_shape_pill), getString(R.string.screen_shape_rounded)),
        if (prefs.screenInt(scope, com.abobakerahmed.rafiq.core.ScreenStyle.KEY_SHAPE, 0) ==
            com.abobakerahmed.rafiq.core.ScreenStyle.SHAPE_ROUNDED
        ) 1 else 0
    ) { which ->
        prefs.setScreenInt(
            scope,
            com.abobakerahmed.rafiq.core.ScreenStyle.KEY_SHAPE,
            if (which == 1) com.abobakerahmed.rafiq.core.ScreenStyle.SHAPE_ROUNDED
            else com.abobakerahmed.rafiq.core.ScreenStyle.SHAPE_PILL
        )
        build()
    }

    // ---------- previews: every screen and sound can be seen and heard before it is relied on ----------

    private var previewPlayer: android.media.MediaPlayer? = null
    /** The sound being previewed right now, so the same button stops it. */
    private var previewingId: String? = null

    /** A preview that starts the tone and its screen together and stops both from the same row. */
    private fun previewToggleRow(label: String, id: String, scope: String?, soundId: String): View {
        val ctx = requireContext()
        val playing = previewingId == id
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = Ui.dp(ctx, 50f)
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 8f), Ui.dp(ctx, 12f), Ui.dp(ctx, 8f))
            isClickable = true
            isFocusable = true
            setOnClickListener {
                if (previewingId == id) {
                    stopPreview()
                    build()
                } else {
                    startPreview(id, scope, soundId)
                }
            }
        }
        row.addView(TextView(ctx).apply {
            text = label
            textSize = 13f
            setTextColor(Ui.onSurface(ctx))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(TextView(ctx).apply {
            text = getString(if (playing) R.string.preview_stop else R.string.preview_play)
            textSize = 12f
            typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
            setTextColor(Ui.primary(ctx))
        })
        return row
    }

    private fun previewRow(label: String, onClick: () -> Unit): View {
        val ctx = requireContext()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = Ui.dp(ctx, 50f)
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 8f), Ui.dp(ctx, 12f), Ui.dp(ctx, 8f))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
        row.addView(TextView(ctx).apply {
            text = "\u25B6"
            textSize = 13f
            setTextColor(Ui.primary(ctx))
            setPadding(0, 0, Ui.dp(ctx, 10f), 0)
        })
        row.addView(TextView(ctx).apply {
            text = label
            setTextAppearance(R.style.TextAppearance_Rafiq_Body)
            setTextColor(Ui.primary(ctx))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        return row
    }

    /** A sound row with its own preview button: the tone alone, and the same button stops it. */
    private fun soundRow(
        label: String,
        soundId: String,
        onPick: () -> Unit
    ): View {
        val ctx = requireContext()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = Ui.dp(ctx, 52f)
        }
        val column = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        column.addView(TextView(ctx).apply {
            text = label
            textSize = 14f
            setTextColor(Ui.onSurface(ctx))
        })
        column.addView(TextView(ctx).apply {
            text = SoundStore.label(ctx, soundId)
            textSize = 11.5f
            setTextColor(Ui.onSurfaceVariant(ctx))
            setPadding(0, Ui.dp(ctx, 2f), 0, 0)
        })
        row.addView(column, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val playing = previewingId == soundId
        row.addView(TextView(ctx).apply {
            text = getString(if (playing) R.string.preview_stop else R.string.preview_play)
            textSize = 12f
            typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
            setTextColor(Ui.primary(ctx))
            val pad = Ui.dp(ctx, 8f)
            setPadding(pad, pad, pad, pad)
            isClickable = true
            setOnClickListener { togglePreview(soundId, null) }
        })
        row.setOnClickListener { onPick() }
        return row
    }

    /** A preview that fills the card: the tone plays while the real screen opens. */
    private fun previewButton(label: String, onClick: () -> Unit): View {
        val ctx = requireContext()
        return com.google.android.material.button.MaterialButton(
            ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle
        ).apply {
            text = label
            textSize = 13f
            isAllCaps = false
            setTextColor(Ui.primary(ctx))
            strokeColor = android.content.res.ColorStateList.valueOf(Ui.outline(ctx))
            strokeWidth = Ui.dp(ctx, 1f)
            backgroundTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.TRANSPARENT)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = Ui.dp(ctx, 8f)
                bottomMargin = Ui.dp(ctx, 4f)
            }
            setOnClickListener { onClick() }
        }
    }

    /** Starts the tone, or stops it when it is already playing, from one button. */
    private fun togglePreview(id: String, scope: String?) {
        if (previewingId == id) {
            stopPreview()
            build()
            return
        }
        startPreview(id, scope, id)
    }

    /**
     * Starts one preview, and only one at a time. The adhan and the alarm screens play their own
     * tone, so the settings player stays out of it there: two players on one preview is the double
     * sound he is hearing. Everywhere else the settings player is the only sound.
     */
    private fun startPreview(id: String, scope: String?, soundId: String?) {
        stopPreview()
        // Only the alarm screen rings from its own player. The adhan and dua screens have no sound
        // of their own, so their preview's tone is played here and stopped when they close.
        val screenPlaysItsOwnTone = scope == com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ALARM
        if (soundId != null && !screenPlaysItsOwnTone) playSound(soundId)
        previewingId = id
        if (scope != null) previewScreen(scope)
        build()
    }

    private fun stopPreview() {
        com.abobakerahmed.rafiq.core.PreviewAudio.stop()
        runCatching { previewPlayer?.release() }
        previewPlayer = null
        previewingId = null
        // Closes the preview screen that was opened with it, if it is still up.
        runCatching {
            requireContext().sendBroadcast(
                android.content.Intent(com.abobakerahmed.rafiq.core.Preview.ACTION_STOP)
                    .setPackage(requireContext().packageName)
            )
        }
    }

    /** Plays one sound id once, so the preview is the real tone. */
    private fun playSound(id: String) {
        com.abobakerahmed.rafiq.core.PreviewAudio.play(requireContext(), id)
    }

    /** Opens the real full-screen screen with sample content. */
    private fun previewScreen(scope: String) {
        val ctx = requireContext()
        val style = com.abobakerahmed.rafiq.core.ScreenStyle
        if (scope == style.SCOPE_DUA) {
            val at = com.abobakerahmed.rafiq.core.TimeFmt.clock(18 * 60 + 4)
            startActivity(
                com.abobakerahmed.rafiq.ui.adhan.AdhanActivity.intent(
                    ctx, "MAGHRIB", at, preview = true, dua = true
                )
            )
            return
        }
        if (scope == style.SCOPE_ADHAN) {
            val at = com.abobakerahmed.rafiq.core.TimeFmt.clock(18 * 60 + 4)
            startActivity(
                com.abobakerahmed.rafiq.ui.adhan.AdhanActivity.intent(ctx, "MAGHRIB", at, preview = true)
            )
        } else {
            startActivity(
                com.abobakerahmed.rafiq.ui.alarm.AlarmActivity.intent(
                    ctx, -1L, getString(R.string.reminder_default_label),
                    com.abobakerahmed.rafiq.core.TimeFmt.clock(4 * 60 + 11),
                    prefs.soundGeneral, 10, com.abobakerahmed.rafiq.core.Reminders.VOLUME_NOTHING,
                    preview = true
                )
            )
        }
    }

    /** The dua after the adhan, shown as it will be read. */
    private fun previewDua() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.dua_after_adhan)
            .setMessage(R.string.dua_after_adhan_text)
            .setPositiveButton(R.string.save, null)
            .show()
    }

    /** The developer's contact channels, in the order he gave them. */
    private fun contacts(): List<Pair<String, String>> = listOf(
        "WhatsApp" to "https://wa.me/201029881145",
        "Telegram" to "https://t.me/AbobakerHemida",
        "Gmail" to "mailto:abobaker.hemida@gmail.com",
        "GitHub" to "https://github.com/Dev-Abobaker"
    )

    private fun linkRow(label: String, url: String): View {
        val ctx = requireContext()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = Ui.dp(ctx, 50f)
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 8f), Ui.dp(ctx, 12f), Ui.dp(ctx, 8f))
            isClickable = true
            isFocusable = true
            // The channels are English wherever the app runs, so the row always reads left to
            // right in its own order: the link, then its name, then its icon.
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setOnClickListener {
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            }
        }
        val iconRes = when (label) {
            "WhatsApp" -> R.drawable.ic_whatsapp
            "Telegram" -> R.drawable.ic_telegram
            "Gmail" -> R.drawable.ic_gmail
            else -> R.drawable.ic_github
        }
        row.addView(TextView(ctx).apply {
            text = url.removePrefix("mailto:").removePrefix("https://")
            setTextAppearance(R.style.TextAppearance_Rafiq_Body)
            textSize = 13f
            setTextColor(Ui.onSurfaceVariant(ctx))
            gravity = Gravity.START
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(TextView(ctx).apply {
            text = label
            setTextAppearance(R.style.TextAppearance_Rafiq_Body)
            setTextColor(Ui.onSurface(ctx))
            setPadding(Ui.dp(ctx, 10f), 0, Ui.dp(ctx, 10f), 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        })
        row.addView(ImageView(ctx).apply {
            setImageResource(iconRes)
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.primary(ctx))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 18f), Ui.dp(ctx, 18f))
        })
        return row
    }

    /** Which stream the alert plays on, in the user's own four names. */
    private fun alertStreamLabel(): String = getString(
        when (prefs.alertStream) {
            0 -> R.string.alert_ring
            1 -> R.string.alert_alarm
            2 -> R.string.alert_media
            else -> R.string.alert_notification
        }
    )

    private fun pickAlertStream() {
        val options = arrayOf(
            getString(R.string.alert_ring),
            getString(R.string.alert_alarm),
            getString(R.string.alert_media),
            getString(R.string.alert_notification)
        )
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.alert_type)
            .setSingleChoiceItems(options, prefs.alertStream.coerceIn(0, 3)) { dialog, which ->
                prefs.alertStream = which
                // A channel keeps the sound attributes it was created with, so rebuild them.
                com.abobakerahmed.rafiq.core.Notifications.ensureChannels(requireContext())
                dialog.dismiss()
                build()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun copyDonation() {
        val cm = requireContext().getSystemService(android.content.ClipboardManager::class.java)
        cm?.setPrimaryClip(android.content.ClipData.newPlainText("vodafone", "+201029881145"))
        Toast.makeText(requireContext(), getString(R.string.donation_copied), Toast.LENGTH_SHORT).show()
    }

    /**
     * Every font and every file the package actually carries, with where it came from and its
     * licence. Nothing is given a licence it does not have: anything whose terms are not
     * established says so in the same words, so the list never overstates what is known.
     */
    /**
     * Every font and every file the package carries: its name on one line, where it came from and
     * its licence on the next. Nothing is given a licence it does not have, and a file with no
     * external licence names its owner and asks God's reward for him.
     */
    private fun licences(): List<Pair<String, String>> {
        val rights = getString(R.string.lic_rights)
        fun owner(name: String) = name + " · " + rights
        return listOf(
            "readex_pro.ttf · 278,544" to "Readex Pro, Google Fonts · " + getString(R.string.lic_ofl),
            "uthmanic_hafs.ttf · 297,700" to
                "King Fahd Complex (KFGQPC) · " + getString(R.string.lic_kfgqpc),
            "amiri_bold.ttf · 413,480" to "Amiri Bold, Khaled Hosny · " + getString(R.string.lic_ofl),
            "amiri_quran.ttf · 133,376" to "Amiri Quran, Khaled Hosny · " + getString(R.string.lic_ofl),
            "adhan_fajr_alafasy.mp3" to owner("العفاسي"),
            "qatami.ogg" to owner("القطامي"),
            "iqama_husary.mp3" to owner("الحصري"),
            "suhoor.mp3 · نغمة السحور" to owner("أبو أيوب"),
            "rafiq_tone.ogg" to getString(R.string.lic_rafiq_tone),
            "adhan_kamil.mp3" to rights,
            "adhkar_alert.mp3" to rights,
            "iqama_phrase.mp3" to rights,
            "pre_sallati.mp3" to rights,
            "dua_after_adhan.mp3" to rights,
            "qiyam.mp3" to rights,
            "salawat.mp3" to rights,
            "quran_text.tsv, quran_suras.tsv, quran_juz.tsv, quran_pages.tsv, quran_slugs.tsv" to
                getString(R.string.lic_quran),
            "mushaf/ · 604 صفحة" to getString(R.string.lic_layout),
            "cities.tsv" to getString(R.string.lic_geonames),
            "tafsir/" to getString(R.string.lic_tafsir),
            "adhkar" to getString(R.string.lic_adhkar)
        )
    }

    /** The app's own signing certificate, read from the installed package. */
    private fun signatureShort(): String = signatureFingerprint()?.take(17) ?: "—"

    private fun signatureFingerprint(): String? = runCatching {
        val pm = requireContext().packageManager
        val info = if (android.os.Build.VERSION.SDK_INT >= 28) {
            pm.getPackageInfo(requireContext().packageName, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(requireContext().packageName, android.content.pm.PackageManager.GET_SIGNATURES)
        }
        val bytes = if (android.os.Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            info.signatures?.firstOrNull()?.toByteArray()
        } ?: return null
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
        digest.joinToString(":") { String.format(java.util.Locale.US, "%02X", it) }
    }.getOrNull()

    private fun showSignature() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.signing_key)
            .setMessage(signatureFingerprint() ?: "—")
            .setPositiveButton(R.string.save, null)
            .show()
    }

    private fun openAppPermissions() {
        val intent = Intent(
            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", requireContext().packageName, null)
        )
        runCatching { startActivity(intent) }
    }

    /**
     * A font change does not recreate the screen: the whole window is re-faced in place and the
     * page is rebuilt from its own data. Recreating was what flashed a black frame between the old
     * text and the new.
     */
    /** The newest version GitHub last reported, so the version card can show it beside the installed one. */
    private var latestVersion: String? = null

    /** What the page was last built with, so restart() can tell a font change from a theme one. */
    private var builtTheme: ThemeMode? = null
    private var builtAccent: Int? = null
    private var builtScale: Int? = null

    /** Opens Android's own share sheet with the release link and one line about the app. */
    private fun shareApp() {
        val ctx = requireContext()
        val text = getString(R.string.share_message, com.abobakerahmed.rafiq.core.Updates.RELEASES_PAGE)
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_TEXT, text)
        }
        runCatching {
            ctx.startActivity(android.content.Intent.createChooser(send, getString(R.string.share_title)))
        }
    }

    /** Asks GitHub for the newest release and says what it found, or exactly what failed. */
    private fun checkForUpdates() {
        val ctx = requireContext()
        Toast.makeText(ctx, getString(R.string.update_check), Toast.LENGTH_SHORT).show()
        com.abobakerahmed.rafiq.core.Updates.check { result ->
            val act = activity ?: return@check
            when (result) {
                is com.abobakerahmed.rafiq.core.Updates.Result.Newer -> {
                    // No browser: the app downloads the release itself and hands it to Android.
                    val asset = result.asset
                    if (asset != null) {
                        runCatching {
                            act.startActivity(UpdateActivity.intent(act, result.version, asset))
                        }
                    } else {
                        com.google.android.material.dialog.MaterialAlertDialogBuilder(act)
                            .setTitle(getString(R.string.update_available_fmt, result.version))
                            .setMessage(getString(R.string.update_open_page))
                            .setPositiveButton(R.string.update_open_page) { _, _ ->
                                openUrl(act, result.page)
                            }
                            .setNegativeButton(R.string.cancel, null)
                            .show()
                    }
                }
                is com.abobakerahmed.rafiq.core.Updates.Result.Current ->
                    Toast.makeText(act, getString(R.string.update_none), Toast.LENGTH_LONG).show()
                is com.abobakerahmed.rafiq.core.Updates.Result.Failed -> {
                    val text = when (result.reason) {
                        com.abobakerahmed.rafiq.core.Updates.Reason.NOT_FOUND ->
                            getString(R.string.update_err_not_found)
                        com.abobakerahmed.rafiq.core.Updates.Reason.RATE_LIMIT ->
                            getString(R.string.update_err_rate)
                        com.abobakerahmed.rafiq.core.Updates.Reason.NETWORK ->
                            getString(R.string.update_err_network)
                        com.abobakerahmed.rafiq.core.Updates.Reason.PARSE ->
                            getString(R.string.update_err_parse)
                        else -> getString(R.string.update_err_server)
                    }
                    Toast.makeText(act, text + " (" + result.status + ")", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun openUrl(act: android.app.Activity, url: String) {
        runCatching {
            act.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
            )
        }
    }

    private fun restartForFont() {
        // The face is part of the rebuilt context too, so this is the same recreate path.
        val act = activity
        if (act is com.abobakerahmed.rafiq.ui.MainActivity) {
            act.applyAppearanceChange()
            return
        }
        if (act == null) return
        val decor = act.window.decorView
        // The size is a scale on every run of text, so it is applied here as a ratio rather than
        // waiting for the next cold start.
        val previous = builtScale ?: prefs.appTextScale
        val ratio = prefs.appTextScale.toFloat() / previous.toFloat()
        builtScale = prefs.appTextScale
        com.abobakerahmed.rafiq.ui.Fonts.scale(decor, ratio)
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        decor.post {
            com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
            runCatching { build() }
        }
    }

    /** The widget card's corner radius, − and + around the value, in dp, for all four styles. */
    /** The accent the widget marks the current prayer with, by name from the app palette. */
    private fun accentRow(): View {
        val ctx = requireContext()
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 10f), Ui.dp(ctx, 12f), Ui.dp(ctx, 10f))
        }
        box.addView(TextView(ctx).apply {
            text = getString(R.string.widget_accent)
            textSize = 15f
            setTextColor(Ui.onSurface(ctx))
        })
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, Ui.dp(ctx, 8f), 0, 0)
        }
        for (accent in com.abobakerahmed.rafiq.core.Accent.values()) {
            val colour = androidx.core.content.ContextCompat.getColor(ctx, accent.colorRes)
            val on = colour == prefs.widgetAccent
            // Every colour gets an equal share of the row, so the set always fits the card on one
            // line however many colours there are, with nothing cut off at either edge.
            val cell = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            cell.addView(android.view.View(ctx).apply {
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(colour)
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    if (on) setStroke(Ui.dp(ctx, 3f), Ui.onSurface(ctx))
                }
                layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 28f), Ui.dp(ctx, 28f))
                isClickable = true
                isFocusable = true
                contentDescription = getString(accent.label)
                setOnClickListener {
                    prefs.widgetAccent = colour
                    com.abobakerahmed.rafiq.core.WidgetRender.refresh(requireContext())
                    build()
                }
            })
            row.addView(cell)
        }
        box.addView(row)
        return box
    }


    private fun restart() {
        // A size or typeface change has to rebuild the activity's context, because the scale lives
        // in that context's configuration. The in-place repaint never took on his phone, so every
        // appearance change goes through the recreate path, which now paints the page before the
        // rebuild and carries no transition for him to see.
        (activity as? com.abobakerahmed.rafiq.ui.MainActivity)?.applyAppearanceChange()
    }

    override fun onStart() {
        super.onStart()
        // A preview screen that has just closed has stopped its own sound; the button here must
        // not still offer to stop it.
        if (previewingId != null && !com.abobakerahmed.rafiq.core.PreviewAudio.playing) {
            previewingId = null
            runCatching { build() }
        }
    }

    override fun onDestroyView() {
        if (previewingId != null) stopPreview()
        worker.shutdown()
        super.onDestroyView()
    }

    companion object {
        private const val ARG_SECTION = "section"
        private const val KEY_FAJR = "fajr"
    private const val KEY_GENERAL = "general"
        private const val KEY_OTHER = "other"
        private const val KEY_PRE = "pre"
        private const val KEY_IQAMA = "iqama"
        private const val KEY_ADHKAR = "adhkar"
        private const val KEY_DUA = "dua"
        private const val KEY_SALAWAT = "salawat"
        private const val KEY_QYAM = "qiyam"
    }
}
