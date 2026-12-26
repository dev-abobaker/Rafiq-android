package com.abobakerahmed.rafiq.ui.home

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.core.Dates
import com.abobakerahmed.rafiq.core.LocationHelper
import com.abobakerahmed.rafiq.core.Places
import com.abobakerahmed.rafiq.core.Prayer
import com.abobakerahmed.rafiq.core.PrayerScheduler
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.Qibla
import com.abobakerahmed.rafiq.core.Schedule
import com.abobakerahmed.rafiq.core.TimeFmt
import com.abobakerahmed.rafiq.ui.MainActivity
import com.abobakerahmed.rafiq.ui.Ui
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Calendar

/**
 * The home screen on one screen: the next prayer card carrying the place, the compass header
 * and the direction line, then the prayer card headed by the date. Seven rows, no scrolling.
 */
class HomeFragment : Fragment(), SensorEventListener, com.abobakerahmed.rafiq.ui.PageRebuild {
    /** Builds this page again where it stands, from the resources as they are now. */
    override fun rebuildPage() {
        runCatching { onViewCreated(requireView(), null) }
    }


    /** One row of the times card; the last third of the night is not a Prayer. */
    private data class Row(val key: String, val prayer: Prayer?, val labelRes: Int, val hasAlert: Boolean)

    private val rowsSpec = listOf(
        Row("fajr", Prayer.FAJR, R.string.prayer_fajr, true),
        Row("sunrise", Prayer.SUNRISE, R.string.prayer_sunrise, true),
        // Duha sits right after sunrise and the Islamic midnight right before the last third, in
        // the order the day actually runs. The stored show/hide mask is remapped by key in Prefs.
        Row("duha", null, R.string.duha, true),
        Row("dhuhr", Prayer.DHUHR, R.string.prayer_dhuhr, true),
        Row("asr", Prayer.ASR, R.string.prayer_asr, true),
        Row("maghrib", Prayer.MAGHRIB, R.string.prayer_maghrib, true),
        Row("isha", Prayer.ISHA, R.string.prayer_isha, true),
        Row("midnight", null, R.string.midnight, true),
        Row("lastthird", null, R.string.last_third, true)
    )

    /** Duha starts a quarter of an hour after sunrise, the app's own default. */
    private val duhaOffsetMinutes = 15

    private lateinit var prefs: Prefs
    private lateinit var locationChip: TextView
    private lateinit var nextName: TextView
    private lateinit var nextTime: TextView
    private lateinit var nextChip: TextView
    private lateinit var zoneLine: TextView
    private lateinit var messageLine: TextView
    private lateinit var qiblaBearingView: TextView
    private lateinit var qiblaHeadingView: TextView
    private lateinit var compass: CompassView
    private lateinit var directionLine: TextView
    private lateinit var gregDate: TextView
    private lateinit var hijriDate: TextView
    private lateinit var rows: LinearLayout

    private var sensorManager: SensorManager? = null
    private var rotationSensor: Sensor? = null
    /** When the phone has no rotation sensor, the accelerometer and magnetometer pair stands in. */
    private var accelSensor: Sensor? = null
    private var magnetSensor: Sensor? = null
    private val accelValues = FloatArray(3)
    private val magnetValues = FloatArray(3)
    private var haveAccel = false
    private var haveMagnet = false
    /** Whether this phone has any sensor that can turn the dial at all. */
    private var hasCompassSensor = false
    /** Whether one of those sensors has actually delivered a reading since the screen opened. */
    private var compassAlive = false
    private var declination: Double = 0.0
    private var bearing: Double = 0.0
    private val rowViews = mutableMapOf<String, Pair<TextView, TextView>>()
    private val rowContainers = mutableMapOf<String, View>()
    private val rowAlerts = mutableMapOf<Prayer, ImageView>()
    private val elapsedWindowMs = 10 * 60 * 1000L

