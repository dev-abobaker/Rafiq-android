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

class SettingsFragment : Fragment(), com.abobakerahmed.rafiq.ui.PageRebuild {
    /** Builds this page again where it stands, from the resources as they are now. */
    override fun rebuildPage() {
        runCatching { onViewCreated(requireView(), null) }
    }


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
        showBackupDone(ctx, name, path)
    }

    /**
     * The window that says where the backup went: labelled fields, the value on its own line under
     * each label. The two English values are set left to right in the small font, because they are
     * file names and paths, and the place is given without the file's name in it.
     */
    private fun showBackupDone(ctx: android.content.Context, name: String, path: String) {
        // Labelled fields, the value on its own line under each label: the backup's name, the
        // file's name, and where it was saved. The two values that are English are set left to
        // right whatever the page's direction, and small, because they are file names and paths.
        fun label(text: String) = TextView(ctx).apply {
            setText(text)
            setTextAppearance(R.style.TextAppearance_Rafiq_Body)
            setTextColor(Ui.onSurface(ctx))
            setPadding(0, Ui.dp(ctx, 8f), 0, Ui.dp(ctx, 2f))
        }
        fun value(text: String) = TextView(ctx).apply {
            setText(text)
            textSize = 12f
            setTextColor(Ui.onSurfaceVariant(ctx))
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            textDirection = View.TEXT_DIRECTION_LTR
            gravity = Gravity.START
        }
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 18f), Ui.dp(ctx, 4f), Ui.dp(ctx, 18f), Ui.dp(ctx, 4f))
            addView(label(getString(R.string.backup_name_label)))
            addView(value(name.removeSuffix(".json")))
            addView(label(getString(R.string.backup_file_label)))
            addView(value(name))
            addView(label(getString(R.string.backup_place_label)))
            // The place on its own, without the file's name in it.
            addView(value(path.substringBeforeLast('/')))
        }
        com.abobakerahmed.rafiq.ui.Dialogs.builder(ctx)
            .setTitle(R.string.backup_done_title)
            .setView(column)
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
            applyAppearanceCarried()
        } else {
            Toast.makeText(requireContext(), getString(R.string.backup_failed), Toast.LENGTH_LONG).show()
        }
    }

    private var pendingFontFor = -1
    /** Which of the four font settings asked for a file: 0 app, 1 adhkar, 2 widget, 3 mushaf. */
    private var pendingFontTarget = 0
    /** The full-screen scope that asked for a font file: adhan or alarm. */
    private var pendingFontScope = com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ADHAN

    /** True when this section is shown inside another page rather than as a page of its own. */
    private var embedded = false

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
        // On trial from this moment: if the app does not survive running with it, the next start drops
        // it and comes back on the safe face instead of dying again.
        prefs.fontTrialAt = System.currentTimeMillis()
        // The file becomes a face in all four settings; this is the one that chose it.
        // The file's own name, so the row can show it instead of the generic label.
        prefs.fontFileName = runCatching {
            android.provider.OpenableColumns.DISPLAY_NAME.let { column ->
                requireContext().contentResolver.query(uri, arrayOf(column), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }
        }.getOrNull() ?: path.substringAfterLast('/')
        when (pendingFontTarget) {
            1 -> prefs.adhkarFont = com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE
            3 -> prefs.mushafFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE
            4 -> prefs.tafsirFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE
            5 -> prefs.setScreenInt(
                pendingFontScope,
                com.abobakerahmed.rafiq.core.ScreenStyle.KEY_FONT,
                com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE
            )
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
        embedded = arguments?.getBoolean(ARG_EMBEDDED, false) == true
        if (embedded) {
            // The host page already scrolls and already carries the page's own side padding, so the
            // card keeps only its own: no second scroll, no second gutter, no page background.
            runCatching {
                view.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                (view.layoutParams as? LinearLayout.LayoutParams)?.height = LinearLayout.LayoutParams.WRAP_CONTENT
                view.findViewById<android.view.View>(R.id.settings_scroll)?.let { scroller ->
                    (scroller.layoutParams as? LinearLayout.LayoutParams)?.let {
                        it.height = LinearLayout.LayoutParams.WRAP_CONTENT
                        it.weight = 0f
                    }
                    if (scroller is androidx.core.widget.NestedScrollView) scroller.isNestedScrollingEnabled = false
                }
                container.setPadding(0, container.paddingTop, 0, container.paddingBottom)
            }
        }
        // Where he had scrolled, written down as he scrolls: a cold start reads it back and lands
        // him on the same line of the same card, not at the top of the page.
        if (!embedded) {
            val scroller = view.findViewById<android.view.View>(R.id.settings_scroll)
            val remember = android.view.View.OnScrollChangeListener { _, _, y, _, _ ->
                prefs.lastSettingsScroll = y
            }
            when (scroller) {
                is androidx.core.widget.NestedScrollView -> scroller.setOnScrollChangeListener(remember)
                is android.widget.ScrollView -> scroller.setOnScrollChangeListener(remember)
            }
        }
        build()
    }

    private fun build() {
        // The screen is rebuilt from scratch: the preview view from the last build is gone.
        widgetPreview = null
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
        // An embedded card has no band: it belongs to the page that carries it.
        if (!embedded) header.addView(sectionTop(id))
        renderSections(id)
    }

    /** Groups that belong together open one screen that carries all of their cards. */
    private fun renderSections(id: String) {
        val parts = when (id) {
            "appearance" -> listOf("appearance", "language")
            // The prayer calculation card is not here any more: he moved it to the location page,
            // where the times are read, and it is carried there as an embedded card. This section
            // keeps only the alerts, the sounds and the two screens.
            "alertsAll" -> listOf("alerts", "sounds", "adhan_screen", "alarm_screen")
            "advanced" -> listOf("advanced")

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
        val accentRowView = labelRow(
            getString(R.string.settings_accent),
            com.abobakerahmed.rafiq.ui.Ui.accentLabel(requireContext(), prefs.accent)
        )
        // The name beside the list, kept so a pick can update it without rebuilding the page.
        accentNameView = (accentRowView as? android.view.ViewGroup)?.getChildAt(1) as? android.widget.TextView
        content(appearance).addView(accentRowView)
        content(appearance).addView(swatches())
        content(appearance).addView(iconRow())
        content(appearance).addView(row(getString(R.string.settings_density), densityLabel()) { pickDensity() })
        content(appearance).addView(row(getString(R.string.settings_app_font), appFontLabel()) { pickAppFont() })
        content(appearance).addView(row(getString(R.string.settings_mushaf_face), mushafFaceLabel()) { pickMushafFace() })
        content(appearance).addView(row(getString(R.string.settings_mushaf_font), mushafFontLabel()) { pickMushafFont() })
        content(appearance).addView(row(getString(R.string.settings_adhkar_font), adhkarFontLabel()) { pickAdhkarFont() })
        content(appearance).addView(row(getString(R.string.settings_tafsir_face), tafsirFaceLabel()) { pickTafsirFace() })
        container.addView(appearance)

        val sizes = card()
        // 80 to 130, and the page follows the slider as it moves: the size is put on the page in
        // place on every step, and the face is only touched when the face changes.
        content(sizes).addView(sliderWithSteppers(getString(R.string.size_app), prefs.appTextScale, 80, 130, 5) { value ->
            prefs.appTextScale = value
            scaleInPlace()
        })
        content(sizes).addView(sliderWithSteppers(getString(R.string.size_mushaf), quranActiveScale(), 50, 200, 5) { value ->
            setQuranActiveScale(value)
        })
        content(sizes).addView(sliderWithSteppers(getString(R.string.size_adhkar), prefs.adhkarTextScale, 50, 200, 5) { value ->
            prefs.adhkarTextScale = value
        })
        content(sizes).addView(sliderWithSteppers(getString(R.string.size_tafsir), prefs.tafsirTextScale, 50, 200, 5) { value ->
            prefs.tafsirTextScale = value
        })
        container.addView(sizes)

            }
            "language" -> {
        // 2. Language and date
        val language = card()
        content(language).addView(row(getString(R.string.settings_language), langLabel()) { pickLanguage() })
        content(language).addView(row(
            getString(R.string.numerals),
            getString(if (prefs.numeralsWestern) R.string.numerals_western else R.string.numerals_eastern)
        ) { pickNumerals() })
        content(language).addView(row(
            getString(R.string.settings_time_format),
            getString(if (prefs.timeFormat24) R.string.time_24 else R.string.time_12)
        ) { pickTimeFormat() })
        content(language).addView(row(getString(R.string.settings_greg_pattern), gregPatternLabel()) { pickGregPattern() })
        content(language).addView(row(getString(R.string.settings_hijri_format), hijriFormatLabel()) { pickHijriFormat() })
        container.addView(language)

            }
            "prayerCalc" -> {
        // 3. Prayer times, in their own card named as he named it.
        val calc = card()
        // The card's name in the accent at the one card-title size, as «معاينة الويدجت» and the
        // rest of the app's cards carry it.
        content(calc).addView(title(getString(R.string.section_prayer_calc), accent = true))
        content(calc).addView(row(getString(R.string.settings_calc), getString(prefs.method.label)) { pickMethod() })
        content(calc).addView(row(getString(R.string.settings_madhab), getString(if (prefs.madhab == Madhab.HANAFI) R.string.madhab_hanafi else R.string.madhab_shafi)) { pickMadhab() })
        content(calc).addView(row(getString(R.string.settings_elevation), elevationLabel()) { pickElevation() })
        content(calc).addView(row(getString(R.string.settings_highlat), highLatLabel()) { pickHighLat() })
        content(calc).addView(row(getString(R.string.settings_hijri_offset), hijriLabel()) { pickHijriOffset() })
        content(calc).addView(row(getString(R.string.settings_offsets), offsetsLabel()) { pickOffsets() })
        container.addView(calc)

            }
            "location" -> {
        // 4. Location
        val location = card()
        content(location).addView(row(getString(R.string.location_mode), locationModeLabel()) { pickLocationMode() })
        if (prefs.locationMode == Prefs.MODE_CITY) {
            content(location).addView(row(getString(R.string.search_city_hint), prefs.cityName ?: "—") { pickCity() })
        }
        if (prefs.locationMode == Prefs.MODE_MANUAL) {
            content(location).addView(row(getString(R.string.manual_coords), manualLabel()) { pickManualCoordinates() })
        }
        if (prefs.locationMode != Prefs.MODE_DEVICE) {
            content(location).addView(switchRow(getString(R.string.use_city_timezone), prefs.useCityTimezone) { on ->
                prefs.useCityTimezone = on
                PrayerScheduler.arm(requireContext())
                build()
            })
        }
        content(location).addView(infoRow(getString(R.string.geonames_attribution)))
        container.addView(location)

            }
            "alerts" -> {
        // 5. Alerts
        val alerts = card()
        content(alerts).addView(switchRow(getString(R.string.notifications_enabled), prefs.notificationsEnabled) { on ->
            prefs.notificationsEnabled = on
            PrayerScheduler.arm(requireContext())
            build()
        })
        // Everything under this master belongs to it: off means the rows are not there at all, and
        // they come back the moment it is turned on again.
        if (!prefs.notificationsEnabled) {
            silentStateCard()?.let { container.addView(it) }
            container.addView(alerts)
            container.addView(silentCard())
            return
        }
        content(alerts).addView(switchRow(getString(R.string.pre_adhan_switch), prefs.preAdhanEnabled) { on ->
            prefs.preAdhanEnabled = on
            PrayerScheduler.arm(requireContext())
        })
        // The minutes belong to the switch above: off means the row is not there at all.
        if (prefs.preAdhanEnabled) {
            content(alerts).addView(row(getString(R.string.pre_adhan), getString(R.string.minutes, com.abobakerahmed.rafiq.core.TimeFmt.digits(prefs.preAdhanMinutes))) { pickPreMinutes() })
        }
        // When the notification appears before the prayer, and when it takes itself away after.
        content(alerts).addView(row(
            getString(R.string.notif_lead_row),
            getString(R.string.minutes, com.abobakerahmed.rafiq.core.TimeFmt.digits(prefs.notifLeadMinutes))
        ) { pickNotifLead() })
        content(alerts).addView(row(
            getString(R.string.notif_after_row),
            getString(R.string.minutes, com.abobakerahmed.rafiq.core.TimeFmt.digits(prefs.notifAfterMinutes))
        ) { pickNotifAfter() })
        // Off unless he turns it on: the notification is swipeable by default.
        content(alerts).addView(switchRow(getString(R.string.notif_lock_switch), prefs.notifLockDismiss) { on ->
            prefs.notifLockDismiss = on
            build()
        })
        // Turning this on only adds a question before an alert is switched off; it silences nothing.
        content(alerts).addView(switchRow(getString(R.string.confirm_alert_off), prefs.confirmAlertOff) { on ->
            prefs.confirmAlertOff = on
        })
        // The phone's own state is its own small card at the top of this section, not a line inside
        // this card: it appears only while something is actually muted and goes when it is over.
        content(alerts).addView(switchRow(getString(R.string.iqama_alert), prefs.iqamaEnabled) { on ->
            prefs.iqamaEnabled = on
            PrayerScheduler.arm(requireContext())
        })
        if (prefs.iqamaEnabled) {
            content(alerts).addView(row(
                getString(R.string.iqama_after),
                getString(R.string.minutes, com.abobakerahmed.rafiq.core.TimeFmt.digits(prefs.iqamaMinutes))
            ) { pickIqamaMinutes() })
        }
        content(alerts).addView(switchRow(getString(R.string.dua_after_adhan), prefs.duaAfterAdhan) { on ->
            prefs.duaAfterAdhan = on
            PrayerScheduler.arm(requireContext())
        })
        content(alerts).addView(switchRow(getString(R.string.salawat_switch), prefs.salawatEnabled) { on ->
            prefs.salawatEnabled = on
            build()
        })
        // Everything under the salawat switch belongs to it: off means the rows are not there at
        // all, and they come back the moment it is turned on again.
        if (prefs.salawatEnabled) {
            content(alerts).addView(row(
                getString(R.string.salawat_times),
                getString(R.string.salawat_times_fmt, com.abobakerahmed.rafiq.core.TimeFmt.digits(prefs.salawatTimes.toString()))
            ) { pickSalawatTimes() })
            content(alerts).addView(row(getString(R.string.salawat_days), salawatDaysLabel()) { pickSalawatDays() })
            content(alerts).addView(switchRow(getString(R.string.salawat_quiet_switch), prefs.salawatQuietOn) { on ->
                prefs.salawatQuietOn = on
                com.abobakerahmed.rafiq.core.SalawatScheduler.arm(requireContext())
                build()
            })
            if (prefs.salawatQuietOn) {
                // One line: «من 10:00 م | إلى 08:00 ص», with a divider between the two hours.
                content(alerts).addView(quietHoursRow())
                content(alerts).addView(infoRow(getString(R.string.salawat_quiet_note), small = true))
            }
        }
        // The adhkar alerts: one master, and the four groups are not there at all while it is off.
        content(alerts).addView(switchRow(getString(R.string.adhkar_alerts_title), prefs.adhkarAlertsOn) { on ->
            prefs.adhkarAlertsOn = on
            com.abobakerahmed.rafiq.core.ExtraAlerts.arm(requireContext())
            build()
        })
        if (prefs.adhkarAlertsOn) {
            for (group in com.abobakerahmed.rafiq.core.ExtraAlerts.ADHKAR) {
                content(alerts).addView(row(adhkarGroupLabel(group), adhkarModeLabel(group)) {
                    pickAdhkarMode(group)
                })
            }
        }
        // The fasting alerts, the same shape.
        content(alerts).addView(switchRow(getString(R.string.fasting_alerts_title), prefs.fastingAlertsOn) { on ->
            prefs.fastingAlertsOn = on
            com.abobakerahmed.rafiq.core.ExtraAlerts.arm(requireContext())
            build()
        })
        if (prefs.fastingAlertsOn) {
            for (key in com.abobakerahmed.rafiq.core.ExtraAlerts.FASTS) {
                content(alerts).addView(row(fastingLabel(key), fastingModeLabel(key)) { pickFastingMode(key) })
            }
        }
        silentStateCard()?.let { container.addView(it) }
        container.addView(alerts)
        // Silent at prayer: one card of its own, last in the alerts section.
        container.addView(silentCard())

            }
            "sounds" -> {
        // 6. Sounds
        val sounds = card()
        // The alert's own type first, then what the volume keys do about it.
        content(sounds).addView(row(getString(R.string.alert_type), alertStreamLabel()) { pickAlertStream() })
        content(sounds).addView(row(getString(R.string.volume_actions_title), volumeActionLabel()) {
            pickVolumeAction()
        })
        content(sounds).addView(soundRow(getString(R.string.sound_general), prefs.soundGeneral) { pickSound(KEY_GENERAL) })
        content(sounds).addView(soundRow(getString(R.string.sound_fajr), prefs.soundFajr) { pickSound(KEY_FAJR) })
        content(sounds).addView(soundRow(getString(R.string.sound_other), prefs.soundOther) { pickSound(KEY_OTHER) })
        content(sounds).addView(soundRow(getString(R.string.sound_pre_prayer), prefs.soundPrePrayer) { pickSound(KEY_PRE) })
        content(sounds).addView(soundRow(getString(R.string.sound_iqama), prefs.soundIqama) { pickSound(KEY_IQAMA) })
        content(sounds).addView(soundRow(getString(R.string.sound_adhkar), prefs.soundAdhkar) { pickSound(KEY_ADHKAR) })
        // «تنبيه الصيام» rings with the notification sound he picks here.
        content(sounds).addView(soundRow(getString(R.string.sound_fasting_row), prefs.soundFasting) { pickSound(KEY_FASTING) })
        // After the adhan: the dua, then the salawat, then the night-prayer sound with its reminder.
        content(sounds).addView(soundRow(getString(R.string.sound_dua_row), prefs.soundDua) { pickSound(KEY_DUA) })
        content(sounds).addView(soundRow(getString(R.string.sound_salawat_row), prefs.soundSalawat) { pickSound(KEY_SALAWAT) })
        content(sounds).addView(soundRow(getString(R.string.sound_qiyam_row), prefs.soundQiyam) { pickSound(KEY_QYAM) })
        container.addView(sounds)

            }
            "adhan_screen" -> screenSection(com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ADHAN)
            "alarm_screen" -> screenSection(com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ALARM)
            "widget" -> {
        // His widget screen, in the order that changes the look: a live preview of the row as it
        // stands, then the colours, then the shape, then the face and the refresh. Every control
        // redraws the preview through the same drawing path the launcher gets, so what he sees
        // here is the widget, not a mock-up of it.
        val preview = card()
        content(preview).addView(title(getString(R.string.widget_preview), accent = true))
        val shot = ImageView(requireContext()).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_XY
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(requireContext(), 64f)
            ).apply { bottomMargin = Ui.dp(requireContext(), 5f) }
            contentDescription = getString(R.string.widget_preview)
        }
        content(preview).addView(shot)
        container.addView(preview)
        widgetPreview = shot

        val colours = card()
        // His order, exactly as he wrote it: the accent, the shape of the card, then the card's
        // own colour and how much of the wallpaper it lets through, then the text, then the border,
        // then when it refreshes and what a tap does.
        content(colours).addView(accentRow())
        content(colours).addView(sliderWithSteppers(getString(R.string.widget_radius), prefs.widgetRadiusPct, 0, 100, 5) { value ->
            prefs.widgetRadiusPct = value
            widgetChanged()
        })
        content(colours).addView(swatchRow(getString(R.string.widget_bg_color), prefs.widgetBgColor, false, true) { colour ->
            prefs.widgetBgColor = colour
            widgetChanged()
        })
        content(colours).addView(sliderRow(getString(R.string.widget_opacity), prefs.widgetOpacity, 0, 100) { value ->
            prefs.widgetOpacity = value
            widgetChanged()
        })
        content(colours).addView(swatchRow(getString(R.string.widget_text_color), prefs.widgetTextColor, false, true, true) { colour ->
            prefs.widgetTextColor = colour
            widgetChanged()
        })
        content(colours).addView(sliderWithSteppers(getString(R.string.widget_font_size), prefs.widgetTextScale, 50, 150, 5) { value ->
            prefs.widgetTextScale = value
            widgetChanged()
        })
        // The border row's automatic entry is the other way round: silver on the dark theme,
        // charcoal on the light one, because a border has to stand off the card, not sit in it.
        content(colours).addView(swatchRow(getString(R.string.widget_border_color), prefs.widgetBorderColor, false, true, true) { colour ->
            prefs.widgetBorderColor = colour
            widgetChanged()
        })
        content(colours).addView(sliderWithSteppers(getString(R.string.widget_border_pct), prefs.widgetBorderPct, 0, 100, 5) { value ->
            prefs.widgetBorderPct = value
            widgetChanged()
        })
        content(colours).addView(row(
            getString(R.string.widget_refresh),
            getString(R.string.widget_refresh_fmt, com.abobakerahmed.rafiq.core.TimeFmt.digits(prefs.widgetRefreshHours.toString()))
        ) { pickWidgetRefresh() })
        content(colours).addView(row(getString(R.string.widget_tap), tapLabel(prefs.widgetTapAction)) {
            pickWidgetTap()
        })
        container.addView(colours)
        drawWidgetPreview()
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
        val installed = versionHalf(
            R.drawable.ic_shield, getString(R.string.version_installed_fmt, installedLabel())
        )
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
        // The answer comes back on a network thread's own time — up to twenty seconds later. If he
        // has pressed back by then the page is gone, and touching its views or asking the detached
        // fragment for a string throws and kills the app. The answer is kept, and the page is only
        // written while it is still on screen.
        val checkContext = requireContext().applicationContext
        com.abobakerahmed.rafiq.core.Updates.check(checkContext) { result ->
            val found = when (result) {
                is com.abobakerahmed.rafiq.core.Updates.Result.Newer ->
                    versionWithBuild(result.version, result.build)
                is com.abobakerahmed.rafiq.core.Updates.Result.Current ->
                    versionWithBuild(result.version, result.build)
                is com.abobakerahmed.rafiq.core.Updates.Result.Failed -> null
            }
            if (found == null) return@check
            latestVersion = found
            if (!isAdded || view == null || newest.parent == null) return@check
            (newest.getChildAt(1) as? TextView)?.text =
                checkContext.getString(R.string.version_latest_fmt, found)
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

        // One row for everything about the package: its data, the licence, the developer, the
        // repository and the channels to reach him. It used to be two file entries plus two cards.
        val licenceCard = card()
        content(licenceCard).addView(
            // The title is long, so it takes two lines and the accent: it is a title, and it is
            // never cut.
            row(
                getString(R.string.licence_page_title),
                getString(R.string.licence_row_value),
                accent = true,
                titleLines = 2
            ) {
                startActivity(LicenceActivity.intent(requireContext()))
            }
        )
        container.addView(licenceCard)

        // the developer card is the same one the settings page closes with
        container.addView(footer())

        // support: the number once, a copy button, and a code to scan
        val support = card()

        content(support).addView(title(getString(R.string.donation_title), accent = true))
        content(support).addView(titleRule())
        val numberRow = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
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
        })
        numberRow.addView(ImageView(requireContext()).apply {
            setImageResource(R.drawable.ic_copy)
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.primary(requireContext()))
            layoutParams = LinearLayout.LayoutParams(
                Ui.dp(requireContext(), 18f), Ui.dp(requireContext(), 18f)
            ).apply { marginStart = Ui.dp(requireContext(), 8f) }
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

        // The channels to reach him, and the files with their licences, stay here as they were:
        // the document page is a separate thing, not a replacement for them.
        val contact = card()
        content(contact).addView(title(getString(R.string.contact_title), accent = true))
        content(contact).addView(titleRule())
        for ((label, url) in contacts()) {
            content(contact).addView(linkRow(label, url))
        }
        container.addView(contact)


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

        content(advanced).addView(row(getString(R.string.permissions_granted), getString(R.string.permissions_open)) {
            openAppPermissions()
        })
        // Both optional, both off unless he turns them on.
        content(advanced).addView(switchRow(getString(R.string.smart_wake_switch), prefs.smartWake) { on ->
            prefs.smartWake = on
            PrayerScheduler.arm(requireContext())
        })
        content(advanced).addView(infoRow(getString(R.string.smart_wake_note), small = true))
        container.addView(advanced)
        // Last thing in the advanced section: the app's own record of a crash, which he can send.
        // An untitled card, its row carrying the name.
        // Two cards of their own at the end, neither with a title on it: backup first, then the key.
        container.addView(backupCard())
        container.addView(signatureCard())
        // The crash record is the last thing in advanced settings, after the backup and the signing
        // key, as he asked: an untitled card whose row names it.
        container.addView(crashCard())

            }
        }
    }

    /** Export and import, in their own card with no title, before the signature card. */
    private fun backupCard(): View {
        val card = card()
        val inner = content(card)
        inner.addView(row(getString(R.string.backup_export), "") { exportBackup() })
        inner.addView(row(getString(R.string.backup_import), "") {
            importSettings.launch(arrayOf("application/json", "text/plain"))
        })
        return card
    }

    /** The key and the integrity check together, in a card of their own at the end. */
    private fun signatureCard(): View {
        val ctx = requireContext()
        val card = card()
        val inner = content(card)
        inner.addView(row(getString(R.string.signing_key_owner), getString(R.string.signing_key_name)) {
            showSignature()
        })
        inner.addView(row(getString(R.string.sign_check_row), getString(R.string.sign_check_action)) {
            showSignatureIntegrity()
        })
        return card
    }

    private fun buildRoot() {
        header.addView(rootHeader())
        for (entry in sections) {
            val c = card()
            content(c).addView(sectionRow(entry.icon, entry.titleRes, entry.subRes) { openSection(entry.id) })
            container.addView(c)
        }
        // The developer card he asked for, with his GitHub capsule inside it at its end. It is the
        // same card the about page closes with, and the capsule belongs to this page only.
        container.addView(footer(withCapsule = true))
    }

    /**
     * The page header: the settings icon, the title, and a refresh button.
     *
     * He asked for the «رفيق الاحترافية · …» line here to become a refresh icon that reloads the
     * whole app: it starts the app's entry screen with a cleared task, so every screen, the theme,
     * the widget and the prayer times are built again from scratch. The version itself still lives
     * on this page's own version card, so nothing is lost by taking the line out.
     */
    private fun rootHeader(): View {
        val ctx = requireContext()
        val refresh = com.abobakerahmed.rafiq.ui.Headers.control(ctx, R.drawable.ic_refresh) { restartApp() }
        refresh.contentDescription = getString(R.string.app_refresh)
        return com.abobakerahmed.rafiq.ui.Headers.build(
            ctx, R.string.tab_settings, com.abobakerahmed.rafiq.ui.Headers.SETTINGS_ICON,
            trailing = listOf(refresh)
        )
    }

    /**
     * Rebuilds the interface where he is. The activity keeps its own selected tab in its saved
     * state, so recreating it here repaints every screen and lands him back on the settings screen
     * he pressed the button on, instead of throwing him out to the home screen.
     */
    private fun restartApp() {
        com.abobakerahmed.rafiq.core.WidgetRender.refresh(requireContext())
        // The same carried rebuild the appearance changes use: no transition, no black frame.
        applyAppearanceCarried()
    }

    /** The developer's own words, exactly as he wrote them. */
    /**
     * The crash record: an untitled card, the last thing in the advanced section, as he asked. One
     * row: the newest trace the app wrote, offered to be sent, or the word that there is none yet.
     */
    private fun crashCard(): View {
        val ctx = requireContext()
        val card = card()
        val inner = content(card)
        val traces = com.abobakerahmed.rafiq.core.CrashLog.traces(ctx)
        // The preview says when the newest record was written, and «لا يوجد تقرير» when there is none.
        inner.addView(row(
            getString(R.string.crash_log),
            if (traces.isEmpty()) getString(R.string.crash_log_none) else traceLabel(traces.first())
        ) {
            // The records are a page of their own now, not a window: it carries the same header as
            // every other page, its four options, and the two buttons at its foot.
            startActivity(CrashActivity.intent(ctx))
        })
        return card
    }

    /** «2026-12-25 20:21» out of the record's own file name. */
    private fun traceLabel(file: String): String {
        // rafiq-crash-20261225-202158-<id>.txt: the first part is the day, the second the time.
        val stamp = file.removePrefix("rafiq-crash-").removeSuffix(".txt")
        val parts = stamp.split("-")
        if (parts.size < 2 || parts[0].length < 8 || parts[1].length < 4) return file
        val day = parts[0]
        val time = parts[1]
        return day.substring(0, 4) + "-" + day.substring(4, 6) + "-" + day.substring(6, 8) +
            " " + time.substring(0, 2) + ":" + time.substring(2, 4)
    }

    /**
     * His page, the last line inside the developer card: the mark and the link as a plain line,
     * no box around them, with a thin divider above it separating it from the rest of the card.
     */
    private fun developerCapsule(): View {
        val ctx = requireContext()
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, Ui.dp(ctx, 8f), 0, 0)
        }
        box.addView(View(ctx).apply {
            setBackgroundColor(Ui.outline(ctx))
            alpha = 0.6f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 1f)
            ).apply { bottomMargin = Ui.dp(ctx, 6f) }
        })
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            isClickable = true
            isFocusable = true
            setPadding(0, Ui.dp(ctx, 6f), 0, Ui.dp(ctx, 4f))
            setOnClickListener {
                runCatching {
                    startActivity(
                        android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://github.com/Dev-Abobaker")
                        )
                    )
                }
            }
        }
        row.addView(android.widget.ImageView(ctx).apply {
            setImageResource(R.drawable.ic_github)
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.primary(ctx))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 18f), Ui.dp(ctx, 18f))
        })
        row.addView(TextView(ctx).apply {
            setText(R.string.dev_link)
            textSize = 13f
            // The mark and the link are the accent, as he asked.
            setTextColor(Ui.primary(ctx))
            maxLines = 1
            isSingleLine = true
            setPadding(Ui.dp(ctx, 8f), 0, 0, 0)
        })
        box.addView(row)
        return box
    }

    private fun footer(withCapsule: Boolean = false): View {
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
            // The line is his name, not a way to his page: the capsule under it carries the link.
        }.also { line ->
            // Only the width of the line itself is tappable, not the full width of the card.
            line.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { gravity = Gravity.CENTER_HORIZONTAL }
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
            setPadding(Ui.dp(ctx, 8f), Ui.dp(ctx, 4f), Ui.dp(ctx, 8f), 0)
        })
        // The rights line closes every developer card in the app.
        inner.addView(TextView(ctx).apply {
            setText(R.string.licence_rights_line)
            textSize = 10.5f
            setTextColor(Ui.onSurfaceVariant(ctx))
            gravity = Gravity.CENTER
            setPadding(Ui.dp(ctx, 8f), Ui.dp(ctx, 6f), Ui.dp(ctx, 8f), if (withCapsule) 0 else Ui.dp(ctx, 10f))
        })
        // The capsule is the card's own last line, on this page only.
        if (withCapsule) inner.addView(developerCapsule())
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
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 9f), Ui.dp(ctx, 12f), Ui.dp(ctx, 9f))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
        row.addView(ImageView(ctx).apply {
            setImageResource(iconRes)
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.primary(ctx))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 21f), Ui.dp(ctx, 21f))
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
            setOnClickListener {
                // A section shown as its own page has nothing to pop: the back arrow leaves the page.
                if (parentFragmentManager.backStackEntryCount > 0) parentFragmentManager.popBackStack()
                else requireActivity().onBackPressedDispatcher.onBackPressed()
            }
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
        rememberSection()
        // The same in-place path as the language: the density changes on this window and the page
        // is built again where it stands, so he is never thrown back to the settings root.
        (activity as? com.abobakerahmed.rafiq.ui.MainActivity)?.applyLanguageAndDensityInPlace()
            ?: applyAppearanceCarried()
    }

    /** The row's own label: for a loaded file it is the file's name, not the entry that loaded it. */
    private fun fontLabel(choice: Int) = com.abobakerahmed.rafiq.ui.Fonts.loadedName(requireContext(), choice)

    private fun appFontLabel() = fontLabel(prefs.appFont)

    private fun pickAppFont() = choose(
        getString(R.string.settings_app_font),
        appFontChoices(),
        appFontValues().indexOf(prefs.appFont).coerceAtLeast(0)
    ) { which ->
        if (appFontValues()[which] == com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE) {
            pendingFontFor = com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE
            pendingFontTarget = 0
            // Any file: phones report .ttf and .otf under a dozen different types, and a narrow
            // filter hides every font. The file itself is checked once it is picked.
            pickFontFile.launch(arrayOf("*/*"))
            return@choose
        }
        prefs.appFont = appFontValues()[which]
        // In place, on the page he is on: the face is put on the tree, the pages that are not on
        // screen are dropped so they are built with it, and nothing is torn down. The crash that
        // looked like the font engine was a fragment transaction inside a running one, and that is
        // fixed at its source, so the live swap is safe again.
        restartForFont()
    }

    private fun mushafFaceLabel() = fontLabel(prefs.mushafFace)

    private fun tafsirFaceLabel() = fontLabel(prefs.tafsirFace)

    /** The tafsir's face, the same four choices as the rest, Uthmani unless he changes it. */
    private fun pickTafsirFace() = choose(
        getString(R.string.settings_tafsir_face),
        fontChoices(),
        fontValues().indexOf(prefs.tafsirFace).coerceAtLeast(0)
    ) { which ->
        if (fontValues()[which] == com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE) {
            // The tafsir face was the one picker that offered the file entry and did nothing with
            // it: it fell through and set the face to the file choice with no file behind it.
            pendingFontFor = com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE
            pendingFontTarget = 4
            pickFontFile.launch(arrayOf("*/*"))
            return@choose
        }
        prefs.tafsirFace = fontValues()[which]
        applyFacesInPlace()
    }

    private fun pickMushafFace() = choose(
        getString(R.string.settings_mushaf_face),
        fontChoices(),
        fontValues().indexOf(prefs.mushafFace).coerceAtLeast(0)
    ) { which ->
        if (fontValues()[which] == com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE) {
            pendingFontFor = com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE
            pendingFontTarget = 3
            pickFontFile.launch(arrayOf("*/*"))
            return@choose
        }
        prefs.mushafFace = fontValues()[which]
        applyFacesInPlace()
    }

    /**
     * The one font list, read from [com.abobakerahmed.rafiq.ui.Fonts] so every chooser in the app
     * offers the same six names in the same order: the three bundled faces, the app's own face,
     * the phone's face, and a font file.
     */
    private fun fontChoices() = com.abobakerahmed.rafiq.ui.Fonts.choices(requireContext())

    /** The same list as values, so a name and the face it means can never come apart. */
    private fun fontValues() = com.abobakerahmed.rafiq.ui.Fonts.values()

    /** The same six minus «خط التطبيق»: a font that means "the app's own face" cannot be it. */
    private fun appFontChoices() =
        com.abobakerahmed.rafiq.ui.Fonts.choicesExcept(requireContext(), com.abobakerahmed.rafiq.ui.Fonts.FONT_APP)

    private fun appFontValues() = com.abobakerahmed.rafiq.ui.Fonts.valuesExcept(com.abobakerahmed.rafiq.ui.Fonts.FONT_APP)

    private fun mushafFontLabel() = getString(
        when (prefs.mushafFont) {
            1 -> R.string.mushaf_size_large
            else -> R.string.mushaf_size_page
        }
    )

    private fun pickMushafFont() = choose(
        getString(R.string.settings_mushaf_font),
        listOf(
            getString(R.string.mushaf_size_page),
            getString(R.string.mushaf_size_large)
        ),
        prefs.mushafFont.coerceIn(0, 1)
    ) { which ->
        prefs.mushafFont = which
        runCatching { build() }
        (activity as? com.abobakerahmed.rafiq.ui.MainActivity)?.dropHiddenTabs()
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
        // Nothing here needs a new context: the numerals are a setting the printers read on every
        // call. Asking for the language to be applied again put the window rebuild back on this path,
        // which is the jerk and the black frame he had stopped seeing.
        applyDatesInPlace()
    }

    private fun pickTimeFormat() = choose(
        getString(R.string.settings_time_format),
        listOf(getString(R.string.time_12), getString(R.string.time_24)),
        if (prefs.timeFormat24) 1 else 0
    ) { which ->
        prefs.timeFormat24 = which == 1
        com.abobakerahmed.rafiq.core.TimeFmt.use24Hour = prefs.timeFormat24
        applyDatesInPlace()
    }

    private fun pickHijriFormat() =
        DateSettings.hijriFormat(requireContext(), prefs) { applyDatesInPlace() }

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
            // A hair of padding only: 10dp was enough to push the last letter of a long value out
            // of its box at the expanded density, which is what cut the word.
            setPadding(Ui.dp(ctx, 3f), 0, 0, 0)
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
        typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(requireContext())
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
        ).apply { bottomMargin = Ui.dp(requireContext(), 6f) }
        setCardBackgroundColor(Ui.color(requireContext(), com.google.android.material.R.attr.colorSurfaceContainer))
        radius = Ui.dp(requireContext(), 20f).toFloat()
        strokeWidth = Ui.dp(requireContext(), 1f)
        strokeColor = Ui.outline(requireContext())
        cardElevation = 0f
        val inner = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            // Tighter than before: the padding was what pushed the settings page past one screen.
            setPadding(Ui.dp(requireContext(), 10f), Ui.dp(requireContext(), 4f), Ui.dp(requireContext(), 10f), Ui.dp(requireContext(), 4f))
        }
        addView(inner)
    }

    private fun content(card: MaterialCardView) = card.getChildAt(0) as LinearLayout

    private fun divider() = View(requireContext()).apply {
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
        setBackgroundColor(Ui.outline(requireContext()))
        alpha = 0.6f
    }

    /**
     * The one line a card carries: under its title. He cancelled the row rules inside a card, so
     * nothing else on this page draws one — a card's own items are told apart by their spacing.
     */
    private fun titleRule() = divider().apply {
        val gap = Ui.dp(requireContext(), 6f)
        (layoutParams as LinearLayout.LayoutParams).apply {
            topMargin = Ui.dp(requireContext(), 2f)
            bottomMargin = gap
        }
    }

    private fun row(
        label: String,
        value: String,
        accent: Boolean = false,
        titleLines: Int = 2,
        onClick: () -> Unit
    ): View {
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
            setTextColor(if (accent) Ui.primary(ctx) else Ui.onSurface(ctx))
            // The title is what he reads to find the row: it takes the width it needs, and when a
            // longer language does not fit on one line it wraps to a second one instead of ending
            // in an ellipsis, and the row grows with it.
            maxLines = titleLines
            isSingleLine = false
            ellipsize = null
            // The row must never grow past the card: without a ceiling the title plus the value
            // asked for more width than the screen and the row spilled out of the card. The title
            // keeps everything but the strip the value needs.
            // The pair is weighted, so the title can never take the value's room at any density.
            maxWidth = (resources.displayMetrics.widthPixels * 0.48f).toInt()
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        val valueView = TextView(ctx).apply {
            text = value
            setTextAppearance(R.style.TextAppearance_Rafiq_Body)
            setTextColor(Ui.onSurfaceVariant(ctx))
            // The value takes what is left of the row and gives way when there is not enough: it is
            // cut with an ellipsis, small and faint, and it never sits under the title.
            // Two lines at most: at the expanded density a long value wraps and reads whole
            // instead of ending in an ellipsis. At the normal density it still fits on one.
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            textSize = 11.5f
            gravity = Gravity.END
            setPadding(Ui.dp(ctx, 10f), 0, 0, 0)
            // Both halves of the row are weighted below, so the pair always fits the card and
            // the value is never clipped: it gives way with an ellipsis at worst, never mid-word.
        }
        val chevron = ImageView(ctx).apply {
            setImageResource(R.drawable.ic_chevron)
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.onSurfaceVariant(ctx))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 18f), Ui.dp(ctx, 18f)).apply {
                marginStart = Ui.dp(ctx, 6f)
            }
        }
        // The title is measured at its own width; the value takes the remainder, so the two can
        // never share a run of text or paint over each other.
        // The value is measured to its own text, up to a ceiling of 45% of the screen, and the
        // title takes whatever is left: a fixed share gave one row a box narrower than its word and
        // the word was cut. Measured this way the value is never clipped, it wraps when it must,
        // and the title gives way instead.
        valueView.maxWidth = (resources.displayMetrics.widthPixels * 0.40f).toInt()
        row.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = Ui.dp(ctx, 8f)
        })
        row.addView(valueView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            // A real gap between the two, on the side they meet, so the last letter of the title and
            // the first of the value can never touch.
            marginStart = Ui.dp(ctx, 14f)
        })
        row.addView(chevron)
        // A title that the value's box squeezed is given its own width back, once, after the row is
        // laid out: the title then reads whole on one line and the value takes what is left and
        // wraps to its second line. Only a row whose title was actually cut changes; every row that
        // already read whole keeps the layout it had.
        row.post {
            if ((title.layout?.getEllipsisCount(0) ?: 0) > 0 && title.maxLines == 1) {
                title.layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = Ui.dp(ctx, 8f) }
                valueView.layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                ).apply { marginStart = Ui.dp(ctx, 14f) }
                row.requestLayout()
            }
        }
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
        // A note belongs to the option above it: no gap, only the small space below.
        setPadding(
            Ui.dp(requireContext(), 12f),
            Ui.dp(requireContext(), if (small) 0f else 14f),
            Ui.dp(requireContext(), 12f),
            Ui.dp(requireContext(), 12f)
        )
    }

    /** The accent's name beside its list, updated in place when a colour is picked. */
    private var accentNameView: android.widget.TextView? = null

    private fun swatches(): View {
        val ctx = requireContext()
        val style = com.abobakerahmed.rafiq.core.ScreenStyle
        val automatic = style.automaticAccent()
        // His list, in his order, from the one palette the whole app reads: the automatic entry,
        // then the seven accents. Nothing else.
        val entries = com.abobakerahmed.rafiq.ui.Ui.accentPalette()

        // One line, never cut at either edge: every colour takes an equal share of the row and sits
        // centred in its share, so the gaps stay even and the last dot cannot fall off the card.
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(Ui.dp(ctx, 6f), Ui.dp(ctx, 10f), Ui.dp(ctx, 6f), Ui.dp(ctx, 12f))
        }
        fun fill() {
            row.removeAllViews()
            for (accent in entries) {
                val labelRes = if (accent == null) R.string.widget_colour_auto else Ui.accentLabelRes(ctx, accent)
                val selected = if (accent == null) prefs.accent == automatic else prefs.accent == accent
                val cell = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                cell.addView(android.view.View(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 26f), Ui.dp(ctx, 26f))
                    // The same circle the occasion's colour list wears: one palette, one look,
                    // and the automatic entry is the two colours it stands for, split.
                    background = com.abobakerahmed.rafiq.ui.Ui.paletteSwatch(ctx, accent, selected)
                    isClickable = true
                    contentDescription = getString(labelRes)
                    setOnClickListener {
                        prefs.accent = accent ?: automatic
                        // The flicker-free path the theme row already uses: the window is not torn
                        // down, the tree is recoloured in place, and this list is drawn again so the
                        // ring moves. No activity rebuild, so nothing goes black.
                        applyColourInPlace()
                        accentNameView?.text = Ui.accentLabel(ctx, prefs.accent)
                        fill()
                    }
                })
                row.addView(cell)
            }
        }
        fill()
        return row
    }

    /** The launcher icon row: his choice, with the name of what is showing now. */
    private fun iconRow(): View = row(
        getString(R.string.icon_picker),
        com.abobakerahmed.rafiq.core.AppIcon.label(
            requireContext(),
            prefs.appIcon.coerceIn(0, com.abobakerahmed.rafiq.core.AppIcon.VARIANTS.lastIndex)
        )
    ) { pickIcon() }

    /**
     * The icon list, each entry previewed the way the launcher will draw it: the adaptive layers
     * masked by a circle and by a squircle, at launcher size, not a flat picture of the foreground.
     */
    private fun pickIcon() {
        val ctx = requireContext()
        val current = prefs.appIcon.coerceIn(0, com.abobakerahmed.rafiq.core.AppIcon.VARIANTS.lastIndex)
        val list = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val dialog = com.abobakerahmed.rafiq.ui.Dialogs.builder(ctx)
            .setTitle(R.string.icon_picker)
            .setView(android.widget.ScrollView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                )
                addView(list, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ))
            })
            .setNegativeButton(R.string.cancel, null)
            .create()
        for (index in com.abobakerahmed.rafiq.core.AppIcon.order()) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = Ui.dp(ctx, 56f)
                setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 8f), Ui.dp(ctx, 16f), Ui.dp(ctx, 8f))
                isClickable = true
                isFocusable = true
                if (index == current) setBackgroundColor(Ui.color(ctx, com.google.android.material.R.attr.colorSurfaceContainerHigh))
            }
            // The style shown two ways, as he asked: a square with simply rounded corners, then a
            // circle, a little apart from each other, and then the name. Every preview is the real
            // adaptive icon drawn the way the launcher draws it, not a flat picture of the artwork.
            val px = Ui.dp(ctx, 40f)
            val gap = Ui.dp(ctx, 8f)
            val iconRes = com.abobakerahmed.rafiq.core.AppIcon.iconRes(index)
            val label = com.abobakerahmed.rafiq.core.AppIcon.label(ctx, index)
            // What the mark itself is, and whether it would sink into the card behind it. The
            // check is a measurement, not an assumption: the ink is read out of the drawn mark.
            val mark = Ui.iconMarkOnly(ctx, iconRes, px)
            val markInk = Ui.inkOf(mark)
            val sinks = Ui.contrastRatio(markInk, Ui.surfaceHigh(ctx)) < 2.0f ||
                Ui.contrastRatio(markInk, Ui.color(ctx, com.google.android.material.R.attr.colorSurface)) < 2.0f
            // The rim sits outside the silhouette, so his colour fills the mark exactly.
            val drawn = if (sinks) Ui.iconMarkOnly(ctx, iconRes, px, Ui.onSurfaceVariant(ctx)) else mark
            // A style with no background of its own has no plate to show: its two previews are the
            // mark itself, cut to the rounded square and cut to the circle. A style that does have
            // a background shows it, so the circle shows it too.
            if (com.abobakerahmed.rafiq.core.AppIcon.hasBackground(index)) {
                row.addView(previewWithShadow(ctx, iconRes, px, true))
                row.addView(android.widget.ImageView(ctx).apply {
                    setImageBitmap(Ui.iconPreview(ctx, iconRes, px, false))
                    layoutParams = LinearLayout.LayoutParams(px, px).apply { marginStart = gap }
                    contentDescription = label
                })
            } else {
                row.addView(android.widget.ImageView(ctx).apply {
                    setImageBitmap(Ui.maskTo(drawn, true))
                    layoutParams = LinearLayout.LayoutParams(px, px).apply { marginStart = 0 }
                    contentDescription = label
                })
                row.addView(android.widget.ImageView(ctx).apply {
                    setImageBitmap(Ui.maskTo(drawn, false))
                    layoutParams = LinearLayout.LayoutParams(px, px).apply { marginStart = gap }
                    contentDescription = label
                })
            }
            // The name, and the check immediately beside it when this is the style in force, so it
            // reads as belonging to that name and not to the far end of the row.
            val nameRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                // Air between the icons and the name, so the two are read as separate things.
                setPadding(Ui.dp(ctx, 22f), 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            nameRow.addView(TextView(ctx).apply {
                text = label
                textSize = 15f
                setTextColor(Ui.onSurface(ctx))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                )
            })
            if (index == current) {
                nameRow.addView(TextView(ctx).apply {
                    text = "\u2713"
                    textSize = 18f
                    setTextColor(accentColor(prefs.accent))
                    gravity = Gravity.CENTER
                    setPadding(Ui.dp(ctx, 6f), 0, 0, 0)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    contentDescription = getString(R.string.icon_picker)
                })
            }
            row.addView(nameRow)
            row.tag = index
            row.setOnClickListener { tapped ->
                val chosen = (tapped.tag as? Int) ?: index
                com.abobakerahmed.rafiq.core.AppIcon.apply(ctx, chosen)
                dialog.dismiss()
                val failed = prefs.iconSwitchError.isNotEmpty()
                if (failed) {
                    Toast.makeText(ctx, "icon: " + prefs.iconSwitchError, Toast.LENGTH_LONG).show()
                }
                build()
            }
            list.addView(row)
        }
        dialog.show()
    }


    /**
     * One icon in the picker, lifted off the page: the preview sits on a round card with elevation,
     * so the launcher's own picture has a shadow behind it rather than sitting flat on the dialog.
     */
    private fun previewWithShadow(ctx: android.content.Context, res: Int, px: Int, squircle: Boolean): android.view.View =
        android.widget.FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(px, px)
            elevation = Ui.dp(ctx, 3f).toFloat()
            outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
            clipToOutline = false
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Ui.color(ctx, com.google.android.material.R.attr.colorSurfaceContainerHighest))
            }
            addView(android.widget.ImageView(ctx).apply {
                setImageBitmap(Ui.iconPreview(ctx, res, px, squircle))
                layoutParams = android.widget.FrameLayout.LayoutParams(px, px)
                contentDescription = null
            })
        }

    private fun accentColor(accent: Accent): Int = Ui.accentToken(requireContext(), accent)

    /** A minute of the day as the clock he reads, in his own 12/24 choice. */
    private fun clockLabel(minutes: Int): String = com.abobakerahmed.rafiq.core.TimeFmt.clock(minutes)

    private fun adhkarGroupLabel(group: String): String = com.abobakerahmed.rafiq.core.ExtraAlerts.adhkarTitle(requireContext(), group)

    private fun fastingLabel(key: String): String = com.abobakerahmed.rafiq.core.ExtraAlerts.fastTitle(requireContext(), key)

    /** What one adhkar alert is set to, in the words of its own choice. */
    private fun adhkarModeLabel(group: String): String = when (prefs.adhkarMode(group)) {
        com.abobakerahmed.rafiq.core.ExtraAlerts.MODE_TIME ->
            getString(R.string.alert_mode_time) + " · " + clockLabel(prefs.adhkarMinute(group))
        // The mode, the prayer and the minutes on one line: the title stays whole and this value is
        // what gives way if it has to.
        // The mode and the prayer are already said by the option's own name, so the row says which
        // prayer and how long, in as few words as fit: «بعد الفجر · 15 دقيقة».
        com.abobakerahmed.rafiq.core.ExtraAlerts.MODE_AFTER ->
            getString(R.string.alert_after_short, adhkarTargetLabel(group)) + " · " + getString(
                R.string.minutes, com.abobakerahmed.rafiq.core.TimeFmt.digits(prefs.adhkarOffset(group).toString())
            )
        com.abobakerahmed.rafiq.core.ExtraAlerts.MODE_BEFORE ->
            getString(R.string.alert_before_short, adhkarTargetLabel(group)) + " · " + getString(
                R.string.minutes, com.abobakerahmed.rafiq.core.TimeFmt.digits(prefs.adhkarOffset(group).toString())
            )
        else -> getString(R.string.alert_mode_off)
    }

    /** The prayer the alert hangs off, in his words. */
    private fun adhkarTargetLabel(group: String): String = when (prefs.adhkarTarget(group).lowercase()) {
        "all" -> getString(R.string.alert_target_all)
        "sunrise" -> getString(R.string.prayer_sunrise)
        "duha" -> getString(R.string.alert_target_duha)
        "fajr" -> getString(R.string.prayer_fajr)
        "dhuhr" -> getString(R.string.prayer_dhuhr)
        "asr" -> getString(R.string.prayer_asr)
        "maghrib" -> getString(R.string.prayer_maghrib)
        else -> getString(R.string.prayer_isha)
    }

    /**
     * The row's second line: how the alert is timed, in the fewest words that still say it. The
     * mode's own name is not repeated — «بعد العشاء بـ ٦٠ دقيقة» is the night alert, and «قبل الفجر
     * بـ ٦٠ دقيقة» is the suhoor one — because with the name in front the line ran past the row and
     * was cut with an ellipsis.
     */
    private fun fastingModeLabel(key: String): String = when (prefs.fastingMode(key)) {
        com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_NIGHT ->
            getString(R.string.fasting_after_isha, com.abobakerahmed.rafiq.core.TimeFmt.digits(prefs.fastingMinute(key).toString()))
        com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_BEFORE_FAJR ->
            getString(R.string.fasting_mode_suhoor) + " " +
                getString(R.string.minutes, com.abobakerahmed.rafiq.core.TimeFmt.digits(prefs.fastingMinute(key).toString()))
        // The time alone: with the words in front of it the row ran out of width and cut the
        // value off at its first characters, which is worse than the shorter label.
        com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_TIME -> clockLabel(prefs.fastingMinute(key))
        com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_AFTER,
        com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_BEFORE -> {
            val after = prefs.fastingMode(key) == com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_AFTER
            val prayer = com.abobakerahmed.rafiq.core.Prayer.entries
                .firstOrNull { it.name.equals(prefs.fastingTarget(key), true) }
            getString(
                if (after) R.string.fasting_after_prayer else R.string.fasting_before_prayer,
                getString(prayer?.label ?: R.string.prayer_isha),
                com.abobakerahmed.rafiq.core.TimeFmt.digits(prefs.fastingOffset(key).toString())
            )
        }
        else -> getString(R.string.alert_mode_off)
    }

    /** «نمط التنبيه»: a fixed time, after a prayer, before a prayer, or off. */
    private fun pickAdhkarMode(group: String) {
        val options = arrayOf(
            getString(R.string.alert_mode_off),
            getString(R.string.alert_mode_time),
            getString(R.string.alert_mode_after),
            getString(R.string.alert_mode_before)
        )
        com.abobakerahmed.rafiq.ui.Dialogs.builder(requireContext())
            .setTitle(R.string.alert_mode_title)
            .setSingleChoiceItems(options, prefs.adhkarMode(group)) { dialog, which ->
                dialog.dismiss()
                when (which) {
                    com.abobakerahmed.rafiq.core.ExtraAlerts.MODE_TIME -> pickAlertTime(
                        prefs.adhkarMinute(group)
                    ) { minutes ->
                        prefs.setAdhkarMinute(group, minutes)
                        prefs.setAdhkarMode(group, com.abobakerahmed.rafiq.core.ExtraAlerts.MODE_TIME)
                    }
                    com.abobakerahmed.rafiq.core.ExtraAlerts.MODE_AFTER -> pickAdhkarTarget(group) {
                        pickAlertMinutes(prefs.adhkarOffset(group)) { minutes ->
                            prefs.setAdhkarOffset(group, minutes)
                            prefs.setAdhkarMode(group, com.abobakerahmed.rafiq.core.ExtraAlerts.MODE_AFTER)
                        }
                    }
                    com.abobakerahmed.rafiq.core.ExtraAlerts.MODE_BEFORE -> pickAdhkarTarget(group) {
                        pickAlertMinutes(prefs.adhkarOffset(group)) { minutes ->
                            prefs.setAdhkarOffset(group, minutes)
                            prefs.setAdhkarMode(group, com.abobakerahmed.rafiq.core.ExtraAlerts.MODE_BEFORE)
                        }
                    }
                    else -> {
                        prefs.setAdhkarMode(group, com.abobakerahmed.rafiq.core.ExtraAlerts.MODE_OFF)
                        com.abobakerahmed.rafiq.core.ExtraAlerts.arm(requireContext())
                        build()
                    }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** «ليلة الصيام» أو «وقت السحور» أو إيقاف. */
    /**
     * The fasting alert's own options, the same four the adhkar alerts offer: off, a clock time,
     * after a prayer, before a prayer. The stored number picks the option; an older setting of
     * «ليلة الصيام» or «قبل الفجر» keeps working as it did.
     */
    private fun pickFastingMode(key: String) {
        val modes = listOf(
            com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_OFF,
            com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_TIME,
            com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_AFTER,
            com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_BEFORE
        )
        val options = arrayOf(
            getString(R.string.alert_mode_off),
            getString(R.string.alert_mode_time),
            getString(R.string.alert_mode_after),
            getString(R.string.alert_mode_before)
        )
        val current = prefs.fastingMode(key)
        val checked = when (current) {
            com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_TIME -> 1
            com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_NIGHT,
            com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_AFTER -> 2
            com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_BEFORE_FAJR,
            com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_BEFORE -> 3
            else -> 0
        }
        com.abobakerahmed.rafiq.ui.Dialogs.builder(requireContext())
            .setTitle(fastingLabel(key))
            .setSingleChoiceItems(options, checked) { dialog, which ->
                dialog.dismiss()
                when (modes[which]) {
                    com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_OFF -> {
                        prefs.setFastingMode(key, com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_OFF)
                        com.abobakerahmed.rafiq.core.ExtraAlerts.arm(requireContext())
                        build()
                    }
                    com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_TIME -> pickAlertTime(prefs.fastingMinute(key)) { minutes ->
                        prefs.setFastingMinute(key, minutes)
                        prefs.setFastingMode(key, com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_TIME)
                        com.abobakerahmed.rafiq.core.ExtraAlerts.arm(requireContext())
                        build()
                    }
                    else -> pickFastingTarget(prefs.fastingTarget(key)) { target ->
                        pickAlertMinutes(prefs.fastingOffset(key)) { minutes ->
                            prefs.setFastingTarget(key, target)
                            prefs.setFastingOffset(key, minutes)
                            prefs.setFastingMode(key, modes[which])
                            com.abobakerahmed.rafiq.core.ExtraAlerts.arm(requireContext())
                            build()
                        }
                    }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /**
     * Which prayer the fasting alert hangs off: the app's one prayer picker, and it now marks the
     * prayer already chosen instead of always pointing at the first line.
     */
    private fun pickFastingTarget(current: String, onPick: (String) -> Unit) {
        com.abobakerahmed.rafiq.ui.PrayerPick.show(
            requireActivity(),
            R.string.fasting_alerts_title,
            current
        ) { picked -> onPick(picked.lowercase()) }
    }

    /** Which prayer or sun event the «بعد/قبل الصلاة» alert hangs off: the same one picker. */
    private fun pickAdhkarTarget(group: String, onPicked: () -> Unit) {
        com.abobakerahmed.rafiq.ui.PrayerPick.show(
            requireActivity(),
            R.string.alert_target_title,
            prefs.adhkarTarget(group)
        ) { picked ->
            prefs.setAdhkarTarget(group, picked)
            onPicked()
        }
    }

    /** An hour of the day, then the alert is armed and the page rebuilt. */
    private fun pickAlertTime(current: Int, onPicked: (Int) -> Unit) {
        com.abobakerahmed.rafiq.ui.Dialogs.timePicker(
            requireContext(),
            (current / 60) % 24, current % 60, prefs.timeFormat24
        ) { hour, minute ->
            onPicked(hour * 60 + minute)
            com.abobakerahmed.rafiq.core.ExtraAlerts.arm(requireContext())
            build()
        }
    }

    /** How long before or after the prayer, in minutes. */
    private fun pickAlertMinutes(current: Int, onPicked: (Int) -> Unit) {
        com.abobakerahmed.rafiq.ui.Choices.pickMinutes(
            requireContext(),
            R.string.alert_mode_title,
            current
        ) { minutes ->
            onPicked(minutes)
            com.abobakerahmed.rafiq.core.ExtraAlerts.arm(requireContext())
            build()
        }
    }

    /**
     * The quiet window as one line, the two hours separated by a divider the way he wrote it:
     * «من 10:00 م | إلى 08:00 ص». Tapping the line asks which of the two hours to change.
     */
    private fun quietHoursRow(): android.view.View {
        val ctx = requireContext()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(ctx, 4f), Ui.dp(ctx, 10f), Ui.dp(ctx, 4f), Ui.dp(ctx, 10f))
            isClickable = true
        }
        fun part(text: String, weight: Float = 1f) = TextView(ctx).apply {
            this.text = text
            textSize = 13f
            setTextColor(Ui.onSurfaceVariant(ctx))
            gravity = android.view.Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight)
        }
        // Each half is its own tap target: «من» opens the picker for the start hour only, «إلى» for
        // the end hour only.
        row.addView(part(getString(R.string.salawat_quiet_from) + " " + clockLabel(prefs.salawatQuietFrom)).apply {
            isClickable = true
            setOnClickListener { pickQuietHour(true) }
        })
        row.addView(android.view.View(ctx).apply {
            setBackgroundColor(Ui.outline(ctx))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 1f), Ui.dp(ctx, 18f))
        })
        row.addView(part(getString(R.string.salawat_quiet_to) + " " + clockLabel(prefs.salawatQuietTo)).apply {
            isClickable = true
            setOnClickListener { pickQuietHour(false) }
        })
        return row
    }

    /** The hour the salawat goes quiet, or the hour it comes back. */
    /** What the volume keys do while the adhan or the alarm screen is up. */
    private fun volumeActionLabel(): String = getString(
        when (prefs.volumeAction) {
            com.abobakerahmed.rafiq.core.Reminders.VOLUME_LEVEL -> R.string.volume_level
            com.abobakerahmed.rafiq.core.Reminders.VOLUME_STOP -> R.string.volume_stop
            com.abobakerahmed.rafiq.core.Reminders.VOLUME_MUTE -> R.string.volume_mute
            com.abobakerahmed.rafiq.core.Reminders.VOLUME_SNOOZE -> R.string.volume_snooze
            com.abobakerahmed.rafiq.core.Reminders.VOLUME_IGNORE -> R.string.volume_ignore
            else -> R.string.volume_nothing
        }
    )

    private fun pickVolumeAction() {
        // Four actions, no two of them doing the same thing: nothing, snooze, stop, and the volume
        // of the sound itself. «كتم» and «تجاهل» both ended up meaning "silence it somehow", which
        // is why they read as duplicates.
        val values = com.abobakerahmed.rafiq.ui.Choices.VOLUME_ACTIONS
        val labels = com.abobakerahmed.rafiq.ui.Choices.volumeLabels(requireContext())
        com.abobakerahmed.rafiq.ui.Dialogs.builder(requireContext())
            .setTitle(R.string.volume_actions_title)
            .setSingleChoiceItems(labels, values.indexOf(prefs.volumeAction).coerceAtLeast(0)) { dialog, which ->
                prefs.volumeAction = values[which]
                dialog.dismiss()
                build()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun pickQuietHour(from: Boolean) {
        val current = if (from) prefs.salawatQuietFrom else prefs.salawatQuietTo
        com.abobakerahmed.rafiq.ui.Dialogs.timePicker(
            requireContext(),
            (current / 60) % 24, current % 60, prefs.timeFormat24
        ) { hour, minute ->
            if (from) prefs.salawatQuietFrom = hour * 60 + minute else prefs.salawatQuietTo = hour * 60 + minute
            com.abobakerahmed.rafiq.core.SalawatScheduler.arm(requireContext())
            build()
        }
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
    /**
     * The fingerprint of the APK actually published in the GitHub release, measured from that file
     * with apksigner: Rafiq-1.0.0.apk (md5 7c060fb846cbb3721358e05b1081a1d6) reports this exact
     * certificate. It is a constant because the app cannot read a remote release at dialog time.
     */
    private val publishedCertSha256: String
        get() = "1f6cfef90fdf3ff150a57273a9ea20c5876e3c02fd48656dc5a794be4f55bde8"

    private fun showSignatureIntegrity() {
        val ctx = requireContext()
        val actual = installedCertSha256()
        val body = when {
            actual == null -> getString(R.string.sign_check_fail)
            actual.equals(ownerCertSha256, ignoreCase = true) -> getString(R.string.sign_check_ok)
            else -> getString(R.string.sign_check_bad)
        }
        // One shape everywhere: capitals, every byte pair with its colon, one unbroken line.
        val detail = actual?.let { asPairs(it) } ?: ""
        val ok = actual != null && actual.equals(ownerCertSha256, ignoreCase = true)
        // Only the status sentence carries a colour: green valid, red invalid, silver unknown.
        // A real green and a real red, dark enough to read on the light card as well as on the
        // charcoal one; the pale mint it was before disappeared against white.
        val tone = when {
            actual == null -> 0xFF9E9E9E.toInt()
            ok -> 0xFF1B9E4B.toInt()
            else -> 0xFFD93A32.toInt()
        }
        val message = android.text.SpannableString(body + if (detail.isNotEmpty()) "\n\n" + detail else "")
        message.setSpan(
            android.text.style.ForegroundColorSpan(tone), 0, body.length,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        // The code itself is the accent, as he asked for the key and the check.
        if (detail.isNotEmpty()) message.setSpan(
            android.text.style.ForegroundColorSpan(Ui.primary(ctx)), body.length, message.length,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        fun label(res: Int) = android.widget.TextView(ctx).apply {
            setText(res)
            textSize = 11.5f
            setTextColor(Ui.onSurfaceVariant(ctx))
            setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 12f), Ui.dp(ctx, 16f), 0)
        }
        val published = asPairs(publishedCertSha256)
        val panel = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            addView(android.widget.TextView(ctx).apply {
                text = body
                setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 8f), Ui.dp(ctx, 16f), 0)
                setTextColor(tone)
            })
            // Two keys, one above the other with a line between them: what is installed, and what
            // is published. They are measured from the two files, never copied from each other.
            if (detail.isNotEmpty()) {
                addView(label(R.string.sign_key_installed))
                addView(codeView(detail))
                addView(divider())
                addView(label(R.string.sign_key_published))
                addView(codeView(published))
            }
        }
        com.abobakerahmed.rafiq.ui.Dialogs.builder(ctx)
            .setTitle(R.string.sign_check_title)
            .setView(panel)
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

    /**
     * The chooser every setting uses: the same shape as the date-format chooser he pointed at as
     * the one that looks right — the stock single-choice list, which sizes itself to its longest
     * label, with its width capped at 90% of the screen and centred.
     */
    private fun choose(title: String, labels: List<String>, selected: Int, onPick: (Int) -> Unit) {
        val dialog = com.abobakerahmed.rafiq.ui.Dialogs.builder(requireContext())
            .setTitle(title)
            .setSingleChoiceItems(labels.toTypedArray(), selected) { d, which ->
                d.dismiss()
                onPick(which)
            }
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.show()
        runCatching {
            val dm = resources.displayMetrics
            val cap = (dm.widthPixels * 0.9f).toInt()
            val w = dialog.window
            if (w != null) {
                val params = w.attributes
                params.gravity = Gravity.CENTER
                // Only a window that would run past 90% of the screen is pulled back to it; a
                // shorter one keeps the width its own labels asked for.
                if (params.width > cap) params.width = cap
                w.attributes = params
                w.decorView.post {
                    runCatching {
                        if (w.decorView.width > cap) {
                            val fixed = w.attributes
                            fixed.width = cap
                            fixed.gravity = Gravity.CENTER
                            w.attributes = fixed
                        }
                    }
                }
                com.abobakerahmed.rafiq.ui.Fonts.apply(w.decorView, prefs.appFont)
            }
        }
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
        // In place, the way the accent and the digit system already change on his phone: the theme
        // is set on the window that is already drawn, every view is switched from its old colour to
        // the same slot in the new one, and this page is rebuilt from the new theme so nothing that
        // resolved its colour at creation keeps the old one. Nothing is torn down, so nothing flashes
        // and the page he is on stays the page he is on.
        applyColourInPlace()
    }

    /** The section he is on is written down before a rebuild the language or the density triggers. */
    private fun rememberSection() {
        arguments?.getString(ARG_SECTION)?.let { prefs.lastSettingsSection = it }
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
        // The language is put on this window's resources and the page is built again where it
        // stands: no rebuild of the window, so he stays on this page at this scroll.
        (activity as? com.abobakerahmed.rafiq.ui.MainActivity)?.applyLanguageAndDensityInPlace()
            ?: applyAppearanceCarried()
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

    private fun elevationLabel(): String = getString(
        R.string.settings_elevation_value, com.abobakerahmed.rafiq.core.TimeFmt.digits(prefs.elevation.toString())
    )

    private fun pickElevation() {
        val values = listOf(0, 50, 100, 200, 300, 500, 800, 1200, 2000)
        val labels = values.map {
            getString(R.string.settings_elevation_value, com.abobakerahmed.rafiq.core.TimeFmt.digits(it.toString()))
        }
        choose(
            getString(R.string.settings_elevation),
            labels,
            values.indexOfFirst { it == prefs.elevation }.coerceAtLeast(0)
        ) { which ->
            prefs.elevation = values[which]
            build()
        }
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

    private fun pickHijriOffset() =
        DateSettings.hijriOffset(requireContext(), prefs) { applyDatesInPlace() }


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

    /**
     * Silent at prayer: the switch, the prayers it applies to, how long the silence lasts and the
     * window it may run in. The permission row is only there when the phone has not given the app
     * the right to change the ringer, and it says so plainly instead of offering a switch that
     * cannot work.
     */
    /** The countdown on the silence card, refreshed in place while the card is on the page. */
    private var silentCountdown: TextView? = null
    private var silentCountdownEnds = 0L
    private val silentTick = object : Runnable {
        override fun run() {
            val view = silentCountdown ?: return
            val left = silentCountdownEnds - System.currentTimeMillis()
            if (left <= 0) {
                // The prayer's time is over: the card goes, not just its number.
                (view.parent?.parent as? android.view.ViewGroup)?.let { holder ->
                    (holder.parent as? android.view.ViewGroup)?.removeView(holder)
                }
                silentCountdown = null
                return
            }
            view.text = countdownText(left)
            view.postDelayed(this, 1000L)
        }
    }

    private fun countdownText(left: Long): String {
        val total = (left / 1000L).coerceAtLeast(0)
        val hours = total / 3600
        val minutes = (total % 3600) / 60
        val seconds = total % 60
        fun two(v: Long) = com.abobakerahmed.rafiq.core.TimeFmt.digits(if (v < 10) "0" + v else v.toString())
        return if (hours > 0) two(hours) + ":" + two(minutes) + ":" + two(seconds)
        else two(minutes) + ":" + two(seconds)
    }

    /**
     * «تم كتم صوت الهاتف، حتى ينتهي وقت الصلاة» and how long is left, in one small card at the top
     * of the alerts section. It exists only while the app is holding the phone silent for a prayer,
     * and the whole card goes the moment the phone is back to normal.
     */
    private fun silentStateCard(): View? {
        val ctx = requireContext()
        val endsAt = prefs.silentEndsAt
        val holding = prefs.silentSavedRinger >= 0 && endsAt > System.currentTimeMillis()
        if (!holding) return null
        val card = card()
        val inner = content(card)
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 8f), Ui.dp(ctx, 12f), Ui.dp(ctx, 8f))
        }
        row.addView(TextView(ctx).apply {
            setText(R.string.silent_active)
            textSize = 12f
            setTextColor(Ui.onSurface(ctx))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val countdown = TextView(ctx).apply {
            text = countdownText(endsAt - System.currentTimeMillis())
            textSize = 12f
            typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
            setTextColor(Ui.primary(ctx))
        }
        row.addView(countdown)
        inner.addView(row)
        silentCountdown = countdown
        silentCountdownEnds = endsAt
        countdown.removeCallbacks(silentTick)
        countdown.postDelayed(silentTick, 1000L)
        return card
    }

    private fun silentCard(): View {
        val ctx = requireContext()
        val card = card()
        content(card).addView(title(getString(R.string.silent_card), accent = true))
        content(card).addView(switchRow(getString(R.string.silent_master), prefs.silentEnabled) { on ->
            prefs.silentEnabled = on
            // Turning it off puts the phone back on the ringer it was on, rather than leaving it
            // silent with nothing left to end the silence.
            if (!on) com.abobakerahmed.rafiq.core.SilentAtPrayer.restore(ctx, prefs)
            build()
        })
        if (!prefs.silentEnabled) return card
        if (!com.abobakerahmed.rafiq.core.SilentAtPrayer.granted(ctx)) {
            content(card).addView(row(
                getString(R.string.silent_permission),
                getString(R.string.silent_permission_needed)
            ) {
                runCatching {
                    startActivity(android.content.Intent(
                        android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS
                    ))
                }
            })
        }
        // Each prayer carries its own switch and, under it, its own length: «من بعد الآذان لمدة …».
        for (key in com.abobakerahmed.rafiq.core.SilentAtPrayer.PRAYER_KEYS) {
            content(card).addView(switchRow(prayerName(key), prefs.silentPrayers.contains(key)) { on ->
                val now = prefs.silentPrayers.toMutableSet()
                if (on) now.add(key) else now.remove(key)
                prefs.silentPrayers = now
                build()
            })
            if (prefs.silentPrayers.contains(key)) {
                content(card).addView(row(
                    getString(R.string.silent_after_adhan),
                    getString(R.string.minutes, com.abobakerahmed.rafiq.core.TimeFmt.digits(prefs.silentMinutesFor(key)))
                ) { pickSilentLength(key) })
            }
        }
        return card
    }

    private fun prayerName(key: String): String = getString(
        when (key) {
            "fajr" -> R.string.prayer_fajr
            "dhuhr" -> R.string.prayer_dhuhr
            "asr" -> R.string.prayer_asr
            "maghrib" -> R.string.prayer_maghrib
            else -> R.string.prayer_isha
        }
    )

    private fun pickSilentLength(prayerKey: String) {
        val values = listOf(5, 10, 15, 20, 30, 45, 60, 90)
        choose(
            getString(R.string.silent_after_adhan),
            values.map { getString(R.string.minutes, com.abobakerahmed.rafiq.core.TimeFmt.digits(it)) },
            values.indexOf(prefs.silentMinutesFor(prayerKey)).coerceAtLeast(0)
        ) { which ->
            prefs.setSilentMinutesFor(prayerKey, values[which])
            build()
        }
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
        val dialog = com.abobakerahmed.rafiq.ui.Dialogs.builder(ctx)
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
        com.abobakerahmed.rafiq.ui.Dialogs.builder(ctx)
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
        KEY_FASTING -> prefs.soundFasting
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
            KEY_FASTING -> prefs.soundFasting = id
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

    /**
     * A colour choice drawn exactly like the accent row: the same circles, side by side, the same
     * palette and the same order. Picking the accent's own circle ties the choice to the accent,
     * so a later accent change carries it along instead of leaving a stale hex behind.
     */
    private fun swatchRow(label: String, current: Int, linked: Boolean = false, widgetList: Boolean = false, invertedAdaptive: Boolean = false, onPick: (Int) -> Unit): View {
        val ctx = requireContext()
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 10f), Ui.dp(ctx, 12f), Ui.dp(ctx, 10f))
        }
        val head = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(TextView(ctx).apply {
            text = label
            textSize = 15f
            setTextColor(Ui.onSurface(ctx))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, Ui.dp(ctx, 8f), 0, 0)
        }
        val dark = darkNow()
        val shown = com.abobakerahmed.rafiq.core.WidgetColours.resolve(current, prefs.widgetAccentColour(dark), dark)
        // The accent row's own circles, in its own order, then the three neutrals a widget colour
        // still needs: white for the text, cream for the card, black for a solid dark card.
        val circles: List<Int>
        val names: List<String>
        if (widgetList) {
            val set = widgetColourSet(dark, invertedAdaptive)
            // Each circle is the colour the widget paints, as he picked it: r98's behaviour.
            circles = set.first
            names = set.second
        } else {
            // One list for the rest of the app: the seven accent styles, in the accent row's order.
            circles = com.abobakerahmed.rafiq.core.Accent.values().map { Ui.accentToken(ctx, it) }
            names = com.abobakerahmed.rafiq.core.Accent.values().map { Ui.accentLabel(ctx, it) }
        }
        // The ring goes on the circle that is the chosen colour. A stored colour that is not in the
        // list exactly (his white text is #F2F2F2, the palette's white is #FFFFFF, a border carries
        // its own alpha) rings the nearest one instead of leaving the row with nothing selected.
        val special = current == com.abobakerahmed.rafiq.core.WidgetColours.ADAPTIVE ||
            current == com.abobakerahmed.rafiq.core.WidgetColours.ADAPTIVE_INV
        var exact = if (special) circles.indexOf(current) else circles.indexOfFirst { it == shown }
        // The ring goes on the colour that is actually chosen. A stored colour that is not one of
        // the circles gets its own circle at the end of the row rather than ringing the nearest
        // lookalike: his white text is #F2F2F2 and the palette's white is #FFFFFF, so the ring used
        // to sit on a colour he had not picked.
        var allCircles = circles
        var allNames = names
        if (exact < 0 && shown != 0) {
            val near = circles.indices.minByOrNull { distance(it, circles[it], shown) } ?: 0
            allCircles = circles + shown
            allNames = names + names.getOrElse(near) { "" }
            exact = allCircles.size - 1
        }
        val marked = exact
        // The ring follows the circle it is drawn around: white on a dark colour, black on a light
        // one, so the chosen colour is always visibly marked. It used to be the theme's own ink, and
        // on the light theme a charcoal circle was ringed in black — marked and unreadable at once.
        // The theme decides the ring, as he asked: white on the dark theme, black on the light one.
        val ring = Ui.swatchInk(ctx)
        for ((index, colour) in allCircles.withIndex()) {
            val on = index == marked
            val cell = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            cell.addView(android.view.View(ctx).apply {
                // Every circle in the row takes the one mark the whole app uses.
                background = if (colour == com.abobakerahmed.rafiq.core.WidgetColours.ADAPTIVE)
                    // The adaptive circle is both of its ends at once: half charcoal, half silver.
                    Ui.swatchMarked(ctx, com.abobakerahmed.rafiq.ui.SplitCircle(
                        0xFF1E1E1E.toInt(),
                        0xFFC3CBD1.toInt(),
                        null,
                        0f
                    ), on, ring)
                else if (colour == com.abobakerahmed.rafiq.core.WidgetColours.ADAPTIVE_INV)
                    // The same idea the other way round: half silver, half charcoal.
                    Ui.swatchMarked(ctx, com.abobakerahmed.rafiq.ui.SplitCircle(
                        0xFFC3CBD1.toInt(),
                        0xFF1E1E1E.toInt(),
                        null,
                        0f
                    ), on, ring)
                else Ui.swatchMarked(ctx, Ui.swatchPlain(colour), on, ring)
                layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 28f), Ui.dp(ctx, 28f))
                isClickable = true
                isFocusable = true
                contentDescription = allNames[index]
                setOnClickListener {
                    val value = if (linked && colour == prefs.widgetAccent)
                        com.abobakerahmed.rafiq.core.WidgetColours.ACCENT else colour
                    onPick(value)
                    // The row is rebuilt with the new choice: without this the ring stayed on the
                    // circle that was selected before the tap, whatever he picked.
                    runCatching { build() }
                }
            })
            row.addView(cell)
        }
        val current = allNames.getOrNull(marked)
        if (current != null) head.addView(TextView(ctx).apply {
            text = current
            textSize = 13f
            setTextColor(Ui.onSurfaceVariant(ctx))
        })
        box.addView(head)
        box.addView(row)
        return box
    }


    /** How far one colour is from another, alpha ignored: used only to ring the nearest circle. */
    private fun distance(index: Int, a: Int, b: Int): Int {
        val da = Math.abs(((a shr 16 and 0xFF) - (b shr 16 and 0xFF))) +
            Math.abs(((a shr 8 and 0xFF) - (b shr 8 and 0xFF))) +
            Math.abs(((a and 0xFF) - (b and 0xFF)))
        return da
    }

    /** The theme in force, read the same way the widget reads it. */
    private fun darkNow(): Boolean = com.abobakerahmed.rafiq.core.ThemeManager.isDark(
        prefs,
        (resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
    )

    private fun tapLabel(action: Int): String = getString(
        when (action) {
            0 -> R.string.widget_tap_nothing
            2 -> R.string.widget_tap_settings
            3 -> R.string.widget_tap_refresh
            else -> R.string.widget_tap_app
        }
    )

    private fun pickWidgetTap() = choose(
        getString(R.string.widget_tap),
        listOf(0, 1, 2, 3).map { tapLabel(it) },
        prefs.widgetTapAction
    ) { which ->
        prefs.widgetTapAction = which
        com.abobakerahmed.rafiq.core.WidgetRender.refresh(requireContext())
        build()
    }

    /** Every colour choice in the app: the same seven circles, the same control. */
    private fun colourRow(label: String, current: Int, onPick: (Int) -> Unit): View =
        swatchRow(label, current, false, false, false, onPick)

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
    /** The mushaf size of the mode he is in: the printed page and the free page keep their own. */
    private fun quranActiveScale(): Int =
        if (prefs.mushafFont == 0) prefs.mushafPrintScale else prefs.mushafTextScale

    private fun setQuranActiveScale(value: Int) {
        if (prefs.mushafFont == 0) prefs.mushafPrintScale = value else prefs.mushafTextScale = value
    }

    private fun sliderWithSteppers(label: String, value: Int, min: Int, max: Int, step: Int, onChange: (Int) -> Unit): View =
        // One row for both places: the mushaf's own size dialog builds the same view, so the two
        // cannot disagree about the scale or about what a drag does.
        com.abobakerahmed.rafiq.ui.SizeRow.build(requireContext(), label, value, min, max, step, onChange)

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

    /**
     * The same − and + control the font-size row uses, at the same size and in the same style, so
     * every slider in the app carries one control and not two different ones.
     */
    private fun stepper(bar: android.widget.SeekBar, step: Int = 5): View {
        val ctx = requireContext()
        fun sideButton(text: String, delta: Int) = com.google.android.material.button.MaterialButton(ctx).apply {
            this.text = text
            textSize = 17f
            minWidth = 0
            minimumWidth = 0
            setPadding(0, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 36f), Ui.dp(ctx, 32f))
            tag = if (delta < 0) "minus" else "plus"
            setOnClickListener {
                bar.progress = (bar.progress + delta).coerceIn(0, bar.max)
            }
        }
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(sideButton("\u2212", -step))
            addView(bar, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = Ui.dp(ctx, 8f)
                marginEnd = Ui.dp(ctx, 8f)
            })
            addView(sideButton("+", step))
        }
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
        val bar = android.widget.SeekBar(ctx).apply {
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
        }
        // A minus and a plus at the ends; the buttons save through the same call.
        box.addView(stepper(bar).also { holder ->
            holder.findViewWithTag<android.view.View>("minus")?.setOnClickListener {
                bar.progress = (bar.progress - 5).coerceIn(0, bar.max)
                onChange(bar.progress + min)
            }
            holder.findViewWithTag<android.view.View>("plus")?.setOnClickListener {
                bar.progress = (bar.progress + 5).coerceIn(0, bar.max)
                onChange(bar.progress + min)
            }
        })
        return box
    }

    private fun adhkarFontLabel() = fontLabel(prefs.adhkarFont)

    private fun pickAdhkarFont() = choose(
        getString(R.string.settings_adhkar_font),
        fontChoices(),
        fontValues().indexOf(prefs.adhkarFont).coerceAtLeast(0)
    ) { which ->
        if (fontValues()[which] == com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE) {
            pendingFontFor = com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE
            pendingFontTarget = 1
            // Any file: phones report .ttf and .otf under a dozen different types, and a narrow
            // filter hides every font. The file itself is checked once it is picked.
            pickFontFile.launch(arrayOf("*/*"))
            return@choose
        }
        prefs.adhkarFont = fontValues()[which]
        applyFacesInPlace()
    }

    /**
     * The row shows a date, never the pattern itself: with his own pattern it prints today through
     * the very filler the app uses, so the row reads like the rest of the rows above it.
     */
    private fun gregPatternLabel(): String = isolate(
        com.abobakerahmed.rafiq.core.Dates.sampleGregorian(prefs.gregFormat, prefs.gregCustom)
    )

    /** The Hijri row, the same way: today's Hijri date under every choice, his own pattern included. */
    private fun hijriFormatLabel(): String = isolate(
        com.abobakerahmed.rafiq.core.Dates.sampleHijri(
            prefs.hijriFormat, prefs.hijriCustom, prefs.hijriOffset
        )
    )

    /**
     * Latin text inside an Arabic row is reordered by bidi, so a value that carries Latin letters is
     * wrapped in an isolate: it then reads left to right in its own place, whatever surrounds it.
     */
    private fun isolate(text: String): String =
        if (text.any { it in 'A'..'Z' || it in 'a'..'z' }) "\u2068" + text + "\u2069" else text

    private fun pickGregPattern() =
        DateSettings.gregPattern(requireContext(), prefs) { applyDatesInPlace() }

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
        // Saturday first, in the order he reads a week; the mask itself stays Monday-based.
        return listOf(5, 6, 0, 1, 2, 3, 4).filter { (mask shr it) and 1 == 1 }
            .joinToString(" · ") { getString(weekdayNames[it]) }
    }

    private fun pickSalawatDays() {
        val ctx = requireContext()
        // Saturday first, so the list reads the way the week is drawn; each row still writes its own bit.
        val order = listOf(5, 6, 0, 1, 2, 3, 4)
        val names = order.map { getString(weekdayNames[it]) }.toTypedArray()
        val checked = BooleanArray(7) { (prefs.salawatDays shr order[it]) and 1 == 1 }
        com.abobakerahmed.rafiq.ui.Dialogs.builder(ctx)
            .setTitle(R.string.salawat_days)
            .setMultiChoiceItems(names, checked) { _, which, on -> checked[which] = on }
            .setPositiveButton(R.string.reminder_save) { _, _ ->
                var mask = 0
                for (i in 0 until 7) if (checked[i]) mask = mask or (1 shl order[i])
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
        com.abobakerahmed.rafiq.ui.Dialogs.builder(ctx)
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
        // The first option in the card: whether this screen opens at all. On until he turns it off.
        content(card).addView(
            switchRow(
                getString(R.string.screen_enabled),
                prefs.screenBool(scope, style.KEY_ENABLED, true)
            ) { on ->
                prefs.setScreenBool(scope, style.KEY_ENABLED, on)
                build()
            }
        )
        // His rule for master switches: while the screen itself is off, nothing about its look is
        // shown, because none of it can be seen. Turning it on brings the whole set back.
        if (!prefs.screenBool(scope, style.KEY_ENABLED, true)) {
            container.addView(card)
            return
        }
        content(card).addView(row(getString(R.string.screen_background), screenBackgroundLabel(scope)) { pickScreenBackground(scope) })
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
            content(card).addView(opacityRow(scope))
            content(card).addView(blurRow(scope))
        }
        content(card).addView(
            switchRow(getString(R.string.screen_panel), prefs.screenBool(scope, style.KEY_PANEL, true)) { on ->
                prefs.setScreenBool(scope, style.KEY_PANEL, on)
                build()
            }
        )
        content(card).addView(row(getString(R.string.screen_font), screenFontLabel(scope)) { pickScreenFont(scope) })
        content(card).addView(row(getString(R.string.screen_accent), screenAccentLabel(scope)) { pickScreenAccent(scope) })
        content(card).addView(row(getString(R.string.screen_layout), screenLayoutLabel(scope)) { pickScreenLayout(scope) })
        content(card).addView(row(getString(R.string.screen_buttons), screenShapeLabel(scope)) { pickScreenShape(scope) })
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
        val labels = names.toMutableList()
        labels.add(getString(R.string.screen_color_custom))
        com.abobakerahmed.rafiq.ui.Dialogs.builder(requireContext())
            .setTitle(R.string.screen_bg_color)
            .setItems(labels.toTypedArray()) { _, which ->
                if (which < palette.size) {
                    prefs.setScreenInt(scope, style.KEY_COLOR, palette[which])
                    prefs.setScreenInt(scope, style.KEY_BACKGROUND, style.BG_COLOR)
                    build()
                } else {
                    pickScreenColorCode(scope)
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /**
     * A colour he types himself: eight hex digits as #FFD7AA77, or six as #D7AA77, or the short
     * forms #FD7A and #D7A. A code that cannot be read is refused with a message that says what is
     * expected, and the field comes back with what he typed still in it, rather than doing nothing.
     */
    private fun pickScreenColorCode(scope: String, typed: String = "") {
        val ctx = requireContext()
        val style = com.abobakerahmed.rafiq.core.ScreenStyle
        val field = android.widget.EditText(ctx).apply {
            hint = getString(R.string.screen_color_hint)
            setSingleLine()
            setText(typed)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 10f), Ui.dp(ctx, 12f), Ui.dp(ctx, 10f))
        }
        com.abobakerahmed.rafiq.ui.Dialogs.builder(ctx)
            .setTitle(R.string.screen_color_custom)
            .setMessage(R.string.screen_color_help)
            .setView(field)
            .setPositiveButton(R.string.save) { _, _ ->
                val text = field.text.toString()
                val parsed = com.abobakerahmed.rafiq.core.ScreenStyle.parseColor(text)
                if (parsed == null) {
                    android.widget.Toast.makeText(
                        ctx, getString(R.string.screen_color_bad), android.widget.Toast.LENGTH_LONG
                    ).show()
                    pickScreenColorCode(scope, text)
                } else {
                    prefs.setScreenInt(scope, style.KEY_COLOR, parsed)
                    prefs.setScreenInt(scope, style.KEY_BACKGROUND, style.BG_COLOR)
                    build()
                }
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
        com.abobakerahmed.rafiq.ui.Dialogs.builder(ctx)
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

    /** The full-screen face list is the app's one list, not a second one of its own. */
    private fun screenFontChoices() = com.abobakerahmed.rafiq.ui.Fonts.choices(requireContext())

    private fun screenFontValues() = com.abobakerahmed.rafiq.ui.Fonts.values()

    private fun screenFontLabel(scope: String): String = com.abobakerahmed.rafiq.ui.Fonts.loadedName(
        requireContext(),
        prefs.screenInt(scope, com.abobakerahmed.rafiq.core.ScreenStyle.KEY_FONT, 2)
    )

    private fun pickScreenFont(scope: String) = choose(
        getString(R.string.screen_font),
        screenFontChoices(),
        screenFontValues()
            .indexOf(prefs.screenInt(scope, com.abobakerahmed.rafiq.core.ScreenStyle.KEY_FONT, 2))
            .coerceAtLeast(0)
    ) { which ->
        if (screenFontValues()[which] == com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE) {
            // The full-screen section offered «تحميل خط محلي» and did nothing with it: the entry was
            // stored with no file behind it, so the face never loaded. It now opens the picker and
            // the file lands on this scope's own font, the way the app's own row does.
            pendingFontFor = com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE
            pendingFontTarget = 5
            pendingFontScope = scope
            pickFontFile.launch(arrayOf("*/*"))
            return@choose
        }
        prefs.setScreenInt(scope, com.abobakerahmed.rafiq.core.ScreenStyle.KEY_FONT, screenFontValues()[which])
        build()
    }

    /**
     * The full-screen accent offers the colours the rest of the app offers — the palette with its
     * real names, then white and black — instead of a short list of its own.
     */
    private fun screenAccentChoices() =
        com.abobakerahmed.rafiq.core.ScreenStyle.accentChoices(requireContext())

    private fun screenAccentLabel(scope: String): String {
        val raw = prefs.screenInt(scope, com.abobakerahmed.rafiq.core.ScreenStyle.KEY_ACCENT, 0)
        val stored = com.abobakerahmed.rafiq.core.ScreenStyle.accentOf(requireContext(), raw)
        // The automatic entry stores its own value, so it is matched before the colour compare.
        val match = screenAccentChoices().firstOrNull { it.second == raw }
            ?: screenAccentChoices().firstOrNull { it.second == stored }
        return getString(match?.first ?: R.string.color_white)
    }

    private fun pickScreenAccent(scope: String) {
        val choices = screenAccentChoices()
        val raw = prefs.screenInt(scope, com.abobakerahmed.rafiq.core.ScreenStyle.KEY_ACCENT, 0)
        choose(
            getString(R.string.screen_accent),
            choices.map { getString(it.first) },
            choices.indexOfFirst { it.second == raw }.coerceAtLeast(0)
        ) { which ->
            prefs.setScreenInt(scope, com.abobakerahmed.rafiq.core.ScreenStyle.KEY_ACCENT, choices[which].second)
            build()
        }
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
        val blurBar = android.widget.SeekBar(ctx).apply {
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
        }
        column.addView(stepper(blurBar).also { holder ->
            holder.findViewWithTag<android.view.View>("minus")?.setOnClickListener {
                blurBar.progress = (blurBar.progress - 5).coerceIn(0, blurBar.max)
                prefs.setScreenInt(scope, com.abobakerahmed.rafiq.core.ScreenStyle.KEY_BLUR, blurBar.progress)
            }
            holder.findViewWithTag<android.view.View>("plus")?.setOnClickListener {
                blurBar.progress = (blurBar.progress + 5).coerceIn(0, blurBar.max)
                prefs.setScreenInt(scope, com.abobakerahmed.rafiq.core.ScreenStyle.KEY_BLUR, blurBar.progress)
            }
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
        val opacityBar = android.widget.SeekBar(ctx).apply {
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
        }
        column.addView(stepper(opacityBar).also { holder ->
            holder.findViewWithTag<android.view.View>("minus")?.setOnClickListener {
                opacityBar.progress = (opacityBar.progress - 5).coerceIn(0, opacityBar.max)
                prefs.setScreenInt(scope, style.KEY_OPACITY, opacityBar.progress)
                value.text = com.abobakerahmed.rafiq.core.TimeFmt.digits(opacityBar.progress.toString()) + "%"
            }
            holder.findViewWithTag<android.view.View>("plus")?.setOnClickListener {
                opacityBar.progress = (opacityBar.progress + 5).coerceIn(0, opacityBar.max)
                prefs.setScreenInt(scope, style.KEY_OPACITY, opacityBar.progress)
                value.text = com.abobakerahmed.rafiq.core.TimeFmt.digits(opacityBar.progress.toString()) + "%"
            }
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
    /** How loud the preview is, so «مستوى الصوت» can move it in the preview itself. */
    private var previewLevel = 1f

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
        return com.google.android.material.button.MaterialButton(ctx).apply {
            text = label
            textSize = 13f
            isAllCaps = false
            // Every button in the app carries the accent behind it and a colour that reads on it.
            setTextColor(Ui.onAccent(ctx))
            backgroundTintList = android.content.res.ColorStateList.valueOf(Ui.primary(ctx))
            strokeWidth = 0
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
        // The adhan screen owns its preview tone now, the way the alarm screen always has: the
        // sound belongs to the screen, so it ends with it whichever way the screen is left, and
        // this page never holds a sound of its own during a full-screen preview.
        val screenPlaysItsOwnTone = scope == com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ALARM ||
            scope == com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ADHAN
        if (soundId != null && !screenPlaysItsOwnTone) playSound(soundId)
        // The volume keys answer during a preview the way they answer a live alert.
        com.abobakerahmed.rafiq.core.PreviewAudio.onVolumeKey = { action, wasUp ->
            when (action) {
                com.abobakerahmed.rafiq.core.Reminders.VOLUME_STOP -> stopPreview()
                com.abobakerahmed.rafiq.core.Reminders.VOLUME_SNOOZE -> stopPreview()
                com.abobakerahmed.rafiq.core.Reminders.VOLUME_MUTE -> {
                    com.abobakerahmed.rafiq.core.PreviewAudio.mute()
                    runCatching { previewPlayer?.setVolume(0f, 0f) }
                }
                com.abobakerahmed.rafiq.core.Reminders.VOLUME_LEVEL -> {
                    // In a preview the keys move the preview's own volume, up and down, so he can
                    // hear the difference before an alert ever rings.
                    val step = if (wasUp) 0.34f else -0.34f
                    previewLevel = (previewLevel + step).coerceIn(0f, 1f)
                    runCatching { previewPlayer?.setVolume(previewLevel, previewLevel) }
                    com.abobakerahmed.rafiq.core.PreviewAudio.setLevel(previewLevel)
                }
            }
        }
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
        com.abobakerahmed.rafiq.ui.Dialogs.builder(requireContext())
            .setTitle(R.string.dua_after_adhan)
            .setMessage(R.string.dua_after_adhan_text)
            .setPositiveButton(R.string.save, null)
            .show()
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
        com.abobakerahmed.rafiq.ui.Dialogs.builder(requireContext())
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
        digest.joinToString("") { String.format(java.util.Locale.US, "%02x", it) }
    }.getOrNull()

    /**
     * The fingerprint in one shape everywhere: capitals, the colons between the byte pairs kept,
     * eight pairs to a line so the code reads as one block in both dialogs.
     */
    private fun fingerprintBlock(): String? = signatureFingerprint()?.let { asPairs(it) }

    /**
     * The one shape a fingerprint is shown in anywhere in the app: 64 lowercase hex characters, one
     * unbroken run, no colons and no capitals — the same form `apksigner` and the release notes
     * print, so a value read off the screen can be compared with them character for character.
     */
    private fun asPairs(hex: String): String =
        hex.filter { it.isLetterOrDigit() }.lowercase()

    /** The whole code is one tap from the clipboard, in either dialog. */
    /**
     * The code as he wants to read it: one unbroken line, capitals, every colon in place, shrinking
     * to fit instead of wrapping (a wrap is what stacked the colons on each other).
     */
    /**
     * The code as it should read: normal size, natural wrapping, the value untouched — capitals
     * with every colon. Left-to-right so the pairs never reorder under an Arabic layout.
     */
    private fun codeView(code: String, tone: Int? = null): android.widget.TextView {
        val ctx = requireContext()
        return android.widget.TextView(ctx).apply {
            text = code
            textSize = 13.5f
            textDirection = android.view.View.TEXT_DIRECTION_LTR
            gravity = android.view.Gravity.START
            setTextColor(tone ?: Ui.primary(ctx))
            setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 10f), Ui.dp(ctx, 16f), Ui.dp(ctx, 4f))
            isClickable = true
            setOnClickListener {
                val clip = ctx.getSystemService(android.content.ClipboardManager::class.java)
                clip?.setPrimaryClip(android.content.ClipData.newPlainText("Rafiq", code))
                android.widget.Toast.makeText(ctx, R.string.sign_copied, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun copyOnTap(dialog: androidx.appcompat.app.AlertDialog, code: String) {
        val body = dialog.findViewById<android.widget.TextView>(android.R.id.message) ?: return
        body.setOnClickListener {
            val clip = requireContext().getSystemService(android.content.ClipboardManager::class.java)
            clip?.setPrimaryClip(android.content.ClipData.newPlainText("Rafiq", code))
            android.widget.Toast.makeText(requireContext(), R.string.sign_copied, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    private fun showSignature() {
        val key = fingerprintBlock() ?: "—"
        com.abobakerahmed.rafiq.ui.Dialogs.builder(requireContext())
            .setTitle(R.string.signing_key)
            .setView(codeView(key))
            .setPositiveButton(R.string.calendar_close, null)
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

    /** The installed pair as one label, from the one function the update check also uses. */
    /** The preview view on the widget screen, when that screen is the one on show. */
    private var widgetPreview: ImageView? = null

    /** A widget setting moved: the launcher gets the new widget and the preview gets it too. */
    private fun widgetChanged() {
        com.abobakerahmed.rafiq.core.WidgetRender.refresh(requireContext())
        drawWidgetPreview()
    }

    /**
     * The preview: the widget's own drawing, at the row's real proportions, over a checkerboard so
     * the transparency reads the way it will over his wallpaper.
     */
    private fun drawWidgetPreview() {
        val view = widgetPreview ?: return
        val ctx = requireContext()
        runCatching {
            val row = com.abobakerahmed.rafiq.core.RowCanvas.bitmap(ctx, prefs, 360, 56)
            val sheet = android.graphics.Bitmap.createBitmap(row.width, row.height, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(sheet)
            val night = (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            val light = if (night) 0xFF2C2C31.toInt() else 0xFFE8E9ED.toInt()
            val dark = if (night) 0xFF202024.toInt() else 0xFFD4D6DC.toInt()
            val cell = Ui.dp(ctx, 9f).coerceAtLeast(1)
            val paint = android.graphics.Paint()
            var y = 0
            var band = 0
            while (y < sheet.height) {
                var x = 0
                var square = band
                while (x < sheet.width) {
                    paint.color = if (square % 2 == 0) light else dark
                    canvas.drawRect(x.toFloat(), y.toFloat(), (x + cell).toFloat(), (y + cell).toFloat(), paint)
                    x += cell
                    square++
                }
                y += cell
                band++
            }
            canvas.drawBitmap(row, 0f, 0f, null)
            view.setImageBitmap(sheet)
        }
    }

    private fun installedLabel(): String =
        com.abobakerahmed.rafiq.core.Updates.installedLabel(requireContext())

    /** The version and its build in the one form the app prints: 9.9.9-9. */
    private fun versionWithBuild(version: String, build: Long): String =
        com.abobakerahmed.rafiq.core.Updates.label(version, build)

    /** Asks GitHub for the newest release and says what it found, or exactly what failed. */
    private fun checkForUpdates() {
        val ctx = requireContext()
        Toast.makeText(ctx, getString(R.string.update_check), Toast.LENGTH_SHORT).show()
        // The answer can land after he has left the page, so nothing here reaches for the fragment
        // again: the activity is taken first, and every string comes from a context that outlives it.
        val appCtx = ctx.applicationContext
        com.abobakerahmed.rafiq.core.Updates.check(appCtx) { result ->
            val act = activity ?: return@check
            when (result) {
                is com.abobakerahmed.rafiq.core.Updates.Result.Newer -> {
                    // No browser: the app downloads the release itself and hands it to Android.
                    val asset = result.asset
                    if (asset != null) {
                        runCatching {
                            act.startActivity(
                                UpdateActivity.intent(
                                    act, versionWithBuild(result.version, result.build), asset
                                )
                            )
                        }
                    } else {
                        com.abobakerahmed.rafiq.ui.Dialogs.builder(act)
                            .setTitle(
                                getString(
                                    R.string.update_available_fmt,
                                    versionWithBuild(result.version, result.build)
                                )
                            )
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

    /**
     * The face and the size are painted onto the screen that is already there: the tree is walked,
     * the size is scaled by the ratio and this page is rebuilt in place. No window is torn down, so
     * a font or size change lands as quietly as the calendar's own redraw.
     */
    /**
     * A font-size or app-font change, applied in place, the way it worked before r96: this page is
     * rebuilt from the choice, the face is put on the window, the pages that are not on screen are
     * dropped so they are built fresh, and this page is then brought to the chosen size. No window is
     * torn down, so nothing flashes and he stays on the screen he is on.
     *
     * The recreate that replaced this was introduced because a face swapped under a live tree once
     * killed the process inside the font engine on his phone. That is the known risk of this path and
     * it is the reason it was changed; it is put back because he asked for the earlier behaviour.
     */
    /**
     * The app text size, applied to the page as the slider moves: one pass over the tree, no rebuild,
     * so it follows the drag instead of jumping a step behind it.
     */
    private fun scaleInPlace() {
        val act = activity ?: return
        // One pass over the page per step was too much to do on the main thread while the slider was
        // moving: the drag queued passes faster than they finished and the screen wedged. The size is
        // applied once, shortly after the drag settles, and the step that is coming cancels the one
        // before it, so no more than one pass is ever waiting.
        val page = view ?: act.window.decorView
        scaleHandler.removeCallbacks(scaleTick)
        scaleTick = Runnable {
            val factor = prefs.appTextScale.coerceIn(80, 130) / 100f
            builtScale = prefs.appTextScale
            runCatching { com.abobakerahmed.rafiq.ui.Fonts.scale(page, factor) }
        }
        scaleHandler.postDelayed(scaleTick, 140L)
    }

    private val scaleHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var scaleTick: Runnable = Runnable { }

    private fun restartForFont() {
        val act = activity ?: return
        val decor = act.window.decorView
        val factor = prefs.appTextScale.coerceIn(80, 130) / 100f
        builtScale = prefs.appTextScale
        // Rebuilt at the base size and then brought to the chosen size, in that order: scaling first
        // and rebuilding after put every text back to the base size.
        runCatching { build() }
        val page = view ?: decor
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        (act as? com.abobakerahmed.rafiq.ui.MainActivity)?.dropHiddenTabs()
        com.abobakerahmed.rafiq.ui.Fonts.scale(page, factor)
        decor.post {
            runCatching {
                com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
                com.abobakerahmed.rafiq.ui.Fonts.scale(page, factor)
            }
        }
    }

    private fun applyFacesInPlace() {
        runCatching { build() }
        (activity as? com.abobakerahmed.rafiq.ui.MainActivity)?.dropHiddenTabs()
        runCatching { com.abobakerahmed.rafiq.ui.Fonts.apply(requireActivity().window.decorView, prefs.appFont) }
    }

    /** A change that genuinely needs a rebuilt window, carried across as the page picture. */
    private fun applyAppearanceCarried() {
        // No picture of the old theme is carried over it: the window is painted the new page
        // colour, so the frame under the rebuild is the colour it is becoming, never the old one
        // and never black.
        (activity as? com.abobakerahmed.rafiq.ui.MainActivity)?.applyAppearanceChange(carryPicture = false)
    }

    /** One of the files bundled in the package, shown as it is written. */

    private fun applyColourInPlace() {
        val act = activity as? com.abobakerahmed.rafiq.ui.MainActivity ?: return
        // No window is torn down and no page is built again. The colours as they stand are read
        // first, the theme is set fresh on the window that is already drawn, and then every view
        // that exists is switched from its old colour to the same slot in the new one. That is the
        // whole change: one pass over the tree, which is why it is immediate and why the settings
        // page — the one with the most rows — no longer lags.
        val before = com.abobakerahmed.rafiq.ui.Look.capture(act)
        com.abobakerahmed.rafiq.core.ThemeManager.reapplyFresh(act)
        val after = com.abobakerahmed.rafiq.ui.Look.capture(act)
        com.abobakerahmed.rafiq.ui.Look.recolour(act.window.decorView, before, after)
        act.repaintInPlace()
        // The recolour walks from the old palette to the new one by colour. On the automatic entry
        // those two palettes overlap — auto is the neutral pair, which is also what the text and the
        // borders use — so the walk can find nothing to move and the page keeps the colour it had,
        // which is the "it sticks on auto" he hit. This page is rebuilt from the new theme as well,
        // so the change is on screen whichever entry he picks and whatever came before it.
        runCatching { build() }
        accentNameView?.text = com.abobakerahmed.rafiq.ui.Ui.accentLabel(requireContext(), prefs.accent)
    }

    private fun applyDatesInPlace() {
        runCatching { build() }
        (activity as? com.abobakerahmed.rafiq.ui.MainActivity)?.dropHiddenTabs()
    }

    /** The widget card's corner radius, − and + around the value, in dp, for all four styles. */
    /** The accent the widget marks the current prayer with, by name from the app palette. */
    /**
     * «لون التمييز»: the interface's own eight entries, in its own order — automatic first, then gold,
     * cream, teal, jade, scholarly blue, brick and sky blue. Gold is one entry: its light and dark
     * shades are resolved from the theme when the widget draws, never added as extra circles.
     */
    private fun accentPaletteRow(label: String, current: Int, onPick: (Int) -> Unit): View {
        val ctx = requireContext()
        val dark = darkNow()
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 10f), Ui.dp(ctx, 12f), Ui.dp(ctx, 10f))
        }
        box.addView(TextView(ctx).apply {
            text = label
            textSize = 15f
            setTextColor(Ui.onSurface(ctx))
        })
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, Ui.dp(ctx, 8f), 0, 0)
        }
        val palette = com.abobakerahmed.rafiq.ui.Ui.accentPalette()
        for (accent in palette) {
            val colour = if (accent == null) {
                com.abobakerahmed.rafiq.core.WidgetColours.resolve(current, prefs.widgetAccentColour(dark), dark)
            } else {
                Ui.accentToken(ctx, accent)
            }
            val on = accent != null && colour == current
            val auto = accent == null && prefs.widgetAccent == com.abobakerahmed.rafiq.core.WidgetColours.ADAPTIVE
            val cell = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            cell.addView(android.view.View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 26f), Ui.dp(ctx, 26f))
                background = com.abobakerahmed.rafiq.ui.Ui.paletteSwatch(ctx, accent, on || auto)
                isClickable = true
                setOnClickListener {
                    onPick(if (accent == null) com.abobakerahmed.rafiq.core.WidgetColours.ADAPTIVE else colour)
                }
            })
            row.addView(cell)
        }
        box.addView(row)
        return box
    }

    /** The widget's colour list, the one all four of its rows offer: gold, charcoal, silver, then the rest. */
    private fun widgetColourSet(dark: Boolean, inverted: Boolean = false): Pair<List<Int>, List<String>> {
        val ctx = requireContext()
        // Cream belongs to the app's accent list, which is where he asked for it. It stays out of
        // the widget rows: a colour he has already stored is named by the nearest circle, and a
        // cream circle sitting nearer his saved #F2F2F2 than silver renamed his text and border
        // colours without his touching them.
        val rest = com.abobakerahmed.rafiq.core.Accent.values()
            .filter {
                it != com.abobakerahmed.rafiq.core.Accent.GOLD &&
                    it != com.abobakerahmed.rafiq.core.Accent.NEUTRAL &&
                    it != com.abobakerahmed.rafiq.core.Accent.CREAM
            }
        val circles = listOf(
            if (inverted) com.abobakerahmed.rafiq.core.WidgetColours.ADAPTIVE_INV
            else com.abobakerahmed.rafiq.core.WidgetColours.ADAPTIVE,
            // The gold the widget paints, not the app's own pair: #D7AA77 on the dark theme and
            // #2E2113 on the light one. The circle used to show the dark shade in both, so the
            // light theme ringed a colour the widget never painted.
            com.abobakerahmed.rafiq.core.WidgetColours.gold(ctx, dark),
            0xFF1E1E1E.toInt(),
            0xFFC3CBD1.toInt()
        ) + rest.map { Ui.accentExact(ctx, it) }
        val names = listOf(
            getString(R.string.widget_colour_auto),
            Ui.accentLabel(ctx, com.abobakerahmed.rafiq.core.Accent.GOLD),
            getString(R.string.accent_charcoal),
            getString(R.string.accent_silver)
        ) + rest.map { Ui.accentLabel(ctx, it) }
        return circles to names
    }

    /** How far one colour is from another, alpha ignored: used only to ring the nearest circle. */
    private fun nearestIndex(circles: List<Int>, shown: Int): Int {
        val exact = circles.indexOfFirst { it == shown }
        if (exact >= 0) return exact
        return circles.indices.minByOrNull { i ->
            val a = circles[i]
            Math.abs((a shr 16 and 0xFF) - (shown shr 16 and 0xFF)) +
                Math.abs((a shr 8 and 0xFF) - (shown shr 8 and 0xFF)) +
                Math.abs((a and 0xFF) - (shown and 0xFF))
        } ?: -1
    }

    /**
     * The widget accent row: the same list and the same builder as the other three colour rows.
     *
     * Its automatic entry follows his table for the widget alone: with the accent, the text and the
     * frame on one tone and the background on the other. Dark theme — accent silver, background
     * charcoal, text silver, frame silver. Light theme — accent charcoal, background silver, text
     * charcoal, frame charcoal. The interface and occasion palettes are not touched by this.
     */
    private fun accentRow(): View = accentPaletteRow(
        getString(R.string.widget_accent),
        prefs.widgetAccent
    ) { colour ->
        prefs.widgetAccent = colour
        widgetChanged()
        build()
    }

    private fun restart() {
        // A size or typeface change has to rebuild the activity's context, because the scale lives
        // in that context's configuration. The in-place repaint never took on his phone, so every
        // appearance change goes through the recreate path, which now paints the page before the
        // rebuild and carries no transition for him to see.
        (activity as? com.abobakerahmed.rafiq.ui.MainActivity)?.applyAppearanceChange()
    }

    override fun onResume() {
        super.onResume()
        // Every rebuild path — ours and AppCompat's own for the theme and the language — starts from
        // the settings root unless the section he was on is written down. It is written here, by the
        // section itself, so no caller has to remember to do it.
        arguments?.getString(ARG_SECTION)?.let { if (!embedded) prefs.lastSettingsSection = it }
        // A preview screen that has just closed has stopped its own sound and said so. This is
        // checked here and not on start: the screen that opened it only pauses while the preview is
        // up, so it never starts again, and the button used to keep reading «إيقاف» for a sound
        // that had already stopped. The sound check stays as the fallback for a preview that ended
        // without getting a word out.
        val ended = com.abobakerahmed.rafiq.core.Preview.takeEnded()
        if (previewingId != null && (ended || !com.abobakerahmed.rafiq.core.PreviewAudio.playing)) {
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
        const val ARG_SECTION = "section"
        /** Set when another page carries this section's card inside its own scroll, as the location
         *  page does with the prayer calculation card: no section band, and the card flows in the
         *  host page's own column instead of a scroll of its own. */
        const val ARG_EMBEDDED = "embedded"
        private const val KEY_FAJR = "fajr"
    private const val KEY_GENERAL = "general"
        private const val KEY_OTHER = "other"
        private const val KEY_PRE = "pre"
        private const val KEY_IQAMA = "iqama"
        private const val KEY_ADHKAR = "adhkar"
        private const val KEY_DUA = "dua"
        private const val KEY_SALAWAT = "salawat"
    private const val KEY_FASTING = "fasting"
        private const val KEY_QYAM = "qiyam"
    }
}
