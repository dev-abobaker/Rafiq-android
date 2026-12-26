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

        /** How long a second press counts as "in a row" for leaving the app. */
        private const val BACK_EXIT_WINDOW_MS = 2000L

        /** The page as it looked just before a rebuild, carried over the new window. */
        private var pendingSnapshot: android.graphics.Bitmap? = null

        /**
         * Where he was when an appearance change asked for a rebuild: the settings section he had
         * open and how far down it he had scrolled. The rebuild starts from the settings root, so
         * without this a change made inside a section threw him back to the root and he had to walk
         * back in every time.
         */
        private var pendingSection: String? = null
        private var pendingScrollY: Int = 0
    }

    private data class Tab(val id: Int, val icon: Int, val label: Int)

    private lateinit var prefs: Prefs
    private lateinit var nav: android.widget.LinearLayout

    /** A tab drop that was asked for while the window was not able to run it. */
    private var dropTabsPending = false
    private val cells = LinkedHashMap<Int, android.widget.LinearLayout>()

    private val tabs = listOf(
        Tab(R.id.nav_home, R.drawable.ic_home_mark, R.string.tab_home),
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
        // A tap on the home-screen widget can ask for one settings section by name.
        window.decorView.post { openLinkedSection(intent) }
        prefs = Prefs(this)
        // The frame between the old window and the new one belongs to the window itself, not to the
        // content, so it is painted here before anything else: the page as it looked when a change
        // asked for a rebuild, and the page colour otherwise. That frame is then never black.
        val snapshot = pendingSnapshot
        pendingSnapshot = null
        runCatching {
            if (snapshot != null && !snapshot.isRecycled) {
                window.setBackgroundDrawable(android.graphics.drawable.BitmapDrawable(resources, snapshot))
            } else {
                window.setBackgroundDrawable(
                    android.graphics.drawable.ColorDrawable(
                        com.abobakerahmed.rafiq.ui.Ui.color(this, android.R.attr.colorBackground)
                    )
                )
            }
        }
        setContentView(R.layout.activity_main)
        // The Friday prayer is seeded once as an ordinary occasion, and a prayer-tied occasion is
        // kept on this week's own prayer time every time the app opens.
        runCatching { com.abobakerahmed.rafiq.core.UserOccasion.seedFriday(this) }
        runCatching { com.abobakerahmed.rafiq.core.UserOccasion.refreshPrayerTied(this) }
        // The window keeps the picture only for the first frame; the page is drawn after it.
        if (snapshot != null) {
            window.decorView.post {
                runCatching {
                    window.setBackgroundDrawable(
                        android.graphics.drawable.ColorDrawable(
                            com.abobakerahmed.rafiq.ui.Ui.color(this, android.R.attr.colorBackground)
                        )
                    )
                }
            }
        }
        // A cold start lands where he left the app, not on the home tab: the tab and the settings
        // section are written down when they change, so leaving the app and coming back does not
        // lose the page he was reading.
        selectedTab = savedInstanceState?.getInt(STATE_TAB)
            ?: prefs.lastTabId.takeIf { it != 0 }
            ?: R.id.nav_home
        // A section he was on is reopened, whichever path rebuilt the window: the theme and the
        // language are rebuilt by AppCompat itself, and the font picker by the window, and both start
        // from the settings root without this.
        // Whichever path rebuilt the window — ours, AppCompat's own for the theme and the language,
        // or a recreate — the section he was on is written down and is reopened here.
        if (selectedTab == R.id.nav_settings) {
            prefs.lastSettingsSection?.let {
                pendingSection = it
                pendingScrollY = prefs.lastSettingsScroll
            }
        }
        bindWindow()
        rememberPlace()
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // His rule since December 15: one press steps back a page, or to the home tab, and
                // the app leaves only on a second press inside the window.
                //
                // The press that steps back also arms the window. Before, the window was armed only
                // by a press that had nothing left to step back from, so from any tab other than
                // home two presses in a row stepped home and then only armed: the app never left,
                // which is what he ran into. Now the pair is counted on every press, from anywhere,
                // and the first press always says so, so he is never pressing twice blind.
                val now = System.currentTimeMillis()
                if (now - lastBackAt < BACK_EXIT_WINDOW_MS) {
                    lastBackAt = 0L
                    finish()
                    return
                }
                lastBackAt = now
                // No toast: one press is an ordinary back, as he asked. The window stays, so a
                // second press in the same moment still leaves the app.
                goBackOneStep()
            }
        })

        com.abobakerahmed.rafiq.ui.Fonts.install(this, prefs.appFont)
        askForNotificationPermission()
        PrayerScheduler.arm(this)
    }

    /**
     * Finds the window's own pieces and puts them together: the bar, its cells, the room the cards
     * get, the selected tab and the page in it. Called once when the app opens, and again when an
     * appearance setting changes, so the window is built a second time without being torn down.
     */
    /**
     * The page he was on and how far down it he was, kept for the moment the window can reopen it.
     * Nothing is opened here: this runs from the start of the window, and the FragmentManager is
     * still inside its own start-up transaction at that point, so a transaction of ours would throw
     * and the restore would be lost in silence. That is why the page used to come back as the root.
     */
    private fun rememberPlace() {
        if (selectedTab != R.id.nav_settings) return
        pendingSection = pendingSection ?: prefs.lastSettingsSection ?: return
        if (pendingScrollY == 0) pendingScrollY = prefs.lastSettingsScroll
        window.decorView.post { applyPlace() }
    }

    /** Puts him back where he was, once the window is resumed and the manager is idle. */
    private fun applyPlace() {
        val section = pendingSection ?: return
        // Nothing is cleared until the window is in a state that can do the work: a restore that
        // gave up here would take the page he was on with it.
        val fm = supportFragmentManager
        if (fm.isStateSaved || fm.isDestroyed || isFinishing || isDestroyed) return
        if (!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) return
        val scroll = pendingScrollY
        pendingSection = null
        pendingScrollY = 0
        val tag = "settings-" + section
        runCatching {
            // The tab page is committed when the window is built and lands with the first message
            // after it, so it may not be in the manager yet when the window resumes: it is run here.
            fm.executePendingTransactions()
            if (fm.findFragmentByTag(tag)?.isVisible != true) {
                val root = fm.findFragmentById(R.id.container) as? SettingsFragment
                if (root != null) {
                    root.openSection(section)
                    fm.executePendingTransactions()
                } else {
                    openSettingsSection(section)
                    fm.executePendingTransactions()
                }
            }
        }
        val view = fm.fragments.firstOrNull { it.tag == tag }?.view ?: return
        val target = view.findViewById<android.view.View>(R.id.settings_scroll) ?: return
        // After the first layout pass, not before it: a scroll set on a page that has not been
        // measured yet clamps to zero, which is why the page came back at its top. A post is not
        // enough, because the post runs before the frame that measures the page, so it clamps too.
        val put = {
            when (target) {
                is androidx.core.widget.NestedScrollView -> target.scrollTo(0, scroll)
                is android.widget.ScrollView -> target.scrollTo(0, scroll)
            }
        }
        if (target.isLaidOut) put() else target.addOnLayoutChangeListener(
            object : android.view.View.OnLayoutChangeListener {
                override fun onLayoutChange(
                    v: android.view.View, left: Int, top: Int, right: Int, bottom: Int,
                    oldLeft: Int, oldTop: Int, oldRight: Int, oldBottom: Int
                ) {
                    v.removeOnLayoutChangeListener(this)
                    put()
                }
            }
        )
    }

    private fun bindWindow() {
        nav = findViewById(R.id.bottom_nav)
        buildBar()
        val navCard = findViewById<android.view.View>(R.id.nav_card)
        val content = findViewById<android.view.View>(R.id.container)
        navCard.doOnLayout { view ->
            content.setPadding(0, 0, 0, view.height + com.abobakerahmed.rafiq.ui.Ui.dp(this, 20f))
        }
        paintBar()
        show(selectedTab)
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
            // Every tab icon is the same size: the home mark used to be larger, which pushed its
            // label further from it than the other four.
            val iconDp = 24f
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
                // The bar follows the app's font: the selected tab in its bold cut, the rest plain.
                typeface = if (on) com.abobakerahmed.rafiq.ui.Fonts.bold(this@MainActivity)
                else com.abobakerahmed.rafiq.ui.Fonts.appFace(this@MainActivity, prefs.appFont)
            }
        }
    }

    private fun select(itemId: Int) {
        if (itemId == selectedTab) return
        // Leaving for another tab clears the record; a rebuild never does, so nothing can wipe it
        // while the window is being built again.
        if (itemId != R.id.nav_settings) prefs.lastSettingsSection = null
        if (itemId != R.id.nav_calendar) lastTab = selectedTab
        selectedTab = itemId
        prefs.lastTabId = itemId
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

    /**
     * One step back is one page. From «إعدادات موثوقة» it returns to «إعدادات متقدمة», and from a
     * section it returns to the settings root. It used to pop the whole stack and drop every page
     * at once, which threw him from a sub-page straight to the root.
     */
    private fun goBackOneStep(): Boolean {
        if (supportFragmentManager.backStackEntryCount > 0) {
            supportFragmentManager.popBackStackImmediate()
            // Only when no page is left on top of the tabs is the section record cleared, so a
            // rebuild does not reopen the section he has just stepped out of.
            if (supportFragmentManager.backStackEntryCount == 0) prefs.lastSettingsSection = null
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
        // Only a page built in this very call is at the base size and needs the chosen size put on
        // it. A page that already exists was scaled when it was built, and scaling it again on every
        // visit multiplied the size instead of applying it once.
        var builtNow = false
        supportFragmentManager.commit {
            setReorderingAllowed(true)
            supportFragmentManager.fragments.forEach { hide(it) }
            if (existing != null) show(existing) else {
                builtNow = true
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
            // A page built now is built at the base size, so the size he chose is put on it here,
            // once.
            val factor = prefs.appTextScale.coerceIn(80, 130) / 100f
            if (builtNow && factor != 1f) {
                findViewById<android.view.View>(R.id.container)?.let {
                    com.abobakerahmed.rafiq.ui.Fonts.scale(it, factor)
                }
            }
        }
    }

    /**
     * Builds the settings page again, and reopens the section he was in. A look change reaches every
     * card on that page, and the page itself was the one that kept the old colours because it was
     * on screen and never rebuilt.
     */
    fun rebuildSettingsTab(section: String?) {
        val fm = supportFragmentManager
        val old = fm.findFragmentByTag(R.id.nav_settings.toString()) ?: return
        // The section that is open is part of the same page: it goes with it, or the container ends
        // up holding the old section beside the new one and the page can look doubled.
        val staleSections = fm.fragments.filter { it.tag?.startsWith("settings-") == true }
        fm.popBackStackImmediate(null, androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE)
        val root = SettingsFragment()
        // One transaction: the old page goes and the new one arrives in the same pass, so there is
        // never a moment with nothing in the container or with two copies of the page in it. The
        // section is added here too, with the root hidden from the start, instead of being opened
        // afterwards on a page whose view may not exist yet.
        fm.commit {
            setReorderingAllowed(true)
            fm.fragments.forEach { hide(it) }
            staleSections.forEach { remove(it) }
            remove(old)
            add(R.id.container, root, R.id.nav_settings.toString())
            if (section != null) {
                hide(root)
                add(
                    R.id.container,
                    SettingsFragment().apply {
                        arguments = Bundle().apply { putString("section", section) }
                    },
                    "settings-" + section
                )
                addToBackStack("settings-" + section)
            }
        }
        fm.executePendingTransactions()
    }

    /** The calendar is its own tab now, so a link to it just selects that tab. */
    fun openCalendar() {
        select(R.id.nav_calendar)
    }

    /** Back from the calendar to the tab that was showing before it. */
    fun closeCalendar() {
        select(if (lastTab == R.id.nav_calendar) R.id.nav_home else lastTab)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        openLinkedSection(intent)
    }

    /** Honours the widget's «open the widget settings» choice, once the tabs exist. */
    private fun openLinkedSection(intent: Intent?) {
        val section = intent?.getStringExtra("rafiq.section") ?: return
        intent.removeExtra("rafiq.section")
        openSettingsSection(section)
    }

    fun openSettings() {
        select(R.id.nav_settings)
    }

    /** Opens one settings section from another screen's menu. */
    fun openSettingsSection(id: String) {
        prefs.lastSettingsSection = id
        select(R.id.nav_settings)
        supportFragmentManager.executePendingTransactions()
        val root = supportFragmentManager.findFragmentById(R.id.container)
        (root as? SettingsFragment)?.openSection(id)
    }

    /** Called by settings after a preference that changes the whole look. */
    /**
     * Drops the tab pages that are not on screen. The next time one is shown it is built fresh, so a
     * new date format reaches it without recreating the activity and flashing the screen black.
     */
    fun dropHiddenTabs() {
        // The crash record of 2026-12-25 20:21 came from here: «FragmentManager is already executing
        // transactions». This is reached from an activity-result callback — the language and density
        // choices both rebuild the window, which is what re-delivers those callbacks — and the
        // platform delivers them from onStart, while the FragmentManager is still inside its own
        // start-up transaction. Forcing that transaction to finish from inside it is what threw.
        //
        // So nothing here touches the manager while it is busy, and nothing runs before the window
        // is resumed again: the drop is written down and done at the first moment it is allowed.
        dropTabsPending = true
        window.decorView.post { dropTabsNow() }
    }

    /** Runs a pending drop if, and only if, the manager and the window are in a state that allows it. */
    private fun dropTabsNow() {
        if (!dropTabsPending) return
        val fm = supportFragmentManager
        if (isFinishing || isDestroyed || fm.isDestroyed || fm.isStateSaved) return
        // A transaction is refused while the manager is executing one, and the manager executes them
        // on its own during start; the window is resumed only once that is over.
        if (!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) return
        dropTabsPending = false
        runCatching {
            // Every page that is not on screen, the adhkar page included: it keeps its own colours
            // and was the one that stayed on the old ones until it was rebuilt.
            for (id in listOf(R.id.nav_home, R.id.nav_agenda, R.id.nav_calendar, R.id.nav_quran, R.id.nav_adhkar)) {
                if (id == selectedTab) continue
                val existing = fm.findFragmentByTag(id.toString()) ?: continue
                fm.commit {
                    setReorderingAllowed(true)
                    remove(existing)
                }
            }
        }
    }

    /**
     * The page he was on is reopened here, and a tab drop that was asked for while the window could
     * not do it is done here too: at this point the manager has finished its own start-up
     * transactions, so a transaction of ours is allowed.
     */
    override fun onResume() {
        super.onResume()
        applyPlace()
        if (dropTabsPending) window.decorView.post { dropTabsNow() }
    }

    /**
     * Repaints this window in the theme as it now stands: the chrome, the bar and the pages that are
     * not on screen are rebuilt, and the page on show repaints itself. No window is torn down, so a
     * colour change lands like the calendar's own redraw.
     */
    fun repaintInPlace() {
        runCatching {
            window.setBackgroundDrawable(
                android.graphics.drawable.ColorDrawable(
                    com.abobakerahmed.rafiq.ui.Ui.color(this, android.R.attr.colorBackground)
                )
            )
        }
        runCatching { findViewById<android.view.View>(R.id.container)?.setBackgroundColor(
            com.abobakerahmed.rafiq.ui.Ui.color(this, android.R.attr.colorBackground)
        ) }
        runCatching { paintBar() }
        // The two system bars are painted from the theme in force, so a theme change reaches them
        // in the same pass as the page, with nothing rebuilt.
        runCatching { com.abobakerahmed.rafiq.core.ThemeManager.paintSystemBars(this) }
        dropHiddenTabs()
    }

    /**
     * Rebuilds the whole window, so every surface on it is built again from the theme that is now
     * saved: the header card, the cards and their borders, the tab bar, the icons, the mushaf page,
     * the widget previews. A theme change passes carryPicture = false, because the picture of the
     * old theme is the one thing that must not be shown again: the window is painted the new page
     * colour instead, which covers the rebuild with the colour it is about to become.
     */
    /**
     * The language and the display density, applied where the app already stands.
     *
     * No window is rebuilt and nothing is recreated. A rebuild is what threw him back to the root of
     * the settings screen, and it cost a black frame and a jitter as well, so both of those are
     * given up: the resources are changed on this window, and every page on the stack builds its
     * own content again from them, in its own place and at its own scroll.
     */
    fun applyLanguageAndDensityInPlace() {
        // Read before anything is built again: the page's own scroll listener would write the new
        // page's zero over it the moment its content is replaced.
        val keepScroll = prefs.lastSettingsScroll
        com.abobakerahmed.rafiq.core.ThemeManager.applyLiveResources(this)
        runCatching {
            findViewById<android.view.View>(R.id.container)?.setBackgroundColor(
                com.abobakerahmed.rafiq.ui.Ui.color(this, android.R.attr.colorBackground)
            )
        }
        // The bar's own labels are strings, so the bar is built again too.
        runCatching { buildBar() }
        runCatching { paintBar() }
        for (fragment in supportFragmentManager.fragments.toList()) {
            (fragment as? com.abobakerahmed.rafiq.ui.PageRebuild)?.rebuildPage()
        }
        // The direction follows the text in the same pass, with no restart and no back press: the
        // window's own direction is set from the language now in force, and every view under it
        // inherits that and lays itself out again the other way round.
        val locale = when (prefs.lang) {
            com.abobakerahmed.rafiq.core.AppLang.ARABIC -> java.util.Locale("ar")
            com.abobakerahmed.rafiq.core.AppLang.ENGLISH -> java.util.Locale.ENGLISH
            com.abobakerahmed.rafiq.core.AppLang.SYSTEM -> java.util.Locale.getDefault()
        }
        val rightToLeft = android.text.TextUtils.getLayoutDirectionFromLocale(locale) ==
            android.view.View.LAYOUT_DIRECTION_RTL
        runCatching {
            window.decorView.layoutDirection =
                if (rightToLeft) android.view.View.LAYOUT_DIRECTION_RTL
                else android.view.View.LAYOUT_DIRECTION_LTR
            window.decorView.requestLayout()
        }
        runCatching {
            com.abobakerahmed.rafiq.ui.Fonts.apply(window.decorView, prefs.appFont)
        }
        // The page he is on keeps its line: its content was built again, so the scroll it had is put
        // back once the new content has been measured and laid out.
        if (keepScroll > 0) {
            val view = supportFragmentManager.fragments.firstOrNull { it.isVisible }?.view
            val target = view?.findViewById<android.view.View>(R.id.settings_scroll)
            if (target != null) {
                val put = {
                    when (target) {
                        is androidx.core.widget.NestedScrollView -> target.scrollTo(0, keepScroll)
                        is android.widget.ScrollView -> target.scrollTo(0, keepScroll)
                    }
                }
                if (target.isLaidOut) put() else target.addOnLayoutChangeListener(
                    object : android.view.View.OnLayoutChangeListener {
                        override fun onLayoutChange(
                            v: android.view.View, left: Int, top: Int, right: Int, bottom: Int,
                            oldLeft: Int, oldTop: Int, oldRight: Int, oldBottom: Int
                        ) {
                            v.removeOnLayoutChangeListener(this)
                            put()
                        }
                    }
                )
            }
        }
    }

    fun applyAppearanceChange(carryPicture: Boolean = true) {
        // The choice is already in prefs when this is called. Two things make the rebuild land
        // without a black frame and without a blank one:
        //  - the window is painted the colour the page is about to become, so the frame between the
        //    old content and the new content is the new page, never black;
        //  - the transition and the window animation are suppressed, so nothing fades or slides.
        // The window itself is then rebuilt, which is what guarantees the new page is actually built
        // from the new theme: the app is back to building the window, not re-colouring one.
        runCatching {
            window.setBackgroundDrawable(
                android.graphics.drawable.ColorDrawable(
                    com.abobakerahmed.rafiq.core.ThemeManager.pageColour(this)
                )
            )
        }
        runCatching { overridePendingTransition(0, 0) }
        runCatching { window.setWindowAnimations(0) }
        runCatching { window.setTransitionBackgroundFadeDuration(0) }
        // Where he is, before the window goes: the section he has open and its scroll position.
        val openTag = supportFragmentManager.fragments
            .mapNotNull { it.tag }
            .firstOrNull { it.startsWith("settings-") }
        if (openTag != null) {
            pendingSection = openTag.removePrefix("settings-")
            pendingScrollY = runCatching {
                val view = supportFragmentManager.fragments.firstOrNull { it.tag == openTag }?.view
                view?.findViewById<android.view.View>(R.id.settings_scroll)
                    ?.let { (it as? android.widget.ScrollView)?.scrollY ?: (it as? androidx.core.widget.NestedScrollView)?.scrollY ?: 0 }
                    ?: 0
            }.getOrDefault(0)
        } else {
            pendingSection = null
            pendingScrollY = 0
        }
        // The window is rebuilt here, always, for every appearance setting. Leaving the theme to
        // AppCompat's own dispatch meant the accent change could ride on a rebuild that never came:
        // the accent is read from the preferences when the window is built, so the rebuild is asked
        // for directly and the mode is kept on the delegate for the next window that AppCompat builds.
        val mode = when (prefs.theme) {
            com.abobakerahmed.rafiq.core.ThemeMode.SYSTEM ->
                androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            com.abobakerahmed.rafiq.core.ThemeMode.LIGHT ->
                androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
            else -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
        }
        if (androidx.appcompat.app.AppCompatDelegate.getDefaultNightMode() != mode) {
            runCatching { androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(mode) }
        }
        // The rebuild is asked for after the frame that asked for it has finished: these changes
        // are chosen from a dialog, and tearing the window down from inside the dialog's own click
        // callback is how the app came down with the window instead of coming back.
        val host = window.decorView
        host.post {
            if (isFinishing || isDestroyed) return@post
            runCatching { recreate() }
        }
    }
}