    private val ticker = object : Runnable {
        override fun run() {
            updateNext()
            view?.postDelayed(this, 1000L)
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_home, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        prefs = Prefs(requireContext())
        locationChip = view.findViewById(R.id.location_chip)
        nextName = view.findViewById(R.id.next_name)
        nextTime = view.findViewById(R.id.next_time)
        nextChip = view.findViewById(R.id.next_chip)
        zoneLine = view.findViewById(R.id.zone_line)
        messageLine = view.findViewById(R.id.message_line)
        qiblaBearingView = view.findViewById(R.id.qibla_bearing)
        qiblaBearingView.textDirection = View.TEXT_DIRECTION_LTR
        qiblaHeadingView = view.findViewById(R.id.qibla_heading)
        qiblaHeadingView.textDirection = View.TEXT_DIRECTION_LTR
        compass = view.findViewById(R.id.compass)
        directionLine = view.findViewById(R.id.direction_line)
        gregDate = view.findViewById(R.id.greg_date)
        hijriDate = view.findViewById(R.id.hijri_date)
        rows = view.findViewById(R.id.prayer_rows)

        view.findViewById<View>(R.id.location_button).setOnClickListener { refreshLocation() }
        locationChip.setOnClickListener {
            runCatching {
                startActivity(com.abobakerahmed.rafiq.ui.location.LocationActivity.intent(requireContext()))
            }
        }
        // The calendar mark opens the date settings themselves — the same three the settings page
        // has, through the same code — and the three dots open the list of rows to show or hide.
        view.findViewById<View>(R.id.calendar_button).setOnClickListener { showDateSettings() }
        view.findViewById<View>(R.id.date_menu).setOnClickListener { pickShownPrayers() }

        buildRows()
        // Every row he has ticked must be fully visible: once the layout is known, the rows share
        // the height the card can actually give them, down to a floor that still reads cleanly.
        // The first layout of a page is not the final one, so the fit is re-run once the page has
        // its real height, and only shrinks the rows when they would otherwise run past the bottom.
        view.viewTreeObserver.addOnGlobalLayoutListener(object : android.view.ViewTreeObserver.OnGlobalLayoutListener {
            override fun onGlobalLayout() {
                fitRows()
            }
        })
        view.post { fitRows() }
        sensorManager = requireContext().getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        // Any of the three rotation sensors will do; a phone that reports none of them falls back
        // to the accelerometer and magnetometer pair rather than showing a dead dial.
        rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
        if (rotationSensor == null) {
            accelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            magnetSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        }
        hasCompassSensor = rotationSensor != null || (accelSensor != null && magnetSensor != null)
        refreshAll()
    }

    /**
     * Shrinks the rows to fit the space the card has, when the number of rows would otherwise run
     * past the bottom of the screen. With few rows nothing changes: the card keeps wrapping its
     * content, so five rows still end under the fifth.
     */
    private fun fitRows() {
        val ctx = context ?: return
        val card = view?.findViewById<android.view.View>(R.id.times_card) ?: return
        val page = card.parent as? android.view.View ?: return
        if (rows.childCount == 0) return
        val full = com.abobakerahmed.rafiq.ui.Ui.dp(ctx, 44f)
        val minRow = com.abobakerahmed.rafiq.ui.Ui.dp(ctx, 34f)
        val inset = com.abobakerahmed.rafiq.ui.Ui.dp(ctx, 8f)
        // Measured against the window, not the page view: the page's own height is not settled on
        // the first passes, and the window is what the rows actually have to fit inside.
        val loc = IntArray(2)
        card.getLocationInWindow(loc)
        val windowBottom = resources.displayMetrics.heightPixels -
            (page.height - (loc[1] + card.height)).coerceAtLeast(0)
        val chrome = (card.height - rows.height).coerceAtLeast(0)
        val room = windowBottom - loc[1] - chrome - inset
        if (room <= 0) return
        val target = if (room / rows.childCount >= full) full
        else (room / rows.childCount).coerceIn(minRow, full)
        for (i in 0 until rows.childCount) {
            val row = rows.getChildAt(i)
            if (row.layoutParams.height != target) {
                row.layoutParams = row.layoutParams.apply { height = target }
            }
        }
    }

    private fun buildRows() {
        rows.removeAllViews()
        rowViews.clear()
        rowContainers.clear()
        rowAlerts.clear()
        for ((index, spec) in rowsSpec.withIndex()) {
            if (prefs.shownMask and (1 shl index) == 0) continue
            val row = layoutInflater.inflate(R.layout.item_prayer_row, rows, false)
            val name = row.findViewById<TextView>(R.id.row_name)
            val time = row.findViewById<TextView>(R.id.row_time)
            val alert = row.findViewById<ImageView>(R.id.row_alert)
            val friday = com.abobakerahmed.rafiq.core.Prayer.displayLabel(
                requireContext(), spec.prayer ?: com.abobakerahmed.rafiq.core.Prayer.DHUHR
            )
            name.setText(
                if (spec.prayer == com.abobakerahmed.rafiq.core.Prayer.DHUHR)
                    com.abobakerahmed.rafiq.core.Prayer.displayLabel(requireContext(), spec.prayer)
                else getString(spec.labelRes)
            )
            // A long name shrinks first and ellipsizes after that, so it never reaches the time.
            androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                name, 10, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP
            )
            if (spec.key in setOf("sunrise", "lastthird", "duha", "midnight")) {
                val target = when (spec.key) {
                    "sunrise" -> Prayer.SUNRISE.name
                    "duha" -> com.abobakerahmed.rafiq.core.Reminders.DUHA
                    "midnight" -> com.abobakerahmed.rafiq.core.Reminders.MIDNIGHT
                    else -> com.abobakerahmed.rafiq.core.Reminders.LAST_THIRD
                }
                alert.visibility = View.VISIBLE
                paintTargetAlert(target, alert)
                alert.setOnClickListener { toggleTargetAlert(target); paintTargetAlert(target, alert) }
                alert.setOnLongClickListener { (activity as? MainActivity)?.selectTab(1); true }
            } else if (spec.hasAlert && spec.prayer != null) {
                val prayer = spec.prayer
                alert.visibility = View.VISIBLE
                alert.setOnClickListener {
                    val enabled = !prefs.prayerEnabled(prayer)
                    val apply = {
                        prefs.setPrayerEnabled(prayer, enabled)
                        PrayerScheduler.arm(requireContext())
                        paintAlert(prayer, alert)
                    }
                    // With the guard on, switching a prayer's alert off asks first; switching one
                    // on never asks.
                    if (!enabled && prefs.confirmAlertOff) {
                        com.abobakerahmed.rafiq.ui.Dialogs.builder(requireContext())
                            .setTitle(R.string.confirm_alert_off_title)
                            .setMessage(getString(R.string.confirm_alert_off_body, name.text))
                            .setNegativeButton(R.string.cancel, null)
                            .setPositiveButton(R.string.confirm_alert_off_ok) { _, _ -> apply() }
                            .show()
                    } else {
                        apply()
                    }
                }
                paintAlert(prayer, alert)
                rowAlerts[prayer] = alert
            } else {
                alert.visibility = View.INVISIBLE
            }
            rowViews[spec.key] = name to time
            rowContainers[spec.key] = row
            rows.addView(row)
        }
    }

