package com.abobakerahmed.rafiq.ui.location

import android.content.Context
import android.content.Intent
import androidx.fragment.app.commitNow
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.core.CityRepository
import com.abobakerahmed.rafiq.core.Dates
import com.abobakerahmed.rafiq.core.Places
import com.abobakerahmed.rafiq.core.Prayer
import com.abobakerahmed.rafiq.core.PrayerScheduler
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.SavedPlace
import com.abobakerahmed.rafiq.core.SavedPlaces
import com.abobakerahmed.rafiq.core.TimeFmt
import com.abobakerahmed.rafiq.ui.BaseActivity
import com.abobakerahmed.rafiq.ui.Ui
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Locale

/**
 * The location page: the place the app uses with its coordinates and its six times, and the places
 * the user has saved, each with its own times.
 */
class LocationActivity : BaseActivity() {

    companion object {
        private const val REQUEST_LOCATION = 41

        fun intent(context: Context): Intent =
            Intent(context, LocationActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private lateinit var prefs: Prefs

    /** Set while a permission prompt or the system settings screen is in front of this page. */
    private var awaitingLocation = false
    private lateinit var container: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Ui.color(this@LocationActivity, android.R.attr.colorBackground))
            isFillViewport = true
        }
        container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val h = Ui.dp(this@LocationActivity, 12f)
            setPadding(h, Ui.dp(this@LocationActivity, 12f), h, Ui.dp(this@LocationActivity, 20f))
        }
        scroll.addView(container)
        setContentView(scroll)
        render()
    }


    private fun card(): Pair<MaterialCardView, LinearLayout> {
        val ctx = this
        val card = MaterialCardView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 10f) }
            radius = Ui.dp(ctx, 20f).toFloat()
            strokeWidth = Ui.dp(ctx, 1f)
            strokeColor = Ui.outline(ctx)
            setCardBackgroundColor(Ui.color(ctx, com.google.android.material.R.attr.colorSurfaceContainer))
            cardElevation = 0f
        }
        val inner = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 14f), Ui.dp(ctx, 12f), Ui.dp(ctx, 14f), Ui.dp(ctx, 12f))
        }
        card.addView(inner)
        return card to inner
    }

    private fun title(text: String) = TextView(this).apply {
        this.text = text
        textSize = 13f
        typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(this@LocationActivity)
        setTextColor(Ui.primary(this@LocationActivity))
        setPadding(0, 0, 0, Ui.dp(this@LocationActivity, 6f))
    }

    private fun detail(text: String) = TextView(this).apply {
        this.text = text
        textSize = 12f
        setTextColor(Ui.onSurfaceVariant(this@LocationActivity))
        setPadding(0, Ui.dp(this@LocationActivity, 1f), 0, 0)
    }

    private fun action(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 13.5f
        setTextColor(Ui.onSurface(this@LocationActivity))
        setPadding(0, Ui.dp(this@LocationActivity, 11f), 0, Ui.dp(this@LocationActivity, 11f))
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

    private fun divider() = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this@LocationActivity, 1f)
        )
        setBackgroundColor(Ui.outline(this@LocationActivity))
    }

    /**
     * The line a card carries under its title, and the only one it carries: the rules between the
     * items inside a card were cancelled, so a card's own rows sit apart by their spacing alone.
     */
    private fun titleRule() = divider().apply {
        (layoutParams as LinearLayout.LayoutParams).apply {
            topMargin = Ui.dp(this@LocationActivity, 2f)
            bottomMargin = Ui.dp(this@LocationActivity, 6f)
        }
    }

    /** The six prayers in one row, the name over its time. */
    /**
     * The six times in one row, the name over its time. He wants this strip in 24-hour: that is
     * what fits six of them on one line, and he reads it as the timetable it is. The rest of the
     * app keeps the 12-hour two-digit clock.
     */
    private fun timesRow(times: Map<Prayer, Int>?): LinearLayout {
        val ctx = this
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, Ui.dp(ctx, 4f), 0, 0)
        }
        val pairs = listOf(
            Prayer.FAJR to R.string.prayer_fajr, Prayer.SUNRISE to R.string.prayer_sunrise,
            Prayer.DHUHR to R.string.prayer_dhuhr, Prayer.ASR to R.string.prayer_asr,
            Prayer.MAGHRIB to R.string.prayer_maghrib, Prayer.ISHA to R.string.prayer_isha
        )
        for (pair in pairs) {
            val column = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            column.addView(TextView(ctx).apply {
                text = getString(pair.second)
                textSize = 10.5f
                setTextColor(Ui.onSurfaceVariant(ctx))
            })
            column.addView(TextView(ctx).apply {
                text = clock24(times?.get(pair.first) ?: -1)
                textSize = 12.5f
                maxLines = 1
                setTextColor(Ui.onSurface(ctx))
            })
            row.addView(column)
        }
        return row
    }

    /** The six-times strip follows his 12/24 choice, and in 12-hour form carries no ص/م. */
    private fun clock24(minutes: Int): String = TimeFmt.clockCompact(minutes)

    private fun render() {
        container.removeAllViews()
        container.addView(headerCard())
        container.addView(selectedCard())
        // Full width, directly under the current-location card: it opens its own page.
        container.addView(calcRowCard())
        container.addView(actionCards())
        container.addView(savedCard())
    }

    /** The row that opens «طريقة حساب الصلوات»: full width, the same card style as the page. */
    private fun calcRowCard(): MaterialCardView {
        val ctx = this
        val (card, inner) = card()
        val line = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            setOnClickListener { startActivity(PrayerCalcActivity.intent(ctx)) }
        }
        line.addView(TextView(ctx).apply {
            text = getString(R.string.section_prayer_calc)
            textSize = 14f
            setTextColor(Ui.onSurface(ctx))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        line.addView(ImageView(ctx).apply {
            setImageResource(R.drawable.ic_chevron)
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.onSurfaceVariant(ctx))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 18f), Ui.dp(ctx, 18f))
        })
        inner.addView(line)
        return card
    }

    /**
     * The shared header band, with this page's own mark and its «تفعيل الموقع» action, so the
     * location page opens exactly like every other page.
     */
    private fun headerCard(): MaterialCardView {
        val ctx = this
        val back = ImageView(ctx).apply {
            setImageResource(R.drawable.ic_chevron)
            rotation = 180f
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.onSurface(ctx))
            setPadding(Ui.dp(ctx, 4f), Ui.dp(ctx, 4f), Ui.dp(ctx, 4f), Ui.dp(ctx, 4f))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 26f), Ui.dp(ctx, 26f))
            setOnClickListener { finish() }
        }
        val action = TextView(ctx).apply {
            setText(if (locationReady()) R.string.location_refresh else R.string.location_enable)
            textSize = 12f
            typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
            setTextColor(Ui.primary(ctx))
            // The mark is drawn at 14dp so it reads as part of the line, not as a badge over it.
            val mark = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.ic_target)
            mark?.setBounds(0, 0, Ui.dp(ctx, 14f), Ui.dp(ctx, 14f))
            mark?.setTint(Ui.primary(ctx))
            setCompoundDrawables(mark, null, null, null)
            compoundDrawablePadding = Ui.dp(ctx, 4f)
            setPadding(Ui.dp(ctx, 6f), Ui.dp(ctx, 4f), Ui.dp(ctx, 2f), Ui.dp(ctx, 4f))
            isClickable = true
            isFocusable = true
            setOnClickListener { enableLocation() }
        }
        return com.abobakerahmed.rafiq.ui.Headers.build(
            // No mark beside the page name: he asked for the icon next to «الموقع» to go.
            ctx, R.string.location_page_title, 0,
            trailing = listOf(action), leading = back
        )
    }

    private fun selectedCard(): MaterialCardView {
        val ctx = this
        val (card, inner) = card()
        val place = Places.resolve(ctx, prefs)
        // «الموقع الحالي المحدد» with the add-to-list button on the same row.
        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(title(getString(R.string.location_current_selected)).apply {
            setPadding(0, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        // The pin carries its words: a bare icon does not say what it does.
        val add = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            setPadding(Ui.dp(ctx, 4f), Ui.dp(ctx, 2f), 0, Ui.dp(ctx, 2f))
            setOnClickListener { addCurrent() }
        }
        add.addView(ImageView(ctx).apply {
            // A plus, not a pin: the button adds a place to the list, it does not point at one.
            setImageResource(R.drawable.ic_plus)
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.primary(ctx))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 16f), Ui.dp(ctx, 16f))
            contentDescription = getString(R.string.location_add_to_list)
        })
        add.addView(TextView(ctx).apply {
            text = getString(R.string.location_add_to_list)
            textSize = 11f
            maxLines = 1
            typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
            setTextColor(Ui.primary(ctx))
            setPadding(Ui.dp(ctx, 4f), 0, 0, 0)
        })
        head.addView(add)
        inner.addView(head)
        inner.addView(titleRule())
        inner.addView(TextView(ctx).apply {
            text = place.label.ifBlank { getString(R.string.location_unknown) }
            textSize = 17f
            typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
            setTextColor(Ui.primary(ctx))
            setPadding(0, Ui.dp(ctx, 6f), 0, 0)
        })
        if (place.valid) {
            inner.addView(detail(getString(
                R.string.location_coords_pair_fmt, format(place.longitude), format(place.latitude)
            )))
            inner.addView(detail(getString(R.string.location_tz_fmt, place.timezone.id)))
            val saved = SavedPlaces.current(ctx, prefs)
            inner.addView(timesRow(saved?.let { SavedPlaces.times(prefs, it) }))
        } else {
            inner.addView(detail(getString(R.string.location_unknown)))
        }
        return card
    }

    /** «استخدام موقع الجهاز» and «اختيار مدينة», two cards side by side. */
    private fun actionCards(): View {
        val ctx = this
        // The row carries the same 10dp gap every card on this page carries, so the two tiles are
        // not flush against the card below them.
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 10f) }
        }
        fun tile(labelRes: Int, onClick: () -> Unit): MaterialCardView {
            val (card, inner) = card()
            card.layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            ).apply {
                marginStart = Ui.dp(ctx, 5f)
                marginEnd = Ui.dp(ctx, 5f)
                // The row's own 10dp is the gap here, so a tile must not add a second one.
                topMargin = 0
                bottomMargin = 0
            }
            inner.addView(TextView(ctx).apply {
                text = getString(labelRes)
                textSize = 11.5f
                typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
                setTextColor(Ui.onSurface(ctx))
                gravity = Gravity.CENTER
                setPadding(0, Ui.dp(ctx, 6f), 0, Ui.dp(ctx, 6f))
            })
            card.isClickable = true
            card.isFocusable = true
            card.setOnClickListener { onClick() }
            return card
        }
        // The same single path as «تحديث الموقع»: it must fetch, not only switch the mode.
        row.addView(tile(R.string.location_use_device) {
            com.abobakerahmed.rafiq.core.LocationRefresh.run(this) { render() }
        })
        row.addView(tile(R.string.location_choose_city) { pickCity() })
        return row
    }

    private fun savedCard(): MaterialCardView {
        val ctx = this
        val (card, inner) = card()
        // The selected place and the pin that saves the one the phone is at, on the same row.
        val headRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headRow.addView(title(getString(R.string.location_saved)).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        inner.addView(headRow)
        inner.addView(titleRule())
        val list = SavedPlaces.all(prefs)
        if (list.isEmpty()) {
            inner.addView(detail(getString(R.string.location_saved_empty)))
            return card
        }
        for ((index, place) in list.withIndex()) {
            val block = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, Ui.dp(ctx, 8f), 0, Ui.dp(ctx, 8f))
                isClickable = true
                setOnClickListener { select(place) }
            }
            val head = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            head.addView(TextView(ctx).apply {
                text = place.label(Dates.isArabic())
                textSize = 14f
                setTextColor(Ui.onSurface(ctx))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            head.addView(ImageView(ctx).apply {
                setImageResource(R.drawable.ic_delete)
                imageTintList = android.content.res.ColorStateList.valueOf(Ui.primary(ctx))
                layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 18f), Ui.dp(ctx, 18f))
                setOnClickListener { confirmRemove(place) }
            })
            block.addView(head)
            block.addView(detail(getString(
                R.string.location_coords_pair_fmt, format(place.longitude), format(place.latitude)
            )))
            block.addView(timesRow(SavedPlaces.times(prefs, place)))
            inner.addView(block)
        }
        return card
    }

    /** "30.0626, 31.2497" as one left-to-right run, so the pair never swaps under RTL. */
    private fun coords(latitude: Double, longitude: Double): String =
        "\u2066" + format(latitude) + ", " + format(longitude) + "\u2069"

    private fun format(value: Double): String =
        "\u2066" + String.format(Locale.US, "%.4f", value) + "\u2069"


    private fun select(place: SavedPlace) {
        SavedPlaces.select(prefs, place)
        PrayerScheduler.arm(this)
        render()
    }

    private fun addCurrent() {
        val current = SavedPlaces.current(this, prefs)
        if (current == null) {
            com.abobakerahmed.rafiq.ui.Dialogs.builder(this)
                .setTitle(R.string.location_page_title)
                .setMessage(R.string.location_unknown)
                .setPositiveButton(R.string.save, null)
                .show()
            return
        }
        // The name is resolved from these same coordinates first; if it cannot be, say so instead
        // of writing whatever name was left over from the previous place.
        if (prefs.locationMode == Prefs.MODE_DEVICE &&
            prefs.locationLabel.isNullOrBlank()
        ) {
            val lat = current.latitude
            val lon = current.longitude
            android.widget.Toast.makeText(this, R.string.location_updating, android.widget.Toast.LENGTH_SHORT).show()
            Thread {
                val name = com.abobakerahmed.rafiq.core.LocationHelper.label(this, lat, lon, arabic = true)
                val nameEn = com.abobakerahmed.rafiq.core.LocationHelper.label(this, lat, lon, arabic = false)
                runOnUiThread {
                    val named = com.abobakerahmed.rafiq.core.SavedPlace(
                        name, nameEn, lat, lon, current.timezone
                    )
                    com.abobakerahmed.rafiq.core.SavedPlaces.add(prefs, named)
                    render()
                }
            }.start()
            return
        }
        SavedPlaces.add(prefs, current)
        render()
    }

    private fun confirmRemove(place: SavedPlace) {
        com.abobakerahmed.rafiq.ui.Dialogs.builder(this)
            .setTitle(R.string.location_remove_title)
            .setMessage(place.label(Dates.isArabic()))
            .setPositiveButton(R.string.reminder_delete) { _, _ ->
                SavedPlaces.remove(prefs, place)
                render()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** True when the app holds the permission and the phone's own location switch is on. */
    private fun locationReady(): Boolean = permissionGranted() && systemLocationOn()

    private fun permissionGranted(): Boolean =
        androidx.core.content.ContextCompat.checkSelfPermission(
            this, android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED

    private fun systemLocationOn(): Boolean {
        val manager = getSystemService(Context.LOCATION_SERVICE) as? android.location.LocationManager
            ?: return false
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            manager.isLocationEnabled
        } else {
            @Suppress("DEPRECATION")
            manager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER) ||
                @Suppress("DEPRECATION")
                manager.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER)
        }
    }

    /**
     * One tap, and it does whichever of the three things is missing: asks for the permission, opens
     * the phone's location settings when the switch itself is off, or refreshes the position.
     */
    private fun enableLocation() {
        if (!permissionGranted()) {
            awaitingLocation = true
            androidx.core.app.ActivityCompat.requestPermissions(
                this,
                arrayOf(
                    android.Manifest.permission.ACCESS_FINE_LOCATION,
                    android.Manifest.permission.ACCESS_COARSE_LOCATION
                ),
                REQUEST_LOCATION
            )
            return
        }
        if (!systemLocationOn()) {
            awaitingLocation = true
            runCatching {
                startActivity(android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }
            return
        }
        awaitingLocation = false
        // A ready location means the label said «تحديث الموقع»: fetch a new fix.
        useDevice(fetchNow = true)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_LOCATION) return
        if (!permissionGranted()) {
            awaitingLocation = false
            render()
            return
        }
        // The permission is there; the switch may still be off, so hand over to the settings step.
        enableLocation()
    }

    /** Coming back from the settings screen: if everything is on now, take the position. */
    override fun onResume() {
        super.onResume()
        if (!awaitingLocation) return
        if (locationReady()) {
            awaitingLocation = false
            useDevice()
        }
        render()
    }

    /**
     * Switches to the phone's own position and, when this is a refresh, actually asks for a fresh
     * fix: the old version only changed the mode and redrew, so the button did nothing.
     */
    private fun useDevice(fetchNow: Boolean = false) {
        prefs.locationMode = Prefs.MODE_DEVICE
        if (!fetchNow) {
            PrayerScheduler.arm(this)
            render()
            return
        }
        if (!permissionGranted() || !systemLocationOn()) {
            enableLocation()
            return
        }
        com.abobakerahmed.rafiq.core.LocationRefresh.run(this) { render() }
    }

    private fun pickCity() {
        val ctx = this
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
        // One row view per visible position, formatted only when it is drawn, so a long list of
        // cities costs nothing to open.
        var shown: List<com.abobakerahmed.rafiq.core.City> = emptyList()
        val adapter = object : android.widget.BaseAdapter() {
            override fun getCount(): Int = shown.size
            override fun getItem(position: Int): Any? = shown.getOrNull(position)
            override fun getItemId(position: Int): Long = position.toLong()
            override fun getView(position: Int, convertView: android.view.View?, parent: android.view.ViewGroup?): android.view.View {
                val row = convertView as? android.widget.TextView
                    ?: android.widget.TextView(ctx).apply {
                        setTextColor(Ui.onSurface(ctx))
                        textSize = 15f
                        setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 12f), Ui.dp(ctx, 16f), Ui.dp(ctx, 12f))
                    }
                val city = shown.getOrNull(position)
                row.text = if (city == null) "" else city.label(true) + " — " + city.country
                return row
            }
        }
        list.adapter = adapter
        val dialog = com.abobakerahmed.rafiq.ui.Dialogs.builder(ctx)
            .setTitle(R.string.search_city_hint)
            .setView(box)
            .setNegativeButton(R.string.cancel, null)
            .create()

        // Filtering runs off the main thread and only after he stops typing, so the dialog stays
        // responsive while the list is searched.
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        var pending: Runnable? = null
        fun refresh(immediate: Boolean = false) {
            pending?.let { handler.removeCallbacks(it) }
            val query = input.text.toString()
            val job = Runnable {
                val results = CityRepository.search(ctx, query, if (query.isBlank()) 500 else 40)
                shown = results
                adapter.notifyDataSetChanged()
            }
            pending = job
            handler.postDelayed(job, if (immediate) 0L else 180L)
            list.setOnItemClickListener { _, _, position, _ ->
                val city = shown.getOrNull(position) ?: return@setOnItemClickListener
                SavedPlaces.select(
                    prefs,
                    SavedPlace(city.label(true), city.name, city.latitude, city.longitude, city.timezone)
                )
                PrayerScheduler.arm(this@LocationActivity)
                dialog.dismiss()
                render()
            }
        }
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) = refresh()
        })
        refresh(immediate = true)
        dialog.show()
    }
}
