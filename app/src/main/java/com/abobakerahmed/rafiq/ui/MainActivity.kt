package com.abobakerahmed.rafiq.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.doOnLayout
import androidx.fragment.app.Fragment
import androidx.fragment.app.commit
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.PrayerScheduler
import com.abobakerahmed.rafiq.ui.home.HomeFragment
import com.abobakerahmed.rafiq.ui.settings.SettingsFragment

class MainActivity : BaseActivity() {

    companion object {
        fun intent(context: Context): Intent =
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        private const val STATE_TAB = "tab"
    }

    private data class Tab(val id: Int, val icon: Int, val label: Int)

    private lateinit var prefs: Prefs
    private lateinit var nav: android.widget.LinearLayout
    private val cells = LinkedHashMap<Int, android.widget.LinearLayout>()

    private val tabs = listOf(
        Tab(R.id.nav_home, R.drawable.ic_rafiq_mark, R.string.tab_home),
        Tab(R.id.nav_agenda, R.drawable.ic_bell, R.string.tab_agenda),
        Tab(R.id.nav_calendar, R.drawable.ic_calendar, R.string.tab_calendar),
        Tab(R.id.nav_quran, R.drawable.ic_quran, R.string.tab_quran),
        Tab(R.id.nav_adhkar, R.drawable.ic_beads, R.string.tab_adhkar),
        Tab(R.id.nav_settings, com.abobakerahmed.rafiq.ui.Headers.SETTINGS_ICON, R.string.tab_settings)
    )
    private var selectedTab = R.id.nav_home
    private var lastTab = R.id.nav_home
    private var lastBackAt = 0L