    private fun targetReminder(target: String) = com.abobakerahmed.rafiq.core.Reminders.all(prefs)
        .firstOrNull { it.prayer == target && it.isPrayerRelative && !it.suhoor }

    private fun paintTargetAlert(target: String, icon: ImageView) {
        val on = targetReminder(target)?.enabled == true
        icon.setImageResource(if (on) R.drawable.ic_bell else R.drawable.ic_bell_off)
        icon.imageTintList = android.content.res.ColorStateList.valueOf(
            if (on) Ui.primary(requireContext()) else Ui.onSurfaceVariant(requireContext())
        )
    }

    /** Tap switches an at-the-time alert on or off; a long press opens the agenda editor. */
    private fun toggleTargetAlert(target: String) {
        val ctx = requireContext()
        val existing = targetReminder(target)
        if (existing != null) {
            com.abobakerahmed.rafiq.core.Reminders.upsert(prefs, existing.copy(enabled = !existing.enabled))
        } else {
            val base = com.abobakerahmed.rafiq.core.Reminder(
                id = com.abobakerahmed.rafiq.core.Reminders.newId(), hour = 0, minute = 0, label = "",
                days = 0x7F, kind = com.abobakerahmed.rafiq.core.Reminders.KIND_AFTER, prayer = target, offset = 0
            )
            val label = com.abobakerahmed.rafiq.core.Reminders.patternSummary(ctx, base)
            com.abobakerahmed.rafiq.core.Reminders.upsert(prefs, base.copy(label = label))
        }
        com.abobakerahmed.rafiq.core.ReminderScheduler.arm(ctx)
    }

    private fun paintAlert(prayer: Prayer, icon: ImageView) {
        val on = prefs.prayerEnabled(prayer)
        icon.setImageResource(if (on) R.drawable.ic_bell else R.drawable.ic_bell_off)
        icon.imageTintList = android.content.res.ColorStateList.valueOf(
            if (on) Ui.primary(requireContext()) else Ui.onSurfaceVariant(requireContext())
        )
    }

