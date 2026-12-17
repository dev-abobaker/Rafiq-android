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
class HomeFragment : Fragment(), SensorEventListener {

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
        view.findViewById<View>(R.id.date_menu).setOnClickListener { showHomeMenu(it) }
        view.findViewById<View>(R.id.calendar_button).setOnClickListener { (activity as? MainActivity)?.openCalendar() }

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
        rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        refreshAll()
        if (!prefs.hasLocation) refreshLocation()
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
            name.setText(spec.labelRes)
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
                        com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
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

    private fun showHomeMenu(anchor: View) {
        val popup = PopupMenu(requireContext(), anchor)
        popup.menu.add(0, 1, 0, getString(R.string.menu_hijri))
        popup.menu.add(0, 2, 1, getString(R.string.menu_greg))
        popup.menu.add(0, 3, 2, getString(R.string.menu_times))
        popup.menu.add(0, 4, 3, getString(R.string.menu_shown))
        popup.menu.add(0, 5, 4, getString(R.string.menu_alerts))
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> pickHijriOffset()
                2 -> pickGregorianFormat()
                3 -> com.abobakerahmed.rafiq.ui.QuickPicks.method(requireContext()) { buildRows() }
                4 -> pickShownPrayers()
                5 -> pickAlerts()
            }
            true
        }
        popup.show()
    }

    private fun pickHijriOffset() {
        val options = listOf("-2", "-1", getString(R.string.calendar_none), "+1", "+2")
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.menu_hijri)
            .setSingleChoiceItems(options.toTypedArray(), prefs.hijriOffset + 2) { dialog, which ->
                prefs.hijriOffset = which - 2
                dialog.dismiss()
                refreshAll()
            }
            .show()
    }

    private fun pickGregorianFormat() {
        val options = arrayOf(getString(R.string.greg_written), getString(R.string.greg_numeric))
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.menu_greg)
            .setSingleChoiceItems(options, prefs.gregFormat) { dialog, which ->
                prefs.gregFormat = which
                dialog.dismiss()
                refreshAll()
            }
            .show()
    }

    private fun pickShownPrayers() {
        val labels = rowsSpec.map { getString(it.labelRes) }.toTypedArray()
        val checked = BooleanArray(rowsSpec.size) { prefs.shownMask and (1 shl it) != 0 }
        MaterialAlertDialogBuilder(requireContext())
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
        MaterialAlertDialogBuilder(requireContext())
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

    fun refreshLocation() {
        if (!LocationHelper.hasPermission(requireContext())) {
            (activity as? MainActivity)?.requestLocationPermission()
            locationChip.text = getString(R.string.location_unknown)
            return
        }
        LocationHelper.requestSingle(requireContext()) { loc ->
            if (loc != null) {
                prefs.latitude = loc.latitude.toFloat()
                prefs.longitude = loc.longitude.toFloat()
                prefs.locationLabel = LocationHelper.label(requireContext(), loc.latitude, loc.longitude, arabic = true)
                prefs.locationLabelEn = LocationHelper.label(requireContext(), loc.latitude, loc.longitude, arabic = false)
                PrayerScheduler.arm(requireContext())
                view?.post { refreshAll() }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        rotationSensor?.let { sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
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

    private fun updateQibla() {
        val place = Schedule.place(requireContext(), prefs)
        if (!place.valid) {
            qiblaBearingView.text = "—"
            return
        }
        bearing = Qibla.bearing(place.latitude, place.longitude)
        compass.qiblaBearing = bearing
        qiblaBearingView.text = degreeIsland(bearing)
        if (rotationSensor == null) {
            compass.heading = null
            qiblaHeadingView.text = "—"
            directionLine.setText(R.string.qibla_no_sensor)
            directionLine.setTextColor(Ui.onSurfaceVariant(requireContext()))
        }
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
            nextName.setText(justPassed.first.label)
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
        nextName.setText(next.first.label)
        nextTime.text = TimeFmt.clock(Calendar.getInstance().apply { timeInMillis = next.second })
        nextChip.text = getString(R.string.remaining) + " " + TimeFmt.countdown(next.second - now)
        highlight(next.first)
    }

    private fun highlight(prayer: Prayer?) {
        for ((key, views) in rowViews) {
            val container = rowContainers[key] ?: continue
            val isCurrent = prayer != null && rowsSpec.firstOrNull { it.key == key }?.prayer == prayer
            if (isCurrent) {
                container.background = android.graphics.drawable.GradientDrawable().apply {
                    // A pill: the ends read as a half circle and the border runs edge to edge.
                    cornerRadius = 1000f
                    setStroke(Ui.dp(requireContext(), 1.2f), Ui.primary(requireContext()))
                }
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
        if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR) return
        val matrix = FloatArray(9)
        SensorManager.getRotationMatrixFromVector(matrix, event.values)
        val orientation = FloatArray(3)
        SensorManager.getOrientation(matrix, orientation)
        val azimuth = Math.toDegrees(orientation[0].toDouble())
        val heading = (azimuth + declination + 360.0) % 360.0
        compass.heading = heading
        qiblaHeadingView.text = degreeIsland(heading)
        updateDirectionLine(heading)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        if (accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE) {
            compass.heading = null
            qiblaHeadingView.text = "—"
            directionLine.setText(R.string.qibla_no_sensor)
            directionLine.setTextColor(Ui.onSurfaceVariant(requireContext()))
        }
    }
}