    private val locationPermission = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.any { it }) (currentFragment() as? HomeFragment)?.refreshLocation()
    }

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        setContentView(R.layout.activity_main)
        nav = findViewById(R.id.bottom_nav)
        buildBar()
        val navCard = findViewById<android.view.View>(R.id.nav_card)
        val content = findViewById<android.view.View>(R.id.container)
        navCard.doOnLayout { view ->
            content.setPadding(0, 0, 0, view.height + com.abobakerahmed.rafiq.ui.Ui.dp(this, 20f))
        }
        selectedTab = savedInstanceState?.getInt(STATE_TAB) ?: R.id.nav_home
        paintBar()
        if (savedInstanceState == null) show(selectedTab)
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // One press steps back a page, or to the home tab; the app only leaves on two.
                if (goBackOneStep()) return
                val now = System.currentTimeMillis()
                if (now - lastBackAt < 2000L) {
                    finish()
                    return
                }
                lastBackAt = now
                android.widget.Toast.makeText(
                    this@MainActivity, getString(R.string.back_again_to_exit), android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        })

        com.abobakerahmed.rafiq.ui.Fonts.install(this, prefs.appFont)
        askForNotificationPermission()
        PrayerScheduler.arm(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(STATE_TAB, selectedTab)
        super.onSaveInstanceState(outState)
    }

    /** Used by the screenshot harness and by deep links. */
    fun selectTab(index: Int) {
        tabs.getOrNull(index.coerceIn(0, tabs.size - 1))?.let { select(it.id) }
    }

    private fun buildBar() {
        nav.removeAllViews()
        cells.clear()
        for (tab in tabs) {
            val cell = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                )
                setPadding(0, Ui.dp(this@MainActivity, 8f), 0, Ui.dp(this@MainActivity, 8f))
                isClickable = true
                isFocusable = true
                setOnClickListener { select(tab.id) }
            }
            // The home mark is the tab he looks for, so it carries a little more size than the rest.
            val iconDp = if (tab.id == R.id.nav_home) 28f else 24f
            cell.addView(android.widget.ImageView(this).apply {
                setImageResource(tab.icon)
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    Ui.dp(this@MainActivity, iconDp), Ui.dp(this@MainActivity, iconDp)
                )
            })
            cell.addView(android.widget.TextView(this).apply {
                text = getString(tab.label)
                textSize = 9f
                maxLines = 1
                gravity = android.view.Gravity.CENTER
                setPadding(0, Ui.dp(this@MainActivity, 2f), 0, 0)
            })
            cells[tab.id] = cell
            nav.addView(cell)
        }
    }

    /** One cell in accent, the rest quiet, the way the rest of the app marks a selection. */
    private fun paintBar() {
        for ((id, cell) in cells) {
            val on = id == selectedTab
            val colour = if (on) Ui.primary(this) else Ui.onSurfaceVariant(this)
            val tint = android.content.res.ColorStateList.valueOf(colour)
            (cell.getChildAt(0) as android.widget.ImageView).imageTintList = tint
            (cell.getChildAt(1) as android.widget.TextView).apply {
                setTextColor(colour)
                typeface = androidx.core.content.res.ResourcesCompat.getFont(
                    this@MainActivity, if (on) R.font.readex_pro else R.font.readex_pro
                )
            }
        }
    }

    private fun select(itemId: Int) {
        if (itemId == selectedTab) return
        if (itemId != R.id.nav_calendar) lastTab = selectedTab
        selectedTab = itemId
        paintBar()
        show(itemId)
    }

    fun requestLocationPermission() {
        locationPermission.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        )
    }

    private fun askForNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun currentFragment(): Fragment? =
        supportFragmentManager.findFragmentById(R.id.container)

    /** One step back: a page on top of the tabs, then the home tab. False when there is nowhere left. */
    private fun goBackOneStep(): Boolean {
        val overlays = supportFragmentManager.fragments.filter { fragment ->
            fragment.tag == "calendar" || fragment.tag == "reliable" || fragment.tag?.startsWith("settings-") == true
        }
        if (overlays.isNotEmpty()) {
            supportFragmentManager.popBackStack(null, androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE)
            supportFragmentManager.commit {
                for (fragment in overlays) remove(fragment)
                // Only the selected tab is shown again: showing every fragment would leave the
                // screen the user came from drawn behind this one.
                val selected = selectedTab.toString()
                supportFragmentManager.fragments.forEach { if (it.tag == selected) show(it) else hide(it) }
                supportFragmentManager.executePendingTransactions()
            }
            return true
        }
        if (selectedTab != R.id.nav_home) {
            select(R.id.nav_home)
            return true
        }
        return false
    }

    /** Drops any page that was pushed on top of the tabs: the calendar, a settings section. */
    private fun clearOverlays() {
        supportFragmentManager.popBackStack(null, androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE)
        val overlays = supportFragmentManager.fragments.filter { fragment ->
            fragment.tag == "calendar" || fragment.tag == "reliable" || fragment.tag?.startsWith("settings-") == true
        }
        if (overlays.isEmpty()) return
        supportFragmentManager.commit {
            for (fragment in overlays) remove(fragment)
            supportFragmentManager.executePendingTransactions()
        }
    }

    private fun show(itemId: Int) {
        clearOverlays()
        val tag = itemId.toString()
        val existing = supportFragmentManager.findFragmentByTag(tag)
        supportFragmentManager.commit {
            setReorderingAllowed(true)
            supportFragmentManager.fragments.forEach { hide(it) }
            if (existing != null) show(existing) else {
                val fragment = when (itemId) {
                    R.id.nav_home -> HomeFragment()
                    R.id.nav_settings -> SettingsFragment()
                    R.id.nav_agenda -> com.abobakerahmed.rafiq.ui.agenda.AgendaFragment()
                    R.id.nav_calendar -> com.abobakerahmed.rafiq.ui.calendar.CalendarFragment()
                    R.id.nav_quran -> com.abobakerahmed.rafiq.ui.quran.QuranFragment()
                    else -> com.abobakerahmed.rafiq.ui.adhkar.AdhkarFragment()
                }
                add(R.id.container, fragment, tag)
            }
            supportFragmentManager.executePendingTransactions()
            com.abobakerahmed.rafiq.ui.Fonts.apply(window.decorView, prefs.appFont)
        }
    }

    /** The calendar is its own tab now, so a link to it just selects that tab. */
    fun openCalendar() {
        select(R.id.nav_calendar)
    }

    /** Back from the calendar to the tab that was showing before it. */
    fun closeCalendar() {
        select(if (lastTab == R.id.nav_calendar) R.id.nav_home else lastTab)
    }

    fun openSettings() {
        select(R.id.nav_settings)
    }

    /** Opens one settings section from another screen's menu. */
    fun openSettingsSection(id: String) {
        select(R.id.nav_settings)
        supportFragmentManager.executePendingTransactions()
        val root = supportFragmentManager.findFragmentById(R.id.container)
        (root as? SettingsFragment)?.openSection(id)
    }

    /** Called by settings after a preference that changes the whole look. */
    fun applyAppearanceChange() {
        // A recreate tears the window down and draws nothing for a frame, which is the black
        // flash. Painting the window the page colour first means that frame is the page, not black.
        runCatching {
            window.setBackgroundDrawable(
                android.graphics.drawable.ColorDrawable(
                    com.abobakerahmed.rafiq.ui.Ui.color(this, android.R.attr.colorBackground)
                )
            )
        }
        // No transition and no cross-fade: the rebuilt window replaces the old one with no
        // animation for him to read as a shudder.
        runCatching { overridePendingTransition(0, 0) }
        runCatching { window.setTransitionBackgroundFadeDuration(0) }
        recreate()
        runCatching { overridePendingTransition(0, 0) }
    }
}