    private fun pickHijriOffset() =
        com.abobakerahmed.rafiq.ui.settings.DateSettings.hijriOffset(requireContext(), prefs) { refreshAll() }

    /** The three date settings, in a window, backed by the one shared implementation. */
    private fun showDateSettings() {
        val ctx = requireContext()
        val items = arrayOf(
            getString(R.string.date_format_greg),
            getString(R.string.date_format_hijri),
            getString(R.string.settings_hijri_offset)
        )
        com.abobakerahmed.rafiq.ui.Dialogs.builder(ctx)
            .setTitle(R.string.calendar_display)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> com.abobakerahmed.rafiq.ui.settings.DateSettings.gregPattern(ctx, prefs) {
                        refreshAll()
                    }
                    1 -> com.abobakerahmed.rafiq.ui.settings.DateSettings.hijriFormat(ctx, prefs) {
                        refreshAll()
                    }
                    else -> com.abobakerahmed.rafiq.ui.settings.DateSettings.hijriOffset(ctx, prefs) {
                        refreshAll()
                    }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun pickShownPrayers() {
        val labels = rowsSpec.map { getString(it.labelRes) }.toTypedArray()
        val checked = BooleanArray(rowsSpec.size) { prefs.shownMask and (1 shl it) != 0 }
        com.abobakerahmed.rafiq.ui.Dialogs.builder(requireContext())
            .setTitle(R.string.shown_prayers_title)
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                checked[which] = isChecked
            }
            .setPositiveButton(android.R.string.ok) { _, _ ->
                var mask = 0
                for (i in checked.indices) if (checked[i]) mask = mask or (1 shl i)
                prefs.shownMask = mask
                buildRows()
                refreshAll()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun pickAlerts() {
        val prayers = listOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA)
        val labels = prayers.map { getString(it.label) }.toTypedArray()
        val checked = BooleanArray(prayers.size) { prefs.prayerEnabled(prayers[it]) }
        com.abobakerahmed.rafiq.ui.Dialogs.builder(requireContext())
            .setTitle(R.string.menu_alerts)
            .setMultiChoiceItems(labels, checked) { _, which, isChecked -> checked[which] = isChecked }
            .setPositiveButton(android.R.string.ok) { _, _ ->
                for (i in prayers.indices) prefs.setPrayerEnabled(prayers[i], checked[i])
                PrayerScheduler.arm(requireContext())
                for ((prayer, icon) in rowAlerts) paintAlert(prayer, icon)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** The card's location control: the same one path the location page uses, never its own. */
    fun refreshLocation() {
        val host = activity ?: return
        com.abobakerahmed.rafiq.core.LocationRefresh.run(host) { good ->
            if (good) view?.post { refreshAll() } else view?.post { refreshAll() }
        }
    }

    override fun onResume() {
        super.onResume()
        rotationSensor?.let { sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        if (rotationSensor == null) {
            accelSensor?.let { sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
            magnetSensor?.let { sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        }
        refreshAll()
        view?.post(ticker)
    }

    override fun onPause() {
        view?.removeCallbacks(ticker)
        sensorManager?.unregisterListener(this)
        super.onPause()
    }

    fun refreshAll() {
        if (!isAdded) return
        val place = Schedule.place(requireContext(), prefs)
        locationChip.text = place.label.ifBlank { prefs.placeLabel(Dates.isArabic()) ?: getString(R.string.location_unknown) }

        val now = Calendar.getInstance()
        gregDate.text = Dates.gregorian(now)
        hijriDate.text = Dates.hijri(now, prefs.hijriOffset)

        val times = Schedule.timesForDay(requireContext(), prefs, now)
        for ((key, views) in rowViews) {
            val minutes = minutesFor(key, times)
            views.second.text = if (minutes >= 0) TimeFmt.clock(minutes) else "—"
        }
        zoneLine.text = Places.zoneLabel(requireContext(), place)
        messageLine.setText(messageForDay(times))
        updateQibla()
        updateNext()
    }

    /**
     * The minutes the alerts actually fire at. The rows and the reminder engine read the same
     * instants, so the time he reads on a row is exactly when its alert goes off: no row is
     * rounded away from the instant the scheduler holds.
     */
    private fun alertInstants(): Map<Prayer, Long>? = runCatching {
        com.abobakerahmed.rafiq.core.Schedule.adhanInstants(
            requireContext(), prefs, Calendar.getInstance()
        )
    }.getOrNull()

    private fun minutesFor(key: String, times: Map<Prayer, Int>?): Int {
        if (times == null) return -1
        val instants = alertInstants()
        if (instants != null) {
            // The same conversion the alert's own display uses, so the two can never disagree.
            fun minutesOf(at: Long): Int =
                com.abobakerahmed.rafiq.core.TimeFmt.minutesInZone(prefs, at)
            val maghrib = instants[Prayer.MAGHRIB]
            val fajrTomorrow = runCatching {
                com.abobakerahmed.rafiq.core.Schedule.adhanInstants(
                    requireContext(), prefs,
                    Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
                )[Prayer.FAJR]
            }.getOrNull()
            if (maghrib != null && fajrTomorrow != null) {
                val night = fajrTomorrow - maghrib
                when (key) {
                    "lastthird" -> return minutesOf(maghrib + night * 2 / 3)
                    "midnight" -> return minutesOf(maghrib + night / 2)
                }
            }
            if (key == "duha") {
                instants[Prayer.SUNRISE]?.let { return minutesOf(it + duhaOffsetMinutes * 60_000L) }
            }
            val prayer = rowsSpec.firstOrNull { it.key == key }?.prayer
            if (prayer != null) instants[prayer]?.let { return minutesOf(it) }
        }
        if (key == "lastthird") {
            val fajr = times[Prayer.FAJR] ?: return -1
            val maghrib = times[Prayer.MAGHRIB] ?: return -1
            val night = (24 * 60 - maghrib) + fajr
            return (maghrib + night * 2 / 3) % (24 * 60)
        }
        // Duha: sunrise plus the app's own offset, worked out from the day's own sunrise.
        if (key == "duha") {
            val sunrise = times[Prayer.SUNRISE] ?: return -1
            return (sunrise + duhaOffsetMinutes) % (24 * 60)
        }
        // The middle of the night: half way from Maghrib to Fajr, the same night the last third
        // is measured across, so the two rows always agree with each other.
        if (key == "midnight") {
            val fajr = times[Prayer.FAJR] ?: return -1
            val maghrib = times[Prayer.MAGHRIB] ?: return -1
            val night = (24 * 60 - maghrib) + fajr
            return (maghrib + night / 2) % (24 * 60)
        }
        val prayer = rowsSpec.firstOrNull { it.key == key }?.prayer ?: return -1
        return times[prayer] ?: -1
    }

    /** A small line that changes with the time of day. */
    private fun messageForDay(times: Map<Prayer, Int>?): Int {
        if (times == null) return R.string.msg_noon
        val minutes = Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }
        val fajr = times[Prayer.FAJR] ?: 0
        val dhuhr = times[Prayer.DHUHR] ?: 720
        val maghrib = times[Prayer.MAGHRIB] ?: 1080
        val isha = times[Prayer.ISHA] ?: 1200
        return when {
            minutes in fajr until dhuhr -> R.string.msg_morning
            minutes in dhuhr until maghrib -> R.string.msg_noon
            minutes in maghrib until isha -> R.string.msg_evening
            else -> R.string.msg_night
        }
    }

    /**
     * The line under the dial says which of the three states the compass is in: no sensor at all,
     * a sensor that has not delivered a reading, or a working dial. The Kaaba caption is only for
     * a compass that is actually turning.
     */
    private fun showCompassState() {
        val line = directionLine
        when {
            !hasCompassSensor -> {
                line.setText(R.string.qibla_no_sensor)
                line.setTextColor(Ui.onSurfaceVariant(requireContext()))
            }
            !compassAlive -> {
                line.setText(R.string.qibla_broken)
                line.setTextColor(Ui.onSurfaceVariant(requireContext()))
            }
            else -> {
                line.setText(R.string.kaaba_caption)
                line.setTextColor(Ui.onSurfaceVariant(requireContext()))
            }
        }
    }

    private fun updateQibla() {
        val place = Schedule.place(requireContext(), prefs)
        if (!place.valid) {
            qiblaBearingView.text = "—"
            return
        }
        bearing = Qibla.bearing(place.latitude, place.longitude)
        compass.qiblaBearing = bearing
        qiblaBearingView.text = degreeIsland(bearing)
        if (!hasCompassSensor) {
            compass.heading = null
            qiblaHeadingView.text = "—"
        }
        showCompassState()
        val geo = android.hardware.GeomagneticField(
            place.latitude.toFloat(), place.longitude.toFloat(), 0f, System.currentTimeMillis()
        )
        declination = geo.declination.toDouble()
    }

    private fun degreeIsland(value: Double): String =
        "\u2066" + TimeFmt.digits(String.format(java.util.Locale.US, "%d°", Math.round(value).toInt())) + "\u2069"

    private fun updateDirectionLine(heading: Double?) {
        if (heading == null) return
        val delta = Math.abs(((bearing - heading + 540.0) % 360.0) - 180.0)
        val facing = delta <= 8.0
        directionLine.setText(if (facing) R.string.direction_correct else R.string.direction_incorrect)
        val green = 0xFF4CAF50.toInt()
        val red = 0xFFE53935.toInt()
        directionLine.setTextColor(if (facing) green else red)
    }

    private fun updateNext() {
        val now = System.currentTimeMillis()
        val previous = Schedule.previousPrayer(requireContext(), prefs, now)
        val next = Schedule.nextPrayer(requireContext(), prefs, now)

        val justPassed = previous?.takeIf { now - it.second <= elapsedWindowMs }
        if (justPassed != null) {
            nextName.setText(com.abobakerahmed.rafiq.core.Prayer.displayLabel(requireContext(), justPassed.first))
            nextTime.text = TimeFmt.clock(Calendar.getInstance().apply { timeInMillis = justPassed.second })
            nextChip.text = getString(R.string.elapsed) + " +" + TimeFmt.countdown(now - justPassed.second)
            highlight(justPassed.first)
            return
        }
        if (next == null) {
            nextName.setText(R.string.location_unknown)
            nextTime.text = "—"
            nextChip.text = "—"
            highlight(null)
            return
        }
        nextName.setText(com.abobakerahmed.rafiq.core.Prayer.displayLabel(requireContext(), next.first))
        nextTime.text = TimeFmt.clock(Calendar.getInstance().apply { timeInMillis = next.second })
        nextChip.text = getString(R.string.remaining) + " " + TimeFmt.countdown(next.second - now)
        highlight(next.first)
    }

    private fun highlight(prayer: Prayer?) {
        for ((key, views) in rowViews) {
            val container = rowContainers[key] ?: continue
            val isCurrent = prayer != null && rowsSpec.firstOrNull { it.key == key }?.prayer == prayer
            if (isCurrent) {
                // A pill inside the row, not the whole row: the highlight is inset top and bottom so
                // it never touches the divider under the header, which is where it read as too tall.
                val pill = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 1000f
                    setStroke(Ui.dp(requireContext(), 1.2f), Ui.primary(requireContext()))
                }
                val inset = Ui.dp(requireContext(), 4f)
                container.background = android.graphics.drawable.InsetDrawable(pill, 0, inset, 0, inset)
                Ui.tint(views.first, Ui.primary(requireContext()))
                Ui.tint(views.second, Ui.primary(requireContext()))
            } else {
                container.background = null
                Ui.tint(views.first, Ui.onSurface(requireContext()))
                Ui.tint(views.second, Ui.onSurface(requireContext()))
            }
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val rotation = FloatArray(9)
        val ok = when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR,
            Sensor.TYPE_GAME_ROTATION_VECTOR,
            Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotation, event.values)
                true
            }
            Sensor.TYPE_ACCELEROMETER -> {
                System.arraycopy(event.values, 0, accelValues, 0, 3)
                haveAccel = true
                haveMagnet && SensorManager.getRotationMatrix(rotation, null, accelValues, magnetValues)
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                System.arraycopy(event.values, 0, magnetValues, 0, 3)
                haveMagnet = true
                haveAccel && SensorManager.getRotationMatrix(rotation, null, accelValues, magnetValues)
            }
            else -> false
        }
        if (!ok) return
        val orientation = FloatArray(3)
        SensorManager.getOrientation(rotation, orientation)
        val azimuth = Math.toDegrees(orientation[0].toDouble())
        val heading = (azimuth + declination + 360.0) % 360.0
        compass.heading = heading
        compassAlive = true
        qiblaHeadingView.text = degreeIsland(heading)
        updateDirectionLine(heading)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        if (accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE) {
            compass.heading = null
            compassAlive = false
            qiblaHeadingView.text = "—"
            showCompassState()
        }
    }
}
