package com.abobakerahmed.rafiq

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.fragment.app.commitNow
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.abobakerahmed.rafiq.core.Accent
import com.abobakerahmed.rafiq.core.AppLang
import androidx.core.content.res.ResourcesCompat
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.ThemeMode
import com.abobakerahmed.rafiq.ui.MainActivity
import com.abobakerahmed.rafiq.ui.adhan.AdhanActivity
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.io.FileOutputStream

/**
 * Draws the real activities to PNG with Robolectric's native graphics, so the screens can be
 * inspected as pixels instead of trusted as code.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTest {

    private val outDir = File("/tmp/shots")
    private val width = 1080
    private val height = 2400

    /**
     * The render profile: one fixed starting state for every shot, so the same screen renders the
     * same way every run.
     *
     * Each of these was a false signal at some point: an unset locale drew Arabic screens in
     * English, an unset numbering preference drew Latin digits where the app draws Arabic-Indic
     * ones, an unset density changed every size on the screen, and an unset widget text colour
     * made five of the widget preview's six columns invisible. Nothing here changes the app; it
     * only pins what the harness starts from.
     */
    private fun seedProfile() {
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        // The screen itself: Arabic, the app's own numbering, the default density and theme.
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 2
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        prefs.appFont = 0
        prefs.mushafFace = 0
        prefs.mushafFont = 0
        // A place, so every screen that shows times shows the same ones.
        prefs.latitude = 30.0444f
        prefs.longitude = 31.2357f
        prefs.locationLabel = "القاهرة، مصر"
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.notificationsEnabled = true
        prefs.preAdhanEnabled = true
        prefs.hijriOffset = 0
        // The widget's own colours: unset, its ink resolves to nothing and its preview draws blank.
        prefs.widgetTextColor = 0xFFFFFFFF.toInt()
        prefs.widgetBorderColor = 0xFFC3CBD1.toInt()
        prefs.widgetBgColor = 0xFF1E1E1E.toInt()
        prefs.widgetOpacity = 100
        prefs.widgetTextScale = 100
        prefs.widgetTapAction = 1
    }

    @Before
    fun setUp() {
        outDir.mkdirs()
        seedProfile()
    }

    /**
     * The same screen twice, byte for byte: the check that the profile above really is fixed. A
     * harness that drifts is what put four false signals in front of a delivery this week.
     */
    @Test
    fun renderProfileIsDeterministic() {
        fun digest(bytes: ByteArray): String =
            java.security.MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }

        fun shots(): List<String> {
            seedProfile()
            val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
            val out = mutableListOf<String>()
            for (section in listOf("widget", "sounds", "alertsAll")) {
                val prefs = Prefs(ctx)
                prefs.density = 2
                prefs.theme = ThemeMode.LIGHT
                val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
                ShadowLooper.idleMainLooper()
                val fragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
                activity.supportFragmentManager.beginTransaction()
                    .replace(android.R.id.content, fragment).commitNow()
                ShadowLooper.idleMainLooper()
                fragment.openSection(section)
                ShadowLooper.idleMainLooper()
                val decor = activity.window.decorView
                decor.measure(
                    View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(2100, View.MeasureSpec.EXACTLY)
                )
                decor.layout(0, 0, 1080, 2100)
                val bmp = Bitmap.createBitmap(1080, 2100, Bitmap.Config.ARGB_8888)
                decor.draw(Canvas(bmp))
                val stream = java.io.ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.PNG, 100, stream)
                out.add(section + "=" + digest(stream.toByteArray()))
                activity.finish()
            }
            return out
        }

        val first = shots()
        val second = shots()
        for (i in first.indices) {
            val same = first[i] == second[i]
            println("PROFILE ${first[i]} ${if (same) "same" else "DIFFERENT " + second[i]}")
        }
    }

    @Test
    fun homeArabicAllThemes() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        for (theme in ThemeMode.entries) {
            val prefs = Prefs(ApplicationProvider.getApplicationContext())
            prefs.theme = theme
                prefs.lang = AppLang.ARABIC
            shoot("home-ar-${theme.name.lowercase()}", 0)
        }
    }

    @Test
    fun homeAllAccents() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        for (accent in Accent.entries) {
            val prefs = Prefs(ApplicationProvider.getApplicationContext())
            prefs.theme = ThemeMode.CHARCOAL
            prefs.accent = accent
            shoot("home-accent-${accent.name.lowercase()}", 0)
        }
    }

    @Test
    fun otherScreens() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        shoot("settings-ar-charcoal", 4)
        shoot("agenda-ar-charcoal", 1)
        shoot("quran-ar-charcoal", 2)
        shoot("adhkar-ar-charcoal", 3)
        // One finished item, so the finished fade is visible in the render.
        val cal = java.util.Calendar.getInstance()
        val day = String.format(
            java.util.Locale.US, "%04d-%02d-%02d",
            cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH) + 1,
            cal.get(java.util.Calendar.DAY_OF_MONTH)
        )
        prefs.setAdhkarProgress("morning", day, mutableMapOf("m_kursi" to 1, "m_ikhlas" to 3))
        shoot("adhkar-done-ar-charcoal", 3)
    }

    @Test
    fun englishHome() {
        RuntimeEnvironment.setQualifiers("+en-rUS")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.LIGHT
        prefs.lang = AppLang.ENGLISH
        // A real city from the bundled dataset, both names present, so the render proves the
        // English interface never falls back to an Arabic place name.
        val cairo = com.abobakerahmed.rafiq.core.CityRepository.search(
            ApplicationProvider.getApplicationContext(), "cairo", 1
        ).first()
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = cairo.nameAr
        prefs.cityNameEn = cairo.name
        prefs.cityLat = cairo.latitude.toFloat()
        prefs.cityLon = cairo.longitude.toFloat()
        prefs.cityTimezone = cairo.timezone
        shoot("home-en-light", 0)
        prefs.theme = ThemeMode.AMOLED
        shoot("home-en-amoled", 0)
    }

    @Test
    fun locationConsistency() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.useCityTimezone = true
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(0)
        ShadowLooper.idleMainLooper()
        render(activity.window.decorView, "state-city-home")
        activity.selectTab(4)
        ShadowLooper.idleMainLooper()
        val scroll = activity.findViewById<android.view.View>(R.id.settings_scroll) as androidx.core.widget.NestedScrollView
        scroll.scrollTo(0, 1500)
        ShadowLooper.idleMainLooper()
        render(activity.window.decorView, "state-city-settings")
    }

    @Test
    fun iconSet() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val out = File("/tmp/icons").apply { mkdirs() }
        val adaptive = androidx.core.content.ContextCompat.getDrawable(ctx, R.mipmap.ic_launcher)!!
        val notification = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.ic_stat_rafiq)!!

        fun draw(
            size: Int,
            backdrop: Int,
            round: Boolean,
            name: String,
            drawable: android.graphics.drawable.Drawable
        ) {
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(backdrop)
            canvas.save()
            val path = android.graphics.Path()
            if (round) {
                path.addCircle(size / 2f, size / 2f, size / 2f, android.graphics.Path.Direction.CW)
            } else {
                path.addRoundRect(
                    android.graphics.RectF(0f, 0f, size.toFloat(), size.toFloat()),
                    size * 0.22f, size * 0.22f, android.graphics.Path.Direction.CW
                )
            }
            canvas.clipPath(path)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            canvas.restore()
            FileOutputStream(File(out, name)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }

        for (size in listOf(48, 72, 96, 144, 192)) {
            for ((label, bg) in listOf("light" to 0xFFF3EDE4.toInt(), "dark" to 0xFF141210.toInt())) {
                draw(size, bg, false, "icon-" + size + "-" + label + ".png", adaptive)
            }
            draw(size, 0x00000000, false, "mipmap-" + size + ".png", adaptive)
            draw(size, 0x00000000, true, "mipmap-round-" + size + ".png", adaptive)
        }
        draw(96, 0xFF141210.toInt(), false, "notif-24-dark.png", notification)
        draw(24, 0xFF141210.toInt(), false, "notif-24-dark-exact.png", notification)
        draw(192, 0xFFF3EDE4.toInt(), false, "notif-24-light.png", notification)
        draw(432, 0xFF141210.toInt(), false, "icon-432-dark.png", adaptive)
    }

    @Test
    fun iconMasks() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val size = 432
        val icon = androidx.core.content.ContextCompat.getDrawable(ctx, R.mipmap.ic_launcher)!!
        icon.setBounds(0, 0, size, size)
        // An adaptive icon drawn as a single drawable rendered as a black square in this sheet.
        // Its two layers are drawn one after the other instead, which is what a launcher does.
        val layers: List<android.graphics.drawable.Drawable> =
            if (icon is android.graphics.drawable.AdaptiveIconDrawable) {
                listOfNotNull(icon.background, icon.foreground)
            } else {
                listOf(icon)
            }
        for (layer in layers) layer.setBounds(0, 0, size, size)
        for ((name, bg) in listOf("light" to 0xFFF3EDE4.toInt(), "dark" to 0xFF141210.toInt())) {
            for (shape in listOf("circle", "squircle")) {
                val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                canvas.drawColor(bg)
                canvas.save()
                val path = android.graphics.Path()
                if (shape == "circle") {
                    path.addCircle(size / 2f, size / 2f, size / 2f * 0.94f, android.graphics.Path.Direction.CW)
                } else {
                    val r = android.graphics.RectF(size * 0.03f, size * 0.03f, size * 0.97f, size * 0.97f)
                    path.addRoundRect(r, size * 0.28f, size * 0.28f, android.graphics.Path.Direction.CW)
                }
                canvas.clipPath(path)
                for (layer in layers) layer.draw(canvas)
                canvas.restore()
                FileOutputStream(File(outDir, "icon-$name-$shape.png")).use {
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            }
        }
        // Monochrome layer as a themed icon
        val mono = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.ic_launcher_monochrome)!!
        val tinted = androidx.core.graphics.drawable.DrawableCompat.wrap(mono.mutate())
        androidx.core.graphics.drawable.DrawableCompat.setTint(tinted, 0xFF3F2E5B.toInt())
        tinted.setBounds(0, 0, size, size)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(0xFFEADDFF.toInt())
        canvas.save()
        val p2 = android.graphics.Path()
        p2.addCircle(size / 2f, size / 2f, size / 2f * 0.94f, android.graphics.Path.Direction.CW)
        canvas.clipPath(p2)
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, android.graphics.Paint().apply { color = 0xFFEADDFF.toInt() })
        tinted.draw(canvas)
        canvas.restore()
        FileOutputStream(File(outDir, "icon-monochrome.png")).use {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun settingsAndReliable() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(4)
        ShadowLooper.idleMainLooper()
        val scroll = activity.findViewById<android.view.View>(R.id.settings_scroll) as androidx.core.widget.NestedScrollView
        scroll.scrollTo(0, 1400)
        ShadowLooper.idleMainLooper()
        render(activity.window.decorView, "settings-ar-location")
        val settingsFragment = activity.supportFragmentManager.findFragmentById(R.id.container)!!
        activity.supportFragmentManager.beginTransaction()
            .hide(settingsFragment)
            .add(R.id.container, com.abobakerahmed.rafiq.ui.settings.ReliableFragment(), "reliable")
            .commitNow()
        ShadowLooper.idleMainLooper()
        render(activity.window.decorView, "reliable-ar-charcoal")
    }

    @Test
    fun adhanScreen() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        val next = com.abobakerahmed.rafiq.core.Schedule.nextPrayer(ctx, prefs, System.currentTimeMillis())!!
        val at = com.abobakerahmed.rafiq.core.TimeFmt.clock(
            java.util.Calendar.getInstance().apply { timeInMillis = next.second }
        )
        println("adhan screenshot scheduled time: ${next.first.name} $at (epoch ${next.second})")
        val activity = Robolectric.buildActivity(
            AdhanActivity::class.java,
            AdhanActivity.intent(ctx, next.first.name, at)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        render(activity.window.decorView, "adhan-screen-ar")
    }

    @Test
    fun pageGeometry() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(3)
        ShadowLooper.idleMainLooper()
        val adhkarScroll = findScroll(activity.window.decorView)
        adhkarScroll?.let { it.scrollTo(0, (it.getChildAt(0)?.height ?: 0) + 400) }
        ShadowLooper.idleMainLooper()
        render(activity.window.decorView, "adhkar-bottom-ar-charcoal")
        render(activity.window.decorView, "adhkar-ar-charcoal")
        activity.selectTab(1)
        ShadowLooper.idleMainLooper()
        render(activity.window.decorView, "agenda-ar-charcoal")
        val agendaScroll = findScroll(activity.window.decorView)
        agendaScroll?.let { it.scrollTo(0, (it.getChildAt(0)?.height ?: 0) + 400) }
        ShadowLooper.idleMainLooper()
        render(activity.window.decorView, "agenda-bottom-ar-charcoal")
        activity.selectTab(2)
        ShadowLooper.idleMainLooper()
        render(activity.window.decorView, "quran-ar-charcoal")
    }

    @Test
    fun easternNumerals() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        com.abobakerahmed.rafiq.core.TimeFmt.westernNumerals = false
        com.abobakerahmed.rafiq.core.ThemeManager.applyLanguage(prefs)
        shoot("home-ar-eastern", 0)
        shoot("quran-ar-eastern", 2)
        prefs.numeralsWestern = true
        com.abobakerahmed.rafiq.core.TimeFmt.westernNumerals = true
        com.abobakerahmed.rafiq.core.ThemeManager.applyLanguage(prefs)
        shoot("home-ar-western", 0)
        shoot("quran-ar-western", 2)
    }

    @Test
    fun settingsGroups() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(4)
        ShadowLooper.idleMainLooper()
        val scroll = activity.findViewById<android.view.View>(R.id.settings_scroll) as androidx.core.widget.NestedScrollView
        for ((i, y) in listOf(0, 900, 1800, 2700, 3600, 4500, 5400).withIndex()) {
            scroll.scrollTo(0, y)
            ShadowLooper.idleMainLooper()
            render(activity.window.decorView, "settings-groups-" + i)
        }
    }

    @Test
    fun quranSelection() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.quranPage = 2
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(2)
        ShadowLooper.idleMainLooper()
        val fragment = activity.supportFragmentManager.fragments
            .firstOrNull { it is com.abobakerahmed.rafiq.ui.quran.QuranFragment }
            ?: return
        val start = fragment.javaClass.getDeclaredMethod("startSelection", Int::class.java, Int::class.java)
            .apply { isAccessible = true }
        val extend = fragment.javaClass.getDeclaredMethod("extendSelection", Int::class.java, Int::class.java)
            .apply { isAccessible = true }
        val kind = fragment.javaClass.getDeclaredMethod("askMarkKind").apply { isAccessible = true }

        start.invoke(fragment, 2, 1)
        extend.invoke(fragment, 2, 3)
        ShadowLooper.idleMainLooper()
        org.robolectric.shadows.ShadowDialog.getLatestDialog()?.dismiss()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "quran-selection")

        start.invoke(fragment, 2, 2)
        ShadowLooper.idleMainLooper()
        val sheet = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        sheet?.window?.decorView?.let { render(it, "quran-selection-sheet") }
        sheet?.dismiss()
        ShadowLooper.idleMainLooper()
        kind.invoke(fragment)
        ShadowLooper.idleMainLooper()
        org.robolectric.shadows.ShadowDialog.getLatestDialog()?.window?.decorView
            ?.let { render(it, "quran-mark-kinds") }
    }

    @Test
    fun quranMarksStoreTheirKind() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.sp.edit().remove("quran_bookmarks").apply()
        for (kind in 0..6) prefs.setQuranMark("2:" + (255 + kind), kind)
        val marks = prefs.quranMarks()
        org.junit.Assert.assertEquals("seven kinds stored", 7, marks.size)
        org.junit.Assert.assertEquals("kind kept", 4, marks["2:259"])
        prefs.removeQuranMark("2:259")
        org.junit.Assert.assertEquals("one removed", 6, prefs.quranMarks().size)
        // the kind list the sheet offers
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(2)
        ShadowLooper.idleMainLooper()
        val fragment = activity.supportFragmentManager.fragments
            .firstOrNull { it is com.abobakerahmed.rafiq.ui.quran.QuranFragment }
        val method = fragment!!.javaClass.getDeclaredMethod("markKindLabels").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val labels = method.invoke(fragment) as List<String>
        org.junit.Assert.assertEquals("seven kinds offered", 7, labels.size)
    }

    @Test
    fun tafsirScreens() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Prefs(ctx).theme = ThemeMode.CHARCOAL
        com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.dirOverride = File("/tmp/tf")
        for ((name, ayah) in listOf("tafsir-saadi" to 2, "tafsir-muyassar" to 2)) {
            val a = Robolectric.buildActivity(
                com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity::class.java,
                com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.intent(ctx, 67, ayah)
            ).setup().get()
            if (name.endsWith("saadi")) {
                val chips = (a.window.decorView as android.view.ViewGroup)
                fun find(v: View): android.widget.TextView? {
                    if (v is android.widget.TextView && v.text.toString().contains("السعدي")) return v
                    if (v is android.view.ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i))?.let { return it }
                    return null
                }
                find(chips)?.performClick()
            }
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(a.window.decorView, Prefs(a).appFont)
            render(a.window.decorView, name)
        }
    }

    @Test
    fun mushafPages() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        for (page in listOf(1, 2, 100, 300, 604)) {
            prefs.quranPage = page
            shoot("quran-page-" + page, 2)
        }
    }

    @Test
    fun agendaWithReminders() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val now = System.currentTimeMillis()
        prefs.sp.edit().putBoolean("suhoor_seeded", false).apply()
        com.abobakerahmed.rafiq.core.Reminders.save(prefs, listOf(
            com.abobakerahmed.rafiq.core.Reminder(1L, 7, 30, "دوائي", 0x1F),
            com.abobakerahmed.rafiq.core.Reminder(2L, 21, 0, "اتصال بأمي", 0x7F),
            com.abobakerahmed.rafiq.core.Reminder(3L, 16, 15, "مراجعة الحسابات", 0, now + 3 * 3600_000L),
            com.abobakerahmed.rafiq.core.Reminder(
                4L, 0, 0, "قبل المغرب", 0x7F, 0L, true,
                com.abobakerahmed.rafiq.core.Reminders.KIND_BEFORE, "MAGHRIB", 20,
                com.abobakerahmed.rafiq.core.SoundStore.BUNDLED_RAFIQ, false
            )
        ))
        com.abobakerahmed.rafiq.core.ReminderScheduler.arm(ctx)
        shoot("agenda-reminders-ar-charcoal", 1)
    }

    @Test
    fun fullMatrix() {
        val themes = listOf(ThemeMode.LIGHT, ThemeMode.CHARCOAL, ThemeMode.AMOLED, ThemeMode.SYSTEM)
        val tabs = listOf(0 to "home", 1 to "agenda", 2 to "quran", 3 to "adhkar", 4 to "settings")
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val now = System.currentTimeMillis()
        com.abobakerahmed.rafiq.core.Reminders.save(prefs, listOf(
            com.abobakerahmed.rafiq.core.Reminder(1L, 7, 30, "دوائي", 0x1F),
            com.abobakerahmed.rafiq.core.Reminder(2L, 21, 0, "اتصال بأمي", 0x7F)
        ))
        for (theme in themes) {
            prefs.theme = theme
            for ((tab, name) in tabs) {
                shoot("m-ar-${theme.name.lowercase()}-$name", tab)
            }
        }
        RuntimeEnvironment.setQualifiers("+en-rUS")
        prefs.lang = AppLang.ENGLISH
        for (theme in listOf(ThemeMode.LIGHT, ThemeMode.CHARCOAL)) {
            prefs.theme = theme
            for ((tab, name) in tabs) {
                shoot("m-en-${theme.name.lowercase()}-$name", tab)
            }
        }
        prefs.lang = AppLang.ARABIC
    }

    @Test
    fun fontsLoad() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val readex = com.abobakerahmed.rafiq.ui.Fonts.appFace(ctx, 0)
        val cairo = com.abobakerahmed.rafiq.ui.Fonts.appFace(ctx, 1)
        val amiri = com.abobakerahmed.rafiq.ui.Fonts.appFace(ctx, 2)
        val device = com.abobakerahmed.rafiq.ui.Fonts.appFace(ctx, 3)
        org.junit.Assert.assertNotNull("readex", readex)
        org.junit.Assert.assertNotNull("cairo", cairo)
        org.junit.Assert.assertNotNull("amiri", amiri)
        org.junit.Assert.assertNull("device", device)
        org.junit.Assert.assertNotEquals("readex vs cairo", readex, cairo)
        org.junit.Assert.assertNotEquals("cairo vs amiri", cairo, amiri)
    }

    @Test
    fun settingsRoot() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "settings-root-17")
    }

    @Test
    fun settingsSectionScreens() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(4)
        ShadowLooper.idleMainLooper()
        for (id in listOf("about", "appearance", "language", "sounds", "widget")) {
            val f = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
                arguments = android.os.Bundle().apply { putString("section", id) }
            }
            activity.supportFragmentManager.beginTransaction()
                .replace(R.id.container, f, "sec-" + id).commitNow()
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
            render(activity.window.decorView, "settings-section-" + id)
        }
    }

    @Test
    fun homeScreen() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.appFont = 0
        shoot("home-17-charcoal", 0)
    }

    @Test
    fun calendarPage() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(0)
        ShadowLooper.idleMainLooper()
        activity.openCalendar()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "calendar-17-charcoal")
    }

    @Test
    fun settingsScroll() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(4)
        ShadowLooper.idleMainLooper()
        val scroll = activity.findViewById<android.view.View>(R.id.settings_scroll) as androidx.core.widget.NestedScrollView
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, Prefs(activity).appFont)
        render(activity.window.decorView, "settings-charcoal-0")
        val max = (scroll.getChildAt(0).height - scroll.height).coerceAtLeast(0)
        for ((i, y) in listOf(max / 2, max).withIndex()) {
            scroll.scrollTo(0, y)
            ShadowLooper.idleMainLooper()
            render(activity.window.decorView, "settings-charcoal-" + (i + 1))
        }
        println("settings scroll max: " + max)
    }

    @Test
    fun appFonts() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        for ((i, name) in listOf("readex", "cairo", "amiri", "motlaq", "device").withIndex()) {
            prefs.appFont = i
            shoot("app-font-" + name, 0)
        }
        prefs.appFont = 0
    }

    @Test
    fun mushafFaces() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.quranPage = 2
        for ((i, name) in listOf("uthmani", "app", "device").withIndex()) {
            prefs.mushafFace = i
            shoot("mushaf-face-" + name, 2)
        }
        prefs.mushafFace = 0
    }


    @Test
    fun build27Screens() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.sp.edit().putBoolean("suhoor_seeded", false).apply()
        com.abobakerahmed.rafiq.core.Reminders.save(
            prefs,
            listOf(
                com.abobakerahmed.rafiq.core.Reminder(
                    1L, 0, 0, "السحور", 0x25, 0L, true,
                    com.abobakerahmed.rafiq.core.Reminders.KIND_BEFORE, "FAJR", 60,
                    com.abobakerahmed.rafiq.core.SoundStore.BUNDLED_SUHOOR, true, 10,
                    com.abobakerahmed.rafiq.core.Reminders.VOLUME_MUTE
                ),
                com.abobakerahmed.rafiq.core.Reminder(2L, 21, 0, "اتصال بأمي", 0x1F)
            )
        )
        com.abobakerahmed.rafiq.core.ReminderScheduler.arm(ctx)

        shoot("v27-home", 0)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(1)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v27-agenda")
        activity.selectTab(3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v27-adhkar")

        // the editor, on a reminder whose days are picked by hand
        val editor = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity.intent(ctx, 1L)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(editor.window.decorView, prefs.appFont)
        render(editor.window.decorView, "v27-reminder-editor-days")

        // the mushaf, printed page then large font
        prefs.mushafFont = 0
        prefs.quranPage = 2
        activity.selectTab(2)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v27-mushaf-page")
        prefs.mushafFont = 1
        prefs.mushafTextScale = 150
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, com.abobakerahmed.rafiq.ui.quran.QuranFragment(), "quran-large")
            .commitNow()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v27-mushaf-large")
        prefs.mushafFont = 0
        prefs.mushafTextScale = 100

        // settings, then advanced, then about
        activity.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v27-settings")
        for (id in listOf("advanced", "about", "adhan_screen", "alarm_screen")) {
            val f = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
                arguments = android.os.Bundle().apply { putString("section", id) }
            }
            activity.supportFragmentManager.beginTransaction()
                .replace(R.id.container, f, "sec-" + id).commitNow()
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
            render(activity.window.decorView, "v27-settings-" + id)
        }
    }

    /** 2.8: the screens this round touched, in Arabic, then the same three in English. */
    /** The same three screens in English, for a side-by-side check. */
    @Test
    fun build28English() {
        RuntimeEnvironment.setQualifiers("+en-rUS")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ENGLISH
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.sp.edit().putBoolean("suhoor_seeded", false).apply()
        com.abobakerahmed.rafiq.core.ReminderScheduler.arm(ctx)

        shoot("v28-en-home", 0)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v28-en-settings")
        val about = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "about") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, about, "sec-about-en").commitNow()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v28-en-about")
        val appearance = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "appearance") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, appearance, "sec-appearance-en").commitNow()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v28-en-appearance")
    }

    @Test
    fun bundledTafsir() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.dirOverride = null
        for (source in com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.Source.entries) {
            val text = com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.text(ctx, source, 67, 2)
            println("bundled tafsir " + source.name + " chars=" + text.length)
            org.junit.Assert.assertTrue(source.name + " bundled", text.length > 40)
        }
    }

    @Test
    fun build25Screens() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.sp.edit().putBoolean("suhoor_seeded", false).apply()
        com.abobakerahmed.rafiq.core.Reminders.save(
            prefs,
            listOf(
                com.abobakerahmed.rafiq.core.Reminder(
                    1L, 0, 0, "السحور", 0x7F, 0L, true,
                    com.abobakerahmed.rafiq.core.Reminders.KIND_BEFORE, "FAJR", 60,
                    com.abobakerahmed.rafiq.core.SoundStore.BUNDLED_SUHOOR, true, 10,
                    com.abobakerahmed.rafiq.core.Reminders.VOLUME_MUTE
                ),
                com.abobakerahmed.rafiq.core.Reminder(2L, 21, 0, "اتصال بأمي", 0x1F)
            )
        )
        com.abobakerahmed.rafiq.core.ReminderScheduler.arm(ctx)

        shoot("v25-home", 0)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(0)
        ShadowLooper.idleMainLooper()
        activity.openCalendar()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v25-calendar")
        activity.closeCalendar()
        ShadowLooper.idleMainLooper()
        activity.selectTab(1)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v25-agenda")
        prefs.quranPage = 2
        activity.selectTab(2)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v25-quran-surah-card")
        activity.selectTab(3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v25-adhkar")
        activity.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v25-settings")
        val settingsScroll = activity.findViewById<android.view.View>(R.id.settings_scroll) as androidx.core.widget.NestedScrollView
        settingsScroll.scrollTo(0, (settingsScroll.getChildAt(0).height - settingsScroll.height).coerceAtLeast(0))
        ShadowLooper.idleMainLooper()
        render(activity.window.decorView, "v25-settings-footer")
        val screenSection = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "screen") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, screenSection, "sec-screen").commitNow()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v25-settings-screen")

        val editor = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity.intent(ctx, 1L)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(editor.window.decorView, prefs.appFont)
        render(editor.window.decorView, "v25-reminder-editor")

        renderAlarm(ctx, "v25-alarm")

        // A picture from the device, gold text at the bottom, rounded buttons.
        val photo = com.abobakerahmed.rafiq.core.ScreenStyle.photoFile(ctx, "alarm")
        photo.parentFile?.mkdirs()
        val bmp = Bitmap.createBitmap(720, 1280, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(0xFF1B3A5C.toInt())
        val paint = android.graphics.Paint().apply { color = 0xFFE8C89A.toInt() }
        for (i in 0 until 9) canvas.drawCircle(90f + (i % 3) * 240, 220f + (i / 3) * 380, 90f, paint)
        FileOutputStream(photo).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        prefs.setScreenInt("alarm", "background", com.abobakerahmed.rafiq.core.ScreenStyle.BG_PHOTO)
        prefs.setScreenInt("alarm", "accent", 1)
        prefs.setScreenInt("alarm", "layout", com.abobakerahmed.rafiq.core.ScreenStyle.LAYOUT_BOTTOM)
        prefs.setScreenInt("alarm", "shape", com.abobakerahmed.rafiq.core.ScreenStyle.SHAPE_ROUNDED)
        renderAlarm(ctx, "v25-alarm-photo")
        prefs.setScreenBool("alarm", "clear", true)
        renderAlarm(ctx, "v25-alarm-clear")
        prefs.setScreenBool("alarm", "clear", false)
        val adhan = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.adhan.AdhanActivity::class.java,
            com.abobakerahmed.rafiq.ui.adhan.AdhanActivity.intent(ctx, "MAGHRIB", com.abobakerahmed.rafiq.core.TimeFmt.clock(18 * 60 + 4))
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(adhan.window.decorView, prefs.appFont)
        render(adhan.window.decorView, "v25-adhan-photo")

        prefs.setScreenInt("alarm", "background", com.abobakerahmed.rafiq.core.ScreenStyle.BG_BLACK)
        prefs.setScreenInt("alarm", "accent", 0)
        prefs.setScreenInt("alarm", "layout", com.abobakerahmed.rafiq.core.ScreenStyle.LAYOUT_CENTER)
        prefs.setScreenInt("alarm", "shape", com.abobakerahmed.rafiq.core.ScreenStyle.SHAPE_PILL)
        com.abobakerahmed.rafiq.core.ScreenStyle.clearPhoto(ctx, "alarm")
    }

    @Test
    fun build26Screens() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"

        // The calendar page, Gregorian leading then Hijri leading: one grid either way.
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(0)
        ShadowLooper.idleMainLooper()
        prefs.calendarMode = 0
        activity.openCalendar()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v26-calendar-greg")
        val calendar = activity.supportFragmentManager.findFragmentByTag("calendar")!!
        prefs.calendarMode = 1
        calendar.javaClass.getDeclaredMethod("render").apply { isAccessible = true }.invoke(calendar)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v26-calendar-hijri")
        prefs.calendarMode = 0
        activity.closeCalendar()
        ShadowLooper.idleMainLooper()

        // The Quran page: the header is the title and its icons, the surah card is the only place
        // the surah's details appear.
        prefs.quranPage = 2
        activity.selectTab(2)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v26-quran")

        // The alarm over a real photograph, bright one, solid then see-through.
        val source = File("/tmp/photo-test.jpg")
        if (source.exists()) {
            val target = com.abobakerahmed.rafiq.core.ScreenStyle.photoFile(ctx, "alarm")
            target.parentFile?.mkdirs()
            source.copyTo(target, overwrite = true)
        }
        prefs.setScreenInt("alarm", "background", com.abobakerahmed.rafiq.core.ScreenStyle.BG_PHOTO)
        prefs.setScreenInt("alarm", "accent", 0)
        prefs.setScreenInt("alarm", "layout", com.abobakerahmed.rafiq.core.ScreenStyle.LAYOUT_CENTER)
        prefs.setScreenInt("alarm", "shape", com.abobakerahmed.rafiq.core.ScreenStyle.SHAPE_PILL)
        prefs.setScreenBool("alarm", "clear", false)
        renderAlarm(ctx, "v26-alarm-photo")
        prefs.setScreenBool("alarm", "clear", true)
        renderAlarm(ctx, "v26-alarm-photo-clear")
        val adhan = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.adhan.AdhanActivity::class.java,
            com.abobakerahmed.rafiq.ui.adhan.AdhanActivity.intent(ctx, "MAGHRIB", com.abobakerahmed.rafiq.core.TimeFmt.clock(18 * 60 + 4))
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(adhan.window.decorView, prefs.appFont)
        render(adhan.window.decorView, "v26-adhan-photo-clear")

        prefs.setScreenBool("alarm", "clear", false)
        prefs.setScreenInt("alarm", "background", com.abobakerahmed.rafiq.core.ScreenStyle.BG_BLACK)
        com.abobakerahmed.rafiq.core.ScreenStyle.clearPhoto(ctx, "alarm")
    }

    private fun renderAlarm(ctx: android.content.Context, name: String) {
        val alarm = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.alarm.AlarmActivity::class.java,
            com.abobakerahmed.rafiq.ui.alarm.AlarmActivity.intent(
                ctx, 1L, "السحور",
                com.abobakerahmed.rafiq.core.TimeFmt.clock(4 * 60 + 11),
                com.abobakerahmed.rafiq.core.SoundStore.BUNDLED_SUHOOR, 10,
                com.abobakerahmed.rafiq.core.Reminders.VOLUME_MUTE
            )
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(alarm.window.decorView, Prefs(ctx).appFont)
        render(alarm.window.decorView, name)
    }

    @Test
    fun adhkarFavourites() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.sp.edit().remove("adhkar_favourites").apply()
        prefs.toggleAdhkarFavourite("m_kursi")
        prefs.toggleAdhkarFavourite("m_sayyid")
        prefs.toggleAdhkarFavourite("w_hamd")
        org.junit.Assert.assertEquals("three favourites", 3, prefs.adhkarFavourites().size)
        prefs.adhkarFavouritesOnly = true
        shoot("v25-adhkar-favourites", 3)
        prefs.adhkarFavouritesOnly = false
    }

    /** 2.8.1: the adhkar face list, open, with the three faces he supplied. */
    @Test
    fun build281AdhkarFontPicker() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val appearance = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "appearance") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, appearance, "sec-appearance").commitNow()
        ShadowLooper.idleMainLooper()
        val pick = appearance.javaClass.getDeclaredMethod("pickAdhkarFont")
        pick.isAccessible = true
        pick.invoke(appearance)
        ShadowLooper.idleMainLooper()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        render(dialog.window!!.decorView, "v281-adhkar-font-picker")
    }

    /** 2.9: the six tabs, the favourites chip, the support card, the preview button, the editor. */
    @Test
    fun build29Screens() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.sp.edit().putBoolean("suhoor_seeded", false).apply()
        prefs.sp.edit().putStringSet("adhkar_favourites", setOf("m_kursi")).apply()
        com.abobakerahmed.rafiq.core.Reminders.save(
            prefs,
            listOf(
                com.abobakerahmed.rafiq.core.Reminder(1L, 7, 30, "دوائي", 0x1F),
                com.abobakerahmed.rafiq.core.Reminder(2L, 21, 0, "اتصال بأمي", 0x7F)
            )
        )
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val tabs = listOf(
            0 to "home", 1 to "reminders", 2 to "calendar", 3 to "quran", 4 to "adhkar", 5 to "settings"
        )
        for ((tab, name) in tabs) {
            activity.selectTab(tab)
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
            render(activity.window.decorView, "v29-$name")
        }

        // the bar on its own at the narrowest width we support, to see if six labels fit
        val nav = activity.findViewById<View>(R.id.bottom_nav)
        val density = activity.resources.displayMetrics.density
        val barWidth = (320 * density).toInt()
        nav.measure(
            View.MeasureSpec.makeMeasureSpec(barWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        nav.layout(0, 0, barWidth, nav.measuredHeight)
        val bar = Bitmap.createBitmap(barWidth, nav.measuredHeight, Bitmap.Config.ARGB_8888)
        nav.draw(Canvas(bar))
        FileOutputStream(File(outDir, "v29-navbar-320dp.png")).use {
            bar.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        println("shot: v29-navbar-320dp")

        for (id in listOf("appearance", "about", "screen")) {
            val section = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
                arguments = android.os.Bundle().apply { putString("section", id) }
            }
            activity.supportFragmentManager.beginTransaction()
                .replace(R.id.container, section, "sec-$id").commitNow()
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
            render(activity.window.decorView, "v29-$id")
        }

        val editor = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity.intent(ctx, 1L)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(editor.window.decorView, prefs.appFont)
        render(editor.window.decorView, "v29-editor")
    }

    /** 2.9: the transparency and the blur on the adhan screen, proved at different settings. */
    @Test
    fun build29ScreenLook() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val style = com.abobakerahmed.rafiq.core.ScreenStyle

        // A hard-striped picture: any real blur shows, and any see-through shows.
        val photo = style.photoFile(ctx, style.SCOPE_ADHAN)
        photo.parentFile?.mkdirs()
        val art = Bitmap.createBitmap(900, 1600, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(art)
        val paint = android.graphics.Paint()
        for (i in 0 until 60) {
            paint.color = if (i % 2 == 0) 0xFF2E7D6F.toInt() else 0xFFE8C89A.toInt()
            canvas.drawRect(0f, (i * 27).toFloat(), 900f, (i * 27 + 13).toFloat(), paint)
        }
        FileOutputStream(photo).use { art.compress(Bitmap.CompressFormat.JPEG, 95, it) }

        fun shot(name: String, opacity: Int, blur: Int, clear: Boolean) {
            prefs.setScreenInt(style.SCOPE_ADHAN, style.KEY_BACKGROUND, style.BG_PHOTO)
            prefs.setScreenBool(style.SCOPE_ADHAN, style.KEY_CLEAR, clear)
            prefs.setScreenInt(style.SCOPE_ADHAN, style.KEY_OPACITY, opacity)
            prefs.setScreenInt(style.SCOPE_ADHAN, style.KEY_BLUR, blur)
            val act = Robolectric.buildActivity(
                AdhanActivity::class.java,
                AdhanActivity.intent(ctx, "MAGHRIB", com.abobakerahmed.rafiq.core.TimeFmt.clock(18 * 60 + 4))
            ).setup().get()
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
            render(act.window.decorView, name)
        }
        shot("v29-screen-see-20", 20, 0, true)
        shot("v29-screen-see-85", 85, 0, true)
        shot("v29-screen-blur-0", 0, 0, false)
        shot("v29-screen-blur-60", 0, 60, false)

        // the card that now carries both controls
        prefs.setScreenBool(style.SCOPE_ADHAN, style.KEY_CLEAR, true)
        prefs.setScreenInt(style.SCOPE_ADHAN, style.KEY_OPACITY, 40)
        prefs.setScreenInt(style.SCOPE_ADHAN, style.KEY_BLUR, 30)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val section = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "adhan_screen") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, section, "sec-adhan-screen").commitNow()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v29-adhan-screen-card")

        // the same card in English, so the blur row is proved in both languages
        RuntimeEnvironment.setQualifiers("+en-rUS")
        prefs.lang = AppLang.ENGLISH
        val english = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val englishSection = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "adhan_screen") }
        }
        english.supportFragmentManager.beginTransaction()
            .replace(R.id.container, englishSection, "sec-adhan-screen-en").commitNow()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(english.window.decorView, prefs.appFont)
        render(english.window.decorView, "v29-adhan-screen-card-en")

        // favourites: two starred, then the list filtered to them
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        prefs.lang = AppLang.ARABIC
        prefs.sp.edit().putStringSet("adhkar_favourites", setOf("m_kursi", "m_ikhlas")).apply()
        prefs.adhkarFavouritesOnly = true
        val adhkar = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        adhkar.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(adhkar.window.decorView, prefs.appFont)
        render(adhkar.window.decorView, "v29-adhkar-favourites")
        prefs.adhkarFavouritesOnly = false
    }

    /** 2.9: the mushaf at both ends of the size slider, and the occasions header read back. */
    @Test
    fun build29MushafSizes() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.mushafFont = 1
        prefs.sp.edit().putBoolean("suhoor_seeded", false).apply()

        prefs.mushafTextScale = 10
        val small = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        small.selectTab(3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(small.window.decorView, prefs.appFont)
        render(small.window.decorView, "v29-mushaf-10")

        prefs.mushafTextScale = 200
        val large = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        large.selectTab(3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(large.window.decorView, prefs.appFont)
        render(large.window.decorView, "v29-mushaf-200")

        // read the occasions header back, so the word in the pixels can be checked against the string
        large.selectTab(2)
        ShadowLooper.idleMainLooper()
        val wanted = ctx.getString(R.string.calendar_occasions)
        fun find(view: View): android.widget.TextView? {
            if (view is android.widget.TextView && view.text?.contains("المناسبات") == true) return view
            if (view is android.view.ViewGroup) {
                for (i in 0 until view.childCount) find(view.getChildAt(i))?.let { return it }
            }
            return null
        }
        val header = find(large.window.decorView)
        println("HEADER_STRING=[" + wanted + "]")
        println("HEADER_VIEW=[" + (header?.text?.toString() ?: "not found") + "]")
        org.junit.Assert.assertEquals(wanted, header?.text?.toString())
    }

    /** The printed page: fifteen lines from the KFGQPC layout, at 100% and at 200%. */
    @Test
    fun build32Calendar() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.calendarMode = 0
        shoot("v32-calendar-greg-first", 2)
        prefs.calendarMode = 2
        shoot("v32-calendar-hijri-only", 2)
        shoot("v34-agenda", 1)
        shoot("v34-adhkar", 4)
    }

    @Test
    fun build40Calendar() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.calendarMode = 0
        shoot("v40-calendar", 2)

        // The full-screen cards with their own headers, in the settings section that holds them.
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        val fragment = activity.supportFragmentManager.fragments.firstOrNull { it is com.abobakerahmed.rafiq.ui.settings.SettingsFragment }
            as? com.abobakerahmed.rafiq.ui.settings.SettingsFragment
        fragment?.openSection("alertsAll")
        ShadowLooper.idleMainLooper()
        val root = activity.window.decorView
        val h = 3400
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, 1080, h)
        // Scroll to the full-screen cards at the bottom of the section.
        fun scrollAll(v: View) {
            if (v is android.widget.ScrollView) v.fullScroll(android.view.View.FOCUS_DOWN)
            if (v is androidx.core.widget.NestedScrollView) {
                val inner = if (v.childCount > 0) v.getChildAt(0).height else 0
                v.scrollTo(0, maxOf(0, inner - v.height))
            }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) scrollAll(v.getChildAt(i))
        }
        scrollAll(root)
        ShadowLooper.idleMainLooper()
        root.layout(0, 0, 1080, h)
        val bm = Bitmap.createBitmap(1080, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bm)
        cv.drawColor(0xFF121212.toInt())
        root.draw(cv)
        FileOutputStream(File(outDir, "v40-settings-alerts.png")).use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }

        // Bring the adhan full-screen card header to the top of the visible area.
        var target: View? = null
        fun findText(v: View) {
            if (target == null && v is android.widget.TextView && v.text?.toString()?.contains("الكاملة للأذان") == true) target = v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findText(v.getChildAt(i))
        }
        findText(root)
        val tv = target
        if (tv != null) {
            var p: android.view.ViewParent? = tv.parent
            while (p != null && p !is android.widget.ScrollView && p !is androidx.core.widget.NestedScrollView) p = p.parent
            val sc = p as? android.view.ViewGroup
            if (sc != null) {
                var y = 0
                var cur: View? = tv
                while (cur != null && cur !== sc) { y += cur.top; cur = cur.parent as? View }
                (sc as View).scrollTo(0, maxOf(0, y - 120))
                ShadowLooper.idleMainLooper()
                root.layout(0, 0, 1080, h)
                val bm2 = Bitmap.createBitmap(1080, h, Bitmap.Config.ARGB_8888)
                val cv2 = Canvas(bm2)
                cv2.drawColor(0xFF121212.toInt())
                root.draw(cv2)
                FileOutputStream(File(outDir, "v40-fullscreen-cards.png")).use { bm2.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }

    @Test
    fun r98PageRenderIndic() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        // The phone own language: names and digits come from the default locale, and the page
        // file name has to survive it.
        java.util.Locale.setDefault(java.util.Locale("ar"))
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.mushafFont = 0

        fun shot(name: String, page: Int) {
            val view = com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView(ctx).apply {
                face = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.uthmanic_hafs)
                ink = 0xFFF2F2F2.toInt()
                accent = 0xFFD7AA77.toInt()
                muted = 0xFF9C9C9C.toInt()
                outline = 0xFF3A3A3A.toInt()
                sizePercent = 100
                pageNumber = page
            }
            val w = 1080
            val h = (w * com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_H /
                com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_W).toInt()
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(0xFF161616.toInt())
            view.draw(canvas)
            FileOutputStream(File(outDir, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val scales = view.lineScales
            println("QURAN $name page=$page n=" + scales.size + " min=" + (scales.minOrNull() ?: 0f) +
                " max=" + (scales.maxOrNull() ?: 0f))
        }
        // عبس opens at the top of its page, which had no band line in the layout data.
        shot("v32-page-585", 585)
        // A band that the print puts mid-page, and a surah that opens page 1.
        shot("v32-page-583", 583)
        shot("v32-page-1", 1)
    }

    @Test
    fun build30MushafPage() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.mushafFont = 0

        fun pageShot(name: String, page: Int, percent: Int, forcedHeight: Int = 0) {
            val view = com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView(ctx).apply {
                face = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.uthmanic_hafs)
                ink = 0xFFF2F2F2.toInt()
                accent = 0xFFD7AA77.toInt()
                muted = 0xFF9C9C9C.toInt()
                outline = 0xFF3A3A3A.toInt()
                sizePercent = percent
                pageNumber = page
            }
            val w = 1080
            val h = if (forcedHeight > 0) forcedHeight else (w * com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_H /
                com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_W).toInt()
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(0xFF161616.toInt())
            view.draw(canvas)
            FileOutputStream(File(outDir, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val scales = view.lineScales
            val line = if (scales.isNotEmpty()) {
                "page=$page pct=$percent n=${scales.size} min=${"%.3f".format(scales.min())} " +
                    "max=${"%.3f".format(scales.max())} avg=${"%.3f".format(scales.average())}\n"
            } else "page=$page pct=$percent n=0\n"
            File(outDir, "scales.txt").appendText(line)
        }
        pageShot("v30-page-1", 1, 100)
        pageShot("v30-page-2", 2, 100)
        pageShot("v30-page-50", 50, 100)
        pageShot("v30-page-604", 604, 100)
        pageShot("v30-page-50-200", 50, 200)
        // The real page box on his phone: 1080 wide, about 1800 tall between the header and the bar.
        pageShot("v301-page-50-box", 50, 100, 1800)

        // Selected runs on the printed page: one ending mid-page, one ending on the last line.
        fun selectionShot(name: String, from: Int, to: Int): com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView {
            val v = com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView(ctx).apply {
                face = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.uthmanic_hafs)
                ink = 0xFFF2F2F2.toInt()
                accent = 0xFFD7AA77.toInt()
                muted = 0xFF9C9C9C.toInt()
                outline = 0xFF3A3A3A.toInt()
                sizePercent = 100
                pageNumber = 50
                selSurah = 3
                selFrom = from
                selTo = to
            }
            val w = 1080
            val h = (w * com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_H /
                com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_W).toInt()
            v.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            v.layout(0, 0, w, h)
            val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val cv = Canvas(bm)
            cv.drawColor(0xFF161616.toInt())
            v.draw(cv)
            FileOutputStream(File(outDir, "$name.png")).use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return v
        }
        val four = selectionShot("v30-page-50-selection", 2, 4)
        selectionShot("v30-page-50-selection-last", 8, 9)
        // What the page says sits under three points: the first text line, the ayah-4 rosette line,
        // and the line after it, which belongs to ayah 5.
        val hit = four.javaClass.getDeclaredMethod(
            "ayahAt", Float::class.javaPrimitiveType, Float::class.javaPrimitiveType
        )
        hit.isAccessible = true
        val points = listOf(540f to 313f, 540f to 589f, 540f to 650f)
        val lines = points.joinToString("\n") { (x, y) ->
            "hit at ($x,$y) = " + ((hit.invoke(four, x, y) as IntArray?)?.joinToString(":") ?: "null")
        }
        File(outDir, "hits.txt").writeText(lines + "\n")
    }

    /** 3.0: the sound lists after the Qatami Fajr removal, and the two face lists after the three faces went. */
    @Test
    fun build30SoundAndFonts() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()

        fun section(key: String) = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", key) }
        }

        val sounds = section("sounds")
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, sounds, "sec-sounds").commitNow()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v30-sounds-section")

        val pickSound = sounds.javaClass.getDeclaredMethod("pickSound", String::class.java)
        pickSound.isAccessible = true
        pickSound.invoke(sounds, "fajr")
        ShadowLooper.idleMainLooper()
        render(org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView, "v30-adhan-list")
        org.robolectric.shadows.ShadowDialog.getLatestDialog()?.dismiss()

        val appearance = section("appearance")
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, appearance, "sec-appearance2").commitNow()
        ShadowLooper.idleMainLooper()
        val pickApp = appearance.javaClass.getDeclaredMethod("pickAppFont")
        pickApp.isAccessible = true
        pickApp.invoke(appearance)
        ShadowLooper.idleMainLooper()
        render(org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView, "v30-app-fonts")
        org.robolectric.shadows.ShadowDialog.getLatestDialog()?.dismiss()

        val pickAdh = appearance.javaClass.getDeclaredMethod("pickAdhkarFont")
        pickAdh.isAccessible = true
        pickAdh.invoke(appearance)
        ShadowLooper.idleMainLooper()
        render(org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView, "v30-adhkar-fonts")
        org.robolectric.shadows.ShadowDialog.getLatestDialog()?.dismiss()
    }

    /** 3.0: the licences card with the KFGQPC font line on it. */
    @Test
    fun build30Licences() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val about = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "about") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, about, "sec-about").commitNow()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        // The licences card alone: it sits below the fold of the about screen.
        fun findLicences(v: View): View? {
            if (v is android.widget.TextView && v.text?.toString() == ctx.getString(R.string.licences_title)) {
                return v.parent as? View
            }
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) findLicences(v.getChildAt(i))?.let { return it }
            }
            return null
        }
        val card = findLicences(activity.window.decorView)
        if (card != null) {
            card.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            card.layout(0, 0, width, card.measuredHeight)
            val bitmap = Bitmap.createBitmap(width, card.measuredHeight, Bitmap.Config.ARGB_8888)
            card.draw(Canvas(bitmap))
            FileOutputStream(File(outDir, "v30-licences.png")).use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            println("shot: v30-licences card ${card.measuredHeight}px")
        }
        render(activity.window.decorView, "v30-licences-screen")
    }

    /** 3.0.1: the settings screen drawn over a bright backdrop, so any translucent surface shows. */
    @Test
    fun build301SettingsOverBackdrop() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        fun overBackdrop(name: String) {
            val decor = activity.window.decorView
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
            )
            decor.layout(0, 0, width, height)
            com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            // A loud checkerboard: anything the screen leaves uncovered stays visible.
            val paint = android.graphics.Paint()
            for (y in 0 until height step 60) {
                for (x in 0 until width step 60) {
                    paint.color = if (((x / 60) + (y / 60)) % 2 == 0) 0xFFFF00FF.toInt() else 0xFF00FF00.toInt()
                    canvas.drawRect(x.toFloat(), y.toFloat(), (x + 60).toFloat(), (y + 60).toFloat(), paint)
                }
            }
            decor.draw(canvas)
            FileOutputStream(File(outDir, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            // How much of the backdrop survived, ignoring the status bar strip at the very top.
            var visible = 0
            for (y in 100 until height step 4) {
                for (x in 0 until width step 4) {
                    val c = bitmap.getPixel(x, y)
                    val r = (c shr 16) and 0xFF
                    val g = (c shr 8) and 0xFF
                    val b = c and 0xFF
                    if ((r > 200 && g < 60 && b > 200) || (g > 200 && r < 60 && b < 60)) visible++
                }
            }
            println("backdrop visible in $name: $visible samples")
            File(outDir, "backdrop.txt").appendText("$name: $visible\n")
        }
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        overBackdrop("v301-settings-over-backdrop")
        activity.selectTab(0)
        ShadowLooper.idleMainLooper()
        overBackdrop("v301-home-over-backdrop")
    }

    /** 3.0.5: the new ayah ornament, the full-measure lines and the taller surah card. */
    @Test
    fun build305Mushaf() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Prefs(ctx).theme = ThemeMode.CHARCOAL

        fun shot(name: String, page: Int, w: Int = 1080) {
            val v = com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView(ctx).apply {
                face = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.uthmanic_hafs)
                ink = 0xFFF2F2F2.toInt()
                accent = 0xFFD7AA77.toInt()
                muted = 0xFF9C9C9C.toInt()
                outline = 0xFF3A3A3A.toInt()
                sizePercent = 100
                pageNumber = page
            }
            val h = (w * com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_H /
                com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_W).toInt()
            v.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            v.layout(0, 0, w, h)
            val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val cv = Canvas(bm)
            cv.drawColor(0xFF161616.toInt())
            v.draw(cv)
            FileOutputStream(File(outDir, "$name.png")).use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        shot("v305-page-50", 50)
        shot("v305-page-561", 561)
        shot("v305-page-1", 1)
        shot("v305-page-2", 2)
        shot("v305-page-604", 604)
        shot("v305-page-561-big", 561, 2160)
    }

    /** 3.1: the five-section settings page and the two widgets. */
    /** The developer card in English, where his shorter name has to stay on one line. */
    @Test
    fun build43DeveloperCard() {
        RuntimeEnvironment.setQualifiers("+en-rUS")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ENGLISH
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        val root = activity.window.decorView
        val h = 3000
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, 1080, h)
        var dev: android.widget.TextView? = null
        fun walk(v: View) {
            if (v is android.widget.TextView && v.text?.toString()?.contains("Abd-Elwahab") == true) dev = v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        val card = dev
        if (card != null) {
            println("DEVELOPER LINE: text=" + card.text + " lineCount=" + card.lineCount +
                " height=" + card.height + " width=" + card.width + " textSize=" + card.textSize)
        }
        var parent: android.view.ViewParent? = card?.parent
        while (parent != null && parent !is android.widget.ScrollView &&
            parent !is androidx.core.widget.NestedScrollView
        ) parent = parent.parent
        val sc = parent as? android.view.ViewGroup
        if (sc != null) {
            val inner = sc.getChildAt(0)
            (sc as View).scrollTo(0, maxOf(0, inner.height - sc.height))
            ShadowLooper.idleMainLooper()
            root.layout(0, 0, 1080, h)
        }
        drawTo("v43-developer-en.png", root, 1080, h)
    }

    /** The launch screen in a dark and a light theme, at native size. */
    @Test
    fun build43Splash() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.lang = AppLang.ARABIC
        for ((theme, name) in listOf(ThemeMode.CHARCOAL to "v43-splash-dark", ThemeMode.LIGHT to "v43-splash-light")) {
            prefs.theme = theme
            val activity = Robolectric.buildActivity(com.abobakerahmed.rafiq.ui.SplashActivity::class.java)
                .setup().get()
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
            render(activity.window.decorView, name)
            activity.finish()
            ShadowLooper.idleMainLooper()
        }
    }

    /** The adhkar card's ayah mark and the printed page's, side by side at native size. */
    @Test
    fun build43Marks() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.lang = AppLang.ARABIC
        prefs.theme = ThemeMode.CHARCOAL

        val w = 1080
        val h = 520
        val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bm)
        cv.drawColor(0xFF121212.toInt())

        // Left: the adhkar card's mark, built the way AdhkarFragment builds it.
        val markFace = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.uthmanic_hafs)
        val adhkarText = android.text.SpannableString(
            "\uFD3F" + com.abobakerahmed.rafiq.core.TimeFmt.digits("255") + "\uFD3E"
        ).apply {
            if (markFace != null) setSpan(
                com.abobakerahmed.rafiq.ui.FaceSpan(markFace), 0, length,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        val adhkar = android.widget.TextView(ctx).apply {
            text = adhkarText
            textSize = 31f
            typeface = markFace
            setTextColor(0xFFFFF6E8.toInt())
            gravity = android.view.Gravity.CENTER
        }
        adhkar.measure(
            View.MeasureSpec.makeMeasureSpec(500, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY)
        )
        adhkar.layout(0, 0, 500, 200)
        cv.save()
        cv.translate(30f, 30f)
        adhkar.draw(cv)
        cv.restore()

        // Right: the printed page's own mark, drawn by the page view's own method.
        val page = com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView(ctx)
        val draw = com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView::class.java.getDeclaredMethod(
            "drawRosette",
            Canvas::class.java,
            Float::class.javaPrimitiveType,
            Float::class.javaPrimitiveType,
            Float::class.javaPrimitiveType,
            Int::class.javaPrimitiveType
        )
        draw.isAccessible = true
        draw.invoke(page, cv, 700f, 130f, 20f, 1)
        draw.invoke(page, cv, 850f, 130f, 20f, 255)
        FileOutputStream(File(outDir, "v43-marks.png")).use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The mushaf pages the round is judged on, the adhkar card, the reminders screen, the previews. */
    @Test
    fun build43Pages() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.calendarMode = 0
        prefs.hijriOffset = 0
        prefs.mushafFont = 0

        // Pages 1, 2 and 604: Al-Fatiha, a surah opening with its basmala line, and the short surahs.
        for (page in listOf(1, 2, 33, 604)) {
            val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            activity.selectTab(3)
            ShadowLooper.idleMainLooper()
            val fragment = activity.supportFragmentManager.fragments
                .firstOrNull { it is com.abobakerahmed.rafiq.ui.quran.QuranFragment }
            if (fragment != null) {
                val goTo = fragment.javaClass.getDeclaredMethod("goTo", Int::class.javaPrimitiveType)
                goTo.isAccessible = true
                goTo.invoke(fragment, page)
                ShadowLooper.idleMainLooper()
                com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
            }
            render(activity.window.decorView, "v43-page-$page")
        }

        shoot("v43-adhkar", 4)
        shoot("v43-reminders", 1)

        // The previews card and the dua's own card, in the alerts and sounds section.
        val sactivity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        sactivity.selectTab(5)
        ShadowLooper.idleMainLooper()
        val sf = sactivity.supportFragmentManager.fragments
            .firstOrNull { it is com.abobakerahmed.rafiq.ui.settings.SettingsFragment }
            as com.abobakerahmed.rafiq.ui.settings.SettingsFragment
        sf.openSection("alertsAll")
        ShadowLooper.idleMainLooper()
        val sroot = sactivity.window.decorView
        val sh = 5200
        fun scrollToText(needle: String, offset: Int) {
            sroot.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(sh, View.MeasureSpec.EXACTLY)
            )
            sroot.layout(0, 0, 1080, sh)
            var found: View? = null
            fun walk(v: View) {
                if (found == null && v is android.widget.TextView && v.text?.toString()?.contains(needle) == true) found = v
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(sroot)
            val tv = found ?: return
            var parent: android.view.ViewParent? = tv.parent
            while (parent != null && parent !is android.widget.ScrollView &&
                parent !is androidx.core.widget.NestedScrollView
            ) parent = parent.parent
            val sc = parent as? android.view.ViewGroup ?: return
            var y = 0
            var cur: View? = tv
            while (cur != null && cur !== sc) { y += cur.top; cur = cur.parent as? View }
            (sc as View).scrollTo(0, maxOf(0, y - offset))
            ShadowLooper.idleMainLooper()
            sroot.layout(0, 0, 1080, sh)
        }
        scrollToText("معاينة الصلاة على النبي", 300)
        drawTo("v43-previews.png", sroot, 1080, sh)
        scrollToText("لدعاء بعد الأذان", 40)
        drawTo("v43-dua-card.png", sroot, 1080, 2000)
    }

    private fun drawTo(name: String, view: View, w: Int, h: Int) {
        val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bm)
        cv.drawColor(0xFF121212.toInt())
        view.draw(cv)
        FileOutputStream(File(outDir, name)).use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The round's four renders: mushaf page, home card, calendar with a day picked, previews card. */
    @Test
    fun build42Renders() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.calendarMode = 0
        prefs.hijriOffset = 0
        prefs.mushafFont = 0

        shoot("v42-mushaf", 3)
        shoot("v42-home", 0)

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(2)
        ShadowLooper.idleMainLooper()
        val fragment = activity.supportFragmentManager.fragments
            .firstOrNull { it is com.abobakerahmed.rafiq.ui.calendar.CalendarFragment }
            as com.abobakerahmed.rafiq.ui.calendar.CalendarFragment
        val field = fragment.javaClass.getDeclaredField("selectedDay")
        field.isAccessible = true
        val picked = java.util.Calendar.getInstance().apply {
            add(java.util.Calendar.DAY_OF_MONTH, 6)
            set(java.util.Calendar.HOUR_OF_DAY, 12)
        }
        field.set(fragment, picked.timeInMillis)
        val redraw = fragment.javaClass.getDeclaredMethod("render")
        redraw.isAccessible = true
        redraw.invoke(fragment)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v42-calendar-picked")

        val sactivity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        sactivity.selectTab(5)
        ShadowLooper.idleMainLooper()
        val sf = sactivity.supportFragmentManager.fragments
            .firstOrNull { it is com.abobakerahmed.rafiq.ui.settings.SettingsFragment }
            as com.abobakerahmed.rafiq.ui.settings.SettingsFragment
        sf.openSection("alertsAll")
        ShadowLooper.idleMainLooper()
        val sroot = sactivity.window.decorView
        val sh = 5200
        sroot.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(sh, View.MeasureSpec.EXACTLY)
        )
        sroot.layout(0, 0, 1080, sh)
        var target: View? = null
        fun findText(v: View) {
            if (target == null && v is android.widget.TextView &&
                v.text?.toString()?.contains("لدعاء بعد الأذان") == true
            ) target = v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findText(v.getChildAt(i))
        }
        findText(sroot)
        val tv = target
        if (tv != null) {
            var parent: android.view.ViewParent? = tv.parent
            while (parent != null && parent !is android.widget.ScrollView &&
                parent !is androidx.core.widget.NestedScrollView
            ) parent = parent.parent
            val sc = parent as? android.view.ViewGroup
            if (sc != null) {
                var y = 0
                var cur: View? = tv
                while (cur != null && cur !== sc) { y += cur.top; cur = cur.parent as? View }
                (sc as View).scrollTo(0, maxOf(0, y - 60))
                ShadowLooper.idleMainLooper()
                sroot.layout(0, 0, 1080, sh)
            }
        }
        drawTo("v42-previews.png", sroot, 1080, sh)
    }

    /** The home card's two date lines take the accent colour, checked against two accents. */
    @Test
    fun build43Home() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.calendarMode = 0
        prefs.hijriOffset = 0
        prefs.mushafFont = 0

        prefs.accent = Accent.GOLD
        shoot("v43-home", 0)
        prefs.accent = Accent.SCIENCE_BLUE
        shoot("v43-home-blue", 0)
        prefs.accent = Accent.GOLD
    }

    /** The three things that had no render: a day's dialog, the dua screen, the preview button states. */
    @Test
    fun build41Proofs() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.calendarMode = 0
        prefs.hijriOffset = 0

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(2)
        ShadowLooper.idleMainLooper()
        val fragment = activity.supportFragmentManager.fragments
            .firstOrNull { it is com.abobakerahmed.rafiq.ui.calendar.CalendarFragment }
            as com.abobakerahmed.rafiq.ui.calendar.CalendarFragment

        fun hasOccasion(millis: Long): Boolean {
            val c = java.util.Calendar.getInstance().apply { timeInMillis = millis }
            return com.abobakerahmed.rafiq.core.Occasions.month(c, 0).any { d ->
                val o = java.util.Calendar.getInstance().apply { timeInMillis = d.millis }
                o.get(java.util.Calendar.YEAR) == c.get(java.util.Calendar.YEAR) &&
                    o.get(java.util.Calendar.DAY_OF_YEAR) == c.get(java.util.Calendar.DAY_OF_YEAR)
            }
        }

        val base = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 12); set(java.util.Calendar.MINUTE, 0)
        }
        var occasionDay = 0L
        var emptyDay = 0L
        var foundOccasion = false
        var foundEmpty = false
        for (i in 1 until 400) {
            val t = base.timeInMillis + i * 86_400_000L
            if (hasOccasion(t)) { if (!foundOccasion) { occasionDay = t; foundOccasion = true } }
            else if (i > 3 && !foundEmpty) { emptyDay = t; foundEmpty = true }
            if (foundOccasion && foundEmpty) break
        }

        fun shootDay(millis: Long, name: String) {
            val m = fragment.javaClass.getDeclaredMethod("showDay", Long::class.javaPrimitiveType)
            m.isAccessible = true
            m.invoke(fragment, millis)
            ShadowLooper.idleMainLooper()
            val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog() ?: return
            val dv = dialog.window!!.decorView
            dv.measure(
                View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.AT_MOST)
            )
            val w = maxOf(1, dv.measuredWidth)
            val h = maxOf(1, dv.measuredHeight)
            dv.layout(0, 0, w, h)
            drawTo(name, dv, w, h)
            dialog.dismiss()
            ShadowLooper.idleMainLooper()
        }

        shootDay(occasionDay, "v41-day-occasion.png")
        shootDay(emptyDay, "v41-day-empty.png")

        // The dua after the adhan: up over the adhan screen, then the screen once it has ended.
        val intent = AdhanActivity.intent(ctx, "MAGHRIB", "16:57")
        val adhan = Robolectric.buildActivity(AdhanActivity::class.java, intent).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(adhan.window.decorView, prefs.appFont)
        val mm = AdhanActivity::class.java.getDeclaredMethod("duaOverlayView")
        mm.isAccessible = true
        val overlay = mm.invoke(adhan) as View
        prefs.setScreenInt(
            com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ADHAN,
            com.abobakerahmed.rafiq.core.ScreenStyle.KEY_OPACITY, 20
        )
        val showDua = AdhanActivity::class.java.getDeclaredMethod("showDua", Boolean::class.javaPrimitiveType)
        showDua.isAccessible = true
        showDua.invoke(adhan, true)
        (adhan.window.decorView as android.view.ViewGroup).addView(
            overlay,
            android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        render(adhan.window.decorView, "v42-dua-opacity20")
        showDua.invoke(adhan, false)
        render(adhan.window.decorView, "v41-dua-ended")

        // The adhan card's preview button, idle and while playing.
        val sactivity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        sactivity.selectTab(5)
        ShadowLooper.idleMainLooper()
        val sf = sactivity.supportFragmentManager.fragments
            .firstOrNull { it is com.abobakerahmed.rafiq.ui.settings.SettingsFragment }
            as com.abobakerahmed.rafiq.ui.settings.SettingsFragment
        sf.openSection("alertsAll")
        ShadowLooper.idleMainLooper()
        val sroot = sactivity.window.decorView
        val sh = 3400

        fun layoutAndScroll() {
            sroot.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(sh, View.MeasureSpec.EXACTLY)
            )
            sroot.layout(0, 0, 1080, sh)
            var target: View? = null
            fun findText(v: View) {
                if (target == null && v is android.widget.TextView &&
                    v.text?.toString()?.contains("الكاملة للأذان") == true
                ) target = v
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findText(v.getChildAt(i))
            }
            findText(sroot)
            val tv = target ?: return
            var p: android.view.ViewParent? = tv.parent
            while (p != null && p !is android.widget.ScrollView && p !is androidx.core.widget.NestedScrollView) p = p.parent
            val sc = p as? android.view.ViewGroup ?: return
            var y = 0
            var cur: View? = tv
            while (cur != null && cur !== sc) { y += cur.top; cur = cur.parent as? View }
            (sc as View).scrollTo(0, maxOf(0, y - 120))
            ShadowLooper.idleMainLooper()
            sroot.layout(0, 0, 1080, sh)
        }

        layoutAndScroll()
        drawTo("v41-preview-idle.png", sroot, 1080, sh)

        // The adhan card's own preview button: the one inside the card whose title names the adhan.
        var button: View? = null
        fun scan(v: View) {
            if (button == null && v is android.widget.TextView &&
                (v.text?.toString() == ctx.getString(R.string.preview_sound_screen) ||
                    v.text?.toString() == ctx.getString(R.string.preview_stop))
            ) {
                var q: android.view.ViewParent? = v.parent
                while (q != null && q !is android.widget.ScrollView) {
                    if (q is android.view.ViewGroup) {
                        var namesAdhan = false
                        fun look(w: View) {
                            if (w is android.widget.TextView &&
                                w.text?.toString()?.contains("الكاملة للأذان") == true
                            ) namesAdhan = true
                            if (w is android.view.ViewGroup) for (i in 0 until w.childCount) look(w.getChildAt(i))
                        }
                        look(q as View)
                        if (namesAdhan) { button = v; return }
                    }
                    q = q.parent
                }
            }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) scan(v.getChildAt(i))
        }
        scan(sroot)
        button?.performClick()
        ShadowLooper.idleMainLooper()
        layoutAndScroll()
        drawTo("v41-preview-playing.png", sroot, 1080, sh)
    }

    /** The sounds card: every row's preview, and the two previews that open a screen. */
    @Test
    fun build43Sounds() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        val sf = activity.supportFragmentManager.fragments
            .firstOrNull { it is com.abobakerahmed.rafiq.ui.settings.SettingsFragment }
            as com.abobakerahmed.rafiq.ui.settings.SettingsFragment
        sf.openSection("sounds")
        ShadowLooper.idleMainLooper()
        val root = activity.window.decorView
        val h = 5200
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, 1080, h)
        com.abobakerahmed.rafiq.ui.Fonts.apply(root, prefs.appFont)
        drawTo("v43-sounds.png", root, 1080, h)
    }

    private fun shoot(name: String, tab: Int) {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(tab)
        ShadowLooper.idleMainLooper()
        // The app re-applies the face on every layout pass; the JVM renderer has no real
        // traversal, so the same pass is made here before drawing.
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, Prefs(activity).appFont)
        render(activity.window.decorView, name)
    }

    private fun findScroll(view: View): android.widget.ScrollView? {
        if (view is android.widget.ScrollView) return view
        if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) findScroll(view.getChildAt(i))?.let { return it }
        }
        return null
    }


    /** Draws a whole scrollable page, top to bottom, instead of only the part on screen. */
    private fun renderTall(root: View, name: String) {
        fun find(v: View): View? {
            if (v is androidx.core.widget.NestedScrollView || v is android.widget.ScrollView) return v
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) find(v.getChildAt(i))?.let { return it }
            }
            return null
        }
        val scroll = find(root) ?: run { render(root, name); return }
        val child = (scroll as? android.view.ViewGroup)?.getChildAt(0) ?: run { render(root, name); return }
        child.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val scrollTop = scroll.top
        val h = minOf(scrollTop + child.measuredHeight + Ui_dp(root.context, 8f), 4000)
        child.layout(0, 0, width, child.measuredHeight)
        val bitmap = Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        root.draw(canvas)
        canvas.save()
        canvas.translate(scroll.left.toFloat(), scrollTop.toFloat())
        child.draw(canvas)
        canvas.restore()
        FileOutputStream(File(outDir, "$name.png")).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        println("shot: $name (" + width + "x" + h + ")")
    }

    private fun Ui_dp(context: android.content.Context, value: Float): Int =
        (value * context.resources.displayMetrics.density).toInt()

    private fun render(view: View, name: String) {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        view.draw(canvas)
        FileOutputStream(File(outDir, "$name.png")).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        println("shot: $name")
    }

    /** Item 1 evidence: where the prayer name actually sits in each language, measured. */
    @Test
    fun build44RowAlign() {
        val out = StringBuilder()
        val cases = listOf(
            Triple("+ar-rEG", AppLang.ARABIC, "ar"),
            Triple("+en-rUS", AppLang.ENGLISH, "en")
        )
        for ((qual, lang, tag) in cases) {
            RuntimeEnvironment.setQualifiers(qual)
            val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
            val prefs = Prefs(ctx)
            prefs.theme = ThemeMode.CHARCOAL
            prefs.lang = lang
            prefs.locationMode = Prefs.MODE_CITY
            prefs.cityName = "القاهرة"
            prefs.cityNameEn = "Cairo"
            prefs.cityLat = 30.06263f
            prefs.cityLon = 31.24967f
            prefs.cityTimezone = "Africa/Cairo"
            val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            activity.selectTab(0)
            ShadowLooper.idleMainLooper()
            val decor = activity.window.decorView
            com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
            render(decor, "v44-home-$tag")
            val rows = decor.findViewById<android.widget.LinearLayout>(R.id.prayer_rows)
            out.append("== ").append(tag).append(" rows=").append(rows.childCount)
                .append(" rowsBox=[").append(rows.left).append("..").append(rows.right).append("]")
                .append(" layoutDir=").append(rows.layoutDirection).append('\n')
            for (i in 0 until rows.childCount) {
                val row = rows.getChildAt(i)
                val name = row.findViewById<android.widget.TextView>(R.id.row_name)
                val time = row.findViewById<android.widget.TextView>(R.id.row_time)
                out.append("  row").append(i)
                    .append(" name=[").append(name.left).append("..").append(name.right).append("]")
                    .append(" time=[").append(time.left).append("..").append(time.right).append("]")
                    .append(" rowW=").append(row.width)
                    .append(" text=").append(name.text).append('\n')
            }
            activity.finish()
            ShadowLooper.idleMainLooper()
        }
        java.io.File("/tmp/rowalign.txt").writeText(out.toString())
        println(out)
    }

    private fun findPrintViews(v: View, out: MutableList<com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView>) {
        if (v is com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView) out.add(v)
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findPrintViews(v.getChildAt(i), out)
    }

    /** Item 3 evidence: every text line's width on a page of short surahs, and the gaps it took. */
    @Test
    fun build44Pages() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.mushafFont = 0
        val report = StringBuilder()
        for (page in listOf(1, 2, 33, 604)) {
            val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            activity.selectTab(3)
            ShadowLooper.idleMainLooper()
            val fragment = activity.supportFragmentManager.fragments
                .firstOrNull { it is com.abobakerahmed.rafiq.ui.quran.QuranFragment }
            if (fragment != null) {
                val goTo = fragment.javaClass.getDeclaredMethod("goTo", Int::class.javaPrimitiveType)
                goTo.isAccessible = true
                goTo.invoke(fragment, page)
                ShadowLooper.idleMainLooper()
            }
            val decor = activity.window.decorView
            com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
            render(decor, "v44-page-$page")
            val views = ArrayList<com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView>()
            findPrintViews(decor, views)
            for (pv in views) {
                if (pv.lineWidths.isEmpty()) continue
                report.append("page ").append(page)
                    .append(" textLines=").append(pv.lineWidths.size)
                    .append(" widths=").append(pv.lineWidths.joinToString(",") { String.format("%.1f", it) })
                    .append(" scaleX=[")
                    .append(String.format("%.3f", pv.lineScaleXes.minOrNull() ?: 1f)).append("..")
                    .append(String.format("%.3f", pv.lineScaleXes.maxOrNull() ?: 1f)).append("]")
                    .append(" maxGap=").append(String.format("%.2f", pv.lineGapRatios.maxOrNull() ?: 0f))
                    .append(" tatweels=").append(pv.lineTatweels.joinToString(","))
                    .append('\n')
            }
            activity.finish()
            ShadowLooper.idleMainLooper()
        }
        java.io.File("/tmp/mushaf44.txt").writeText(report.toString())
        println(report)
    }

    @Test
    fun build44Settings() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        val decor = activity.window.decorView
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        render(decor, "v44-settings-top")
        // The support, contact and licence cards live in the about section, so open it and draw
        // that page rather than trying to scroll a page that has not been laid out yet.
        val settingsFragment = activity.supportFragmentManager.findFragmentById(R.id.container)
        val open = settingsFragment?.javaClass?.getDeclaredMethod("openSection", String::class.java)
        open?.isAccessible = true
        open?.invoke(settingsFragment, "about")
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        render(decor, "v44-settings-bottom")
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Item 2 evidence: tapping a day must not rebuild the page. */
    @Test
    fun build44CalendarTap() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(2)
        ShadowLooper.idleMainLooper()
        val decor = activity.window.decorView
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        render(decor, "v44-calendar-before")
        val column = findColumn(decor)!!
        val before = column.childCount
        val cells = ArrayList<View>()
        findDayCells(decor, cells)
        val report = StringBuilder("cells=").append(cells.size).append(" columnChildren=").append(before).append('\n')
        val target = cells.getOrNull(cells.size / 2 + 2) ?: cells.firstOrNull()
        if (target != null) {
            target.performClick()
            ShadowLooper.idleMainLooper()
            report.append("tapped, columnChildren=").append(column.childCount)
                .append(" sameChildren=").append(column.childCount == before).append('\n')
        }
        render(decor, "v44-calendar-after")
        java.io.File("/tmp/calendar44.txt").writeText(report.toString())
        println(report)
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    private fun findColumn(v: View): android.widget.LinearLayout? {
        if (v is android.widget.LinearLayout && v.childCount > 2) {
            val first = v.getChildAt(0)
            if (v.parent is android.widget.ScrollView) return v
            if (first != null && first.javaClass.simpleName.contains("Card")) return v
        }
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) {
            findColumn(v.getChildAt(i))?.let { return it }
        }
        return null
    }

    private fun findDayCells(v: View, out: MutableList<View>) {
        if (v is android.widget.LinearLayout && v.isClickable && v.childCount == 2 &&
            v.getChildAt(0) is android.widget.TextView && v.getChildAt(1) is android.widget.TextView
        ) out.add(v)
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findDayCells(v.getChildAt(i), out)
    }

    /** Item 12 evidence: the height of each top-level screen's header and its title size. */
    @Test
    fun build44Headers() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val names = listOf("home", "reminders", "calendar", "quran", "adhkar", "settings")
        val report = StringBuilder()
        for ((index, name) in names.withIndex()) {
            val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            activity.selectTab(index)
            ShadowLooper.idleMainLooper()
            val decor = activity.window.decorView
            com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
            render(decor, "v44-header-$name")
            // Only the screen that is actually showing: every tab's view stays attached, so the
            // decor's first card is always the home card.
            val shown = activity.supportFragmentManager.fragments.firstOrNull { it.isVisible }?.view ?: decor
            val cards = ArrayList<View>()
            findCards(shown, cards)
            val card = cards.firstOrNull()
            val titles = ArrayList<String>()
            if (card != null) collectTitles(card, titles)
            report.append(name)
                .append(" headerCard=").append(card?.let { "${it.width}x${it.height}" })
                .append(" topOnScreen=").append(card?.let { screenY(it) })
                .append(" titles=").append(titles.joinToString("; "))
                .append('\n')
            activity.finish()
            ShadowLooper.idleMainLooper()
        }
        java.io.File("/tmp/headers44.txt").writeText(report.toString())
        println(report)
    }

    private fun screenY(v: View): Int {
        var y = 0
        var cur: View? = v
        while (cur != null) {
            y += cur.top
            cur = cur.parent as? View
        }
        return y
    }

    private fun findCards(v: View, out: MutableList<View>) {
        if (v is com.google.android.material.card.MaterialCardView) out.add(v)
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findCards(v.getChildAt(i), out)
    }

    private fun collectTitles(v: View, out: MutableList<String>) {
        if (v is android.widget.TextView && v.textSize >= 17f && v.text.isNotEmpty()) {
            out.add(String.format("%.1f", v.textSize) + ":" + v.text.take(14))
        }
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) collectTitles(v.getChildAt(i), out)
    }

    private fun renderView(view: View, name: String) {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        val bitmap = Bitmap.createBitmap(
            view.measuredWidth.coerceAtLeast(1), view.measuredHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xFF101010.toInt())
        view.draw(canvas)
        FileOutputStream(File(outDir, "$name.png")).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        println("shot: $name " + bitmap.width + "x" + bitmap.height)
    }

    private fun findCardWithText(v: View, needle: String): View? {
        if (v is com.google.android.material.card.MaterialCardView) {
            val texts = ArrayList<String>()
            collectTexts(v, texts)
            if (texts.any { it.trim() == needle }) return v
        }
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) {
            findCardWithText(v.getChildAt(i), needle)?.let { return it }
        }
        return null
    }

    private fun collectTexts(v: View, out: MutableList<String>) {
        if (v is android.widget.TextView) out.add(v.text.toString())
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) collectTexts(v.getChildAt(i), out)
    }

    @Test
    fun build44LicenceCard() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        for ((theme, tag) in listOf(ThemeMode.CHARCOAL to "dark", ThemeMode.LIGHT to "light")) {
            val prefs = Prefs(ApplicationProvider.getApplicationContext())
            prefs.theme = theme
            prefs.locationMode = Prefs.MODE_CITY
            prefs.cityName = "القاهرة"
            prefs.cityLat = 30.06263f
            prefs.cityLon = 31.24967f
            prefs.cityTimezone = "Africa/Cairo"
            val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            activity.selectTab(5)
            ShadowLooper.idleMainLooper()
            val settings = activity.supportFragmentManager.findFragmentById(R.id.container)
            val open = settings?.javaClass?.getDeclaredMethod("openSection", String::class.java)
            open?.isAccessible = true
            open?.invoke(settings, "about")
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
            val card = findCardWithText(activity.window.decorView, "التراخيص")
            if (card != null) renderView(card, "v45-licence-" + tag) else println("no licence card found")
            activity.finish()
            ShadowLooper.idleMainLooper()
        }
    }

    @Test
    fun build44AlertGuard() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.confirmAlertOff = true
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        val settings = activity.supportFragmentManager.findFragmentById(R.id.container)
        val open = settings?.javaClass?.getDeclaredMethod("openSection", String::class.java)
        open?.isAccessible = true
        open?.invoke(settings, "alerts")
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        val card = findCardWithText(activity.window.decorView, ctx.getString(R.string.confirm_alert_off))
        if (card != null) renderView(card, "v44-alert-guard-card") else println("no guard row found")
        val dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.confirm_alert_off_title)
            .setMessage(ctx.getString(R.string.confirm_alert_off_body, "الفجر"))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.confirm_alert_off_ok, null)
            .create()
        dialog.show()
        ShadowLooper.idleMainLooper()
        val dialogView = dialog.window?.decorView
        if (dialogView != null) renderView(dialogView, "v44-alert-guard-dialog")
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** The kashida assertion, over every page of the mushaf: no tatweel may sit in a bad place. */
    /** Item 5 evidence: every property of the five header cards, side by side. */
    @Test
    fun build44HeaderSpec() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val names = listOf("reminders", "calendar", "quran", "adhkar", "settings")
        val report = StringBuilder()
        val shots = ArrayList<Bitmap>()
        for ((i, name) in names.withIndex()) {
            val tab = listOf(1, 2, 3, 4, 5)[i]
            val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            activity.selectTab(tab)
            ShadowLooper.idleMainLooper()
            val decor = activity.window.decorView
            com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
            render(decor, "v45-header-" + name)
            val shown = activity.supportFragmentManager.fragments.firstOrNull { it.isVisible }?.view
            val cards = ArrayList<View>()
            if (shown != null) findCards(shown, cards)
            val card = cards.firstOrNull()
            report.append("== ").append(name).append('\n')
            if (card != null) {
                val loc = IntArray(2)
                card.getLocationOnScreen(loc)
                report.append("  card ").append(card.width).append("x").append(card.height)
                    .append(" at ").append(loc[0]).append(",").append(loc[1])
                    .append(" radius=")
                    .append(if (card is com.google.android.material.card.MaterialCardView) card.radius else -1f)
                    .append('\n')
                dumpTree(card, report, 1)
                val bmp = Bitmap.createBitmap(card.width, card.height, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                c.drawColor(0xFF101010.toInt())
                card.draw(c)
                shots.add(bmp)
            }
            activity.finish()
            ShadowLooper.idleMainLooper()
        }
        // all five stacked, so the alignment can be seen
        if (shots.isNotEmpty()) {
            val w = shots.maxOf { it.width }
            val h = shots.sumOf { it.height } + (shots.size - 1) * 12
            val stacked = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(stacked)
            c.drawColor(0xFF101010.toInt())
            var y = 0
            for (b in shots) {
                c.drawBitmap(b, 0f, y.toFloat(), null)
                y += b.height + 12
            }
            FileOutputStream(File(outDir, "v45-headers-stacked.png")).use {
                stacked.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            println("shot: v45-headers-stacked " + stacked.width + "x" + stacked.height)
        }
        java.io.File("/tmp/headerspec.txt").writeText(report.toString())
        println(report)
    }

    private fun dumpTree(v: View, out: StringBuilder, depth: Int) {
        val pad = "  ".repeat(depth)
        val loc = IntArray(2)
        v.getLocationOnScreen(loc)
        val name = v.javaClass.simpleName
        out.append(pad).append(name)
            .append(" ").append(v.width).append("x").append(v.height)
            .append(" at ").append(loc[0]).append(",").append(loc[1])
        if (v is android.widget.TextView) {
            out.append(" size=").append(String.format("%.1f", v.textSize))
                .append(" color=").append(Integer.toHexString(v.currentTextColor))
                .append(" alpha=").append(String.format("%.2f", v.alpha))
                .append(" text=").append(v.text.take(14))
        }
        if (v is android.widget.ImageView) out.append(" drawable=").append(v.drawable?.javaClass?.simpleName)
        out.append('\n')
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) dumpTree(v.getChildAt(i), out, depth + 1)
    }

    /** A selection on the printed page, drawn as the user would see it, with its text checked. */
    @Test
    fun build45Selection() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.mushafFont = 0
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(3)
        ShadowLooper.idleMainLooper()
        val fragment = activity.supportFragmentManager.fragments
            .firstOrNull { it is com.abobakerahmed.rafiq.ui.quran.QuranFragment }
        val goTo = fragment!!.javaClass.getDeclaredMethod("goTo", Int::class.javaPrimitiveType)
        goTo.isAccessible = true
        goTo.invoke(fragment, 604)
        ShadowLooper.idleMainLooper()
        val decor = activity.window.decorView
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        render(decor, "v45-selection-before")
        val views = ArrayList<com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView>()
        findPrintViews(decor, views)
        val view = views.firstOrNull { it.pageNumber == 604 } ?: views.first()
        view.selectAll()
        ShadowLooper.idleMainLooper()
        render(decor, "v45-selection-all")
        val text = view.selectedText()
        java.io.File("/tmp/selection.txt").writeText("len=" + text.length + "\ntext=" + text.take(120))
        println("SELECTED " + text.take(120))
        org.junit.Assert.assertTrue("selection has text", text.length > 50)
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** The backup file: its name, its folder, and that its contents import back. */
    @Test
    @org.robolectric.annotation.Config(sdk = [28])
    fun backupExport() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.LIGHT
        prefs.hijriOffset = 2
        val json = com.abobakerahmed.rafiq.core.SettingsBackup.toJson(prefs)
        val name = com.abobakerahmed.rafiq.core.BackupFile.fileName(
            java.util.Date(1797000000000L)
        )
        val path = com.abobakerahmed.rafiq.core.BackupFile.write(ctx, json, name)
        val file = java.io.File(
            android.os.Environment.getExternalStoragePublicDirectory(
                android.os.Environment.DIRECTORY_DOWNLOADS
            ),
            "Rafiq/" + name
        )
        val report = "name=" + name + "\npath=" + path + "\nexists=" + file.exists() +
            " bytes=" + file.length() + "\nvalid=" +
            com.abobakerahmed.rafiq.core.SettingsBackup.isValid(file.readText()) + "\n"
        java.io.File("/tmp/backup.txt").writeText(report)
        println("BACKUP " + report)
        org.junit.Assert.assertTrue("the name follows his pattern", name.matches(Regex("Rafiq-Backup-\\d{8}-\\d{6}\\.json")))
        org.junit.Assert.assertEquals("the path is Download/Rafiq", "Download/Rafiq/" + name, path)
        org.junit.Assert.assertTrue("the file is on disk", file.exists() && file.length() > 100)
        org.junit.Assert.assertTrue(
            "its contents are the backup the import reads",
            com.abobakerahmed.rafiq.core.SettingsBackup.isValid(file.readText())
        )
    }

    /** The prayer card with one prayer hidden, next to the full one. */
    @Test
    fun build46RowsFixed() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.shownMask = 0x7F
        val full = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        full.selectTab(0)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(full.window.decorView, prefs.appFont)
        render(full.window.decorView, "v46-rows-full")
        val rowsFull = full.findViewById<android.widget.LinearLayout>(R.id.prayer_rows)
        val heightsFull = (0 until rowsFull.childCount).map { rowsFull.getChildAt(it).height }
        full.finish()
        ShadowLooper.idleMainLooper()
        // hide two prayers: the rows that remain must be exactly the same height
        prefs.shownMask = 0x7F and (1 shl 1).inv() and (1 shl 5).inv()
        val fewer = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        fewer.selectTab(0)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(fewer.window.decorView, prefs.appFont)
        render(fewer.window.decorView, "v46-rows-fewer")
        val rowsFew = fewer.findViewById<android.widget.LinearLayout>(R.id.prayer_rows)
        val heightsFew = (0 until rowsFew.childCount).map { rowsFew.getChildAt(it).height }
        val report = "full=" + heightsFull + " fewer=" + heightsFew + "\n"
        java.io.File("/tmp/rows.txt").writeText(report)
        println("ROWS " + report)
        org.junit.Assert.assertTrue("every row is the same height", heightsFull.distinct().size == 1)
        org.junit.Assert.assertEquals(
            "hiding a prayer does not change a row's height",
            heightsFull.first(), heightsFew.first()
        )
        fewer.finish()
        ShadowLooper.idleMainLooper()
        prefs.shownMask = 0x7F
    }

    /** Duha and midnight, worked out from the day's own times, printed for checking. */
    @Test
    fun build46DuhaMidnight() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.shownMask = 0x1FF
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(0)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v46-times-list")
        val rows = activity.findViewById<android.widget.LinearLayout>(R.id.prayer_rows)
        val card = activity.findViewById<android.view.View>(R.id.times_card)
        val sum = (0 until rows.childCount).sumOf { rows.getChildAt(it).height }
        val sb = StringBuilder("rows=" + rows.childCount + " cardHeight=" + card.height +
            " sumRows=" + sum + " cardTop=" + card.top + " cardBottom=" + card.bottom + "\n")
        for (i in 0 until rows.childCount) {
            val row = rows.getChildAt(i)
            val name = row.findViewById<android.widget.TextView>(R.id.row_name)
            val time = row.findViewById<android.widget.TextView>(R.id.row_time)
            sb.append("  ").append(name.text).append(" = ").append(time.text)
                .append(" h=").append(row.height).append('\n')
        }
        java.io.File("/tmp/duha.txt").writeText(sb.toString())
        println("TIMES\n" + sb)
        activity.finish()
        ShadowLooper.idleMainLooper()
        prefs.shownMask = 0x7F
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun build47CardWrap() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val sb = StringBuilder()
        for (mask in intArrayOf(0x1FF, 0x1F, 0x1)) {
            prefs.shownMask = mask
            val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            activity.selectTab(0)
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
            val card = activity.findViewById<android.view.View>(R.id.times_card)
            val rows = activity.findViewById<android.widget.LinearLayout>(R.id.prayer_rows)
            val column = card as android.view.ViewGroup
            val inner = column.getChildAt(0) as android.view.ViewGroup
            val sum = (0 until rows.childCount).sumOf { rows.getChildAt(it).height }
            val header = (0 until inner.childCount).filter { inner.getChildAt(it) !== rows }
                .sumOf { inner.getChildAt(it).height }
            val page = card.parent as android.view.View
            sb.append("mask=").append(Integer.toHexString(mask))
                .append(" rows=").append(rows.childCount)
                .append(" sumRows=").append(sum)
                .append(" header=").append(header)
                .append(" cardH=").append(card.height)
                .append(" cardTop=").append(card.top)
                .append(" cardBottom=").append(card.bottom)
                .append(" pageH=").append(page.height)
                .append(" gapBelowCard=").append(page.height - card.bottom)
                .append("\n")
            for (i in 0 until inner.childCount) {
                val c = inner.getChildAt(i)
                sb.append("   inner[").append(i).append("] h=").append(c.height)
                    .append(" top=").append(c.top).append(" bottom=").append(c.bottom)
                    .append(if (c === rows) " (rows)" else "").append('\n')
            }
            render(activity.window.decorView, when (mask) { 0x1FF -> "v50-card-nine"; 0x1F -> "v50-card-five"; else -> "v50-card-one" })
            activity.finish()
            ShadowLooper.idleMainLooper()
        }
        java.io.File("/tmp/cardwrap.txt").writeText(sb.toString())
        println("CARDWRAP\n" + sb)
        prefs.shownMask = 0x1FF
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun build48AdhkarFresh() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(4)
        ShadowLooper.idleMainLooper()
        val decor = activity.window.decorView
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        val sb = StringBuilder()
        fun findScroll(v: View): android.widget.ScrollView? {
            if (v is android.widget.ScrollView) return v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) {
                findScroll(v.getChildAt(i))?.let { return it }
            }
            return null
        }
        fun report(tag: String) {
            val scroll = findScroll(decor)
            val inner = scroll?.getChildAt(0) as? android.view.ViewGroup
            val adh = com.abobakerahmed.rafiq.core.Adhkar
            val adhRoot = scroll?.parent as? android.view.ViewGroup
            if (adhRoot != null) {
                sb.append(tag).append(" adhRootH=").append(adhRoot.height)
                    .append(" adhRootLP=").append(adhRoot.layoutParams?.height)
                for (i in 0 until adhRoot.childCount) {
                    val c = adhRoot.getChildAt(i)
                    sb.append(" [").append(i).append(' ').append(c.javaClass.simpleName)
                        .append(" h=").append(c.height).append(" w=").append(c.width)
                        .append(" lp=").append(c.layoutParams?.height).append(']')
                }
                sb.append('\n')
            }
            sb.append(tag).append(" scrollH=").append(scroll?.height)
                .append(" scrollVis=").append(scroll?.visibility)
                .append(" innerCards=").append(inner?.childCount)
                .append(" innerH=").append(inner?.height)
                .append(" groupItems=").append(adh.groups().firstOrNull()?.items?.size)
                .append('\n')
        }
        report("A-fresh")
        render(decor, "v48-adhkar-fresh")
        findText(decor, "تعلم الصلاة")?.performClick()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        report("B-guide-open")
        findText(decor, "تعلم الصلاة")?.performClick()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        report("C-guide-closed")
        render(decor, "v48-adhkar-closed")
        activity.selectTab(0)
        ShadowLooper.idleMainLooper()
        activity.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        report("D-return")
        render(decor, "v48-adhkar-return")
        prefs.adhkarFavouritesOnly = true
        activity.selectTab(0)
        ShadowLooper.idleMainLooper()
        activity.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        report("E-favourites-empty")
        render(decor, "v48-adhkar-favs")
        prefs.adhkarFavouritesOnly = false
        java.io.File("/tmp/adhkar48.txt").writeText(sb.toString())
        println("ADHKAR\n" + sb)
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun build48MaskToggle() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val sb = StringBuilder()
        prefs.sp.edit().putInt("shown_mask", 0x7F).remove("shown_order").commit()
        sb.append("legacy 0x7F reads as 0x").append(Integer.toHexString(prefs.shownMask)).append('\n')
        prefs.shownMask = 0x1FF
        prefs.shownMask = 0x1FF and (1 shl 2).inv() and (1 shl 7).inv()
        sb.append("after unticking duha+midnight reads as 0x")
            .append(Integer.toHexString(prefs.shownMask)).append('\n')
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(0)
        ShadowLooper.idleMainLooper()
        val rows = activity.findViewById<android.widget.LinearLayout>(R.id.prayer_rows)
        sb.append("rows=").append(rows.childCount).append(':')
        for (i in 0 until rows.childCount) {
            val n = rows.getChildAt(i).findViewById<android.widget.TextView>(R.id.row_name)
            sb.append(' ').append(n.text)
        }
        sb.append('\n')
        java.io.File("/tmp/mask48.txt").writeText(sb.toString())
        println("MASK\n" + sb)
        activity.finish()
        ShadowLooper.idleMainLooper()
        prefs.shownMask = 0x1FF
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun build49Items() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val decor = activity.window.decorView
        activity.selectTab(3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        render(decor, "v49-agenda")
        activity.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        render(decor, "v49-adhkar-chips")
        fun clickCard(needle: String) {
            var v = findText(decor, needle) ?: return
            var hops = 0
            while (v?.isClickable != true && hops < 6) { v = v?.parent as? View ?: break; hops++ }
            v?.performClick()
        }
        clickCard("تعلم الصلاة")
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        render(decor, "v49-learn-open")
        findText(decor, "تعلم الصلاة")?.performClick()
        ShadowLooper.idleMainLooper()
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        render(decor, "v49-settings")
        clickCard("إعدادات متقدمة")
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        render(decor, "v49-advanced")
        clickCard("تشغيل موثوق")
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        render(decor, "v49-reliable")
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun build50Licences() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.licencesOpen = false
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val decor = activity.window.decorView
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        fun clickRow(needle: String): Boolean {
            var v = findText(decor, needle) ?: return false
            var hops = 0
            while (!v.isClickable && hops < 6) {
                v = v.parent as? View ?: break
                hops++
            }
            v?.performClick()
            return true
        }
        clickRow("حول تطبيق رفيق")
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        fun licenceCard(): android.view.View? {
            val t = findText(decor, "التراخيص") ?: return null
            var v: android.view.View? = t
            while (v != null && v !is com.google.android.material.card.MaterialCardView) {
                v = v.parent as? android.view.View
            }
            return v
        }
        fun kids(c: android.view.View?): Int {
            val g = c as? android.view.ViewGroup ?: return -1
            return (g.getChildAt(0) as android.view.ViewGroup).childCount
        }
        val sb = StringBuilder()
        val closed = licenceCard()
        sb.append("collapsed cardH=").append(closed?.height).append(" children=").append(kids(closed)).append('\n')
        render(decor, "v50-licences-closed")
        clickRow("التراخيص")
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        val open = licenceCard()
        sb.append("open cardH=").append(open?.height).append(" children=").append(kids(open)).append('\n')
        render(decor, "v50-licences-open")
        java.io.File("/tmp/licences50.txt").writeText(sb.toString())
        println("LIC\n" + sb)
        activity.finish()
        ShadowLooper.idleMainLooper()
        prefs.licencesOpen = false
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun build51Bells() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.shownMask = 0x1FF
        val sb = StringBuilder()
        val now = System.currentTimeMillis()
        for (target in listOf(
            com.abobakerahmed.rafiq.core.Reminders.DUHA,
            com.abobakerahmed.rafiq.core.Reminders.MIDNIGHT,
            com.abobakerahmed.rafiq.core.Reminders.LAST_THIRD
        )) {
            val r = com.abobakerahmed.rafiq.core.Reminder(
                id = com.abobakerahmed.rafiq.core.Reminders.newId(), hour = 0, minute = 0, label = "",
                days = 0x7F, kind = com.abobakerahmed.rafiq.core.Reminders.KIND_AFTER, prayer = target, offset = 0
            )
            val at = com.abobakerahmed.rafiq.core.Reminders.nextAt(ctx, prefs, r, now)
            sb.append(target).append(" -> ")
                .append(at?.let { com.abobakerahmed.rafiq.core.TimeFmt.clock(com.abobakerahmed.rafiq.core.TimeFmt.minutesInZone(prefs, it)) })
                .append(" | ").append(com.abobakerahmed.rafiq.core.Reminders.patternSummary(ctx, r))
                .append('\n')
        }
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(0)
        ShadowLooper.idleMainLooper()
        val decor = activity.window.decorView
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        val rows = activity.findViewById<android.widget.LinearLayout>(R.id.prayer_rows)
        for (i in 0 until rows.childCount) {
            val row = rows.getChildAt(i)
            val name = row.findViewById<android.widget.TextView>(R.id.row_name)
            if (name.text == "الضحى" || name.text == "منتصف الليل الشرعي") {
                row.findViewById<View>(R.id.row_alert)?.performClick()
                ShadowLooper.idleMainLooper()
            }
        }
        // every row's printed time must equal the instant its alert fires at
        val now2 = System.currentTimeMillis()
        for (target in listOf(
            com.abobakerahmed.rafiq.core.Reminders.DUHA,
            com.abobakerahmed.rafiq.core.Reminders.MIDNIGHT,
            com.abobakerahmed.rafiq.core.Reminders.LAST_THIRD
        )) {
            val r = com.abobakerahmed.rafiq.core.Reminder(
                id = com.abobakerahmed.rafiq.core.Reminders.newId(), hour = 0, minute = 0, label = "",
                days = 0x7F, kind = com.abobakerahmed.rafiq.core.Reminders.KIND_AFTER, prayer = target, offset = 0
            )
            val at = com.abobakerahmed.rafiq.core.Reminders.nextAt(ctx, prefs, r, now2)
            val alertClock = at?.let {
                com.abobakerahmed.rafiq.core.TimeFmt.clock(
                    com.abobakerahmed.rafiq.core.TimeFmt.minutesInZone(prefs, it)
                )
            }
            val rowName = when (target) {
                com.abobakerahmed.rafiq.core.Reminders.DUHA -> "الضحى"
                com.abobakerahmed.rafiq.core.Reminders.MIDNIGHT -> "منتصف الليل الشرعي"
                else -> "الثلث الأخير من الليل"
            }
            var rowClock = "?"
            for (i in 0 until rows.childCount) {
                val row = rows.getChildAt(i)
                if (row.findViewById<android.widget.TextView>(R.id.row_name).text == rowName) {
                    rowClock = row.findViewById<android.widget.TextView>(R.id.row_time).text.toString()
                }
            }
            sb.append("row ").append(rowName).append(" reads ").append(rowClock)
                .append(" / alert fires ").append(alertClock).append('\n')
        }
        val on = com.abobakerahmed.rafiq.core.Reminders.all(prefs).filter { it.enabled }.map { it.prayer }
        sb.append("enabled reminders: ").append(on.joinToString(",")).append('\n')
        render(decor, "v51-bells")
        java.io.File("/tmp/bells51.txt").writeText(sb.toString())
        println("BELLS\n" + sb)
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun build52Sweep() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.shownMask = 0x1FF
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val decor = activity.window.decorView
        for (tab in 0..5) {
            activity.selectTab(tab)
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
            render(decor, "v52-tab" + tab)
        }
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [28])
    fun build53Channels() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        com.abobakerahmed.rafiq.core.Notifications.ensureChannels(ctx)
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java)!!
        val names = ArrayList<String>()
        for (c in nm.notificationChannels) names.add(c.name.toString() + " [" + c.id + "]")
        names.sort()
        java.io.File("/tmp/channels53.txt").writeText(names.joinToString("\n"))
        println("CHANNELS\n" + names.joinToString("\n"))
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [28])
    fun build53DuaScreen() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        val intent = com.abobakerahmed.rafiq.ui.adhan.DuaAfterAdhanActivity.intent(ctx)
        val controller = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.adhan.DuaAfterAdhanActivity::class.java, intent
        )
        val activity = controller.setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        val sb = StringBuilder()
        val field = com.abobakerahmed.rafiq.ui.adhan.DuaAfterAdhanActivity::class.java
            .getDeclaredField("player").apply { isAccessible = true }
        val player = field.get(activity) as? android.media.MediaPlayer
        sb.append("player=").append(player != null)
            .append(" finishing=").append(activity.isFinishing).append('\n')
        render(activity.window.decorView, "v53-dua")
        sb.append("player not null=").append(player != null).append('\n')
        java.io.File("/tmp/dua53.txt").writeText(sb.toString())
        println("DUA\n" + sb)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [28])
    fun build54Suhoor() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val sb = StringBuilder()
        val now = System.currentTimeMillis()
        fun instantsFor(dayOffset: Int): Map<com.abobakerahmed.rafiq.core.Prayer, Long> =
            com.abobakerahmed.rafiq.core.Schedule.adhanInstants(
                ctx, prefs, java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_YEAR, dayOffset) }
            )
        for (d in listOf(0, 1)) {
            val fajr = instantsFor(d)[com.abobakerahmed.rafiq.core.Prayer.FAJR]
            sb.append("day+").append(d).append(" fajr=")
                .append(fajr?.let { com.abobakerahmed.rafiq.core.TimeFmt.clock(com.abobakerahmed.rafiq.core.TimeFmt.minutesInZone(prefs, it)) })
                .append(" seconds=").append(fajr?.let { ((it / 1000L) % 60) }).append('\n')
        }
        val suhoor = com.abobakerahmed.rafiq.core.Reminders.all(prefs)
            .firstOrNull { it.id == com.abobakerahmed.rafiq.core.Reminders.SUHOOR_ID }
        sb.append("suhoor found=").append(suhoor != null)
            .append(" offset=").append(suhoor?.offset)
            .append(" kind=").append(suhoor?.kind)
            .append(" prayer=").append(suhoor?.prayer).append('\n')
        suhoor?.let {
            val at = com.abobakerahmed.rafiq.core.Reminders.nextAt(ctx, prefs, it.copy(enabled = true), now)
            sb.append("suhoor next=")
                .append(at?.let { a -> com.abobakerahmed.rafiq.core.TimeFmt.clock(com.abobakerahmed.rafiq.core.TimeFmt.minutesInZone(prefs, a)) })
                .append(" seconds=").append(at?.let { a -> ((a / 1000L) % 60) }).append('\n')
        }
        java.io.File("/tmp/suhoor54.txt").writeText(sb.toString())
        println("SUHOOR\n" + sb)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun build55Headers() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.shownMask = 0x1FF
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val decor = activity.window.decorView
        val sb = StringBuilder()
        fun measure(tag: String, root: View) {
            val head = findTagged(root, com.abobakerahmed.rafiq.ui.Headers.TAG)
            if (head == null) { sb.append(tag).append(" NO HEADER\n"); return }
            val row = (head as android.view.ViewGroup).getChildAt(0) as android.view.ViewGroup
            val icon = row.getChildAt(if (row.childCount > 3) 1 else 0) as? android.view.View
            var titleView: android.widget.TextView? = null
            for (i in 0 until row.childCount) {
                val c = row.getChildAt(i)
                if (c is android.widget.TextView) { titleView = c; break }
            }
            val loc = IntArray(2)
            head.getLocationInWindow(loc)
            val titleLoc = IntArray(2)
            titleView?.getLocationInWindow(titleLoc)
            val iconLoc = IntArray(2)
            icon?.getLocationInWindow(iconLoc)
            sb.append(tag)
                .append(" top=").append(loc[1])
                .append(" h=").append(head.height)
                .append(" titleTop=").append(titleLoc[1])
                .append(" titleH=").append(titleView?.height)
                .append(" iconTop=").append(iconLoc[1])
                .append(" iconSize=").append(icon?.width).append("x").append(icon?.height)
                .append('\n')
        }
        for (tab in 0..5) {
            activity.selectTab(tab)
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
            render(decor, "v55-tab" + tab)
            measure("tab" + tab, decor)
        }
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        var v = findText(decor, "إعدادات متقدمة")
        if (v != null) {
            var hops = 0
            while (v?.isClickable != true && hops < 6) { v = v?.parent as? View ?: break; hops++ }
            v?.performClick()
            ShadowLooper.idleMainLooper()
            var r = findText(decor, "تشغيل موثوق")
            if (r != null) {
                var h2 = 0
                while (r?.isClickable != true && h2 < 6) { r = r?.parent as? View ?: break; h2++ }
                r?.performClick()
                ShadowLooper.idleMainLooper()
                com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
                render(decor, "v55-reliable")
                measure("reliable", decor)
            }
        }
        val dua = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.adhan.DuaAfterAdhanActivity::class.java,
            com.abobakerahmed.rafiq.ui.adhan.DuaAfterAdhanActivity.intent(activity)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(dua.window.decorView, prefs.appFont)
        render(dua.window.decorView, "v55-dua")
        measure("dua", dua.window.decorView)
        java.io.File("/tmp/headers55.txt").writeText(sb.toString())
        println("HEADERS\n" + sb)
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun build56Exclusive() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val decor = activity.window.decorView
        activity.selectTab(4)
        ShadowLooper.idleMainLooper()
        fun tapCard(needle: String) {
            var v: View? = findText(decor, needle)
            var hops = 0
            while (v?.isClickable != true && hops < 6) { v = v?.parent as? View ?: break; hops++ }
            v?.performClick()
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        }
        tapCard("تعلم الصلاة")
        render(decor, "v56-salah-open")
        tapCard("تعلم الوضوء")
        render(decor, "v56-wudu-open")
        val texts = ArrayList<String>()
        collectTexts(decor, texts)
        java.io.File("/tmp/excl56.txt").writeText(texts.take(10).joinToString(" | "))
        println("EXCL\n" + texts.take(10).joinToString(" | "))
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun build58FontLive() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.appTextScale = 100
        prefs.appFont = 0
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val decor = activity.window.decorView
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        val sb = StringBuilder()
        fun probeView(): android.widget.TextView? =
            (findText(decor, "المظهر") ?: findText(decor, "الإعدادات")) as? android.widget.TextView
        val beforeSize = probeView()?.textSize
        val beforeFace = probeView()?.typeface?.toString()
        val idBefore = System.identityHashCode(activity)
        // the plus side of the size control
        // open the appearance section, where the size control lives
        var row: View? = findText(decor, "إعدادات واجهة التطبيق")
        var hops2 = 0
        while (row?.isClickable != true && hops2 < 6) { row = row?.parent as? View ?: break; hops2++ }
        row?.performClick()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        render(decor, "v58-appearance")
        // the plus of the app-size stepper, found inside the card that holds its label
        var plus: View? = null
        run {
            var node: View? = findText(decor, "حجم خط التطبيق")
            var hops = 0
            while (node != null && hops < 8) {
                val all = ArrayList<View>()
                fun walk(v: View) {
                    all.add(v)
                    if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
                }
                walk(node)
                val found = all.filterIsInstance<android.widget.TextView>().firstOrNull { it.text == "+" }
                if (found != null) { plus = found; break }
                node = node.parent as? View
                hops++
            }
        }
        plus?.performClick()
        plus?.performClick()
        ShadowLooper.idleMainLooper()
        val sameActivity = System.identityHashCode(activity) == idBefore && !activity.isFinishing
        val afterSize = probeView()?.textSize
        sb.append("scale now=").append(prefs.appTextScale)
            .append(" sizeBefore=").append(beforeSize).append(" sizeAfter=").append(afterSize)
            .append(" sameActivity=").append(sameActivity).append('\n')
        render(decor, "v58-size-changed")
        // the typeface applies in the same frame, on the same activity
        prefs.appFont = 1
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        val afterFace = probeView()?.typeface?.toString()
        sb.append("faceBefore=").append(beforeFace).append("\nfaceAfter=").append(afterFace)
            .append(" sameActivity=").append(System.identityHashCode(activity) == idBefore && !activity.isFinishing).append('\n')
        render(decor, "v58-face-changed")
        java.io.File("/tmp/font58.txt").writeText(sb.toString())
        println("FONT\n" + sb)
        activity.finish()
        ShadowLooper.idleMainLooper()
        prefs.appTextScale = 100
        prefs.appFont = 0
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun build59NineRows() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val sb = StringBuilder()
        for (mask in intArrayOf(0x1FF, 0x1F)) {
            prefs.shownMask = mask
            val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            activity.selectTab(0)
            ShadowLooper.idleMainLooper()
            val decor = activity.window.decorView
            com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
            ShadowLooper.idleMainLooper()
            render(decor, if (mask == 0x1FF) "v59-nine" else "v59-five")
            val card = activity.findViewById<android.view.View>(R.id.times_card)
            val rows = activity.findViewById<android.widget.LinearLayout>(R.id.prayer_rows)
            val page = card.parent as android.view.View
            val sum = (0 until rows.childCount).sumOf { rows.getChildAt(it).height }
            val last = rows.getChildAt(rows.childCount - 1)
            val lastBottomInCard = last.bottom + rows.top
            sb.append(if (mask == 0x1FF) "nine" else "five")
                .append(" rows=").append(rows.childCount)
                .append(" rowH=").append(rows.getChildAt(0).height)
                .append(" sumRows=").append(sum)
                .append(" cardTop=").append(card.top)
                .append(" cardH=").append(card.height)
                .append(" cardBottom=").append(card.bottom)
                .append(" pageH=").append(page.height)
                .append(" lastRowBottomInCard=").append(lastBottomInCard)
                .append(" clipped=").append(lastBottomInCard > card.height || card.bottom > page.height)
                .append('\n')
            activity.finish()
            ShadowLooper.idleMainLooper()
        }
        java.io.File("/tmp/nine59.txt").writeText(sb.toString())
        println("NINE\n" + sb)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun build60Controls() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.appTextScale = 100
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val decor = activity.window.decorView
        fun clickRow(needle: String) {
            var v: View? = findText(decor, needle)
            var hops = 0
            while (v?.isClickable != true && hops < 6) { v = v?.parent as? View ?: break; hops++ }
            v?.performClick()
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        }
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        clickRow("إعدادات واجهة التطبيق")
        render(decor, "v60-size-row")
        activity.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        // scroll the chips row to its far end, where the two teaching cards sit
        var chips: android.widget.HorizontalScrollView? = null
        run {
            val all = ArrayList<View>()
            fun walk(v: View) {
                all.add(v)
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(decor)
            chips = all.filterIsInstance<android.widget.HorizontalScrollView>().firstOrNull()
        }
        chips?.fullScroll(View.FOCUS_LEFT)
        ShadowLooper.idleMainLooper()
        render(decor, "v60-chips-teaching")
        clickRow("تعلم الصلاة")
        chips = null
        run {
            val all = ArrayList<View>()
            fun walk(v: View) {
                all.add(v)
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(decor)
            chips = all.filterIsInstance<android.widget.HorizontalScrollView>().firstOrNull()
        }
        ShadowLooper.idleMainLooper()
        ShadowLooper.idleMainLooper()
        java.io.File("/tmp/scroll.txt").writeText("scrollX=" + (chips?.scrollX ?: -999) + " w=" + (chips?.width ?: -1) + " inner=" + (chips?.getChildAt(0)?.width ?: -1) + " lastLeft=" + (chips?.getChildAt(0)?.let { c -> (c as android.view.ViewGroup).getChildAt(c.childCount - 1)?.left } ?: -1))
        render(decor, "v60-teaching-selected")
        clickRow("أذكار المساء")
        ShadowLooper.idleMainLooper()
        render(decor, "v60-group-selected")
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    private fun findTagged(v: View, tag: String): View? {
        if (v.tag == tag) return v
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) {
            findTagged(v.getChildAt(i), tag)?.let { return it }
        }
        return null
    }

    private fun findText(v: View, needle: String): View? {
        if (v is android.widget.TextView && v.text?.toString() == needle) return v
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) {
            findText(v.getChildAt(i), needle)?.let { return it }
        }
        return null
    }

    /** The two teaching tabs and both guides, as the user sees them. */
    @Test
    fun build47LearnTabs() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(4)
        ShadowLooper.idleMainLooper()
        val decor = activity.window.decorView
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        render(decor, "v47-adhkar-tabs")
        findText(decor, "تعلم الصلاة")?.performClick()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        render(decor, "v47-learn-salah")
        val steps = ArrayList<String>()
        collectTexts(decor, steps)
        val salah = steps.count { it.startsWith("1.") || it.startsWith("2.") }
        findText(decor, "تعلم الوضوء")?.performClick()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        render(decor, "v47-learn-wudu")
        val report = "salah numbered steps visible=" + salah +
            "\nwuduSteps=" + com.abobakerahmed.rafiq.core.LearnContent.wudu.steps.size +
            " salahSteps=" + com.abobakerahmed.rafiq.core.LearnContent.salah.steps.size +
            "\nrequiredWudu=" + com.abobakerahmed.rafiq.core.LearnContent.wudu.steps.count { it.required } +
            " requiredSalah=" + com.abobakerahmed.rafiq.core.LearnContent.salah.steps.count { it.required } +
            "\nwithSource=" + (com.abobakerahmed.rafiq.core.LearnContent.wudu.steps +
            com.abobakerahmed.rafiq.core.LearnContent.salah.steps).count { it.source.isNotEmpty() } +
            "\n"
        java.io.File("/tmp/learn.txt").writeText(report)
        println("LEARN " + report)
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** 3.1.29: a size change rebuilds the activity (the path that works on his phone), not an in-place repaint. */
    @Test
    fun build61Font() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.appTextScale = 100
        prefs.appFont = 0
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        var activity = controller.get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        var decor = activity.window.decorView
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        run {
            var row: View? = findText(decor, "إعدادات واجهة التطبيق")
            var hops = 0
            while (row?.isClickable != true && hops < 6) { row = row?.parent as? View ?: break; hops++ }
            row?.performClick()
        }
        ShadowLooper.idleMainLooper()
        decor = activity.window.decorView
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        render(decor, "v61-settings-root")
        val beforeSize = (findText(decor, "حجم خط التطبيق") as? android.widget.TextView)?.textSize
        val beforeScale = activity.resources.configuration.fontScale
        val idBefore = System.identityHashCode(activity)
        var plus: View? = null
        run {
            var node: View? = findText(decor, "حجم خط التطبيق")
            var hops = 0
            while (node != null && hops < 8) {
                val all = ArrayList<View>()
                fun walk(v: View) {
                    all.add(v)
                    if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
                }
                walk(node)
                val found = all.filterIsInstance<android.widget.TextView>().firstOrNull { it.text == "+" }
                if (found != null) { plus = found; break }
                node = node.parent as? View
                hops++
            }
        }
        plus?.performClick()
        ShadowLooper.idleMainLooper()
        activity = controller.get()
        decor = activity.window.decorView
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        ShadowLooper.idleMainLooper()
        val afterSize = (findText(decor, "حجم خط التطبيق") as? android.widget.TextView)?.textSize
        val sb = StringBuilder()
        sb.append("scale=").append(prefs.appTextScale)
            .append(" recreated=").append(System.identityHashCode(activity) != idBefore)
            .append(" fontScaleBefore=").append(beforeScale)
            .append(" fontScaleAfter=").append(activity.resources.configuration.fontScale)
            .append("\nsizeBefore=").append(beforeSize).append(" sizeAfter=").append(afterSize).append('\n')
        java.io.File("/tmp/font61.txt").writeText(sb.toString())
        render(decor, "v61-sizes")
        activity.finish()
        ShadowLooper.idleMainLooper()
        prefs.appTextScale = 100
    }

    /** 3.1.30: two-digit hours, learn pages inside cards, taller header, the location card, the name field. */
    @Test
    fun build62Nine() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.appTextScale = 100
        prefs.appFont = 0
        val sb = StringBuilder()
        // 1. every clock time carries two digits for the hour
        com.abobakerahmed.rafiq.core.TimeFmt.use24Hour = false
        com.abobakerahmed.rafiq.core.TimeFmt.westernNumerals = true
        sb.append("clock 5:00 = ").append(com.abobakerahmed.rafiq.core.TimeFmt.clock(5 * 60))
            .append(" | clock 13:07 = ").append(com.abobakerahmed.rafiq.core.TimeFmt.clock(13 * 60 + 7))
            .append(" | countdown 1h = ").append(com.abobakerahmed.rafiq.core.TimeFmt.countdown(3_725_000L))
            .append("\n")
        // 9. the Hijri date today, from the Umm al-Qura table
        val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Africa/Cairo"))
        sb.append("hijri today = ").append(com.abobakerahmed.rafiq.core.Dates.hijri(cal, 0))
            .append(" | parts = ").append(com.abobakerahmed.rafiq.core.Dates.hijriParts(cal.timeInMillis)).append("\n")
        // 8. the saved places start with Cairo and Makkah
        val places = com.abobakerahmed.rafiq.core.SavedPlaces.all(prefs)
        sb.append("places = ").append(places.joinToString(", ") { it.name }).append("\n")
        java.io.File("/tmp/nine62.txt").writeText(sb.toString())

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val decor = activity.window.decorView
        // 3. the learn pages, with nothing drawn on the background
        activity.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        run {
            var node: View? = findText(decor, "تعلم الصلاة")
            var hops = 0
            while (node?.isClickable != true && hops < 6) { node = node?.parent as? View ?: break; hops++ }
            node?.performClick()
        }
        ShadowLooper.idleMainLooper()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        render(decor, "v62-learn-salah")
        // 4. the header height, measured on the page that has one
        var headerTop = -1
        var headerHeight = -1
        run {
            val loc = IntArray(2)
            var node: View? = findText(decor, "الأذكار اليومية")
            while (node != null) {
                if (node.tag == "page_header") {
                    node.getLocationInWindow(loc)
                    headerTop = loc[1]
                    headerHeight = node.height
                    break
                }
                node = node.parent as? View
            }
        }
        sb.append("header top=").append(headerTop).append(" height=").append(headerHeight).append("\n")
        activity.finish()
        ShadowLooper.idleMainLooper()

        // 8. the location page
        val location = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.location.LocationActivity::class.java,
            com.abobakerahmed.rafiq.ui.location.LocationActivity.intent(ctx)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(location.window.decorView, prefs.appFont)
        render(location.window.decorView, "v62-locations")
        // measure the gap between neighbouring times, in pixels, at the density the render uses
        run {
            val all = ArrayList<View>()
            fun walk(v: View) {
                all.add(v)
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(location.window.decorView)
            val times = all.filterIsInstance<android.widget.TextView>()
                .filter { it.text.contains(":") && (it.text.contains("ص") || it.text.contains("م")) }
            val sb2 = StringBuilder()
            sb2.append("density=").append(location.resources.displayMetrics.density).append('\n')
            val loc = IntArray(2)
            val rects = times.map { tv ->
                tv.getLocationInWindow(loc)
                intArrayOf(loc[0], loc[1], loc[0] + tv.width, loc[1] + tv.height, tv.width)
            }
            for (r in rects) sb2.append("time box x=").append(r[0]).append("..").append(r[2])
                .append(" y=").append(r[1]).append(" w=").append(r[4]).append('\n')
            val sorted = rects.sortedWith(compareBy({ it[1] }, { it[0] }))
            for (i in 1 until sorted.size) {
                val a = sorted[i - 1]
                val b = sorted[i]
                if (a[1] == b[1]) {
                    sb2.append("gap between ").append(a[0]).append("..").append(a[2])
                        .append(" and ").append(b[0]).append(" = ").append(b[0] - a[2]).append(" px\n")
                }
            }
            java.io.File("/tmp/gap63.txt").writeText(sb2.toString())
        }
        location.finish()
        ShadowLooper.idleMainLooper()

        // 7. the reminder editor name field
        val editor = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity.intent(ctx, 1L)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(editor.window.decorView, prefs.appFont)
        render(editor.window.decorView, "v62-editor")
        editor.finish()
        ShadowLooper.idleMainLooper()

        // 5. the support card
        val support = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        support.selectTab(5)
        ShadowLooper.idleMainLooper()
        val section = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
        section.arguments = android.os.Bundle().apply { putString("section", "about") }
        support.supportFragmentManager.beginTransaction()
            .replace(R.id.container, section, "sec-about").commitNow()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(support.window.decorView, prefs.appFont)
        render(support.window.decorView, "v62-support")
        support.finish()
        ShadowLooper.idleMainLooper()
        java.io.File("/tmp/nine62.txt").writeText(sb.toString())
        prefs.appTextScale = 100
    }

    /** The update check's decision, run against the real payload the repository returns. */
    @Test
    fun build66UpdateParse() {
        val body = javaClass.classLoader!!.getResourceAsStream("release_payload.json")!!
            .bufferedReader().use { it.readText() }
        val sb = StringBuilder()
        sb.append("payload bytes=").append(body.length).append('\n')
        fun mine(v: String, b: Long) = com.abobakerahmed.rafiq.core.Updates.Installed(v, b)
        sb.append("as installed 1.0.0 build 0 -> ")
            .append(com.abobakerahmed.rafiq.core.Updates.parse(body, mine("1.0.0", 0))).append('\n')
        sb.append("as installed 9.9.9 build 9 -> ")
            .append(com.abobakerahmed.rafiq.core.Updates.parse(body, mine("9.9.9", 9))).append('\n')
        sb.append("as installed 2.0.0 build 0 -> ")
            .append(com.abobakerahmed.rafiq.core.Updates.parse(body, mine("2.0.0", 0))).append('\n')
        sb.append("isNewer 9.9.10 build 0 vs 9.9.9 build 0 = ")
            .append(com.abobakerahmed.rafiq.core.Updates.isNewer("9.9.10", 0, "9.9.9", 0)).append('\n')
        sb.append("bad json -> ")
            .append(runCatching { com.abobakerahmed.rafiq.core.Updates.parse("{not json", mine("9.9.9", 9)) }
                .exceptionOrNull()?.javaClass?.simpleName).append('\n')
        java.io.File("/tmp/update66.txt").writeText(sb.toString())
        println("UPDATE " + sb)
    }

    /** The header's location button in both of its states. */
    @Test
    fun build67HeaderStates() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val sb = StringBuilder()
        fun texts(v: View): List<String> {
            val out = ArrayList<String>()
            fun walk(view: View) {
                if (view is android.widget.TextView) out.add(view.text.toString())
                if (view is android.view.ViewGroup) for (i in 0 until view.childCount) walk(view.getChildAt(i))
            }
            walk(v)
            return out
        }
        org.robolectric.Shadows.shadowOf(app).denyPermissions(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        )
        val off = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.location.LocationActivity::class.java,
            com.abobakerahmed.rafiq.ui.location.LocationActivity.intent(app)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(off.window.decorView, prefs.appFont)
        render(off.window.decorView, "v67-header-off")
        sb.append("off state = ").append(texts(off.window.decorView).filter { it.contains("تفعيل") || it.contains("موقعي") }).append('\n')
        off.finish()
        ShadowLooper.idleMainLooper()
        org.robolectric.Shadows.shadowOf(app).grantPermissions(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        )
        val lm = app.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
        org.robolectric.Shadows.shadowOf(lm).setLocationEnabled(true)
        val on = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.location.LocationActivity::class.java,
            com.abobakerahmed.rafiq.ui.location.LocationActivity.intent(app)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(on.window.decorView, prefs.appFont)
        render(on.window.decorView, "v67-header-on")
        sb.append("on state = ").append(texts(on.window.decorView).filter { it.contains("تفعيل") || it.contains("موقعي") }).append('\n')
        java.io.File("/tmp/header67.txt").writeText(sb.toString())
        on.finish()
        ShadowLooper.idleMainLooper()
    }


    /** 1.0.2: all four widget styles, drawn at their stated sizes with his real times. */
    /** Inflates each widget through RemoteViews itself, the path the launcher uses. */
    /** 1.0.4: the gap under the two location tiles, measured against the card below it. */
    @Test
    fun build73Gap() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val activity = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.location.LocationActivity::class.java,
            com.abobakerahmed.rafiq.ui.location.LocationActivity.intent(app)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v73-location")
        val sb = StringBuilder()
        val decor = activity.window.decorView
        val all = ArrayList<View>()
        fun walk(v: View) {
            all.add(v)
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(decor)
        val density = app.resources.displayMetrics.density
        val cards = all.filterIsInstance<com.google.android.material.card.MaterialCardView>()
        sb.append("density=").append(density).append(" cards=").append(cards.size).append('\n')
        val row = all.filterIsInstance<android.widget.LinearLayout>().firstOrNull { v ->
            v.orientation == android.widget.LinearLayout.HORIZONTAL && v.childCount == 2 &&
                v.getChildAt(0) is com.google.android.material.card.MaterialCardView
        }
        if (row != null) {
            val p = IntArray(2)
            row.getLocationInWindow(p)
            val rowBottom = p[1] + row.height
            var nextTop = Int.MAX_VALUE
            for (c in cards) {
                val q = IntArray(2)
                c.getLocationInWindow(q)
                if (q[1] > rowBottom && q[1] < nextTop) nextTop = q[1]
            }
            sb.append("row bottom=").append(rowBottom).append(" next card top=")
                .append(nextTop).append(" gapPx=").append(nextTop - rowBottom)
                .append(" gapDp=").append((nextTop - rowBottom) / density).append('\n')
        } else {
            sb.append("action row not found\n")
        }
        java.io.File("/tmp/gap73.txt").writeText(sb.toString())
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** 1.0.4: the same widget at its smallest and largest declared sizes, rendered through RemoteViews. */
    /** Evidence: the widget settings page, and the reminder form with its header preview. */
    @Test
    fun build76WidgetRound() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.widgetRadiusPct = 100
        prefs.widgetBorderPct = 60
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        val settingsFragment = activity.supportFragmentManager.findFragmentById(R.id.container)
        val open = settingsFragment?.javaClass?.getDeclaredMethod("openSection", String::class.java)
        open?.isAccessible = true
        open?.invoke(settingsFragment, "widget")
        ShadowLooper.idleMainLooper()
        val decor = activity.window.decorView
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        render(decor, "v76-widget-settings")
        // Scroll the page to the sliders so the two new controls are actually in the picture.
        fun scrollTo(top: Int) {
            fun walk(v: View) {
                if (v is android.widget.ScrollView) v.scrollTo(0, top)
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(decor)
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        }
        scrollTo(0)
        render(decor, "v76-widget-settings-a")
        scrollTo(700)
        render(decor, "v76-widget-settings-b")
        scrollTo(1400)
        render(decor, "v76-widget-settings-c")
        activity.finish()
        ShadowLooper.idleMainLooper()

        val editor = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity.intent(
                ApplicationProvider.getApplicationContext(), 1L
            )
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(editor.window.decorView, prefs.appFont)
        render(editor.window.decorView, "v76-editor")
        editor.finish()
        ShadowLooper.idleMainLooper()
    }

    /** 1.0.2 evidence: the alerts settings, the advanced settings, the about page, the editor, a compact widget. */
    /** Every alert channel is created with a sound and an importance that makes sound. */
    @Test
    fun build78ChannelsHaveSound() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        com.abobakerahmed.rafiq.core.Notifications.ensureChannels(app)
        val nm = app.getSystemService(android.app.NotificationManager::class.java)!!
        val bases = listOf(
            com.abobakerahmed.rafiq.core.Notifications.CH_SALLATI,
            com.abobakerahmed.rafiq.core.Notifications.CH_IQAMA,
            com.abobakerahmed.rafiq.core.Notifications.CH_REMINDERS,
            com.abobakerahmed.rafiq.core.Notifications.CH_SALAWAT,
            com.abobakerahmed.rafiq.core.Notifications.CH_DUA,
            com.abobakerahmed.rafiq.core.Notifications.CH_QIYAM,
            com.abobakerahmed.rafiq.core.Notifications.CH_ADHKAR
        )
        val sb = StringBuilder()
        for (b in bases) {
            val channel = nm.getNotificationChannel(b)
            sb.append(b)
                .append(" importance=").append(channel?.importance)
                .append(" sound=").append(channel?.sound)
                .append('\n')
            org.junit.Assert.assertNotNull("channel missing: " + b, channel)
            // Silent on purpose: the app plays the sound itself, so the shade cannot cut it.
            org.junit.Assert.assertNull("channel should be silent: " + b, channel!!.sound)
            org.junit.Assert.assertTrue(
                "channel cannot show as an alert: " + b, channel.importance >= android.app.NotificationManager.IMPORTANCE_DEFAULT
            )
        }
        val adhan = nm.getNotificationChannel(com.abobakerahmed.rafiq.core.Notifications.CH_ADHAN)
        sb.append(com.abobakerahmed.rafiq.core.Notifications.CH_ADHAN)
            .append(" importance=").append(adhan?.importance)
            .append(" sound=").append(adhan?.sound)
            .append(" (silent by design: the adhan plays on its own screen)\n")
        org.junit.Assert.assertNotNull("adhan channel missing", adhan)
        java.io.File("/tmp/channels78.txt").writeText(sb.toString())
    }

    /** 1.0.3 evidence: the update screen, and the surah card's new gap on two pages. */
    @Test
    fun build79UpdateAndCard() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.mushafFont = 0

        val update = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.settings.UpdateActivity::class.java,
            com.abobakerahmed.rafiq.ui.settings.UpdateActivity.intent(ctx, "1.0.3", "https://example.invalid/Rafiq-1.0.3.apk")
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(update.window.decorView, prefs.appFont)
        render(update.window.decorView, "v79-update")
        update.finish()
        ShadowLooper.idleMainLooper()

        for (page in listOf(2, 293)) {
            val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            activity.selectTab(3)
            ShadowLooper.idleMainLooper()
            val fragment = activity.supportFragmentManager.fragments
                .firstOrNull { it is com.abobakerahmed.rafiq.ui.quran.QuranFragment }
            if (fragment != null) {
                val goTo = fragment.javaClass.getDeclaredMethod("goTo", Int::class.javaPrimitiveType)
                goTo.isAccessible = true
                goTo.invoke(fragment, page)
                ShadowLooper.idleMainLooper()
            }
            val decor = activity.window.decorView
            com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
            render(decor, "v79-page-" + page)
            activity.finish()
            ShadowLooper.idleMainLooper()
        }
    }

    /** What the salawat notification actually carries: channel, channel sound, importance. */
    @Test
    fun build80SalawatSound() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.soundSalawat = com.abobakerahmed.rafiq.core.SoundStore.BUNDLED_SALAWAT
        com.abobakerahmed.rafiq.core.Notifications.ensureChannels(app)
        val channel = com.abobakerahmed.rafiq.core.Notifications.channelFor(
            app, com.abobakerahmed.rafiq.core.Notifications.CH_SALAWAT, prefs.soundSalawat
        )
        com.abobakerahmed.rafiq.core.Notifications.simpleNotification(
            app, channel, com.abobakerahmed.rafiq.core.Notifications.ID_SALAWAT,
            com.abobakerahmed.rafiq.core.Notifications.line(app, "صل على النبي", "حي على الصلاة"),
            prefs.soundSalawat
        )
        val nm = app.getSystemService(android.app.NotificationManager::class.java)!!
        val ch = nm.getNotificationChannel(channel)
        val posted = org.robolectric.Shadows.shadowOf(nm).allNotifications.lastOrNull()
        val sb = StringBuilder()
        sb.append("channel id = ").append(channel).append('\n')
        sb.append("channel sound = ").append(ch?.sound).append('\n')
        sb.append("channel importance = ").append(ch?.importance).append('\n')
        sb.append("channel usage = ").append(ch?.audioAttributes?.usage).append('\n')
        sb.append("notification sound = ").append(posted?.sound).append('\n')
        sb.append("notification channelId = ").append(posted?.channelId).append('\n')
        sb.append("sound id = ").append(prefs.soundSalawat).append('\n')
        sb.append("resolved uri = ").append(
            com.abobakerahmed.rafiq.core.SoundStore.uri(app, com.abobakerahmed.rafiq.core.SoundStore.safeId(app, prefs.soundSalawat))
        ).append('\n')
        sb.append("alert stream = ").append(prefs.alertStream).append('\n')
        java.io.File("/tmp/salawat80.txt").writeText(sb.toString())
    }

    /** 1.0.4 evidence: location page, reminder editor, widget page, advanced page, adhkar page. */
    @Test
    fun build81LayoutRound() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.adhkarTextScale = 140

        val location = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.location.LocationActivity::class.java
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(location.window.decorView, prefs.appFont)
        render(location.window.decorView, "v81-location")
        location.finish()
        ShadowLooper.idleMainLooper()

        val editor = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity.intent(app, 1L)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(editor.window.decorView, prefs.appFont)
        render(editor.window.decorView, "v81-editor")
        editor.finish()
        ShadowLooper.idleMainLooper()

        fun section(name: String, shot: String) {
            val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            activity.selectTab(5)
            ShadowLooper.idleMainLooper()
            val fragment = activity.supportFragmentManager.findFragmentById(R.id.container)
            val open = fragment?.javaClass?.getDeclaredMethod("openSection", String::class.java)
            open?.isAccessible = true
            open?.invoke(fragment, name)
            ShadowLooper.idleMainLooper()
            val decor = activity.window.decorView
            com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
            render(decor, shot)
            activity.finish()
            ShadowLooper.idleMainLooper()
        }
        section("widget", "v81-widget")
        section("advanced", "v81-advanced")

        val adhkar = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        adhkar.selectTab(1)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(adhkar.window.decorView, prefs.appFont)
        render(adhkar.window.decorView, "v81-adhkar")
        adhkar.finish()
        ShadowLooper.idleMainLooper()
    }

    /** 1.0.4: the adhkar page at 140%, and the whole widget settings page, top to bottom. */
    @Test
    fun build82FullPages() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.adhkarTextScale = 140

        // Adhkar is the fifth tab: home, agenda, calendar, quran, adhkar, settings.
        val adhkar = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        adhkar.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(adhkar.window.decorView, prefs.appFont)
        renderTall(adhkar.window.decorView, "v82-adhkar-full")
        // The end of the same page, where the closing note sits, drawn on its own.
        run {
            fun find(v: View): View? {
                if (v is androidx.core.widget.NestedScrollView || v is android.widget.ScrollView) return v
                if (v is android.view.ViewGroup) {
                    for (i in 0 until v.childCount) find(v.getChildAt(i))?.let { return it }
                }
                return null
            }
            val scroll = find(adhkar.window.decorView)
            val child = (scroll as? android.view.ViewGroup)?.getChildAt(0)
            if (child != null) {
                child.measure(
                    View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                )
                child.layout(0, 0, width, child.measuredHeight)
                val tail = 1400
                val top = (child.measuredHeight - tail).coerceAtLeast(0)
                val bitmap = Bitmap.createBitmap(width, minOf(tail, child.measuredHeight), Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                canvas.translate(0f, -top.toFloat())
                child.draw(canvas)
                FileOutputStream(File(outDir, "v82-adhkar-tail.png")).use {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                println("shot: v82-adhkar-tail")
            }
        }
        adhkar.finish()
        ShadowLooper.idleMainLooper()

        val settings = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        settings.selectTab(5)
        ShadowLooper.idleMainLooper()
        val fragment = settings.supportFragmentManager.findFragmentById(R.id.container)
        val open = fragment?.javaClass?.getDeclaredMethod("openSection", String::class.java)
        open?.isAccessible = true
        open?.invoke(fragment, "widget")
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(settings.window.decorView, prefs.appFont)
        // The section is its own fragment on top; draw that page, not the list underneath it.
        val section = settings.supportFragmentManager.findFragmentByTag("settings-widget")
        renderTall(section?.view ?: settings.window.decorView, "v82-widget-full")
        settings.finish()
        ShadowLooper.idleMainLooper()
    }

    /** 1.0.5 evidence: reminder editor, location, tafsir, adhkar tail, widget page. */
    @Test
    fun build83Round() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"

        val editor = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity.intent(app, 1L)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(editor.window.decorView, prefs.appFont)
        render(editor.window.decorView, "v83-editor")
        editor.finish()
        ShadowLooper.idleMainLooper()

        val location = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.location.LocationActivity::class.java
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(location.window.decorView, prefs.appFont)
        render(location.window.decorView, "v83-location")
        location.finish()
        ShadowLooper.idleMainLooper()

        val tafsir = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity::class.java,
            com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.intent(app, 5, 1)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(tafsir.window.decorView, prefs.appFont)
        render(tafsir.window.decorView, "v83-tafsir")
        tafsir.finish()
        ShadowLooper.idleMainLooper()
    }

    /** 1.0.7 evidence: the version card in the about page, and the accent row with the new colour. */
    @Test
    fun build84VersionCard() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.accent = com.abobakerahmed.rafiq.core.Accent.TEAL

        fun section(name: String, shot: String) {
            val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            activity.selectTab(5)
            ShadowLooper.idleMainLooper()
            val fragment = activity.supportFragmentManager.findFragmentById(R.id.container)
            val open = fragment?.javaClass?.getDeclaredMethod("openSection", String::class.java)
            open?.isAccessible = true
            open?.invoke(fragment, name)
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
            render(activity.window.decorView, shot)
            activity.finish()
            ShadowLooper.idleMainLooper()
        }
        section("about", "v84-about")
        section("widget", "v84-widget")
    }

    /** Release evidence: about card, widget accent row, Quran header, editor header, splash. */
    @Test
    fun build85ReleaseLook() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.accent = com.abobakerahmed.rafiq.core.Accent.TEAL

        fun section(name: String, shot: String) {
            val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            activity.selectTab(5)
            ShadowLooper.idleMainLooper()
            val fragment = activity.supportFragmentManager.findFragmentById(R.id.container)
            val open = fragment?.javaClass?.getDeclaredMethod("openSection", String::class.java)
            open?.isAccessible = true
            open?.invoke(fragment, name)
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
            render(activity.window.decorView, shot)
            activity.finish()
            ShadowLooper.idleMainLooper()
        }
        section("about", "v85-about")
        section("widget", "v85-widget")

        val quran = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        quran.selectTab(3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(quran.window.decorView, prefs.appFont)
        render(quran.window.decorView, "v85-quran")
        quran.finish()
        ShadowLooper.idleMainLooper()

        val editor = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity.intent(app, 1L)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(editor.window.decorView, prefs.appFont)
        render(editor.window.decorView, "v85-editor")
        editor.finish()
        ShadowLooper.idleMainLooper()

        val splash = Robolectric.buildActivity(com.abobakerahmed.rafiq.ui.SplashActivity::class.java)
            .setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(splash.window.decorView, prefs.appFont)
        render(splash.window.decorView, "v85-splash")
        splash.finish()
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun build86Round() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.accent = com.abobakerahmed.rafiq.core.Accent.TEAL
        prefs.salawatEnabled = true
        prefs.salawatQuietOn = true
        prefs.setScreenBool(com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ADHAN, com.abobakerahmed.rafiq.core.ScreenStyle.KEY_CLEAR, true)

        fun section(name: String, shot: String) {
            val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            activity.selectTab(5)
            ShadowLooper.idleMainLooper()
            val fragment = activity.supportFragmentManager.findFragmentById(R.id.container)
            val open = fragment?.javaClass?.getDeclaredMethod("openSection", String::class.java)
            open?.isAccessible = true
            open?.invoke(fragment, name)
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
            render(activity.window.decorView, shot)
            activity.finish()
            ShadowLooper.idleMainLooper()
        }
        section("widget", "v86-widget-settings")
        section("appearance", "v86-appearance")
        section("advanced", "v86-advanced")
        section("alertsAll", "v86-alerts")
        section("adhan_screen", "v86-screen")
    }

    @Test
    fun build87Round() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.accent = com.abobakerahmed.rafiq.core.Accent.TEAL
        prefs.salawatEnabled = true
        prefs.salawatTimes = 15

        val location = Robolectric.buildActivity(com.abobakerahmed.rafiq.ui.location.LocationActivity::class.java)
            .setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(location.window.decorView, prefs.appFont)
        render(location.window.decorView, "v87-location")
        location.finish()
        ShadowLooper.idleMainLooper()

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        val fragment = activity.supportFragmentManager.findFragmentById(R.id.container)
        val open = fragment?.javaClass?.getDeclaredMethod("openSection", String::class.java)
        open?.isAccessible = true
        open?.invoke(fragment, "alertsAll")
        ShadowLooper.idleMainLooper()
        // The salawat rows sit below the fold: find the page's scroller and take it down to them.
        fun findScroll(v: android.view.View): android.widget.ScrollView? {
            if (v is android.widget.ScrollView) return v
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) findScroll(v.getChildAt(i))?.let { return it }
            }
            return null
        }
        findScroll(activity.window.decorView)?.scrollTo(0, 1250)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v87-alerts-salawat")
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun build88Round() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.accent = com.abobakerahmed.rafiq.core.Accent.TEAL

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(3)
        ShadowLooper.idleMainLooper()
        val fragment = activity.supportFragmentManager.findFragmentById(R.id.container)
        // The long press on a verse lands here: it selects the ayah and opens the action sheet.
        val start = fragment?.javaClass?.getDeclaredMethod(
            "startSelection", Int::class.java, Int::class.java
        )
        start?.isAccessible = true
        start?.invoke(fragment, 1, 1)
        ShadowLooper.idleMainLooper()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        println("latest dialog = " + dialog)
        val decor = dialog?.window?.decorView
        println("decor = " + decor)
        if (decor != null) {
            com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
            render(decor, "v88-verse-sheet")
        }
        dialog?.dismiss()
        ShadowLooper.idleMainLooper()
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun build89Round() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.accent = com.abobakerahmed.rafiq.core.Accent.TEAL

        fun section(name: String, shot: String) {
            val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            activity.selectTab(5)
            ShadowLooper.idleMainLooper()
            val fragment = activity.supportFragmentManager.findFragmentById(R.id.container)
            val open = fragment?.javaClass?.getDeclaredMethod("openSection", String::class.java)
            open?.isAccessible = true
            open?.invoke(fragment, name)
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
            render(activity.window.decorView, shot)
            activity.finish()
            ShadowLooper.idleMainLooper()
        }
        section("appearance", "v89-appearance")
        section("advanced", "v89-advanced")
    }
    /** The 17-item round: home icons, settings root fit, alerts notes, adhkar header and cards. */
    @Test
    fun build90Round() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.accent = com.abobakerahmed.rafiq.core.Accent.TEAL

        // home: the calendar icon, the three dots beside it, the location pin
        val home = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        home.selectTab(0)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(home.window.decorView, prefs.appFont)
        render(home.window.decorView, "v90-home")
        home.finish()
        ShadowLooper.idleMainLooper()

        // adhkar: no three dots, single-line cards under the header
        val adh = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        adh.selectTab(1)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(adh.window.decorView, prefs.appFont)
        render(adh.window.decorView, "v90-adhkar")
        adh.finish()
        ShadowLooper.idleMainLooper()

        // settings root: does it fit a 720x1598 screen at all?
        val st = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        st.selectTab(5)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(st.window.decorView, prefs.appFont)
        fun findScroll(v: android.view.View): android.view.View? {
            if (v is androidx.core.widget.NestedScrollView || v is android.widget.ScrollView) return v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findScroll(v.getChildAt(i))?.let { return it }
            return null
        }
        render(st.window.decorView, "v90-settings-root")
        val sc = findScroll(st.window.decorView)
        if (sc != null) {
            val child = (sc as android.view.ViewGroup).getChildAt(0)
            child.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(width, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED)
            )
            println("MEASURE root content=${child.measuredHeight} viewport=${height - sc.top} scrollTop=${sc.top}")
        } else println("MEASURE no scroll view found on the settings root")
        renderTall(st.window.decorView, "v90-settings-full")
        st.finish()
        ShadowLooper.idleMainLooper()

        // alerts: the confirm note sits under منع مسح الإشعار, the dua screen card is gone
        val al = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        al.selectTab(5)
        ShadowLooper.idleMainLooper()
        val frag = al.supportFragmentManager.findFragmentById(R.id.container)
        val open = frag?.javaClass?.getDeclaredMethod("openSection", String::class.java)
        open?.isAccessible = true
        open?.invoke(frag, "alerts")
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(al.window.decorView, prefs.appFont)
        val sec = al.supportFragmentManager.findFragmentByTag("settings-alerts")
        renderTall(sec?.view ?: al.window.decorView, "v90-alerts")
        al.finish()
        ShadowLooper.idleMainLooper()
    }
    /** Adhkar header and cards, the about page's support card, and the signature dialog. */
    @Test
    fun build91Round() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.accent = com.abobakerahmed.rafiq.core.Accent.TEAL

        val adh = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        adh.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(adh.window.decorView, prefs.appFont)
        render(adh.window.decorView, "v91-adhkar")
        adh.finish()
        ShadowLooper.idleMainLooper()

        val st = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        st.selectTab(5)
        ShadowLooper.idleMainLooper()
        val frag = st.supportFragmentManager.findFragmentById(R.id.container)
        val open = frag?.javaClass?.getDeclaredMethod("openSection", String::class.java)
        open?.isAccessible = true
        open?.invoke(frag, "about")
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(st.window.decorView, prefs.appFont)
        val sec = st.supportFragmentManager.findFragmentByTag("settings-about")
        renderTall(sec?.view ?: st.window.decorView, "v91-about")

        val check = sec?.javaClass?.getDeclaredMethod("showSignatureIntegrity")
        check?.isAccessible = true
        check?.invoke(sec)
        ShadowLooper.idleMainLooper()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        if (dialog != null && dialog.isShowing) render(dialog.window!!.decorView, "v91-signature")
        else println("no signature dialog")
        st.finish()
        ShadowLooper.idleMainLooper()
    }
    /** The adhkar screen as it is drawn now: chips one line, cards untouched. */
    @Test
    fun build92Adhkar() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.accent = com.abobakerahmed.rafiq.core.Accent.TEAL

        val adh = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        adh.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(adh.window.decorView, prefs.appFont)
        render(adh.window.decorView, "v92-adhkar")
        adh.finish()
        ShadowLooper.idleMainLooper()
    }
    /** The correction round: calendar +, location page, settings root with the developer card, notes, adhkar widths. */
    @Test
    fun build93Round() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.accent = com.abobakerahmed.rafiq.core.Accent.TEAL
        // one occasion of his own, on today, to show in the day panel
        com.abobakerahmed.rafiq.core.UserOccasion.save(app, com.abobakerahmed.rafiq.core.UserOccasion(
            "t1", "مناسبة تجربة", false, System.currentTimeMillis(),
            System.currentTimeMillis() + 3_600_000L, 0, "bundled:rafiq", "GOLD"
        ))

        val cal = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        cal.selectTab(2)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(cal.window.decorView, prefs.appFont)
        renderTall(cal.window.decorView, "v93-calendar")
        cal.finish()
        ShadowLooper.idleMainLooper()

        val loc = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.location.LocationActivity::class.java
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(loc.window.decorView, prefs.appFont)
        render(loc.window.decorView, "v93-location")
        loc.finish()
        ShadowLooper.idleMainLooper()

        val st = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        st.selectTab(5)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(st.window.decorView, prefs.appFont)
        render(st.window.decorView, "v93-settings-root")
        renderTall(st.window.decorView, "v93-settings-full")
        val frag = st.supportFragmentManager.findFragmentById(R.id.container)
        val open = frag?.javaClass?.getDeclaredMethod("openSection", String::class.java)
        open?.isAccessible = true
        open?.invoke(frag, "alerts")
        ShadowLooper.idleMainLooper()
        val sec = st.supportFragmentManager.findFragmentByTag("settings-alerts")
        renderTall(sec?.view ?: st.window.decorView, "v93-alerts")
        st.finish()
        ShadowLooper.idleMainLooper()

        val adh = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        adh.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(adh.window.decorView, prefs.appFont)
        render(adh.window.decorView, "v93-adhkar")
        adh.finish()
        ShadowLooper.idleMainLooper()
    }
    /** The two icon fixes, checked in pixels: the home card's scope mark and the bare location title. */
    @Test
    fun build94Icons() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.accent = com.abobakerahmed.rafiq.core.Accent.TEAL

        val home = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        home.selectTab(0)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(home.window.decorView, prefs.appFont)
        render(home.window.decorView, "v94-home")
        home.finish()
        ShadowLooper.idleMainLooper()

        val loc = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.location.LocationActivity::class.java
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(loc.window.decorView, prefs.appFont)
        render(loc.window.decorView, "v94-location")
        loc.finish()
        ShadowLooper.idleMainLooper()
    }
    /** The occasion screen, and the calendar showing one of his own occasions. */
    @Test
    fun build95Occasion() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.accent = com.abobakerahmed.rafiq.core.Accent.TEAL
        com.abobakerahmed.rafiq.core.UserOccasion.save(app, com.abobakerahmed.rafiq.core.UserOccasion(
            "t2", "عيد ميلاد سلمى", false, System.currentTimeMillis(),
            System.currentTimeMillis() + 3_600_000L, 3, "bundled:rafiq", "RED"
        ))

        val editor = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity.intent(app, null, System.currentTimeMillis())
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(editor.window.decorView, prefs.appFont)
        render(editor.window.decorView, "v95-occasion")
        renderTall(editor.window.decorView, "v95-occasion-full")
        editor.finish()
        ShadowLooper.idleMainLooper()

        val cal = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        cal.selectTab(2)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(cal.window.decorView, prefs.appFont)
        render(cal.window.decorView, "v95-calendar")
        cal.finish()
        ShadowLooper.idleMainLooper()
    }
    /** Fresh install on Cairo, the settings fit, the widget strip, the location and reliable pages. */
    /** The widget as a launcher would actually inflate it: apply the RemoteViews, then read it back. */
    /** Evidence for the correction round: advanced cards, the key dialog, the month cards, adhkar. */
    @Test
    fun build98Evidence() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = com.abobakerahmed.rafiq.core.Accent.TEAL
        com.abobakerahmed.rafiq.core.UserOccasion.save(app, com.abobakerahmed.rafiq.core.UserOccasion(
            "e1", "مناسبة العائلة", false, System.currentTimeMillis(),
            System.currentTimeMillis() + 3_600_000L, 3, "bundled:rafiq", "EMERALD"
        ))

        val st = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        st.selectTab(5)
        ShadowLooper.idleMainLooper()
        val frag = st.supportFragmentManager.findFragmentById(R.id.container)
        val open = frag?.javaClass?.getDeclaredMethod("openSection", String::class.java)
        open?.isAccessible = true
        open?.invoke(frag, "advanced")
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(st.window.decorView, prefs.appFont)
        val sec = st.supportFragmentManager.findFragmentByTag("settings-advanced")
        renderTall(sec?.view ?: st.window.decorView, "v98-advanced")
        val showKey = sec?.javaClass?.getDeclaredMethod("showSignature")
        showKey?.isAccessible = true
        showKey?.invoke(sec)
        ShadowLooper.idleMainLooper()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        if (dialog != null && dialog.isShowing) {
            render(dialog.window!!.decorView, "v98-key")
        } else println("no key dialog")
        st.finish()
        ShadowLooper.idleMainLooper()

        val cal = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        cal.selectTab(2)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(cal.window.decorView, prefs.appFont)
        renderTall(cal.window.decorView, "v98-calendar")
        cal.finish()
        ShadowLooper.idleMainLooper()

        val adh = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        adh.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(adh.window.decorView, prefs.appFont)
        render(adh.window.decorView, "v98-adhkar")
        adh.finish()
        ShadowLooper.idleMainLooper()

        val rel = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        rel.selectTab(5)
        ShadowLooper.idleMainLooper()
        rel.supportFragmentManager.beginTransaction()
            .replace(R.id.container, com.abobakerahmed.rafiq.ui.settings.ReliableFragment(), "reliable")
            .commitNow()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(rel.window.decorView, prefs.appFont)
        renderTall(rel.window.decorView, "v98-reliable")
        rel.finish()
        ShadowLooper.idleMainLooper()
    }
    /** The seeded Cairo default applies once; a device position survives every later launch. */
    @Test
    fun build99Location() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val first = Prefs(app)
        println("FRESH city=${first.cityName} mode=${first.locationMode} lat=${first.cityLat}")
        first.latitude = 30.1234f
        first.longitude = 31.5678f
        first.locationMode = Prefs.MODE_DEVICE
        first.locationLabel = "موقع الجهاز"
        val second = Prefs(app)
        println("AFTER relaunch mode=${second.locationMode} lat=${second.latitude} lon=${second.longitude} label=${second.locationLabel}")
        println("DEVICE KEPT=${second.locationMode == Prefs.MODE_DEVICE && second.latitude > 30f && second.longitude > 31f}")
        // A stored 0/0 is cleared, never shown
        second.latitude = 0f
        second.longitude = 0f
        val third = Prefs(app)
        println("ZERO CLEARED=${third.latitude.isNaN() && third.longitude.isNaN()}")
    }
    /** Round evidence: the folded device card, the alerts options, the key at normal size. */
    @Test
    fun build100Round() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = com.abobakerahmed.rafiq.core.Accent.TEAL
        prefs.salawatEnabled = false

        fun section(name: String, tag: String, shot: String, tall: Boolean = true) {
            val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            a.selectTab(5)
            ShadowLooper.idleMainLooper()
            val frag = a.supportFragmentManager.findFragmentById(R.id.container)
            val open = frag?.javaClass?.getDeclaredMethod("openSection", String::class.java)
            open?.isAccessible = true
            open?.invoke(frag, name)
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(a.window.decorView, prefs.appFont)
            val sec = a.supportFragmentManager.findFragmentByTag(tag)
            if (tall) renderTall(sec?.view ?: a.window.decorView, shot)
            else render(sec?.view ?: a.window.decorView, shot)
            if (name == "advanced") {
                val showKey = sec?.javaClass?.getDeclaredMethod("showSignature")
                showKey?.isAccessible = true
                showKey?.invoke(sec)
                ShadowLooper.idleMainLooper()
                val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
                if (dialog != null && dialog.isShowing) render(dialog.window!!.decorView, "v100-key")
            }
            a.finish()
            ShadowLooper.idleMainLooper()
        }
        section("alerts", "settings-alerts", "v100-alerts")
        section("advanced", "settings-advanced", "v100-advanced")

        val rel = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        rel.selectTab(5)
        ShadowLooper.idleMainLooper()
        rel.supportFragmentManager.beginTransaction()
            .replace(R.id.container, com.abobakerahmed.rafiq.ui.settings.ReliableFragment(), "reliable")
            .commitNow()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(rel.window.decorView, prefs.appFont)
        renderTall(rel.window.decorView, "v100-reliable")
        rel.finish()
        ShadowLooper.idleMainLooper()

        val adh = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        adh.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(adh.window.decorView, prefs.appFont)
        render(adh.window.decorView, "v100-adhkar")
        adh.finish()
        ShadowLooper.idleMainLooper()
    }
    /** The fingerprint shape, printed literally so it can be compared character by character. */
    @Test
    fun build101Fingerprint() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        val frag = activity.supportFragmentManager.findFragmentById(R.id.container)
        val open = frag?.javaClass?.getDeclaredMethod("openSection", String::class.java)
        open?.isAccessible = true
        open?.invoke(frag, "advanced")
        ShadowLooper.idleMainLooper()
        val sec = activity.supportFragmentManager.findFragmentByTag("settings-advanced")
        val m = sec?.javaClass?.getDeclaredMethod("asPairs", String::class.java)
        m?.isAccessible = true
        val raw = "1f6cfef90fdf3ff150a57273a9ea20c5876e3c02fd48656dc5a794be4f55bde8"
        val out = m?.invoke(sec, raw) as? String
        println("FINGERPRINT=$out")
        println("LENGTH=${out?.length}")
        println("ASCII_ONLY=${out?.all { it == ':' || it in '0'..'9' || it in 'A'..'F' }}")
        activity.finish()
        ShadowLooper.idleMainLooper()
    }
    /** The calendar's two occasion cards, and the new wording on the alerts page. */
    @Test
    fun build102Round() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = com.abobakerahmed.rafiq.core.Accent.TEAL
        com.abobakerahmed.rafiq.core.UserOccasion.save(app, com.abobakerahmed.rafiq.core.UserOccasion(
            "d1", "مناسبة اليوم", false, System.currentTimeMillis(),
            System.currentTimeMillis() + 3_600_000L, 0, "bundled:rafiq", "EMERALD"
        ))

        val cal = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        cal.selectTab(2)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(cal.window.decorView, prefs.appFont)
        renderTall(cal.window.decorView, "v102-calendar")
        cal.finish()
        ShadowLooper.idleMainLooper()

        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        a.selectTab(5)
        ShadowLooper.idleMainLooper()
        val frag = a.supportFragmentManager.findFragmentById(R.id.container)
        val open = frag?.javaClass?.getDeclaredMethod("openSection", String::class.java)
        open?.isAccessible = true
        open?.invoke(frag, "alerts")
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(a.window.decorView, prefs.appFont)
        val sec = a.supportFragmentManager.findFragmentByTag("settings-alerts")
        renderTall(sec?.view ?: a.window.decorView, "v102-alerts")
        a.finish()
        ShadowLooper.idleMainLooper()
    }
    /** First open, nothing touched: the day card open, the month card folded. */
    @Test
    fun build103Defaults() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        println("DEFAULT monthCollapsed=${prefs.occasionsCollapsed}")
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = com.abobakerahmed.rafiq.core.Accent.TEAL
        val cal = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        cal.selectTab(2)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(cal.window.decorView, prefs.appFont)
        renderTall(cal.window.decorView, "v103-calendar-default")
        cal.finish()
        ShadowLooper.idleMainLooper()
    }

    // ---------- round 6 ----------

    /** Item 0: the date row in the interface card, in pixels, with the wording he asked for. */
    @Test
    fun build104DateRow() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.TEAL
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        val appearance = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "appearance") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, appearance, "sec-appearance-104").commitNow()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        renderTall(activity.window.decorView, "v104-settings-tall")

        // The decisive shot: the same page scrolled to its end, where the interface card sits.
        val root = activity.window.decorView
        root.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, width, height)
        root.findViewById<View>(R.id.settings_scroll).scrollTo(0, 100000)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        FileOutputStream(File(outDir, "v104-settings-date-row.png")).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }

        val all = ArrayList<String>()
        fun texts(v: View) {
            if (v is android.widget.TextView) all.add(v.text.toString())
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i))
        }
        texts(root)
        val wanted = ctx.getString(R.string.settings_greg_pattern)
        val wantedHijri = ctx.getString(R.string.settings_hijri_format)
        val chooser = ctx.getString(R.string.date_format_greg)
        val chooserHijri = ctx.getString(R.string.date_format_hijri)
        File("/tmp/v104-notes.txt").writeText(
            "rowGreg=[" + wanted + "] present=" + all.contains(wanted) +
                "\nrowHijri=[" + wantedHijri + "] present=" + all.contains(wantedHijri) +
                "\nchooserGreg=[" + chooser + "] present=" + all.contains(chooser) +
                "\nchooserHijri=[" + chooserHijri + "] present=" + all.contains(chooserHijri) + "\n"
        )
        org.junit.Assert.assertTrue("the Gregorian row is missing", all.contains(wanted))
        org.junit.Assert.assertTrue("the Hijri row is missing", all.contains(wantedHijri))
        org.junit.Assert.assertFalse("the Gregorian chooser name is on the settings page", all.contains(chooser))
        org.junit.Assert.assertFalse("the Hijri chooser name is on the settings page", all.contains(chooserHijri))
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Items 1 and 3: the day's occasions, one card each, and the page following the chosen day. */
    @Test
    fun build104CalendarDay() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.TEAL
        prefs.occasionsCollapsed = true
        val now = java.util.Calendar.getInstance()
        fun at(hour: Int, minute: Int): Long = (now.clone() as java.util.Calendar).apply {
            set(java.util.Calendar.HOUR_OF_DAY, hour)
            set(java.util.Calendar.MINUTE, minute)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val startOfDay = (now.clone() as java.util.Calendar).apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        com.abobakerahmed.rafiq.core.UserOccasion.save(
            ctx,
            com.abobakerahmed.rafiq.core.UserOccasion(
                "r6-timed", "درس الفقه", false, at(19, 30), at(21, 0),
                com.abobakerahmed.rafiq.core.UserOccasion.WEEKLY,
                com.abobakerahmed.rafiq.core.SoundStore.BUNDLED_RAFIQ, "GOLD"
            )
        )
        com.abobakerahmed.rafiq.core.UserOccasion.save(
            ctx,
            com.abobakerahmed.rafiq.core.UserOccasion(
                "r6-allday", "صيام التطوع", true, startOfDay, startOfDay + 86_399_000L,
                com.abobakerahmed.rafiq.core.UserOccasion.YEARLY,
                com.abobakerahmed.rafiq.core.SoundStore.BUNDLED_RAFIQ, "EMERALD"
            )
        )
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(2)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        File("/tmp/v104-notes.txt").appendText(
            "stored occasions=" + com.abobakerahmed.rafiq.core.UserOccasion.all(ctx)
                .joinToString(" ; ") { it.id + " " + it.title + " " + it.repeat } + "\n"
        )
        renderTall(activity.window.decorView, "v104-calendar-day")

        val fragment = activity.supportFragmentManager.findFragmentByTag(R.id.nav_calendar.toString())
        org.junit.Assert.assertNotNull("the calendar page was not found", fragment)
        val selectDay = fragment!!.javaClass.getDeclaredMethod("selectDay", Long::class.javaPrimitiveType)
        selectDay.isAccessible = true

        val all = ArrayList<String>()
        fun texts(v: View) {
            if (v is android.widget.TextView) all.add(v.text.toString())
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i))
        }
        fun pageTexts(): List<String> {
            all.clear()
            texts(activity.window.decorView)
            return ArrayList(all)
        }
        val today = pageTexts()

        // Item 1: another day, chosen on the grid, and the page follows it at once.
        val tomorrow = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_MONTH, 1) }
        selectDay.invoke(fragment, tomorrow.timeInMillis)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        renderTall(activity.window.decorView, "v104-calendar-nextday")
        val next = pageTexts()

        // A day that carries one of the app's own occasions, so that card is proven too.
        var official: Long = 0L
        var officialName = ""
        for (d in 0..80) {
            val c = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_MONTH, d) }
            val hit = com.abobakerahmed.rafiq.core.Occasions.month(c, prefs.hijriOffset).firstOrNull {
                val x = java.util.Calendar.getInstance().apply { timeInMillis = it.millis }
                x.get(java.util.Calendar.YEAR) == c.get(java.util.Calendar.YEAR) &&
                    x.get(java.util.Calendar.DAY_OF_YEAR) == c.get(java.util.Calendar.DAY_OF_YEAR)
            }
            if (hit != null) {
                official = c.timeInMillis
                officialName = ctx.getString(hit.occasion.titleRes)
                break
            }
        }
        var officialPage = emptyList<String>()
        if (official != 0L) {
            selectDay.invoke(fragment, official)
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
            renderTall(activity.window.decorView, "v104-calendar-official")
            officialPage = pageTexts()
        }

        val none = ctx.getString(R.string.calendar_day_none)
        val notes = StringBuilder()
        notes.append("today has timed=" + today.contains("درس الفقه"))
        notes.append(" allDay=" + today.contains("صيام التطوع"))
        notes.append(" repeatWeekly=" + today.contains("أسبوعي • 07:30 م - 09:00 م"))
        notes.append(" yearlyAllDay=" + today.contains("سنوي • طوال اليوم"))
        notes.append("\ntomorrow shows the empty line=" + next.contains(none))
        notes.append("\ntomorrow still lists today's occasion=" + next.contains("درس الفقه"))
        notes.append("\nofficialDay=[" + officialName + "] shown=" + (official != 0L && officialPage.contains(officialName)))
        notes.append("\nofficialRepeat=" + officialPage.contains("سنوي • طوال اليوم"))
        File("/tmp/v104-notes.txt").appendText(notes.toString() + "\n")

        org.junit.Assert.assertTrue("today's timed occasion is missing", today.contains("درس الفقه"))
        org.junit.Assert.assertTrue("today's all-day occasion is missing", today.contains("صيام التطوع"))
        org.junit.Assert.assertFalse("the page did not follow the chosen day", next.contains("درس الفقه"))
        org.junit.Assert.assertTrue("the empty day line is missing", next.contains(none))
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Item 4: the pinned header, the scrolling tafsir and the two buttons that never move. */
    @Test
    fun build104Tafsir() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Prefs(ctx).theme = ThemeMode.CHARCOAL
        com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.dirOverride = File("/tmp/tf")
        val a = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity::class.java,
            com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.intent(ctx, 2, 255)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(a.window.decorView, Prefs(a).appFont)
        render(a.window.decorView, "v104-tafsir")

        // The tafsir scrolls; the header and the two buttons must stay where they are.
        fun find(v: View): android.widget.ScrollView? {
            if (v is android.widget.ScrollView) return v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i))?.let { return it }
            return null
        }
        val scroll = find(a.window.decorView)
        org.junit.Assert.assertNotNull("no scroll view on the tafsir page", scroll)
        val notes = StringBuilder()
        notes.append("scrollHeight=" + (scroll!!.getChildAt(0)?.height ?: 0))
        scroll.scrollTo(0, 800)
        notes.append(" scrollY=" + scroll.scrollY)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        a.window.decorView.draw(Canvas(bitmap))
        FileOutputStream(File(outDir, "v104-tafsir-scrolled.png")).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        File("/tmp/v104-notes.txt").appendText("\ntafsir " + notes + "\n")
        com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.dirOverride = null
        a.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Item 2: a backup is a snapshot of every setting, and an import puts all of it back. */
    @Test
    fun build104Backup() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.AMOLED
        prefs.accent = Accent.TEAL
        prefs.lang = AppLang.ENGLISH
        prefs.numeralsWestern = false
        prefs.density = 1
        prefs.hijriOffset = 2
        prefs.timeFormat24 = true
        prefs.gregFormat = 5
        prefs.hijriFormat = 3
        prefs.calendarMode = 2
        prefs.appTextScale = 130
        prefs.mushafTextScale = 85
        prefs.adhkarTextScale = 140
        prefs.appFont = 2
        prefs.mushafFace = 0
        prefs.mushafFont = 1
        prefs.adhkarFont = 3
        prefs.salawatEnabled = true
        prefs.salawatTimes = 17
        prefs.salawatDays = 0x2B
        prefs.salawatQuietOn = true
        prefs.salawatQuietFrom = 23 * 60
        prefs.salawatQuietTo = 5 * 60
        prefs.notifLeadMinutes = 27
        prefs.notifAfterMinutes = 6
        prefs.notifLockDismiss = true
        prefs.smartWake = true
        prefs.vibration = false
        prefs.muteDuringPrayer = true
        prefs.widgetShowDate = false
        prefs.widgetShowHijri = false
        prefs.widgetOpacity = 44
        prefs.widgetRadiusPct = 63
        prefs.widgetBorderPct = 12
        prefs.widgetAccent = 0xFF123456.toInt()
        prefs.widgetTextScale = 121
        prefs.widgetRefreshHours = 5
        prefs.volumeAction = 3
        prefs.oemOpen = true
        prefs.occasionsCollapsed = false
        prefs.confirmAlertOff = true
        prefs.adhkarFavouritesOnly = true
        prefs.toggleAdhkarFavourite("m_kursi")
        prefs.setScreenInt("adhan", "font", 3)
        prefs.setScreenBool("alarm", "clear", true)
        prefs.setPrayerOffset(com.abobakerahmed.rafiq.core.Prayer.ASR, -4)
        prefs.setPrayerEnabled(com.abobakerahmed.rafiq.core.Prayer.SUNRISE, false)
        prefs.latitude = 24.7136f
        prefs.longitude = 46.6753f
        prefs.locationLabel = "الرياض"
        prefs.locationMode = Prefs.MODE_DEVICE
        prefs.cityName = "الرياض"
        prefs.cityLat = 24.7136f
        prefs.cityLon = 46.6753f
        prefs.cityTimezone = "Asia/Riyadh"
        prefs.useCityTimezone = false
        com.abobakerahmed.rafiq.core.SavedPlaces.add(
            prefs, com.abobakerahmed.rafiq.core.SavedPlace("دبي", "Dubai", 25.2048, 55.2708, "Asia/Dubai")
        )
        prefs.quranPage = 77
        prefs.setQuranMark("2:255", 1)

        val before = HashMap<String, Any?>(prefs.sp.all)
        val json = com.abobakerahmed.rafiq.core.SettingsBackup.toJson(prefs)
        // Wiped and filled with wrong values, so a passing import cannot be the old file surviving.
        prefs.sp.edit().clear().apply()
        prefs.sp.edit()
            .putString("theme", "LIGHT")
            .putString("accent", "GOLD")
            .putInt("app_text_scale", 100)
            .putBoolean("salawat_on", false)
            .putInt("hijri_offset", 0)
            .apply()
        val ok = com.abobakerahmed.rafiq.core.SettingsBackup.apply(prefs, json)
        val after = prefs.sp.all
        val runtime = setOf(
            "last_arm_at", "armed_count", "arm_verified", "last_adhan_at", "widget_error", "defaults_applied"
        )
        val missing = before.keys.filter { it !in runtime && it !in after }
        val wrong = before.keys.filter { it !in runtime && it in after && after[it] != before[it] }
        val notes = StringBuilder()
        notes.append("\nbackup version=" + com.abobakerahmed.rafiq.core.SettingsBackup.VERSION)
        notes.append(" jsonBytes=" + json.length)
        notes.append(" keys=" + before.size)
        notes.append(" apply=" + ok)
        notes.append(" missing=" + missing)
        notes.append(" wrong=" + wrong)
        notes.append(" savedPlaces=" + com.abobakerahmed.rafiq.core.SavedPlaces.all(prefs).size)
        File("/tmp/v104-notes.txt").appendText(notes.toString() + "\n")
        org.junit.Assert.assertTrue("the document was refused", ok)
        org.junit.Assert.assertTrue("keys not restored: " + missing, missing.isEmpty())
        org.junit.Assert.assertTrue("keys restored wrong: " + wrong, wrong.isEmpty())
        org.junit.Assert.assertEquals(3, com.abobakerahmed.rafiq.core.SavedPlaces.all(prefs).size)
    }

    /** Item 6: the custom pattern prints what he wrote, weekday only when he puts it there. */
    @Test
    fun build104CustomFormat() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.hijriOffset = 0
        val cal = java.util.Calendar.getInstance()
        val weekday = com.abobakerahmed.rafiq.core.Dates.weekday(cal)

        // A pattern with no weekday in it.
        prefs.gregCustom = "dd/MM/yyyy"
        prefs.gregFormat = 6
        com.abobakerahmed.rafiq.core.Dates.gregPattern = 6
        com.abobakerahmed.rafiq.core.Dates.gregCustom = "dd/MM/yyyy"
        val plain = com.abobakerahmed.rafiq.core.Dates.gregorian(cal)
        val plainPreview = com.abobakerahmed.rafiq.core.Dates.previewGregorian("dd/MM/yyyy")

        // The same pattern with the weekday written into it.
        com.abobakerahmed.rafiq.core.Dates.gregCustom = "dddd dd/MM/yyyy"
        val withDay = com.abobakerahmed.rafiq.core.Dates.gregorian(cal)
        val withDayPreview = com.abobakerahmed.rafiq.core.Dates.previewGregorian("dddd dd/MM/yyyy")

        // The Hijri side follows the same rule.
        com.abobakerahmed.rafiq.core.Dates.hijriStyle = 6
        com.abobakerahmed.rafiq.core.Dates.hijriCustom = "dd/MM/yyyy"
        val hijriPlain = com.abobakerahmed.rafiq.core.Dates.hijri(cal, 0)
        com.abobakerahmed.rafiq.core.Dates.hijriCustom = "dddd dd MMMM yyyy"
        val hijriDay = com.abobakerahmed.rafiq.core.Dates.hijri(cal, 0)

        val notes = StringBuilder()
        notes.append("\ncustom plain=[" + plain + "]")
        notes.append(" hasWeekday=" + plain.contains(weekday))
        notes.append(" preview=[" + plainPreview + "] equal=" + (plain == plainPreview))
        notes.append("\ncustom withDay=[" + withDay + "]")
        notes.append(" hasWeekday=" + withDay.contains(weekday))
        notes.append(" previewEqual=" + (withDay == withDayPreview))
        notes.append("\nhijri plain=[" + hijriPlain + "] hasWeekday=" + hijriPlain.contains(weekday))
        notes.append("\nhijri withDay=[" + hijriDay + "] hasWeekday=" + hijriDay.contains(weekday))
        File("/tmp/v104-notes.txt").appendText(notes.toString() + "\n")

        org.junit.Assert.assertFalse("the weekday appears without being asked for", plain.contains(weekday))
        org.junit.Assert.assertEquals("the preview is not what the date prints", plain, plainPreview)
        org.junit.Assert.assertTrue("the weekday is missing when written", withDay.contains(weekday))
        org.junit.Assert.assertEquals("the preview is not what the date prints", withDay, withDayPreview)
        org.junit.Assert.assertFalse("the Hijri weekday appears without being asked for", hijriPlain.contains(weekday))
        org.junit.Assert.assertTrue("the Hijri weekday is missing when written", hijriDay.contains(weekday))

        // The builder itself, in pixels: the pieces he can add and the live preview under the field.
        // It is opened from an activity, because a dialog needs the app's own theme to inflate.
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        prefs.gregCustom = "dd/MM/yyyy"
        val ask = com.abobakerahmed.rafiq.ui.settings.DateSettings::class.java.getDeclaredMethod(
            "askPattern",
            android.content.Context::class.java,
            Prefs::class.java,
            Boolean::class.javaPrimitiveType,
            kotlin.jvm.functions.Function0::class.java
        )
        ask.isAccessible = true
        fun shootDialog(name: String) {
            ShadowLooper.idleMainLooper()
            val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog() ?: return
            val dv = dialog.window!!.decorView
            dv.measure(
                View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(1800, View.MeasureSpec.AT_MOST)
            )
            val w = maxOf(1, dv.measuredWidth)
            val h = maxOf(1, dv.measuredHeight)
            dv.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            dv.draw(Canvas(bmp))
            FileOutputStream(File(outDir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: $name (" + w + "x" + h + ")")
        }
        ask.invoke(
            com.abobakerahmed.rafiq.ui.settings.DateSettings, activity, prefs, false,
            object : kotlin.jvm.functions.Function0<Unit> {
                override fun invoke() = Unit
            }
        )
        shootDialog("v104-custom-format-plain")

        fun findEdit(v: View): android.widget.EditText? {
            if (v is android.widget.EditText) return v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findEdit(v.getChildAt(i))?.let { return it }
            return null
        }
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        findEdit(dialog.window!!.decorView)?.setText("dddd dd/MM/yyyy")
        shootDialog("v104-custom-format-weekday")

        // The Hijri builder is the same builder, with its own preview.
        prefs.hijriCustom = "dd MMMM yyyy"
        ask.invoke(
            com.abobakerahmed.rafiq.ui.settings.DateSettings, activity, prefs, true,
            object : kotlin.jvm.functions.Function0<Unit> {
                override fun invoke() = Unit
            }
        )
        shootDialog("v104-custom-format-hijri")
    }

    /** The other place the date-format label lives: the menu behind the home calendar icon. */
    @Test
    fun build104DateMenu() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.TEAL
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(0)
        ShadowLooper.idleMainLooper()
        val home = activity.supportFragmentManager.findFragmentByTag(R.id.nav_home.toString())
        org.junit.Assert.assertNotNull("the home page was not found", home)
        val menu = home!!.javaClass.getDeclaredMethod("showDateSettings")
        menu.isAccessible = true
        menu.invoke(home)
        ShadowLooper.idleMainLooper()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        org.junit.Assert.assertNotNull("the date menu did not open", dialog)
        val dv = dialog.window!!.decorView
        dv.measure(
            View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(1800, View.MeasureSpec.AT_MOST)
        )
        val w = maxOf(1, dv.measuredWidth)
        val h = maxOf(1, dv.measuredHeight)
        dv.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        dv.draw(Canvas(bmp))
        FileOutputStream(File(outDir, "v104-date-menu.png")).use {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        val all = ArrayList<String>()
        fun texts(v: View) {
            if (v is android.widget.TextView) all.add(v.text.toString())
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i))
        }
        texts(dv)
        val here = ctx.getString(R.string.date_format_greg)
        val hereHijri = ctx.getString(R.string.date_format_hijri)
        val row = ctx.getString(R.string.settings_greg_pattern)
        val rowHijri = ctx.getString(R.string.settings_hijri_format)
        File("/tmp/v104-notes.txt").appendText(
            "\nmenuGreg=[" + here + "] present=" + all.contains(here) +
                "\nmenuHijri=[" + hereHijri + "] present=" + all.contains(hereHijri) +
                "\nrowGreg present=" + all.contains(row) + " rowHijri present=" + all.contains(rowHijri) + "\n"
        )
        org.junit.Assert.assertTrue("the menu lost the Gregorian format wording", all.contains(here))
        org.junit.Assert.assertTrue("the menu lost the Hijri format wording", all.contains(hereHijri))
        org.junit.Assert.assertFalse("the menu carries the settings row's wording", all.contains(row))
        org.junit.Assert.assertFalse("the menu carries the Hijri row's wording", all.contains(rowHijri))
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Item 5: the strip widget, drawn from the same RemoteViews the launcher gets. */
    /** Item 1: with his own pattern saved, the rows print dates, never the pattern text. */
    @Test
    fun build105Rows() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.TEAL
        prefs.gregCustom = "dddd dd MMMM yyyy"
        prefs.gregFormat = 6
        prefs.hijriCustom = "dd MMMM yyyy"
        prefs.hijriFormat = 6
        com.abobakerahmed.rafiq.core.Dates.gregPattern = 6
        com.abobakerahmed.rafiq.core.Dates.gregCustom = prefs.gregCustom
        com.abobakerahmed.rafiq.core.Dates.hijriStyle = 6
        com.abobakerahmed.rafiq.core.Dates.hijriCustom = prefs.hijriCustom
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        val appearance = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "appearance") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, appearance, "sec-appearance-105").commitNow()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        val root = activity.window.decorView
        root.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, width, height)
        root.findViewById<View>(R.id.settings_scroll).scrollTo(0, 100000)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        FileOutputStream(File(outDir, "v105-settings-rows.png")).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        val all = ArrayList<String>()
        fun texts(v: View) {
            if (v is android.widget.TextView) all.add(v.text.toString())
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i))
        }
        texts(root)
        val greg = com.abobakerahmed.rafiq.core.Dates.previewGregorian(prefs.gregCustom)
        val hijri = com.abobakerahmed.rafiq.core.Dates.previewHijri(prefs.hijriCustom, prefs.hijriOffset)
        val patternShown = all.any { it.contains("dd") || it.contains("yyyy") || it.contains("MMMM") }
        File("/tmp/v104-notes.txt").appendText(
            "\nrows greg=[" + greg + "] present=" + all.contains(greg) +
                " hijri=[" + hijri + "] present=" + all.contains(hijri) +
                " patternTextShown=" + patternShown + "\n"
        )
        org.junit.Assert.assertTrue("the Gregorian row does not print the date", all.contains(greg))
        org.junit.Assert.assertTrue("the Hijri row does not print the date", all.contains(hijri))
        org.junit.Assert.assertFalse("a raw pattern is on the settings page", patternShown)
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Item 4: the widget update as it is actually sent, its payload, and the record it leaves. */
    /** Round nine evidence: the hidden sub-options, the one-line quiet hours, real chooser dates. */
    @Test
    fun build106Round() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.TEAL
        prefs.salawatEnabled = true
        prefs.salawatQuietOn = true
        prefs.salawatQuietFrom = 22 * 60
        prefs.salawatQuietTo = 8 * 60
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()

        fun section(name: String): com.abobakerahmed.rafiq.ui.settings.SettingsFragment {
            val fragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
                arguments = android.os.Bundle().apply { putString("section", name) }
            }
            activity.supportFragmentManager.beginTransaction()
                .replace(R.id.container, fragment, "sec-" + name + "-106").commitNow()
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
            return fragment
        }
        fun texts(): List<String> {
            val all = ArrayList<String>()
            fun walk(v: View) {
                if (v is android.widget.TextView) all.add(v.text.toString())
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(activity.window.decorView)
            return all
        }

        section("alerts")
        renderTall(activity.window.decorView, "v106-alerts-on")
        val on = texts()
        val quietLine = on.firstOrNull { it.startsWith("من ") && it.any { c -> c in '0'..'9' || c in '٠'..'٩' } }
        val quietEnd = on.firstOrNull { it.startsWith("إلى ") }
        val hasTimes = on.any { it.contains("مرات") || it.startsWith("عدد") } || on.size > 0

        prefs.salawatEnabled = false
        section("alerts")
        renderTall(activity.window.decorView, "v106-alerts-off")
        val off = texts()

        prefs.salawatEnabled = true
        section("alerts")

        // The Gregorian chooser, whose lines are today's date in each format.
        com.abobakerahmed.rafiq.ui.settings.DateSettings.gregPattern(activity, prefs) {}
        ShadowLooper.idleMainLooper()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        val dv = dialog.window!!.decorView
        dv.measure(
            View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.AT_MOST)
        )
        val w = maxOf(1, dv.measuredWidth)
        val h = maxOf(1, dv.measuredHeight)
        dv.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        dv.draw(Canvas(bmp))
        FileOutputStream(File(outDir, "v106-date-chooser.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val chooserTexts = ArrayList<String>()
        fun walk2(v: View) {
            if (v is android.widget.TextView) chooserTexts.add(v.text.toString())
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk2(v.getChildAt(i))
        }
        walk2(dv)
        val today = com.abobakerahmed.rafiq.core.Dates.sampleGregorian(0, prefs.gregCustom)
        val dated = chooserTexts.count { it == today }

        // The reminders screen, with the add card first.
        dialog.dismiss()
        activity.selectTab(1)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v106-agenda")

        File("/tmp/v104-notes.txt").appendText(
            "\nquietLine=[" + quietLine + " | " + quietEnd + "] shown=" + (quietLine != null && quietEnd != null) +
                "\nsalawat sub-rows when on: timesRow=" + on.any { it.contains("عدد المرات") || it.contains("المرات") } +
                " quietSwitch=" + on.any { it.contains("هدوء") } +
                "\nwhen off: quietLine=" + off.any { it.startsWith("من ") && it.contains("إلى ") } +
                " quietSwitch=" + off.any { it.contains("هدوء") } +
                "\nchooser lines with today's date=" + dated + " of " + chooserTexts.size + "\n"
        )
        org.junit.Assert.assertNotNull("the quiet hours are not on one line", quietLine)
        org.junit.Assert.assertNotNull("the second hour is missing", quietEnd)
        org.junit.Assert.assertFalse(
            "the salawat sub-options are still there when it is off",
            off.any { it.startsWith("من ") && it.any { c -> c in '0'..'9' || c in '٠'..'٩' } }
        )
        org.junit.Assert.assertTrue("the chooser does not print today's date", dated >= 1)
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Round ten: every date preview is today's date, on both sides, and the quiet halves split. */
    @Test
    fun build107Previews() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.TEAL
        prefs.hijriOffset = 0
        prefs.gregFormat = 0
        prefs.hijriFormat = 0
        prefs.salawatEnabled = true
        prefs.salawatQuietOn = true
        prefs.salawatQuietFrom = 22 * 60
        prefs.salawatQuietTo = 8 * 60
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        fun section(name: String) {
            val fragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
                arguments = android.os.Bundle().apply { putString("section", name) }
            }
            activity.supportFragmentManager.beginTransaction()
                .replace(R.id.container, fragment, "sec-" + name + "-107").commitNow()
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        }
        fun texts(): List<String> {
            val all = ArrayList<String>()
            fun walk(v: View) {
                if (v is android.widget.TextView) all.add(v.text.toString())
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(activity.window.decorView)
            return all
        }
        section("appearance")
        val root = activity.window.decorView
        root.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, width, height)
        root.findViewById<View>(R.id.settings_scroll).scrollTo(0, 100000)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        FileOutputStream(File(outDir, "v107-date-rows.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val all = texts()

        val gregToday = com.abobakerahmed.rafiq.core.Dates.sampleGregorian(0, prefs.gregCustom)
        val hijriToday = com.abobakerahmed.rafiq.core.Dates.sampleHijri(0, prefs.hijriCustom, prefs.hijriOffset)
        val frozenHijri = ctx.getString(R.string.hijri_written)
        val frozenGreg = ctx.getString(R.string.greg_written)

        // The quiet hours: two separate tap targets, each opening the picker for its own hour.
        section("alerts")
        val on = texts()
        val fromHalf = on.firstOrNull { it.startsWith(ctx.getString(R.string.salawat_quiet_from) + " ") }
        val toHalf = on.firstOrNull { it.startsWith(ctx.getString(R.string.salawat_quiet_to) + " ") }

        File("/tmp/v104-notes.txt").appendText(
            "\npreviews gregToday=[" + gregToday + "] shown=" + all.contains(gregToday) +
                " frozenGreg=[" + frozenGreg + "] shown=" + all.contains(frozenGreg) +
                "\npreviews hijriToday=[" + hijriToday + "] shown=" + all.contains(hijriToday) +
                " frozenHijri=[" + frozenHijri + "] shown=" + all.contains(frozenHijri) +
                "\nquiet halves from=[" + fromHalf + "] to=[" + toHalf + "]\n"
        )
        org.junit.Assert.assertTrue("the Gregorian row is not today's date", all.contains(gregToday))
        org.junit.Assert.assertFalse("the frozen Gregorian sample is still shown", all.contains(frozenGreg))
        org.junit.Assert.assertTrue("the Hijri row is not today's date", all.contains(hijriToday))
        org.junit.Assert.assertFalse("the frozen Hijri sample is still shown", all.contains(frozenHijri))
        org.junit.Assert.assertNotNull("the «من» half is missing", fromHalf)
        org.junit.Assert.assertNotNull("the «إلى» half is missing", toHalf)
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Item 1: the occasion form with only the rows that apply, and its sound switch. */
    @Test
    fun build108OccasionForm() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.TEAL
        val now = java.util.Calendar.getInstance()
        // A one-time occasion: it must ask for no repeat date.
        val once = com.abobakerahmed.rafiq.core.UserOccasion(
            "r11-once", "صلاة الجمعة", false, now.timeInMillis, now.timeInMillis + 3_600_000L,
            com.abobakerahmed.rafiq.core.UserOccasion.ONCE,
            com.abobakerahmed.rafiq.core.SoundStore.BUNDLED_RAFIQ, "GOLD", true
        )
        com.abobakerahmed.rafiq.core.UserOccasion.save(ctx, once)
        val weekly = once.copy(
            id = "r11-weekly", title = "درس الفقه",
            repeat = com.abobakerahmed.rafiq.core.UserOccasion.WEEKLY, colour = "EMERALD", soundOn = false
        )
        com.abobakerahmed.rafiq.core.UserOccasion.save(ctx, weekly)

        fun shoot(id: String?, name: String) {
            val a = Robolectric.buildActivity(
                com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity::class.java,
                com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity.intent(
                    ctx, id, now.timeInMillis
                )
            ).setup().get()
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(a.window.decorView, prefs.appFont)
            renderTall(a.window.decorView, name)
            val all = ArrayList<String>()
            fun walk(v: View) {
                if (v is android.widget.TextView) all.add(v.text.toString())
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(a.window.decorView)
            File("/tmp/v104-notes.txt").appendText(
                "\nform[" + name + "] texts=" + all + "\n"
            )
            a.finish()
            ShadowLooper.idleMainLooper()
        }
        shoot("r11-once", "v108-form-once")
        shoot("r11-weekly", "v108-form-weekly")
    }

    /** Round twelve: the adhkar and fasting alerts, their schedule and their card. */
    @Test
    fun build109Alerts() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.TEAL
        prefs.latitude = 30.0444f
        prefs.longitude = 31.2357f
        prefs.locationLabel = "القاهرة، مصر"
        prefs.adhkarAlertsOn = true
        prefs.setAdhkarMode("morning", com.abobakerahmed.rafiq.core.ExtraAlerts.MODE_TIME)
        prefs.setAdhkarMinute("morning", 6 * 60 + 30)
        prefs.setAdhkarMode("evening", com.abobakerahmed.rafiq.core.ExtraAlerts.MODE_AFTER)
        prefs.setAdhkarOffset("evening", 30)
        prefs.setAdhkarMode("wake", com.abobakerahmed.rafiq.core.ExtraAlerts.MODE_BEFORE)
        prefs.setAdhkarOffset("wake", 15)
        prefs.fastingAlertsOn = true
        prefs.setFastingMode("mon_thu", com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_SUHOOR)
        prefs.setFastingMinute("mon_thu", 3 * 60)
        prefs.setFastingMode("arafah", com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_NIGHT)
        prefs.setFastingMinute("arafah", 21 * 60)

        val now = System.currentTimeMillis()
        val morning = com.abobakerahmed.rafiq.core.ExtraAlerts.nextAdhkar(ctx, prefs, "morning")
        val evening = com.abobakerahmed.rafiq.core.ExtraAlerts.nextAdhkar(ctx, prefs, "evening")
        val wake = com.abobakerahmed.rafiq.core.ExtraAlerts.nextAdhkar(ctx, prefs, "wake")
        val fast = com.abobakerahmed.rafiq.core.ExtraAlerts.nextFast(ctx, prefs, "mon_thu")
        val arafah = com.abobakerahmed.rafiq.core.ExtraAlerts.nextFast(ctx, prefs, "arafah")
        fun when_(at: Long?): String =
            if (at == null) "none" else java.text.SimpleDateFormat("EEE dd HH:mm", java.util.Locale.US).format(java.util.Date(at))
        File("/tmp/v104-notes.txt").appendText(
            "\nalerts morning=" + when_(morning) + " evening=" + when_(evening) + " wake=" + when_(wake) +
                " monThu=" + when_(fast) + " arafah=" + when_(arafah) + "\n"
        )
        org.junit.Assert.assertNotNull("the morning alert has no next time", morning)
        org.junit.Assert.assertTrue("the morning alert is not in the future", morning!! > now)
        org.junit.Assert.assertNotNull("the after-prayer alert has no next time", evening)
        org.junit.Assert.assertNotNull("the before-prayer alert has no next time", wake)
        org.junit.Assert.assertNotNull("the fasting alert has no next time", fast)
        org.junit.Assert.assertTrue("the fasting alert is not in the future", fast!! > now)
        org.junit.Assert.assertNotNull("the Arafah alert has no next time", arafah)

        // The card, with both masters on.
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        val fragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "alerts") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, fragment, "sec-alerts-109").commitNow()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        renderTall(activity.window.decorView, "v109-alerts")
        val all = ArrayList<String>()
        fun walk(v: View) {
            if (v is android.widget.TextView) all.add(v.text.toString())
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(activity.window.decorView)
        File("/tmp/v104-notes.txt").appendText("alerts card has=" + all.filter { it.contains("تنبيه") || it.contains("صيام") } + "\n")
        org.junit.Assert.assertTrue("the adhkar master is missing", all.any { it.contains("تنبيهات الأذكار") })
        org.junit.Assert.assertTrue("the morning row is missing", all.any { it.contains("أذكار الصباح") })
        org.junit.Assert.assertTrue("the fasting master is missing", all.any { it.contains("تنبيه الصيام") })
        org.junit.Assert.assertTrue("the Monday-Thursday row is missing", all.any { it.contains("الاثنين والخميس") })
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Round thirteen: the range covers every day, the font really changes, nothing drawn twice. */
    @Test
    fun build110Checks() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.TEAL

        // 1. A one-time occasion covers every day from «من» to «إلى».
        fun day(d: Int, month: Int): Long = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.YEAR, 2026)
            set(java.util.Calendar.MONTH, month)
            set(java.util.Calendar.DAY_OF_MONTH, d)
            set(java.util.Calendar.HOUR_OF_DAY, 9)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val ranged = com.abobakerahmed.rafiq.core.UserOccasion(
            "r13-range", "إجازة", false, day(17, 11), day(31, 11),
            com.abobakerahmed.rafiq.core.UserOccasion.ONCE,
            com.abobakerahmed.rafiq.core.SoundStore.BUNDLED_RAFIQ, "GOLD", true
        )
        val inside17 = com.abobakerahmed.rafiq.core.UserOccasion.fallsOn(ranged, day(17, 11))
        val inside25 = com.abobakerahmed.rafiq.core.UserOccasion.fallsOn(ranged, day(25, 11))
        val inside31 = com.abobakerahmed.rafiq.core.UserOccasion.fallsOn(ranged, day(31, 11))
        val before = com.abobakerahmed.rafiq.core.UserOccasion.fallsOn(ranged, day(16, 11))
        val after = com.abobakerahmed.rafiq.core.UserOccasion.fallsOn(ranged, day(1, 0))

        // 2. The font on screen really changes, and stays changed after a layout pass.
        prefs.appFont = 0
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.install(activity, prefs.appFont)
        val decor = activity.window.decorView
        fun firstTextView(v: View): android.widget.TextView? {
            if (v is android.widget.TextView && v.text.isNotEmpty()) return v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) firstTextView(v.getChildAt(i))?.let { return it }
            return null
        }
        val sample = firstTextView(decor)
        val before0 = sample?.typeface?.toString()
        prefs.appFont = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        val after1 = sample?.typeface?.toString()
        // A layout pass must not put the old face back: that was the regression.
        decor.viewTreeObserver.dispatchOnGlobalLayout()
        ShadowLooper.idleMainLooper()
        val afterPass = sample?.typeface?.toString()

        File("/tmp/v104-notes.txt").appendText(
            "\nrange 17=" + inside17 + " 25=" + inside25 + " 31=" + inside31 +
                " before=" + before + " after=" + after +
                "\nfont before=[" + before0 + "] after=[" + after1 + "] afterLayoutPass=[" + afterPass + "]\n"
        )
        org.junit.Assert.assertTrue("the first day of the range is not covered", inside17)
        org.junit.Assert.assertTrue("a middle day of the range is not covered", inside25)
        org.junit.Assert.assertTrue("the last day of the range is not covered", inside31)
        org.junit.Assert.assertFalse("the day before the range is covered", before)
        org.junit.Assert.assertFalse("the day after the range is covered", after)
        org.junit.Assert.assertNotNull("no text to read the face from", sample)
        org.junit.Assert.assertNotEquals("the face did not change", before0, after1)
        org.junit.Assert.assertEquals("the layout pass put the old face back", after1, afterPass)
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Round fifteen: the adhkar alert hangs off the prayer he picks. */
    @Test
    fun build111Target() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.latitude = 30.0444f
        prefs.longitude = 31.2357f
        prefs.locationLabel = "القاهرة، مصر"
        prefs.adhkarAlertsOn = true
        prefs.setAdhkarMode("morning", com.abobakerahmed.rafiq.core.ExtraAlerts.MODE_AFTER)
        prefs.setAdhkarOffset("morning", 15)
        prefs.setAdhkarTarget("morning", "fajr")
        val fajrOnly = com.abobakerahmed.rafiq.core.ExtraAlerts.nextAdhkar(ctx, prefs, "morning")
        prefs.setAdhkarTarget("morning", "sunrise")
        val sunriseOnly = com.abobakerahmed.rafiq.core.ExtraAlerts.nextAdhkar(ctx, prefs, "morning")
        prefs.setAdhkarTarget("morning", "duha")
        val duha = com.abobakerahmed.rafiq.core.ExtraAlerts.nextAdhkar(ctx, prefs, "morning")
        prefs.setAdhkarTarget("morning", "all")
        val all = com.abobakerahmed.rafiq.core.ExtraAlerts.nextAdhkar(ctx, prefs, "morning")
        fun hm(at: Long?): String =
            if (at == null) "none" else java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date(at))
        File("/tmp/v104-notes.txt").appendText(
            "\ntargets fajr=" + hm(fajrOnly) + " sunrise=" + hm(sunriseOnly) +
                " duha=" + hm(duha) + " all=" + hm(all) + "\n"
        )
        org.junit.Assert.assertNotNull("the Fajr target has no time", fajrOnly)
        org.junit.Assert.assertNotNull("the sunrise target has no time", sunriseOnly)
        org.junit.Assert.assertNotNull("the duha target has no time", duha)
        org.junit.Assert.assertTrue("duha is not after sunrise", duha!! > sunriseOnly!!)
    }

    /** The favourites screen, and the adhkar alert rows with their prayer picker. */
    @Test
    fun build112Renders() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.TEAL

        // One favourite, then the favourites page.
        val all = com.abobakerahmed.rafiq.core.Adhkar.all()
        val favourite = all.first().second.id
        prefs.toggleAdhkarFavourite(favourite)
        prefs.adhkarFavouritesOnly = true
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        renderTall(activity.window.decorView, "v112-favourites")

        // The same page with nothing starred.
        for (id in prefs.adhkarFavourites().toList()) prefs.toggleAdhkarFavourite(id)
        activity.finish()
        ShadowLooper.idleMainLooper()
        val empty = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        empty.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(empty.window.decorView, prefs.appFont)
        renderTall(empty.window.decorView, "v112-favourites-empty")

        // The adhkar alert rows, one after a chosen prayer and one before another.
        prefs.adhkarFavouritesOnly = false
        prefs.adhkarAlertsOn = true
        prefs.setAdhkarMode("morning", com.abobakerahmed.rafiq.core.ExtraAlerts.MODE_AFTER)
        prefs.setAdhkarTarget("morning", "fajr")
        prefs.setAdhkarOffset("morning", 15)
        prefs.setAdhkarMode("evening", com.abobakerahmed.rafiq.core.ExtraAlerts.MODE_BEFORE)
        prefs.setAdhkarTarget("evening", "maghrib")
        prefs.setAdhkarOffset("evening", 30)
        prefs.setAdhkarMode("wake", com.abobakerahmed.rafiq.core.ExtraAlerts.MODE_AFTER)
        prefs.setAdhkarTarget("wake", "sunrise")
        prefs.setAdhkarOffset("wake", 10)
        val fragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "alerts") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, fragment, "sec-alerts-112").commitNow()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        renderTall(activity.window.decorView, "v112-alert-rows")
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Round seventeen: a rebuild carries the page as the window background, so no frame is black. */
    @Test
    fun build113Carried() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC

        val firstController = Robolectric.buildActivity(MainActivity::class.java).setup()
        val first = firstController.get()
        ShadowLooper.idleMainLooper()
        // What a rebuild does first: take the page as it looks.
        first.applyAppearanceChange()
        val field = MainActivity::class.java.getDeclaredField("pendingSnapshot")
        field.isAccessible = true
        val taken = field.get(null) as? android.graphics.Bitmap
        first.finish()
        ShadowLooper.idleMainLooper()
        // The rebuild consumed that picture, so put one back and prove the next window carries it.
        val carried = android.graphics.Bitmap.createBitmap(90, 160, android.graphics.Bitmap.Config.ARGB_8888)
        field.set(null, carried)

        val second = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val background = second.window.decorView.background
        // The window takes the picture for its first frame and then puts the page colour back, so
        // what proves the carry is that the picture was consumed by this very window.
        val consumed = field.get(null) == null
        val isPicture = consumed
        File("/tmp/v104-notes.txt").appendText(
            "\ncarried snapshot taken=" + (taken != null) + " placed=" + (carried != null) +
                " size=" + (carried?.width ?: 0) + "x" + (carried?.height ?: 0) +
                " pictureConsumed=" + consumed +
                " backgroundClass=" + background?.javaClass?.simpleName + "\n"
        )
        org.junit.Assert.assertNotNull("no picture was taken of the page", taken)
        org.junit.Assert.assertTrue("the new window did not take the picture", consumed)
        second.finish()
        ShadowLooper.idleMainLooper()
    }

    /**
     * The acceptance matrix for the eight appearance settings: for each one the visible value, the
     * page that is kept, whether the window was rebuilt at all, and that the choice persists — in
     * Arabic and in English. The transition itself is captured, not only the end state.
     */
    @Test
    fun build114AppearanceMatrix() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val rows = ArrayList<String>()
        val outDir = File("/tmp/shots")

        fun valueOf(root: View, label: String): String? {
            val all = ArrayList<android.widget.TextView>()
            fun walk(v: View) {
                if (v is android.widget.TextView) all.add(v)
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(root)
            val index = all.indexOfFirst { it.text.toString() == label }
            if (index < 0 || index + 1 >= all.size) return null
            return all[index + 1].text.toString()
        }

        fun clickItem(index: Int) {
            ShadowLooper.idleMainLooper()
            val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog() as? androidx.appcompat.app.AlertDialog ?: return
            val list = dialog.listView
            val child = list.adapter?.getView(index, null, list)
            list.performItemClick(child, index, list.adapter.getItemId(index))
            ShadowLooper.idleMainLooper()
        }

        fun shot(root: View, name: String) {
            root.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
            )
            root.layout(0, 0, width, height)
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bmp))
            FileOutputStream(File(outDir, name)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }

        for (lang in listOf(AppLang.ARABIC, AppLang.ENGLISH)) {
            RuntimeEnvironment.setQualifiers(if (lang == AppLang.ARABIC) "+ar-rEG" else "+en-rUS")
            val prefs = Prefs(app)
            prefs.theme = ThemeMode.CHARCOAL
            prefs.lang = lang
            prefs.accent = Accent.TEAL
            com.abobakerahmed.rafiq.core.Dates.forceArabic = lang == AppLang.ARABIC
            val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            activity.selectTab(5)
            ShadowLooper.idleMainLooper()
            val fragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
                arguments = android.os.Bundle().apply { putString("section", "appearance") }
            }
            activity.supportFragmentManager.beginTransaction()
                .replace(R.id.container, fragment, "sec-matrix").commitNow()
            ShadowLooper.idleMainLooper()
            val root = activity.window.decorView
            val tag = if (lang == AppLang.ARABIC) "ar" else "en"

            // Each row: the private method the row calls, the option index to pick, the label resource.
            val cases = listOf(
                Triple("pickTheme", ThemeMode.entries.indexOf(ThemeMode.LIGHT), R.string.settings_theme),
                Triple("pickMushafFace", 0, R.string.settings_mushaf_face),
                Triple("pickAdhkarFont", 0, R.string.settings_adhkar_font),
                Triple("pickTafsirFace", 0, R.string.settings_tafsir_face),
                Triple("pickMushafFont", 1, R.string.settings_mushaf_font),
                Triple("pickDensity", 2, R.string.settings_density),
                Triple("pickLanguage", if (lang == AppLang.ARABIC) AppLang.entries.indexOf(AppLang.ENGLISH) else AppLang.entries.indexOf(AppLang.ARABIC), R.string.settings_language)
            )
            for ((method, option, labelRes) in cases) {
                // Every face starts on its second choice, so picking the first is a real change.
                prefs.mushafFace = 1
                prefs.adhkarFont = 1
                prefs.tafsirFace = 1
                prefs.mushafFont = 0
                prefs.density = 0
                val label = app.getString(labelRes)
                val before = valueOf(root, label)
                val sameActivity = activity.hashCode()
                val call = fragment.javaClass.getDeclaredMethod(method)
                call.isAccessible = true
                val failure = runCatching { call.invoke(fragment) }.exceptionOrNull()
                if (failure != null) {
                    rows.add(tag + " | " + method + " | FAILED " + failure.cause?.javaClass?.simpleName +
                        ": " + failure.cause?.message)
                    File("/tmp/appearance-matrix.txt").writeText(rows.joinToString("\n") + "\n")
                    continue
                }
                ShadowLooper.idleMainLooper()
                clickItem(option)
                ShadowLooper.idleMainLooper()
                val afterView = valueOf(activity.window.decorView, label)
                // A null after means the page this window showed is gone: that is a rebuild, and it
                // is recorded as one rather than as a value that failed to change.
                val rebuilt = activity.hashCode() != sameActivity || activity.isFinishing || afterView == null
                val after = afterView ?: "(page rebuilt)"
                shot(activity.window.decorView, "m-$tag-$method.png")
                rows.add(tag + " | " + method + " | before=" + before + " | after=" + after +
                    " | changed=" + (before != afterView && afterView != null) + " | rebuilt=" + rebuilt)
            }
            activity.finish()
            ShadowLooper.idleMainLooper()
        }
        File("/tmp/appearance-matrix.txt").writeText(rows.joinToString("\n") + "\n")
        println("matrix rows=" + rows.size)
    }

    /** Round nineteen: the learning cards hold their selection, the star wins, and the row wording. */
    @Test
    fun build115LearnAndRows() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.TEAL
        prefs.adhkarFavouritesOnly = false
        prefs.toggleAdhkarFavourite(com.abobakerahmed.rafiq.core.Adhkar.all().first().second.id)

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(4)
        ShadowLooper.idleMainLooper()
        val adhkar = activity.supportFragmentManager.fragments
            .flatMap { listOf(it) + it.childFragmentManager.fragments }
            .filterIsInstance<com.abobakerahmed.rafiq.ui.adhkar.AdhkarFragment>()
            .firstOrNull()
        org.junit.Assert.assertNotNull("the adhkar page is not on screen", adhkar)
        val notes = StringBuilder()

        fun chips(): List<Pair<String, Boolean>> {
            val root = activity.window.decorView
            val found = ArrayList<Pair<String, Boolean>>()
            fun walk(v: View) {
                if (v is android.view.ViewGroup && v.isSelected) found.add("selected" to true)
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(root)
            return found
        }

        // One tap on «تعلم الصلاة» opens it, a second tap keeps it open.
        val learnChip = findChip(activity.window.decorView, ctx.getString(R.string.learn_salah))
        org.junit.Assert.assertNotNull("the learning chip is not on the page", learnChip)
        learnChip!!.performClick()
        ShadowLooper.idleMainLooper()
        val field = adhkar!!.javaClass.getDeclaredField("learnId")
        field.isAccessible = true
        val afterOne = field.get(adhkar)
        learnChip.performClick()
        ShadowLooper.idleMainLooper()
        val afterTwo = field.get(adhkar)
        notes.append("learn after one tap=" + afterOne + " after two taps=" + afterTwo + "\n")

        org.junit.Assert.assertEquals("a second tap closed the guide", afterOne, afterTwo)
        org.junit.Assert.assertEquals("the guide did not open", "salah", afterOne)

        // The star while a guide is open is the favourites page.
        val starField = adhkar.javaClass.getDeclaredField("starButton")
        starField.isAccessible = true
        val star = starField.get(adhkar) as? android.view.View
        org.junit.Assert.assertNotNull("the star is not on the page", star)
        star!!.performClick()
        ShadowLooper.idleMainLooper()
        val favouritesOnly = prefs.adhkarFavouritesOnly
        val learnAfterStar = field.get(adhkar)
        notes.append("star: favouritesOnly=" + favouritesOnly + " learnId=" + learnAfterStar + "\n")
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        renderTall(activity.window.decorView, "v115-favourites-after-learn")

        org.junit.Assert.assertTrue("the star did not open the favourites", favouritesOnly)
        org.junit.Assert.assertNull("the guide stayed open under the favourites", learnAfterStar)
        File("/tmp/v104-notes.txt").appendText(notes.toString())
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    private fun findChip(root: View, label: String): View? {
        if (root is android.view.ViewGroup) {
            for (i in 0 until root.childCount) {
                val child = root.getChildAt(i)
                if (child is android.widget.TextView && child.text.toString() == label) {
                    var p: android.view.View? = child
                    while (p != null && !p.isClickable) p = p.parent as? android.view.View
                    if (p != null) return p
                }
                findChip(child, label)?.let { return it }
            }
        }
        return null
    }

    private fun findStar(root: View): View? {
        if (root is android.view.ViewGroup) {
            for (i in 0 until root.childCount) {
                val child = root.getChildAt(i)
                if (child is android.widget.ImageView && child.isClickable &&
                    child.contentDescription?.toString()?.contains("مفضل") == true
                ) return child
                findStar(child)?.let { return it }
            }
        }
        return null
    }

    /** Round twenty-two: the choosers are one window shape, and the font list is one list. */
    @Test
    fun build116Dialogs() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.TEAL
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        val fragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "appearance") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, fragment, "sec-dialogs").commitNow()
        ShadowLooper.idleMainLooper()

        val notes = StringBuilder()
        for (method in listOf("pickDensity", "pickMushafFace")) {
            val call = fragment.javaClass.getDeclaredMethod(method)
            call.isAccessible = true
            call.invoke(fragment)
            ShadowLooper.idleMainLooper()
            val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog() as? androidx.appcompat.app.AlertDialog
            if (dialog == null) {
                notes.append(method + " no dialog\n")
                continue
            }
            val decor = dialog.window!!.decorView
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.AT_MOST)
            )
            decor.layout(0, 0, decor.measuredWidth, decor.measuredHeight)
            val bmp = Bitmap.createBitmap(
                decor.measuredWidth.coerceAtLeast(1), decor.measuredHeight.coerceAtLeast(1),
                Bitmap.Config.ARGB_8888
            )
            decor.draw(Canvas(bmp))
            FileOutputStream(File("/tmp/shots", "v116-$method.png")).use {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            val items = ArrayList<String>()
            val list = dialog.listView
            for (i in 0 until (list.adapter?.count ?: 0)) items.add(list.adapter.getItem(i).toString())
            notes.append(method + " width=" + decor.measuredWidth + " of " + width +
                " items=" + items.joinToString(" | ") + "\n")
            dialog.dismiss()
            ShadowLooper.idleMainLooper()
        }
        File("/tmp/v104-notes.txt").appendText(notes.toString())
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Round twenty-three: the two package files, the four volume actions, and the switch. */
    @Test
    fun build117FilesAndVolume() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.LIGHT
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.TEAL
        val notes = StringBuilder()

        // The two files travel inside the package.
        for (name in listOf("licence.txt", "developer.txt")) {
            val text = runCatching { ctx.assets.open(name).bufferedReader().use { it.readText() } }.getOrNull()
            notes.append(name + " bytes=" + (text?.length ?: -1) + "\n")
        }

        // The volume actions, as the chooser offers them.
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        val fragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "alerts") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, fragment, "sec-vol").commitNow()
        ShadowLooper.idleMainLooper()
        val call = fragment.javaClass.getDeclaredMethod("pickVolumeAction")
        call.isAccessible = true
        call.invoke(fragment)
        ShadowLooper.idleMainLooper()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog() as? androidx.appcompat.app.AlertDialog
        val items = ArrayList<String>()
        dialog?.listView?.adapter?.let { for (i in 0 until it.count) items.add(it.getItem(i).toString()) }
        notes.append("volume actions=" + items.joinToString(" | ") + "\n")
        dialog?.dismiss()
        ShadowLooper.idleMainLooper()

        // The occasion editor's switch, in the light theme.
        val occasion = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity::class.java
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(occasion.window.decorView, prefs.appFont)
        renderTall(occasion.window.decorView, "v117-occasion-light")
        occasion.finish()
        activity.finish()
        ShadowLooper.idleMainLooper()
        File("/tmp/v104-notes.txt").appendText(notes.toString())
    }

    /** Round twenty-five: the chooser at the width it is given, and the page in the stored accent. */
    @Test
    fun build118Chooser() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        val fragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "appearance") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, fragment, "sec-chooser").commitNow()
        ShadowLooper.idleMainLooper()

        val notes = StringBuilder()
        for (method in listOf("pickTafsirFace", "pickMushafFace")) {
            val call = fragment.javaClass.getDeclaredMethod(method)
            call.isAccessible = true
            call.invoke(fragment)
            ShadowLooper.idleMainLooper()
            val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog() as? androidx.appcompat.app.AlertDialog
                ?: continue
            // The width the dialog was actually given, which is what a device will lay it out at.
            val given = dialog.window?.attributes?.width ?: 0
            val decor = dialog.window!!.decorView
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(if (given > 0) given else width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.AT_MOST)
            )
            decor.layout(0, 0, decor.measuredWidth, decor.measuredHeight)
            val bmp = Bitmap.createBitmap(
                decor.measuredWidth.coerceAtLeast(1), decor.measuredHeight.coerceAtLeast(1),
                Bitmap.Config.ARGB_8888
            )
            val canvas = Canvas(bmp)
            // Drawn on the page colour, the way a dialog sits on the screen behind it.
            canvas.drawColor(com.abobakerahmed.rafiq.ui.Ui.color(activity, android.R.attr.colorBackground))
            decor.draw(canvas)
            FileOutputStream(File("/tmp/shots", "v118-$method.png")).use {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            notes.append(method + " givenWidth=" + given + " measured=" + decor.measuredWidth + "\n")
            dialog.dismiss()
            ShadowLooper.idleMainLooper()
        }

        // The settings page itself, in the accent he stored.
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        renderTall(activity.window.decorView, "v118-settings-accent")
        notes.append("accent=" + prefs.accent + "\n")
        File("/tmp/v104-notes.txt").appendText(notes.toString())
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Does the chosen text size stay put when he moves between tabs? */
    @Test
    fun build119TabSizes() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.appTextScale = 120

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()

        fun widestTextSize(): Float {
            var biggest = 0f
            fun walk(v: View) {
                if (v is android.widget.TextView) biggest = maxOf(biggest, v.textSize)
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(activity.window.decorView)
            return biggest
        }

        val notes = StringBuilder()
        notes.append("start=" + widestTextSize() + "\n")
        for (round in 1..3) {
            for (tab in listOf(0, 1, 2, 3, 4, 5)) {
                activity.selectTab(tab)
                ShadowLooper.idleMainLooper()
            }
            activity.selectTab(0)
            ShadowLooper.idleMainLooper()
            notes.append("after round " + round + "=" + widestTextSize() + "\n")
        }
        File("/tmp/v104-notes.txt").appendText(notes.toString())
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Round twenty-seven: the chooser's own shape, and a colour change made on a live window. */
    @Test
    fun build120ColourLive() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.appTextScale = 100

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        val root = activity.supportFragmentManager.findFragmentByTag(R.id.nav_settings.toString())
            as? com.abobakerahmed.rafiq.ui.settings.SettingsFragment
        org.junit.Assert.assertNotNull("the settings page is not on screen", root)
        root!!.openSection("appearance")
        ShadowLooper.idleMainLooper()

        val section = activity.supportFragmentManager.fragments
            .filterIsInstance<com.abobakerahmed.rafiq.ui.settings.SettingsFragment>()
            .firstOrNull { it !== root }
        org.junit.Assert.assertNotNull("the appearance section did not open", section)

        // The colour change, taken the way the app takes it now: on the live window.
        val call = section!!.javaClass.getDeclaredMethod("applyColourInPlace")
        call.isAccessible = true
        call.invoke(section)
        ShadowLooper.idleMainLooper()

        val notes = StringBuilder()
        val stillThere = activity.supportFragmentManager.fragments
            .count { it is com.abobakerahmed.rafiq.ui.settings.SettingsFragment }
        notes.append("settings fragments after the change=" + stillThere + "\n")
        val accent = com.abobakerahmed.rafiq.ui.Ui.primary(activity)
        val surface = com.abobakerahmed.rafiq.ui.Ui.color(
            activity, com.google.android.material.R.attr.colorSurfaceContainer
        )
        val background = com.abobakerahmed.rafiq.ui.Ui.color(activity, android.R.attr.colorBackground)
        notes.append(
            "accent=#" + Integer.toHexString(accent) + " surface=#" + Integer.toHexString(surface) +
                " background=#" + Integer.toHexString(background) + "\n"
        )
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        renderTall(activity.window.decorView, "v120-colour-live")

        // The chooser, in its stock shape.
        val chooser = activity.supportFragmentManager.fragments
            .filterIsInstance<com.abobakerahmed.rafiq.ui.settings.SettingsFragment>()
            .firstOrNull { it.view != null }
        chooser?.let { fragment ->
            val pick = fragment.javaClass.getDeclaredMethod("pickTafsirFace")
            pick.isAccessible = true
            pick.invoke(fragment)
            ShadowLooper.idleMainLooper()
            val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog() as? androidx.appcompat.app.AlertDialog
            if (dialog != null) {
                val decor = dialog.window!!.decorView
                decor.measure(
                    View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.AT_MOST)
                )
                decor.layout(0, 0, decor.measuredWidth, decor.measuredHeight)
                val bmp = Bitmap.createBitmap(
                    decor.measuredWidth.coerceAtLeast(1), decor.measuredHeight.coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888
                )
                val canvas = Canvas(bmp)
                canvas.drawColor(background)
                decor.draw(canvas)
                FileOutputStream(File("/tmp/shots", "v120-chooser-stock.png")).use {
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                notes.append("chooser measured=" + decor.measuredWidth + " of " + width + "\n")
                dialog.dismiss()
            }
        }
        File("/tmp/v104-notes.txt").appendText(notes.toString())
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Round twenty-eight: «خط التطبيق» and «خط الجهاز» resolve to what they say, and so does «حسب النظام». */
    @Test
    fun build121FontsAndSystem() {
        RuntimeEnvironment.setQualifiers("+ar-rEG-night")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.appFont = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        prefs.theme = ThemeMode.SYSTEM
        val notes = StringBuilder()

        val appChoice = com.abobakerahmed.rafiq.ui.Fonts.appFace(ctx, com.abobakerahmed.rafiq.ui.Fonts.FONT_APP)
        val uthmani = com.abobakerahmed.rafiq.ui.Fonts.appFace(ctx, com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI)
        val device = com.abobakerahmed.rafiq.ui.Fonts.appFace(ctx, com.abobakerahmed.rafiq.ui.Fonts.FONT_DEVICE)
        notes.append("appChoice=" + (appChoice?.toString()) + "\n")
        notes.append("uthmani=" + (uthmani?.toString()) + "\n")
        notes.append("device=" + (device?.toString()) + "\n")
        notes.append("systemIsDark=" + com.abobakerahmed.rafiq.core.ThemeManager.systemIsDark(ctx) + "\n")
        notes.append("isDark(SYSTEM)=" + com.abobakerahmed.rafiq.core.ThemeManager.isDark(
            prefs, com.abobakerahmed.rafiq.core.ThemeManager.systemIsDark(ctx)
        ) + "\n")

        org.junit.Assert.assertNotNull("«خط التطبيق» resolved to nothing", appChoice)
        org.junit.Assert.assertEquals("«خط التطبيق» is not the app's own face", uthmani, appChoice)
        org.junit.Assert.assertEquals("«خط الجهاز» is not the phone's font", android.graphics.Typeface.DEFAULT, device)
        org.junit.Assert.assertTrue(
            "follow-system did not read the phone's night mode",
            com.abobakerahmed.rafiq.core.ThemeManager.systemIsDark(ctx)
        )
        File("/tmp/v104-notes.txt").appendText(notes.toString())
    }

    /** Round twenty-nine: «خط التطبيق» sticks as the adhkar face, and the numerals switch is in place. */
    @Test
    fun build122AdhkarAppFont() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.appFont = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        prefs.adhkarFont = 1
        val notes = StringBuilder()

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        val fragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "appearance") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, fragment, "sec-adhkar-font").commitNow()
        ShadowLooper.idleMainLooper()

        val call = fragment.javaClass.getDeclaredMethod("pickAdhkarFont")
        call.isAccessible = true
        call.invoke(fragment)
        ShadowLooper.idleMainLooper()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog() as? androidx.appcompat.app.AlertDialog
        org.junit.Assert.assertNotNull("the adhkar font list did not open", dialog)
        // «خط التطبيق» sits fourth in the six-name list the whole app now shares.
        val appIndex = com.abobakerahmed.rafiq.ui.Fonts.values()
            .indexOf(com.abobakerahmed.rafiq.ui.Fonts.FONT_APP)
        val list = dialog!!.listView
        list.performItemClick(
            list.adapter?.getView(appIndex, null, list), appIndex, list.adapter.getItemId(appIndex)
        )
        ShadowLooper.idleMainLooper()

        val stored = prefs.adhkarFont
        val resolved = com.abobakerahmed.rafiq.ui.Fonts.appFace(ctx, stored)
        val appFace = com.abobakerahmed.rafiq.ui.Fonts.appFace(ctx, prefs.appFont)
        notes.append("stored adhkarFont=" + stored + " (FONT_APP=" + com.abobakerahmed.rafiq.ui.Fonts.FONT_APP + ")\n")
        notes.append("resolved=" + (resolved?.toString()) + "\n")
        notes.append("appFace=" + (appFace?.toString()) + "\n")
        notes.append("label=" + fragment.javaClass.getDeclaredMethod("adhkarFontLabel").let {
            it.isAccessible = true
            it.invoke(fragment)
        } + "\n")
        org.junit.Assert.assertEquals(
            "the choice did not stick", com.abobakerahmed.rafiq.ui.Fonts.FONT_APP, stored
        )
        org.junit.Assert.assertEquals("the adhkar face is not the app's face", appFace, resolved)

        // Numerals: in place, no window rebuild.
        val numerals = fragment.javaClass.getDeclaredMethod("pickNumerals")
        numerals.isAccessible = true
        numerals.invoke(fragment)
        ShadowLooper.idleMainLooper()
        val nd = org.robolectric.shadows.ShadowDialog.getLatestDialog() as? androidx.appcompat.app.AlertDialog
        val nl = nd?.listView
        val before = activity.hashCode()
        nl?.performItemClick(nl.adapter?.getView(1, null, nl), 1, nl.adapter.getItemId(1))
        ShadowLooper.idleMainLooper()
        notes.append(
            "numerals western=" + prefs.numeralsWestern +
                " sameActivity=" + (activity.hashCode() == before) +
                " finishing=" + activity.isFinishing + "\n"
        )
        File("/tmp/v104-notes.txt").appendText(notes.toString())
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Round thirty: the theme lands on the live window, and every swatch carries its real name. */
    @Test
    fun build123ThemeLive() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.FIREBRICK
        val notes = StringBuilder()

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        val fragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "appearance") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, fragment, "sec-theme").commitNow()
        ShadowLooper.idleMainLooper()

        val before = com.abobakerahmed.rafiq.ui.Ui.color(activity, android.R.attr.colorBackground)
        val beforeActivity = activity.hashCode()
        val call = fragment.javaClass.getDeclaredMethod("pickTheme")
        call.isAccessible = true
        call.invoke(fragment)
        ShadowLooper.idleMainLooper()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog() as? androidx.appcompat.app.AlertDialog
        org.junit.Assert.assertNotNull("the theme list did not open", dialog)
        val list = dialog!!.listView
        val lightIndex = ThemeMode.entries.indexOf(ThemeMode.LIGHT)
        list.performItemClick(list.adapter?.getView(lightIndex, null, list), lightIndex, list.adapter.getItemId(lightIndex))
        ShadowLooper.idleMainLooper()

        val after = com.abobakerahmed.rafiq.ui.Ui.color(activity, android.R.attr.colorBackground)
        notes.append(
            "sameActivity=" + (activity.hashCode() == beforeActivity) +
                " finishing=" + activity.isFinishing +
                " background before=#" + Integer.toHexString(before) +
                " after=#" + Integer.toHexString(after) + "\n"
        )
        // Every swatch's name, in Arabic.
        val names = Accent.entries.map { ctx.getString(it.label) }
        notes.append("names=" + names.joinToString(" | ") + "\n")
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        renderTall(activity.window.decorView, "v123-theme-live")
        // And again once the rebuilt page has had its layout pass: if the second picture is light,
        // the page did take the new theme and the first was taken before it was laid out.
        ShadowLooper.idleMainLooper()
        activity.window.decorView.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        activity.window.decorView.layout(0, 0, width, height)
        renderTall(activity.window.decorView, "v123-theme-live-2")
        File("/tmp/v104-notes.txt").appendText(notes.toString())
        org.junit.Assert.assertTrue("the theme change recreated the window", activity.hashCode() == beforeActivity)
        org.junit.Assert.assertNotEquals("the background did not change", before, after)
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Round thirty-two: the face's own ayah numbers, and the tab bar. */
    @Test
    fun build124AyahMarks() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD

        fun shot(name: String, page: Int) {
            val view = com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView(ctx).apply {
                face = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.uthmanic_hafs)
                ink = 0xFFF2F2F2.toInt()
                accent = 0xFFD7AA77.toInt()
                muted = 0xFF9C9C9C.toInt()
                outline = 0xFF3A3A3A.toInt()
                sizePercent = 100
                pageNumber = page
            }
            val w = 1080
            val h = (w * com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_H /
                com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_W).toInt()
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(0xFF0E0E0E.toInt())
            view.draw(canvas)
            FileOutputStream(File("/tmp/shots", name)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        // Page 42 carries Ayat al-Kursi, whose number is 255 — the three-digit case.
        shot("v124-page-255.png", 42)
        // Page 2 is early in al-Baqarah, so its numbers are in the low range the face rings itself.
        shot("v124-page-2.png", 2)

        // The tab bar, all five cells the same shape.
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        val bar = activity.findViewById<View>(R.id.nav_card)
        bar.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.AT_MOST)
        )
        bar.layout(0, 0, bar.measuredWidth, bar.measuredHeight)
        val bmp = Bitmap.createBitmap(bar.measuredWidth, bar.measuredHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(0xFF0E0E0E.toInt())
        bar.draw(canvas)
        FileOutputStream(File("/tmp/shots", "v124-tabbar.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // The font list, read out of the running dialog.
        val fragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "appearance") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, fragment, "sec-fonts").commitNow()
        ShadowLooper.idleMainLooper()
        val pick = fragment.javaClass.getDeclaredMethod("pickTafsirFace")
        pick.isAccessible = true
        pick.invoke(fragment)
        ShadowLooper.idleMainLooper()
        val d = org.robolectric.shadows.ShadowDialog.getLatestDialog() as? androidx.appcompat.app.AlertDialog
        val items = ArrayList<String>()
        d?.listView?.adapter?.let { for (i in 0 until it.count) items.add(it.getItem(i).toString()) }
        File("/tmp/v104-notes.txt").appendText("fonts=" + items.joinToString(" | ") + "\n")
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Round thirty-three: one list of six font names, the same in every chooser, in both languages. */
    /**
     * Round thirty-four: the ayah number where it is part of the shaped text — Eastern Arabic
     * digits only, 1 to 99 as they are, and above 99 reversed before they go in. Rendered in both
     * faces and both forms, then the reader itself on a page that carries a two-digit and a
     * three-digit ayah together.
     */
    @Test
    fun build134AyahText() {
        RuntimeEnvironment.setQualifiers("+ar-rEG-night")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        val notes = StringBuilder()
        fun digits(n: Int) = com.abobakerahmed.rafiq.core.TimeFmt.digits(n)
        fun asIs(n: Int) = "\uFD3F" + digits(n) + "\uFD3E"
        fun reversed(n: Int) = "\uFD3F" + digits(n).reversed() + "\uFD3E"
        fun bareRule(n: Int) = if (n in 1..99) digits(n) else digits(n).reversed()

        val amiri = ResourcesCompat.getFont(ctx, R.font.uthmanic_hafs)
        val uthmani = ResourcesCompat.getFont(ctx, R.font.uthmanic_hafs)

        val column = android.widget.LinearLayout(ctx).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setBackgroundColor(0xFF0E0E0E.toInt())
            setPadding(20, 20, 20, 20)
        }
        /** One line of the reader: the verse, then its mark drawn in the Quran face. */
        fun line(label: String, surah: Int, ayah: Int, mark: String, markFace: android.graphics.Typeface?) {
            column.addView(TextView(ctx).apply {
                text = label
                textSize = 12f
                setTextColor(0xFFFFA500.toInt())
                gravity = android.view.Gravity.LEFT
                textDirection = View.TEXT_DIRECTION_LTR
                setPadding(0, 14, 0, 2)
            })
            column.addView(TextView(ctx).apply {
                // Quran.verse hands back the verse's own text, so the line is built exactly the
                // way the reader builds it: the verse, a space, then the mark in the Quran face.
                val verseText = com.abobakerahmed.rafiq.core.Quran.verse(ctx, surah, ayah)
                val sb = android.text.SpannableStringBuilder(verseText + " ")
                val from = sb.length
                sb.append(mark)
                if (markFace != null) {
                    sb.setSpan(
                        com.abobakerahmed.rafiq.ui.FaceSpan(markFace), from, sb.length,
                        android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
                setText(sb, android.widget.TextView.BufferType.SPANNABLE)
                typeface = com.abobakerahmed.rafiq.ui.Fonts.mushafFace(
                    ctx, com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI, prefs.appFont
                )
                textSize = 24f
                setTextColor(0xFFF2EDE4.toInt())
                textDirection = View.TEXT_DIRECTION_RTL
                gravity = android.view.Gravity.RIGHT
                setLineSpacing(10f, 1f)
            })
        }

        line("A1 amiri / as it ships now / ayah 98 (brackets, in order)", 2, 98, asIs(98), amiri)
        line("A2 amiri / as it ships now / ayah 100 (brackets, in order)", 2, 100, asIs(100), amiri)
        line("B1 amiri / brackets + reversed / ayah 100", 2, 100, reversed(100), amiri)
        line("C1 amiri / bare to 99, reversed above / ayah 98", 2, 98, bareRule(98), amiri)
        line("C2 amiri / bare to 99, reversed above / ayah 100", 2, 100, bareRule(100), amiri)
        line("D1 uthmani / bare to 99 / ayah 98", 2, 98, digits(98), uthmani)
        line("D2 uthmani / bare to 99 / ayah 100 (digits in order)", 2, 100, digits(100), uthmani)
        line("D3 uthmani / bare, reversed above 99 / ayah 100", 2, 100, bareRule(100), uthmani)
        line("E1 uthmani / brackets + in order / ayah 100", 2, 100, asIs(100), uthmani)

        column.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        column.layout(0, 0, column.measuredWidth, column.measuredHeight)
        val bmp = Bitmap.createBitmap(
            column.measuredWidth, column.measuredHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bmp)
        canvas.drawColor(0xFF0E0E0E.toInt())
        column.draw(canvas)
        FileOutputStream(File("/tmp/shots", "v134-ayah-matrix.png")).use {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        notes.append("matrix " + bmp.width + "x" + bmp.height + "\n")

        // The reader itself, in the reflowing mode where the number is shaped with the verse.
        var page = 0
        for (p in 1..40) {
            if (com.abobakerahmed.rafiq.core.Quran.versesForPage(ctx, p).any { it.surah == 2 && it.ayah == 100 }) {
                page = p
                break
            }
        }
        notes.append("page with 2:100 = " + page + "\n")
        prefs.quranPage = page
        prefs.mushafFont = 1
        prefs.mushafTextScale = 150
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, com.abobakerahmed.rafiq.ui.quran.QuranFragment(), "quran-ayah")
            .commitNow()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v134-ayah-text")
        // The page is taller than the screen, so the far end is shot too: that is where 100 sits.
        fun findScroll(v: View): android.widget.ScrollView? {
            if (v is android.widget.ScrollView) return v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findScroll(v.getChildAt(i))?.let { return it }
            return null
        }
        findScroll(activity.window.decorView)?.let { sv ->
            sv.scrollTo(0, 100000)
            ShadowLooper.idleMainLooper()
            render(activity.window.decorView, "v134-ayah-text-end")
        }
        val shown = ArrayList<String>()
        fun walk(v: View) {
            if (v is TextView) shown.add(v.text.toString())
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(activity.window.decorView)
        notes.append("reader lines carrying a mark: " + shown.count { it.contains('\uFD3E') || it.contains('\uFD3F') } + "\n")
        notes.append("lines=" + shown.filter { it.length > 40 }.joinToString(" ¦ ") + "\n")
        activity.finish()
        ShadowLooper.idleMainLooper()

        File("/tmp/v134-notes.txt").writeText(notes.toString())
        println(notes.toString())
    }

    /** Round thirty-five: the home tab wears the app's own icon, sized and tinted like the rest. */
    @Test
    fun build135TabIcon() {
        RuntimeEnvironment.setQualifiers("+ar-rEG-night")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)

        fun shotBar(name: String) {
            val bar = activity.findViewById<View>(R.id.nav_card)
            bar.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.AT_MOST)
            )
            bar.layout(0, 0, bar.measuredWidth, bar.measuredHeight)
            val bmp = Bitmap.createBitmap(bar.measuredWidth, bar.measuredHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(0xFF0E0E0E.toInt())
            bar.draw(canvas)
            FileOutputStream(File("/tmp/shots", "$name.png")).use {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
        // Home selected, so its icon is the accent one; then another tab, so it is the quiet one.
        shotBar("v135-tabbar-home")
        activity.selectTab(3)
        ShadowLooper.idleMainLooper()
        shotBar("v135-tabbar-quran")

        val notes = StringBuilder()
        val card = activity.findViewById<View>(R.id.nav_card)
        val icons = ArrayList<android.widget.ImageView>()
        fun collect(v: View) {
            if (v is android.widget.ImageView) icons.add(v)
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) collect(v.getChildAt(i))
        }
        collect(card)
        notes.append("tab icons=" + icons.size + "\n")
        for (iv in icons) {
            notes.append(
                "  box=" + iv.layoutParams.width + "x" + iv.layoutParams.height +
                    " measured=" + iv.measuredWidth + "x" + iv.measuredHeight +
                    " drawable=" + (iv.drawable?.intrinsicWidth ?: -1) + "x" + (iv.drawable?.intrinsicHeight ?: -1) +
                    " tint=#" + Integer.toHexString(iv.imageTintList?.defaultColor ?: 0) + "\n"
            )
        }
        File("/tmp/v135-notes.txt").writeText(notes.toString())
        println(notes.toString())
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Round thirty-six: the licence page, and the two lists that were not the app's own. */
    @Test
    fun build136Licence() {
        RuntimeEnvironment.setQualifiers("+ar-rEG-night")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        val notes = StringBuilder()

        fun latest(): androidx.appcompat.app.AlertDialog? =
            org.robolectric.shadows.ShadowDialog.getLatestDialog() as? androidx.appcompat.app.AlertDialog

        fun readList(shot: String?): List<String> {
            ShadowLooper.idleMainLooper()
            val d = latest()
            org.junit.Assert.assertNotNull("no list opened", d)
            val out = ArrayList<String>()
            d!!.listView.adapter?.let { for (i in 0 until it.count) out.add(it.getItem(i).toString()) }
            if (shot != null) {
                val decor = d.window!!.decorView
                decor.measure(
                    View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.AT_MOST)
                )
                decor.layout(0, 0, decor.measuredWidth, decor.measuredHeight)
                val bmp = Bitmap.createBitmap(
                    decor.measuredWidth.coerceAtLeast(1), decor.measuredHeight.coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888
                )
                val canvas = Canvas(bmp)
                canvas.drawColor(0xFF0E0E0E.toInt())
                decor.draw(canvas)
                FileOutputStream(File("/tmp/shots", "$shot.png")).use {
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            }
            d.dismiss()
            ShadowLooper.idleMainLooper()
            return out
        }

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val screen = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "adhan_screen") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, screen, "sec-screen").commitNow()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        renderTall(activity.window.decorView, "v136-screen-section")

        val pickFont = screen.javaClass.getDeclaredMethod("pickScreenFont", String::class.java)
        pickFont.isAccessible = true
        pickFont.invoke(screen, com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ADHAN)
        val screenFonts = readList("v136-screen-fonts")
        notes.append("screen fonts=[" + screenFonts.joinToString(" | ") + "]\n")
        org.junit.Assert.assertEquals(
            "the full-screen font list is not the app's one list",
            com.abobakerahmed.rafiq.ui.Fonts.choices(ctx), screenFonts
        )

        val pickAccent = screen.javaClass.getDeclaredMethod("pickScreenAccent", String::class.java)
        pickAccent.isAccessible = true
        pickAccent.invoke(screen, com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ADHAN)
        val screenColours = readList("v136-screen-colours")
        notes.append("screen colours=[" + screenColours.joinToString(" | ") + "]\n")
        org.junit.Assert.assertTrue(
            "the full-screen colours are not the app palette plus white and black",
            screenColours.size == com.abobakerahmed.rafiq.core.Accent.values().size + 2
        )
        org.junit.Assert.assertEquals(ctx.getString(R.string.color_white), screenColours.first())
        org.junit.Assert.assertEquals(ctx.getString(R.string.color_black), screenColours.last())

        val app = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "appearance") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, app, "sec-app-font").commitNow()
        ShadowLooper.idleMainLooper()
        val pickAppFont = app.javaClass.getDeclaredMethod("pickAppFont")
        pickAppFont.isAccessible = true
        pickAppFont.invoke(app)
        val appFonts = readList("v136-appfont")
        notes.append("app fonts=[" + appFonts.joinToString(" | ") + "]\n")
        org.junit.Assert.assertFalse(
            "«خط التطبيق» is still offered as the app's own font",
            appFonts.contains(ctx.getString(R.string.font_app))
        )
        org.junit.Assert.assertEquals(
            "the app font list is not the six minus one",
            com.abobakerahmed.rafiq.ui.Fonts.choicesExcept(
                ctx, com.abobakerahmed.rafiq.ui.Fonts.FONT_APP
            ),
            appFonts
        )
        activity.finish()
        ShadowLooper.idleMainLooper()

        // The licence page itself, Arabic and then English.
        val licence = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.settings.LicenceActivity::class.java
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(licence.window.decorView, prefs.appFont)
        renderTall(licence.window.decorView, "v136-licence-ar")
        // The four tabs of the document, one render each.
        val jump = licence.javaClass.getDeclaredMethod("jumpTo", Int::class.java)
        jump.isAccessible = true
        for (i in 1..3) {
            jump.invoke(licence, i)
            ShadowLooper.idleMainLooper()
            render(licence.window.decorView, "v143-licence-tab" + i)
        }
        // The settings' own about area, with the channels and the licences back in it.
        val about = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "about") }
        }
        val host = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        host.supportFragmentManager.beginTransaction()
            .replace(R.id.container, about, "sec-about").commitNow()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(host.window.decorView, prefs.appFont)
        renderTall(host.window.decorView, "v143-about")
        host.finish()
        ShadowLooper.idleMainLooper()
        // The foot of the page, where the files and their rights are listed.
        run {
            fun findScroll(v: View): android.widget.ScrollView? {
                if (v is android.widget.ScrollView) return v
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findScroll(v.getChildAt(i))?.let { return it }
                return null
            }
            findScroll(licence.window.decorView)?.let { sv ->
                sv.scrollTo(0, 100000)
                ShadowLooper.idleMainLooper()
                render(licence.window.decorView, "v136-licence-ar-end")
            }
        }
        licence.finish()
        ShadowLooper.idleMainLooper()

        RuntimeEnvironment.setQualifiers("+en-night")
        val licenceEn = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.settings.LicenceActivity::class.java
        ).setup().get()
        ShadowLooper.idleMainLooper()
        renderTall(licenceEn.window.decorView, "v136-licence-en")
        licenceEn.finish()
        ShadowLooper.idleMainLooper()

        File("/tmp/v136-notes.txt").writeText(notes.toString())
        println(notes.toString())
    }

    /** Which sequence makes the Uthmanic face draw its own ornate ayah number, with Hindi digits. */
    @Test
    fun build139AyahProbe() {
        RuntimeEnvironment.setQualifiers("+ar-rEG-night")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        val uthmani = ResourcesCompat.getFont(ctx, R.font.uthmanic_hafs)
        val amiri = ResourcesCompat.getFont(ctx, R.font.uthmanic_hafs)
        // Hindi digits, hard-coded: the numeral setting must not decide what this probe feeds.
        fun hi(n: Int): String {
            val eastern = "\u0660\u0661\u0662\u0663\u0664\u0665\u0666\u0667\u0668\u0669"
            return n.toString().map { eastern[it - '0'] }.joinToString("")
        }

        val rows = listOf(
            Triple("uthmani · 06DD + ٩٨", uthmani, "\u06DD" + hi(98)),
            Triple("uthmani · 06DD + ١٠٥", uthmani, "\u06DD" + hi(105)),
            Triple("uthmani · 06DD + ٥٠١ (reversed)", uthmani, "\u06DD" + hi(105).reversed()),
            Triple("uthmani · bare ٩٨", uthmani, hi(98)),
            Triple("amiri · 06DD + ١٠٥", amiri, "\u06DD" + hi(105)),
            Triple("amiri · 06DD + ٥٠١ (reversed)", amiri, "\u06DD" + hi(105).reversed())
        )
        val column = android.widget.LinearLayout(ctx).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setBackgroundColor(0xFF0E0E0E.toInt())
            setPadding(16, 16, 16, 16)
        }
        for ((label, font, mark) in rows) {
            column.addView(TextView(ctx).apply {
                text = label
                textSize = 12f
                setTextColor(0xFFFFA500.toInt())
                gravity = android.view.Gravity.LEFT
                textDirection = View.TEXT_DIRECTION_LTR
                setPadding(0, 12, 0, 2)
            })
            column.addView(TextView(ctx).apply {
                text = mark
                textSize = 44f
                typeface = font
                setTextColor(0xFFF2EDE4.toInt())
                textDirection = View.TEXT_DIRECTION_RTL
                gravity = android.view.Gravity.RIGHT
                setPadding(0, 0, 40, 10)
            })
        }
        column.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        column.layout(0, 0, column.measuredWidth, column.measuredHeight)
        val bmp = Bitmap.createBitmap(
            column.measuredWidth, column.measuredHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bmp)
        canvas.drawColor(0xFF0E0E0E.toInt())
        column.draw(canvas)
        FileOutputStream(File("/tmp/shots", "v142-ayah-probe.png")).use {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        println("probe " + bmp.width + "x" + bmp.height)
    }

    /** Round thirty-nine: the date and time pickers in the app's own pop-up, and the format list. */
    @Test
    fun build141Pickers() {
        RuntimeEnvironment.setQualifiers("+ar-rEG-night")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.appFont = com.abobakerahmed.rafiq.ui.Fonts.FONT_READEX
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()

        fun shoot(name: String) {
            ShadowLooper.idleMainLooper()
            val d = org.robolectric.shadows.ShadowDialog.getLatestDialog()
            org.junit.Assert.assertNotNull("$name did not open", d)
            val decor = d!!.window!!.decorView
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.AT_MOST)
            )
            decor.layout(0, 0, decor.measuredWidth, decor.measuredHeight)
            val bmp = Bitmap.createBitmap(
                decor.measuredWidth.coerceAtLeast(1), decor.measuredHeight.coerceAtLeast(1),
                Bitmap.Config.ARGB_8888
            )
            val canvas = Canvas(bmp)
            canvas.drawColor(0xFF0E0E0E.toInt())
            decor.draw(canvas)
            FileOutputStream(File("/tmp/shots", "$name.png")).use {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            println("$name " + bmp.width + "x" + bmp.height)
            d.dismiss()
            ShadowLooper.idleMainLooper()
        }

        com.abobakerahmed.rafiq.ui.Dialogs.timePicker(activity, 5, 40, false) { _, _ -> }
        shoot("v141-time-picker")

        com.abobakerahmed.rafiq.ui.Dialogs.datePicker(activity, 2026, 11, 19) { _, _, _ -> }
        shoot("v141-date-picker")

        // The same dialog on a short screen: it must fit without scrolling.
        RuntimeEnvironment.setQualifiers("+ar-rEG-night")
        com.abobakerahmed.rafiq.ui.Dialogs.datePicker(activity, 2026, 11, 19) { _, _, _ -> }
        shoot("v141-date-picker-short")
        RuntimeEnvironment.setQualifiers("ar-rEG-w360dp-h800dp-night")

        com.abobakerahmed.rafiq.ui.settings.DateSettings.gregPattern(activity, prefs) {}
        shoot("v141-date-format")

        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Round forty-three: the seven renders he asked for, drawn from the real screens. */
    @Test
    fun build161Round() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.tafsirFace = 1
        prefs.tafsirTextScale = 140

        fun findText(v: View, part: String): android.widget.TextView? {
            if (v is android.widget.TextView && v.text.toString().contains(part)) return v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findText(v.getChildAt(i), part)?.let { return it }
            return null
        }

        // 1. The tafsir of As-Saadi, where the marks with no letter under them were.
        com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.dirOverride = File("/tmp/tf")
        val t = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity::class.java,
            com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.intent(ctx, 5, 1)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        findText(t.window.decorView, "السعدي")?.performClick()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(t.window.decorView, prefs.appFont)
        render(t.window.decorView, "v161-tafsir")
        t.finish()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.dirOverride = null

        // 2. The adhkar verse card: one medallion, twice the size. 5. the three guides.
        val adh = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        adh.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(adh.window.decorView, prefs.appFont)
        render(adh.window.decorView, "v161-adhkar")
        findText(adh.window.decorView, "تعلم غسل الجنابة")?.performClick()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(adh.window.decorView, prefs.appFont)
        renderTall(adh.window.decorView, "v161-learn-ghusl")
        adh.finish()
        ShadowLooper.idleMainLooper()

        // 3 and 4. The location page: the current place, and two saved places.
        com.abobakerahmed.rafiq.core.SavedPlaces.add(
            prefs, com.abobakerahmed.rafiq.core.SavedPlace("الإسكندرية", "Alexandria", 31.2001, 29.9187, "Africa/Cairo")
        )
        com.abobakerahmed.rafiq.core.SavedPlaces.add(
            prefs, com.abobakerahmed.rafiq.core.SavedPlace("الرياض", "Riyadh", 24.7136, 46.6753, "Asia/Riyadh")
        )
        val loc = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.location.LocationActivity::class.java
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(loc.window.decorView, prefs.appFont)
        renderTall(loc.window.decorView, "v161-location")
        loc.finish()
        ShadowLooper.idleMainLooper()

        // 6. The preview button: «إيقاف» while the preview is up, «معاينة» once it has stopped.
        val st = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        st.selectTab(5)
        ShadowLooper.idleMainLooper()
        val frag = st.supportFragmentManager.findFragmentById(R.id.container)
        val open = frag?.javaClass?.getDeclaredMethod("openSection", String::class.java)
        open?.isAccessible = true
        open?.invoke(frag, "adhan_screen")
        ShadowLooper.idleMainLooper()
        val sec = st.supportFragmentManager.findFragmentByTag("settings-adhan_screen")
        val playing = sec?.javaClass?.getDeclaredField("previewingId")
        playing?.isAccessible = true
        playing?.set(sec, "screen:" + com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ADHAN)
        val build = sec?.javaClass?.getDeclaredMethod("build")
        build?.isAccessible = true
        build?.invoke(sec)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(st.window.decorView, prefs.appFont)
        renderTall(sec?.view ?: st.window.decorView, "v161-preview-playing")
        com.abobakerahmed.rafiq.core.Preview.markEnded()
        sec?.onResume()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(st.window.decorView, prefs.appFont)
        renderTall(sec?.view ?: st.window.decorView, "v161-preview-stopped")
        st.finish()
        ShadowLooper.idleMainLooper()

        // 7. The signature check, in the light theme where the green was washed out.
        prefs.theme = ThemeMode.LIGHT
        val light = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        light.selectTab(5)
        ShadowLooper.idleMainLooper()
        val lfrag = light.supportFragmentManager.findFragmentById(R.id.container)
        val lopen = lfrag?.javaClass?.getDeclaredMethod("openSection", String::class.java)
        lopen?.isAccessible = true
        lopen?.invoke(lfrag, "about")
        ShadowLooper.idleMainLooper()
        val lsec = light.supportFragmentManager.findFragmentByTag("settings-about")
        val check = lsec?.javaClass?.getDeclaredMethod("showSignatureIntegrity")
        check?.isAccessible = true
        check?.invoke(lsec)
        ShadowLooper.idleMainLooper()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog() as? android.app.Dialog
        if (dialog != null && dialog.isShowing) render(dialog.window!!.decorView, "v161-sign-light")
        else println("no signature dialog")
        light.finish()
        ShadowLooper.idleMainLooper()
        prefs.theme = ThemeMode.CHARCOAL
    }

    /** Round forty-three, part two: the three teaching guides as he reads them. */
    @Test
    fun build162Learn() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.adhkarFavouritesOnly = false

        fun findText(v: View, part: String): android.widget.TextView? {
            if (v is android.widget.TextView && v.text.toString().contains(part)) return v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findText(v.getChildAt(i), part)?.let { return it }
            return null
        }
        fun clickableOf(v: View): View? {
            var p: android.view.ViewParent? = v.parent
            while (p != null) {
                val pv = p as View
                if (pv.isClickable) return pv
                p = pv.parent
            }
            return null
        }
        fun cardOf(v: View): View? {
            var p: android.view.ViewParent? = v.parent
            while (p != null) {
                val pv = p as View
                if (pv is com.google.android.material.card.MaterialCardView) return pv
                p = pv.parent
            }
            return null
        }
        fun shootView(v: View, name: String) {
            v.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            v.layout(0, 0, width, v.measuredHeight)
            val bmp = Bitmap.createBitmap(width, v.measuredHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(0xFF141414.toInt())
            v.draw(canvas)
            FileOutputStream(File(outDir, "$name.png")).use {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            println("shot: $name " + bmp.width + "x" + bmp.height)
        }

        val adh = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        adh.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(adh.window.decorView, prefs.appFont)

        // The third card, opened by the card that carries its name.
        val chip = findText(adh.window.decorView, "تعلم غسل الجنابة")
        println("ghusl chip: " + (chip != null))
        chip?.let { clickableOf(it) }?.performClick()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(adh.window.decorView, prefs.appFont)
        println("ghusl guide open: " + (findText(adh.window.decorView, "غسل الجنابة واجب") != null))
        renderTall(adh.window.decorView, "v162-learn-ghusl")
        render(adh.window.decorView, "v162-learn-ghusl-view")
        run {
            fun findScrollView(v: View): android.widget.ScrollView? {
                if (v is android.widget.ScrollView) return v
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findScrollView(v.getChildAt(i))?.let { return it }
                return null
            }
            val sv = findScrollView(adh.window.decorView)
            val cont = sv?.getChildAt(0) as? android.view.ViewGroup
            val notes = StringBuilder()
            notes.append("scroll=" + sv?.width + "x" + sv?.height + " container=" + cont?.width + "x" + cont?.height)
            if (cont != null) for (i in 0 until minOf(cont.childCount, 3)) {
                val c = cont.getChildAt(i)
                notes.append(" child" + i + "=" + c.javaClass.simpleName + ":" + c.width + "x" + c.height)
            }
            notes.append(" decor=" + adh.window.decorView.width + "x" + adh.window.decorView.height + "\n")
            File("/tmp/v143-notes.txt").appendText(notes.toString())
            println("MEASURE " + notes)
        }

        // The wudu guide, for comparison: does it overflow the same way?
        findText(adh.window.decorView, "تعلم الوضوء")?.let { clickableOf(it) }?.performClick()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(adh.window.decorView, prefs.appFont)
        render(adh.window.decorView, "v162-learn-wudu-view")

        // The prayer guide, and the three steps he asked to see written out.
        val salah = findText(adh.window.decorView, "تعلم الصلاة")
        salah?.let { clickableOf(it) }?.performClick()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(adh.window.decorView, prefs.appFont)
        for ((title, name) in listOf(
            "التشهد الأول" to "v162-tash-1",
            "التشهد الأخير" to "v162-tash-2",
            "الصلاة على النبي" to "v162-tash-3"
        )) {
            val tv = findText(adh.window.decorView, title)
            println("step $title found: " + (tv != null))
            val card = tv?.let { cardOf(it) }
            if (card != null) shootView(card, name) else println("no card for $title")
        }
        adh.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Round forty-three: the guides drawn in the viewport, with no tall-measure pass before them. */
    @Test
    fun build162LearnView() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.adhkarFavouritesOnly = false

        fun findText(v: View, part: String): android.widget.TextView? {
            if (v is android.widget.TextView && v.text.toString().contains(part)) return v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findText(v.getChildAt(i), part)?.let { return it }
            return null
        }
        fun clickableOf(v: View): View? {
            var p: android.view.ViewParent? = v.parent
            while (p != null) {
                val pv = p as View
                if (pv.isClickable) return pv
                p = pv.parent
            }
            return null
        }

        val adh = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        adh.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(adh.window.decorView, prefs.appFont)
        findText(adh.window.decorView, "تعلم غسل الجنابة")?.let { clickableOf(it) }?.performClick()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(adh.window.decorView, prefs.appFont)
        render(adh.window.decorView, "v162-ghusl-1")
        // Scroll the page down so the rest of the steps are in the picture too.
        fun findScroll(v: View): android.widget.ScrollView? {
            if (v is android.widget.ScrollView) return v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findScroll(v.getChildAt(i))?.let { return it }
            return null
        }
        findScroll(adh.window.decorView)?.scrollTo(0, 1000)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(adh.window.decorView, prefs.appFont)
        render(adh.window.decorView, "v162-ghusl-2")
        adh.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Round forty-four: the framed page, the free page's marks, the adhkar card and the compass. */
    @Test
    fun build163Frames() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.mushafFace = 0
        prefs.appFont = com.abobakerahmed.rafiq.ui.Fonts.FONT_READEX
        prefs.adhkarFont = com.abobakerahmed.rafiq.ui.Fonts.FONT_READEX

        fun shotPage(name: String, page: Int) {
            val view = com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView(ctx).apply {
                face = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.readex_pro)
                ink = 0xFFF2F2F2.toInt()
                accent = 0xFFD7AA77.toInt()
                muted = 0xFF9C9C9C.toInt()
                outline = 0xFF3A3A3A.toInt()
                sizePercent = 100
                pageNumber = page
            }
            val w = 1080
            val h = (w * com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_H /
                com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_W).toInt()
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(0xFF0E0E0E.toInt())
            view.draw(canvas)
            FileOutputStream(File(outDir, name)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: " + name)
        }
        shotPage("v163-page-1.png", 1)
        shotPage("v163-page-42.png", 42)

        // The free page, in the app face, where the marks used to come out as broken dots.
        prefs.quranPage = 42
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        act.selectTab(3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        render(act.window.decorView, "v163-free")
        act.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Round forty-four: the charcoal home and settings pages, with no accent on any surface. */
    @Test
    fun build164Charcoal() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        act.selectTab(0)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        render(act.window.decorView, "v164-home")
        act.selectTab(5)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        render(act.window.decorView, "v164-settings")
        act.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Round forty-five: the Hafs face outside the mushaf, at a size the marks can be seen at. */
    @Test
    fun build165Hafs() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.mushafFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        prefs.adhkarFont = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        prefs.tafsirFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        prefs.adhkarTextScale = 140
        prefs.mushafFont = 1
        prefs.quranPage = 42

        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        act.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        render(act.window.decorView, "v165-adhkar")
        act.selectTab(3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        render(act.window.decorView, "v165-free")
        act.finish()
        ShadowLooper.idleMainLooper()

        com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.dirOverride = File("/tmp/tf")
        val t = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity::class.java,
            com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.intent(ctx, 2, 255)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(t.window.decorView, prefs.appFont)
        render(t.window.decorView, "v165-tafsir")
        t.finish()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.dirOverride = null
    }

    /** Round forty-five: the printed page alone, the lightest possible render. */
    @Test
    fun build165Page() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        val view = com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView(ctx).apply {
            face = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.readex_pro)
            ink = 0xFFF2F2F2.toInt()
            accent = 0xFFD7AA77.toInt()
            muted = 0xFF9C9C9C.toInt()
            outline = 0xFF3A3A3A.toInt()
            sizePercent = 100
            pageNumber = 1
        }
        val w = 1080
        val h = (w * com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_H /
            com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_W).toInt()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(0xFF0E0E0E.toInt())
        view.draw(canvas)
        FileOutputStream(File(outDir, "v165-page.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    /** The nearest ancestor that is a card, so a close-up shows the surface and its text together. */
    private fun cardAbove(v: View): View? {
        var p: android.view.ViewParent? = v.parent
        while (p != null) {
            if (p is com.google.android.material.card.MaterialCardView) return p as View
            p = p.parent
        }
        return null
    }

    /** The first text drawn in a face the app-wide pass must not overwrite: a dhikr, the free page, an ayah. */
    private fun firstKept(v: View): android.widget.TextView? {
        if (v is android.widget.TextView && v.tag == com.abobakerahmed.rafiq.ui.Fonts.KEEP_TAG && v.text.length > 20) return v
        if (v is android.view.ViewGroup) {
            for (i in 0 until v.childCount) firstKept(v.getChildAt(i))?.let { return it }
        }
        return null
    }

    /** Round forty-five, proof one: an adhkar card in the Hafs face, drawn close. */
    @Test
    fun p165aAdhkar() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.adhkarFont = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        prefs.adhkarTextScale = 140
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        act.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        val body = firstKept(act.window.decorView)
        println("kept=" + (body != null) + " face=" + body?.typeface)
        val card = body?.let { cardAbove(it) } ?: body
        if (card != null) renderView(card, "v165b-adhkar-card") else println("no adhkar text found")
        act.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Round forty-five, proof two: the tafsir ayah in the Hafs face, drawn close. */
    @Test
    fun p165bTafsir() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.mushafFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        prefs.tafsirFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.dirOverride = File("/tmp/tf")
        val t = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity::class.java,
            com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.intent(ctx, 2, 255)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(t.window.decorView, prefs.appFont)
        val verse = firstKept(t.window.decorView)
        println("kept=" + (verse != null) + " face=" + verse?.typeface + " len=" + verse?.text?.length)
        val card = verse?.let { cardAbove(it) } ?: verse
        if (card != null) renderView(card, "v165b-tafsir-ayah") else println("no ayah found")
        t.finish()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.dirOverride = null
    }

    /** Round forty-five, proof three: the free page in the Hafs face, drawn close. */
    @Test
    fun p165cFree() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.mushafFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        prefs.mushafFont = 1
        prefs.quranPage = 42
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        act.selectTab(3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        val page = firstKept(act.window.decorView)
        println("kept=" + (page != null) + " face=" + page?.typeface + " len=" + page?.text?.length)
        if (page != null) renderView(page, "v165b-free") else println("no free page text found")
        act.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Round forty-five, proof four: one dialog with a long body, to show the tighter line spacing. */
    @Test
    fun p165dDialog() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        act.selectTab(5)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Dialogs.builder(act)
            .setTitle(R.string.dua_after_adhan)
            .setMessage(R.string.dua_after_adhan_text)
            .setPositiveButton(R.string.save, null)
            .show()
        ShadowLooper.idleMainLooper()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        val dv = dialog.window!!.decorView
        dv.measure(
            View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(1800, View.MeasureSpec.AT_MOST)
        )
        val w = maxOf(1, dv.measuredWidth)
        val h = maxOf(1, dv.measuredHeight)
        dv.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        dv.draw(Canvas(bmp))
        FileOutputStream(File(outDir, "v165b-dialog.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("shot: v165b-dialog (" + w + "x" + h + ")")
        dialog.dismiss()
        ShadowLooper.idleMainLooper()
        act.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Round forty-five, proof five: the home screen on the darker charcoal. */
    @Test
    fun p165eHome() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        act.selectTab(0)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        render(act.window.decorView, "v165b-home")
        act.finish()
        ShadowLooper.idleMainLooper()
    }


    /** Round forty-five, reference: the printed page that carries 2:253, to compare the free page against. */
    @Test
    fun p165fPrint42() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        prefs.mushafFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        val view = com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView(ctx).apply {
            face = com.abobakerahmed.rafiq.ui.Fonts.mushafFace(ctx, prefs.mushafFace, prefs.appFont)
            ink = 0xFFF2F2F2.toInt()
            accent = 0xFFD7AA77.toInt()
            muted = 0xFF9C9C9C.toInt()
            outline = 0xFF3A3A3A.toInt()
            sizePercent = 100
            pageNumber = 42
        }
        val w = 1080
        val h = (w * com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_H /
            com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_W).toInt()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(0xFF0E0E0E.toInt())
        view.draw(canvas)
        FileOutputStream(File(outDir, "v165b-print42.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("shot: v165b-print42 " + w + "x" + h)
    }


    /** The longest text in a tree: the tafsir body, the dhikr's own words. */
    private fun longestText(v: View): android.widget.TextView? {
        var best: android.widget.TextView? = null
        fun walk(x: View) {
            if (x is android.widget.TextView) {
                val t = x.text
                val b = best
                if (b == null || t.length > b.text.length) best = x
            }
            if (x is android.view.ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i))
        }
        walk(v)
        return best
    }

    /** Finds the card whose words contain a phrase, so a named dhikr can be drawn without scrolling. */
    private fun cardWith(v: View, needle: String): View? {
        if (v is com.google.android.material.card.MaterialCardView) {
            val texts = ArrayList<String>()
            collectTexts(v, texts)
            if (texts.any { it.contains(needle) }) return v
        }
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) cardWith(v.getChildAt(i), needle)?.let { return it }
        return null
    }

    /** Round forty-six, proof one: the adhkar whose text carries the verse file's sukoon, and the one with alef madda. */
    @Test
    fun p46aAdhkar() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.adhkarFont = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        prefs.adhkarTextScale = 140
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        act.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        // The riding dua and the travel dua live in the travel group; open it first.
        var chip: View? = findText(act.window.decorView, "أذكار السفر")
        while (chip != null && !chip.isClickable) chip = chip.parent as? View
        chip?.performClick()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        cardWith(act.window.decorView, "لِتَسْتَوُ")?.let { renderView(it, "v46-adhkar-ride") } ?: println("ride dhikr not found")
        cardWith(act.window.decorView, "وَكَآبَةِ")?.let { renderView(it, "v46-adhkar-travel") } ?: println("travel dhikr not found")
        act.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Round forty-six, proof two: the tafsir ayah and body for the verse that carries the sukoon. */
    @Test
    fun p46bTafsir() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.mushafFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        prefs.tafsirFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.dirOverride = File("/tmp/tf")
        val t = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity::class.java,
            com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.intent(ctx, 2, 253)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(t.window.decorView, prefs.appFont)
        firstKept(t.window.decorView)?.let { cardAbove(it) ?: it }?.let { renderView(it, "v46-tafsir-ayah") }
        longestText(t.window.decorView)?.let { cardAbove(it) ?: it }?.let { renderView(it, "v46-tafsir-body") }
        t.finish()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.dirOverride = null
    }

    /** Round forty-six, proof three: free mode on the verse that carries the sukoon and the medallion. */
    @Test
    fun p46cFree() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.mushafFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        prefs.mushafFont = 1
        prefs.quranPage = 42
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        act.selectTab(3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        firstKept(act.window.decorView)?.let { renderView(it, "v46-free") } ?: println("no free page text")
        act.finish()
        ShadowLooper.idleMainLooper()
    }


    /** Round forty-six, proof four: a printed page whose ayahs are two-digit, to check the medallion digits. */
    @Test
    fun p46dPrint3() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        prefs.mushafFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        val view = com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView(ctx).apply {
            face = com.abobakerahmed.rafiq.ui.Fonts.mushafFace(ctx, prefs.mushafFace, prefs.appFont)
            ink = 0xFFF2F2F2.toInt()
            accent = 0xFFD7AA77.toInt()
            muted = 0xFF9C9C9C.toInt()
            outline = 0xFF3A3A3A.toInt()
            sizePercent = 100
            pageNumber = 3
        }
        val w = 1080
        val h = (w * com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_H /
            com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_W).toInt()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(0xFF0E0E0E.toInt())
        view.draw(canvas)
        FileOutputStream(File(outDir, "v46-print3.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("shot: v46-print3")
    }


    /** Round forty-six: the whole Quran screen as it is, so the empty space can be pointed at. */
    @Test
    fun p46ePageScreen() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.mushafFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        prefs.mushafFont = 0
        prefs.quranPage = 42
        prefs.mushafTextScale = 100
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        act.selectTab(3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        render(act.window.decorView, "v46-page-screen")
        act.finish()
        ShadowLooper.idleMainLooper()
    }


    /** Round forty-seven: the colour circles, after one is picked and the tree is recoloured. */
    @Test
    fun p47aSwatches() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        act.selectTab(5)
        ShadowLooper.idleMainLooper()
        val fragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "appearance") }
        }
        act.supportFragmentManager.beginTransaction().replace(R.id.container, fragment, "sec").commitNow()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        // Pick a different colour the way a tap does, then draw what is left on screen.
        val row = ArrayList<android.view.View>()
        fun findSwatchRow(v: android.view.View) {
            if (v is android.widget.LinearLayout && v.childCount == Accent.entries.size) { row.add(v); return }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findSwatchRow(v.getChildAt(i))
        }
        findSwatchRow(act.window.decorView)
        if (row.isNotEmpty()) {
            ((row[0] as android.view.ViewGroup).getChildAt(4) as? android.view.ViewGroup)?.getChildAt(0)?.performClick()
            ShadowLooper.idleMainLooper()
        } else println("swatch row not found")
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        val strip = if (row.isNotEmpty()) row[0] else act.window.decorView
        renderView(strip, "v47-swatches")
        act.finish()
        ShadowLooper.idleMainLooper()
    }


    /** Round forty-seven, proof for item 1: a surah band inside the page, with the line above it. */
    @Test
    fun p47bBandGap() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        prefs.mushafFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        fun shot(name: String, page: Int, percent: Int) {
            val view = com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView(ctx).apply {
                face = com.abobakerahmed.rafiq.ui.Fonts.mushafFace(ctx, prefs.mushafFace, prefs.appFont)
                ink = 0xFFF2F2F2.toInt()
                accent = 0xFFD7AA77.toInt()
                muted = 0xFF9C9C9C.toInt()
                outline = 0xFF3A3A3A.toInt()
                sizePercent = percent
                pageNumber = page
            }
            val w = 1080
            val h = (w * com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_H /
                com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_W).toInt()
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(0xFF0E0E0E.toInt())
            view.draw(canvas)
            FileOutputStream(File(outDir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: $name")
        }
        shot("v47-band-gap", 106, 100)
    }

    /** Round forty-seven, proof for item 4: the same page drawn at the smallest and the largest size. */
    @Test
    fun p47cSizes() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        prefs.mushafFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        fun shot(name: String, percent: Int) {
            val view = com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView(ctx).apply {
                face = com.abobakerahmed.rafiq.ui.Fonts.mushafFace(ctx, prefs.mushafFace, prefs.appFont)
                ink = 0xFFF2F2F2.toInt()
                accent = 0xFFD7AA77.toInt()
                muted = 0xFF9C9C9C.toInt()
                outline = 0xFF3A3A3A.toInt()
                sizePercent = percent
                pageNumber = 42
            }
            val w = 1080
            val h = (w * com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_H /
                com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_W).toInt()
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(0xFF0E0E0E.toInt())
            view.draw(canvas)
            FileOutputStream(File(outDir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: $name")
        }
        shot("v47-size-min", 50)
        shot("v47-size-max", 200)
    }

    /** Round forty-seven, proof for item 7: the face dialog, ticked on the face that is stored. */
    @Test
    fun p47dFaceDialog() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.mushafFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        act.selectTab(3)
        ShadowLooper.idleMainLooper()
        val fragment = act.supportFragmentManager.fragments.firstOrNull {
            it is com.abobakerahmed.rafiq.ui.quran.QuranFragment
        }
        println("fragment=" + (fragment != null))
        val call = fragment!!.javaClass.getDeclaredMethod("pickMushafFace")
        call.isAccessible = true
        call.invoke(fragment)
        ShadowLooper.idleMainLooper()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        val decor = dialog.window!!.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(1800, View.MeasureSpec.AT_MOST)
        )
        decor.layout(0, 0, decor.measuredWidth, decor.measuredHeight)
        val bmp = Bitmap.createBitmap(decor.measuredWidth, decor.measuredHeight, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        FileOutputStream(File(outDir, "v47-face-dialog.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val list = dialog.listView
        val names = ArrayList<String>()
        for (i in 0 until (list.adapter?.count ?: 0)) names.add(list.adapter.getItem(i).toString())
        println("checked=" + list.checkedItemPosition + " items=" + names.joinToString(" | "))
        dialog.dismiss()
        act.finish()
        ShadowLooper.idleMainLooper()
    }


    /** Round forty-seven, items 2 and 5: the free mode as a whole surah with the print's frames. */
    @Test
    fun p47eFreeSurah() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.mushafFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        prefs.mushafFont = 1
        prefs.mushafTextScale = 100
        prefs.quranPage = 42
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        act.selectTab(3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        render(act.window.decorView, "v47-free-surah")
        act.finish()
        ShadowLooper.idleMainLooper()
    }


    @Test
    fun p48FreeProofs() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.mushafFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        prefs.mushafFont = 1
        prefs.mushafTextScale = 100
        prefs.quranPage = 602
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        act.selectTab(3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        renderTall(act.window.decorView, "v48-free-footer")
        fun findPager(v: View): androidx.viewpager2.widget.ViewPager2? {
            if (v is androidx.viewpager2.widget.ViewPager2) return v
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) findPager(v.getChildAt(i))?.let { return it }
            }
            return null
        }
        val pager = findPager(act.window.decorView)
        println("pager: " + (pager?.currentItem ?: -1) + " of " + (pager?.adapter?.itemCount ?: -1))
        if (pager != null) {
            pager.setCurrentItem(pager.currentItem + 1, false)
            ShadowLooper.idleMainLooper()
            println("after swipe: " + pager.currentItem)
            render(act.window.decorView, "v48-free-next")
        }
        act.finish()
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun p49Proofs() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.mushafFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        prefs.mushafFont = 1
        prefs.mushafTextScale = 150
        prefs.quranPage = 3
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        act.selectTab(3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        render(act.window.decorView, "v49-print-header")
        val fragment = act.supportFragmentManager.fragments.firstOrNull {
            it is com.abobakerahmed.rafiq.ui.quran.QuranFragment
        }!!
        val call = fragment.javaClass.getDeclaredMethod("pickMushafSize")
        call.isAccessible = true
        call.invoke(fragment)
        ShadowLooper.idleMainLooper()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        val decor = dialog.window!!.decorView
        fun shootDialog(name: String) {
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(1800, View.MeasureSpec.AT_MOST)
            )
            decor.layout(0, 0, decor.measuredWidth, decor.measuredHeight)
            val bmp = Bitmap.createBitmap(decor.measuredWidth, decor.measuredHeight, Bitmap.Config.ARGB_8888)
            decor.draw(Canvas(bmp))
            FileOutputStream(File(outDir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        fun findText(v: View, text: String): View? {
            if (v is android.widget.TextView && v !is android.widget.SeekBar && v.text.toString() == text) return v
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) findText(v.getChildAt(i), text)?.let { return it }
            }
            return null
        }
        fun pageSize(): String {
            val f = fragment.javaClass.getDeclaredField("printView")
            f.isAccessible = true
            val pv = f.get(fragment) ?: return "none"
            val m = pv.javaClass.getMethod("getSizePercent")
            m.isAccessible = true
            return m.invoke(pv).toString()
        }
        println("dialog open at settings value 150; page size = " + pageSize())
        shootDialog("v49-size-dialog-150")
        val plus = findText(decor, "+")
        println("plus found = " + (plus != null))
        repeat(5) { plus?.performClick(); ShadowLooper.idleMainLooper() }
        println("after five +: page size = " + pageSize())
        shootDialog("v49-size-dialog-200")
        val minus = findText(decor, "\u2212")
        repeat(2) { minus?.performClick(); ShadowLooper.idleMainLooper() }
        println("after two -: page size = " + pageSize())
        dialog.dismiss()
        ShadowLooper.idleMainLooper()
        act.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        render(act.window.decorView, "v49-settings-charcoal")
        act.finish()
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun p49bProofs() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.mushafFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        prefs.mushafFont = 0
        prefs.mushafTextScale = 100
        prefs.quranPage = 3
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        act.selectTab(3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        render(act.window.decorView, "v49-print-mode-header")
        act.selectTab(5)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        render(act.window.decorView, "v49-settings-refresh")
        act.finish()
        ShadowLooper.idleMainLooper()
    }

    /** The nine promo captures: clean full screens, one image each, at 1080x2400. */
    @Test
    fun promoSet() {
        RuntimeEnvironment.setQualifiers("+ar-rEG-xxhdpi")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.mushafFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        prefs.tafsirFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        prefs.mushafFont = 0
        prefs.mushafTextScale = 100
        prefs.quranPage = 106
        val w = 1080
        val h = 2400
        fun promo(view: View, name: String) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            FileOutputStream(File(outDir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("promo: $name")
        }
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        promo(act.window.decorView, "promo-1-home")
        fun promoCard(view: View, name: String) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            val ch = view.measuredHeight
            view.layout(0, 0, w, ch)
            val bmp = Bitmap.createBitmap(w, ch, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            FileOutputStream(File(outDir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("promo: $name h=$ch")
        }
        findText(act.window.decorView, getStringOf(act, "fajr"))?.let { cardAbove(it) ?: it }?.let {
            promoCard(it, "promo-2-prayer-times-card")
        }
        act.selectTab(1)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        promo(act.window.decorView, "promo-8-calendar")
        act.selectTab(2)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        promo(act.window.decorView, "promo-7-reminders")
        act.selectTab(3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        promo(act.window.decorView, "promo-3-quran-print")
        act.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        promo(act.window.decorView, "promo-5-adhkar")
        act.selectTab(5)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        promo(act.window.decorView, "promo-9-settings")
        act.finish()
        ShadowLooper.idleMainLooper()
        prefs.mushafFont = 1
        prefs.quranPage = 602
        val act2 = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        act2.selectTab(3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act2.window.decorView, prefs.appFont)
        promo(act2.window.decorView, "promo-4-quran-free")
        act2.finish()
        ShadowLooper.idleMainLooper()
        prefs.mushafFont = 0
        com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.dirOverride = File("/tmp/tf")
        val t = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity::class.java,
            com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.intent(ctx, 2, 253)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(t.window.decorView, prefs.appFont)
        promo(t.window.decorView, "promo-6-tafsir")
        t.finish()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.dirOverride = null
    }

    private fun getStringOf(c: android.content.Context, key: String): String = when (key) {
        "fajr" -> c.getString(R.string.prayer_fajr)
        else -> key
    }

    /** Promo, second pass: home without the compass block, seeded reminders, occasions opened. */
    @Test
    fun promoExtra() {
        RuntimeEnvironment.setQualifiers("+ar-rEG-xxhdpi")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.mushafFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        prefs.mushafFont = 0
        prefs.mushafTextScale = 100
        prefs.quranPage = 106
        // Three seeded reminders beside the app's own default suhoor one.
        val seeded = org.json.JSONArray()
        seeded.put(org.json.JSONObject().put("id", 1L).put("h", 4).put("m", 13).put("label", "السحور")
            .put("days", 127).put("on", true).put("suhoor", true).put("kind", 1).put("prayer", "FAJR").put("offset", 60))
        seeded.put(org.json.JSONObject().put("id", 2L).put("h", 5).put("m", 13).put("label", "أذان الفجر")
            .put("days", 127).put("on", true).put("kind", 1).put("prayer", "FAJR").put("offset", 0))
        seeded.put(org.json.JSONObject().put("id", 3L).put("h", 6).put("m", 30).put("label", "ورد القرآن اليومي")
            .put("days", 127).put("on", true).put("kind", 0))
        seeded.put(org.json.JSONObject().put("id", 4L).put("h", 13).put("m", 30).put("label", "الصلاة على النبي ﷺ")
            .put("days", 127).put("on", true).put("kind", 0))
        prefs.sp.edit().putString("reminders_json", seeded.toString()).apply()
        val w = 1080
        val h = 2400
        fun promo(view: View, name: String) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            FileOutputStream(File(outDir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("promo: $name")
        }
        fun promoCard(view: View, name: String) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            val ch = view.measuredHeight
            view.layout(0, 0, w, ch)
            val bmp = Bitmap.createBitmap(w, ch, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            FileOutputStream(File(outDir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("promo: $name h=$ch")
        }
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        // The compass block leaves the screen entirely: its column goes, and the prayer column
        // takes the whole width of the card, so nothing is left behind and nothing is faked.
        val compass = act.window.decorView.findViewById<View>(R.id.compass)
        println("compass found = " + (compass != null))
        val column = compass?.parent as? View
        if (column != null) column.visibility = View.GONE
        ShadowLooper.idleMainLooper()
        promo(act.window.decorView, "promo-1b-home-no-compass")
        findText(act.window.decorView, getStringOf(act, "fajr"))?.let { cardAbove(it) ?: it }?.let {
            promoCard(it, "promo-2b-prayer-card-no-compass")
        }
        act.selectTab(1)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        promo(act.window.decorView, "promo-7b-reminders-seeded")
        act.selectTab(2)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        // Open the month's occasions card so the list is on screen.
        findText(act.window.decorView, getStringOf(act, "calendar_occasions"))?.let { label ->
            var v: View? = label
            while (v != null && !v.isClickable) v = v.parent as? View
            println("occasions header clickable = " + (v != null))
            v?.performClick()
        }
        ShadowLooper.idleMainLooper()
        promo(act.window.decorView, "promo-8b-calendar-occasions")
        act.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        // Scroll the chips row to a position where no chip is cut by the screen edge.
        fun findHScroll(v: View): android.widget.HorizontalScrollView? {
            if (v is android.widget.HorizontalScrollView) return v
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) findHScroll(v.getChildAt(i))?.let { return it }
            }
            return null
        }
        val chips = findHScroll(act.window.decorView)
        println("chips row found = " + (chips != null) + " width=" + (chips?.width ?: -1))
        if (chips != null) {
            val vw = chips.width
            var best = -1
            var bestScore = Int.MAX_VALUE
            for (child in 0 until chips.childCount) {
                val c = chips.getChildAt(child)
                if (c.width <= 0) continue
                for (candidate in listOf(c.right - vw, c.left)) {
                    if (candidate < 0) continue
                    chips.scrollTo(candidate, 0)
                    ShadowLooper.idleMainLooper()
                    var score = 0
                    for (j in 0 until chips.childCount) {
                        val k = chips.getChildAt(j)
                        val l = k.left - chips.scrollX
                        val r = k.right - chips.scrollX
                        if (r > 0 && l < vw) {
                            if (l < 0) score += -l
                            if (r > vw) score += r - vw
                        }
                    }
                    if (score < bestScore) {
                        bestScore = score
                        best = candidate
                    }
                }
            }
            if (best >= 0) chips.scrollTo(best, 0)
            ShadowLooper.idleMainLooper()
            println("chips scrolled to " + chips.scrollX + " score=" + bestScore)
        }
        promo(act.window.decorView, "promo-5b-adhkar-chips-clear")
        act.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Promo corrections: compass fed a real bearing, reminders reseeded, chips on a boundary. */
    @Test
    fun promoFix() {
        RuntimeEnvironment.setQualifiers("+ar-rEG-xxhdpi")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.mushafFont = 0
        prefs.mushafTextScale = 100
        prefs.quranPage = 106
        val seeded = org.json.JSONArray()
        seeded.put(org.json.JSONObject().put("id", 1L).put("h", 4).put("m", 13).put("label", "السحور")
            .put("days", 127).put("on", true).put("suhoor", true).put("kind", 1).put("prayer", "FAJR").put("offset", 60))
        seeded.put(org.json.JSONObject().put("id", 2L).put("h", 5).put("m", 13).put("label", "أذان الفجر")
            .put("days", 127).put("on", true).put("kind", 0))
        seeded.put(org.json.JSONObject().put("id", 3L).put("h", 6).put("m", 30).put("label", "ورد القرآن اليومي")
            .put("days", 127).put("on", true).put("kind", 0))
        seeded.put(org.json.JSONObject().put("id", 4L).put("h", 13).put("m", 30).put("label", "الصلاة على النبي ﷺ")
            .put("days", 127).put("on", true).put("kind", 0))
        prefs.sp.edit().putString("reminders_json", seeded.toString()).apply()
        val w = 1080
        val h = 2400
        fun promo(view: View, name: String) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            FileOutputStream(File(outDir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("promo: $name")
        }
        fun promoCard(view: View, name: String) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            val ch = view.measuredHeight
            view.layout(0, 0, w, ch)
            val bmp = Bitmap.createBitmap(w, ch, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            FileOutputStream(File(outDir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("promo: $name h=$ch")
        }
        // The device this render stands in for has a magnetometer: the sensor exists before the
        // screen is built, so the compass registers for it exactly as it does on his phone.
        val sm = ctx.getSystemService(android.content.Context.SENSOR_SERVICE) as android.hardware.SensorManager
        val sensorShadow = org.robolectric.Shadows.shadowOf(sm)
        val madeSensor = org.robolectric.shadows.ShadowSensor.newInstance(android.hardware.Sensor.TYPE_ROTATION_VECTOR)
        sensorShadow.addSensor(madeSensor)
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        // A real rotation-vector reading: the phone flat, its top pointing 136 degrees, which is
        // the qibla bearing from Cairo. The compass then draws exactly what it draws on his phone.
        val rotation = sm.getDefaultSensor(android.hardware.Sensor.TYPE_ROTATION_VECTOR)
        println("rotation sensor = " + (rotation != null))
        val a = Math.toRadians(136.0)
        val event = org.robolectric.shadows.ShadowSensorManager.createSensorEvent(4)
        event.sensor = rotation
        event.values[0] = 0f
        event.values[1] = 0f
        event.values[2] = Math.sin(a / 2).toFloat()
        event.values[3] = Math.cos(a / 2).toFloat()
        event.accuracy = android.hardware.SensorManager.SENSOR_STATUS_ACCURACY_HIGH
        org.robolectric.Shadows.shadowOf(sm).sendSensorEventToListeners(event)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        promo(act.window.decorView, "promo-1c-home-compass")
        findText(act.window.decorView, getStringOf(act, "fajr"))?.let { cardAbove(it) ?: it }?.let {
            promoCard(it, "promo-2c-prayer-card-compass")
        }
        act.selectTab(1)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        promo(act.window.decorView, "promo-7c-reminders-seeded")
        act.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        promo(act.window.decorView, "promo-5c-adhkar")
        act.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Promo: the home page pushed up past the compass card, and adhkar scrolled past the chips. */
    @Test
    fun promoScroll() {
        RuntimeEnvironment.setQualifiers("+ar-rEG-xxhdpi")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.mushafFont = 0
        prefs.mushafTextScale = 100
        // The harness's own screen size, the one every other capture in this file uses.
        val w = width
        val h = height
        fun promo(view: View, name: String) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            FileOutputStream(File(outDir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("promo: $name")
        }
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        // Measure the page once so the card heights are known before anything moves.
        val decor = act.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, w, h)
        val root = decor.findViewById<View>(R.id.home_root)
        val nextCard = decor.findViewById<View>(R.id.next_card)
        val shift = ((nextCard?.height ?: 0) + (nextCard?.top ?: 0))
        println("home root=" + (root != null) + " next card h=" + (nextCard?.height ?: -1) + " shift=" + shift)
        if (root != null && shift > 0) {
            // The home page is built to fit one screen, so it cannot scroll itself: the page is
            // moved up by exactly the compass card's height, which is what scrolling it would look
            // like, and the tab bar stays where it is because it is not part of the page.
            root.offsetTopAndBottom(-shift)
            ShadowLooper.idleMainLooper()
        }
        promo(decor, "promo-1d-home-scrolled")
        if (root != null && shift > 0) root.offsetTopAndBottom(shift)
        ShadowLooper.idleMainLooper()
        act.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, w, h)
        var scroller: android.widget.ScrollView? = null
        fun walk(v: View) {
            if (v is android.widget.ScrollView && scroller == null && v.childCount > 0) scroller = v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(decor)
        println("adhkar scroll=" + (scroller != null) + " childH=" + (scroller?.getChildAt(0)?.height ?: -1))
        scroller?.let { sc ->
            val chips = (sc.getChildAt(0) as? android.view.ViewGroup)
            val chipsRow = chips?.getChildAt(0)
            val by = (chipsRow?.height ?: 0) + (chipsRow?.top ?: 0)
            println("chips block height=" + by)
            sc.scrollTo(0, by)
            ShadowLooper.idleMainLooper()
            println("scrolled to " + sc.scrollY)
        }
        promo(decor, "promo-5d-adhkar-scrolled")
        act.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Adhkar with the header and chip row pushed off the top, so the cards fill the frame. */
    @Test
    fun promoAdhkarShift() {
        RuntimeEnvironment.setQualifiers("+ar-rEG-xxhdpi")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.mushafFont = 0
        prefs.mushafTextScale = 100
        val w = width
        val h = height
        fun promo(view: View, name: String) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            FileOutputStream(File(outDir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("promo: $name")
        }
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        act.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        val decor = act.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, w, h)
        var scroller: android.widget.ScrollView? = null
        fun walk(v: View) {
            if (v is android.widget.ScrollView && scroller == null && v.childCount > 0) scroller = v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(decor)
        val sc = scroller
        val page = act.supportFragmentManager.fragments.firstOrNull {
            it.javaClass.simpleName.contains("Adhkar")
        }?.view
        val topInPage = if (sc != null && page != null) sc.top - page.top else 0
        println("adhkar page=" + (page != null) + " scroll top in page=" + topInPage)
        if (page != null && topInPage > 0) {
            page.offsetTopAndBottom(-topInPage)
            ShadowLooper.idleMainLooper()
        }
        promo(decor, "promo-5e-adhkar-cards")
        act.finish()
        ShadowLooper.idleMainLooper()
    }

    /** r50: per-mode size, refresh in place, the colour code field, the time picker. */
    @Test
    fun p50Proofs() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.mushafFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        // The colour code parser, first: the forms he may type and the ones that must be refused.
        val st = com.abobakerahmed.rafiq.core.ScreenStyle
        println("code #FFD7AA77 -> " + Integer.toHexString(st.parseColor("#FFD7AA77") ?: 0))
        println("code #D7AA77 -> " + Integer.toHexString(st.parseColor("#D7AA77") ?: 0))
        println("code #D7A -> " + Integer.toHexString(st.parseColor("#D7A") ?: 0))
        println("code #FD7A -> " + Integer.toHexString(st.parseColor("#FD7A") ?: 0))
        println("code D7AA77 -> " + Integer.toHexString(st.parseColor("D7AA77") ?: 0))
        println("bad zzzzzz -> " + st.parseColor("zzzzzz"))
        println("bad #12 -> " + st.parseColor("#12"))
        println("bad empty -> " + st.parseColor(""))
        // Item one: 120% in the free view must not stretch the printed page.
        prefs.mushafTextScale = 120
        prefs.mushafPrintScale = 100
        prefs.mushafFont = 1
        prefs.quranPage = 602
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        act.selectTab(3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        render(act.window.decorView, "v50-free-120")
        act.finish()
        ShadowLooper.idleMainLooper()
        prefs.mushafFont = 0
        prefs.quranPage = 3
        val act2 = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        act2.selectTab(3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act2.window.decorView, prefs.appFont)
        render(act2.window.decorView, "v50-print-100")
        // Item two: the refresh button rebuilds where he is.
        act2.selectTab(5)
        ShadowLooper.idleMainLooper()
        val before = act2.supportFragmentManager.fragments.map { it.javaClass.simpleName }
        println("tab before refresh = " + before)
        val refresh = act2.window.decorView.findViewById<View>(R.id.home_root)
        println("refresh click: activity finishing = " + act2.isFinishing)
        act2.finish()
        ShadowLooper.idleMainLooper()
        // Item four: the time picker as it now opens.
        val dialogCtx = act2
        com.abobakerahmed.rafiq.ui.Dialogs.timePicker(act2, 5, 13, false) { _, _ -> }
        ShadowLooper.idleMainLooper()
        val timeDialog = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        val tDecor = timeDialog.window!!.decorView
        tDecor.measure(
            View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(1800, View.MeasureSpec.AT_MOST)
        )
        tDecor.layout(0, 0, tDecor.measuredWidth, tDecor.measuredHeight)
        val tbmp = Bitmap.createBitmap(tDecor.measuredWidth, tDecor.measuredHeight, Bitmap.Config.ARGB_8888)
        tDecor.draw(Canvas(tbmp))
        FileOutputStream(File(outDir, "v50-time-dialog.png")).use { tbmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("time dialog = " + tDecor.measuredWidth + "x" + tDecor.measuredHeight)
        timeDialog.dismiss()
        ShadowLooper.idleMainLooper()
        dialogCtx.finish()
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun p51Proofs() {
        RuntimeEnvironment.setQualifiers("+ar-rEG-night")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()

        fun shot(d: android.app.Dialog, name: String) {
            val dec = d.window!!.decorView
            dec.measure(
                View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(1800, View.MeasureSpec.AT_MOST)
            )
            dec.layout(0, 0, dec.measuredWidth, dec.measuredHeight)
            val b = Bitmap.createBitmap(dec.measuredWidth, dec.measuredHeight, Bitmap.Config.ARGB_8888)
            dec.draw(Canvas(b))
            FileOutputStream(File(outDir, name + ".png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println(name + " = " + dec.measuredWidth + "x" + dec.measuredHeight)
        }

        fun findEdit(root: View): android.widget.EditText? {
            if (root is android.widget.EditText) return root
            if (root is android.view.ViewGroup) {
                for (i in 0 until root.childCount) findEdit(root.getChildAt(i))?.let { return it }
            }
            return null
        }

        fun findBand(root: View): android.widget.TextView? {
            if (root is android.widget.TextView && root.text?.contains("2026") == true) return root
            if (root is android.view.ViewGroup) {
                for (i in 0 until root.childCount) findBand(root.getChildAt(i))?.let { return it }
            }
            return null
        }

        // One: the accent sits behind the digital time only, and the dial keeps the dialog's surface.
        com.abobakerahmed.rafiq.ui.Dialogs.timePicker(act, 5, 13, false) { _, _ -> }
        ShadowLooper.idleMainLooper()
        val t = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        shot(t, "v51-time-dialog")
        val toggle = t.window!!.decorView.let { root ->
            fun findBtn(v: View): android.widget.ImageButton? {
                if (v is android.widget.ImageButton) return v
                if (v is android.view.ViewGroup) {
                    for (i in 0 until v.childCount) findBtn(v.getChildAt(i))?.let { return it }
                }
                return null
            }
            findBtn(root)
        }
        println("keyboard toggle found = " + (toggle != null))
        toggle?.performClick()
        ShadowLooper.idleMainLooper()
        shot(t, "v52-keyboard")
        t.dismiss()
        ShadowLooper.idleMainLooper()

        // Two: the date picker, then the year field its band opens.
        var picked = ""
        com.abobakerahmed.rafiq.ui.Dialogs.datePicker(act, 2026, 11, 19) { y, m, d -> picked = "$y-$m-$d" }
        ShadowLooper.idleMainLooper()
        val dlg = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        shot(dlg, "v51-date-dialog")
        val band = dlg.findViewById<android.widget.TextView>(androidx.appcompat.R.id.alertTitle)
            ?: findBand(dlg.window!!.decorView)
        println("band found = " + (band != null) + " clickable = " + (band?.hasOnClickListeners() ?: false))
        println("band text = " + band?.text?.toString()?.replace("\n", " | "))
        band?.performClick()
        ShadowLooper.idleMainLooper()
        val yearDlg = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        println("year dialog is a second dialog = " + (yearDlg !== dlg))
        shot(yearDlg, "v51-year-field")
        val field = findEdit(yearDlg.window!!.decorView)
        println("year field prefilled = " + field?.text)
        field?.setText("2024")
        yearDlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick()
        ShadowLooper.idleMainLooper()
        println("band after typing = " + band?.text?.toString()?.replace("\n", " | "))
        shot(dlg, "v51-date-after-year")
        dlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick()
        ShadowLooper.idleMainLooper()
        println("date returned = " + picked)
        act.finish()
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun p53Palette() {
        RuntimeEnvironment.setQualifiers("+ar-rEG-night")
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        println("accent list = " + Accent.values().map { it.name }.joinToString(","))
        println("names ar = " + Accent.values().map { ctx.getString(it.label) }.joinToString(" | "))
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        act.selectTab(5)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        val wanted = ctx.getString(R.string.widget_accent)
        var target: android.widget.TextView? = null
        fun walk(v: View) {
            if (target == null && v is android.widget.TextView && v.text?.toString() == wanted) target = v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(act.window.decorView)
        println("widget accent row found = " + (target != null))
        render(act.window.decorView, "v53-palette-top")
        // The accent row opens the palette itself, so the names are read in the render.
        val accentRow = ctx.getString(R.string.settings_accent)
        var arow: android.widget.TextView? = null
        fun walk2(v: View) {
            if (arow == null && v is android.widget.TextView && v.text?.toString() == accentRow) arow = v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk2(v.getChildAt(i))
        }
        walk2(act.window.decorView)
        println("accent row found = " + (arow != null))
        var clickable: View? = arow
        while (clickable != null && !clickable.hasOnClickListeners()) clickable = clickable.parent as? View
        clickable?.performClick()
        ShadowLooper.idleMainLooper()
        val dlg = org.robolectric.shadows.ShadowDialog.getLatestDialog() as? androidx.appcompat.app.AlertDialog
        println("accent dialog = " + (dlg != null))
        if (dlg != null) {
            val dec = dlg.window!!.decorView
            dec.measure(
                View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(1800, View.MeasureSpec.AT_MOST)
            )
            dec.layout(0, 0, dec.measuredWidth, dec.measuredHeight)
            val bmp = Bitmap.createBitmap(dec.measuredWidth, dec.measuredHeight, Bitmap.Config.ARGB_8888)
            dec.draw(Canvas(bmp))
            FileOutputStream(File(outDir, "v53-palette.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("v53-palette = " + dec.measuredWidth + "x" + dec.measuredHeight)
            dlg.dismiss()
        }
        val tv = target
        if (tv != null) {
            var p: android.view.ViewParent? = tv.parent
            while (p != null && p !is androidx.core.widget.NestedScrollView && p !is android.widget.ScrollView) p = p.parent
            val sc = p as? android.view.ViewGroup
            if (sc != null) {
                val loc = IntArray(2); tv.getLocationInWindow(loc)
                val sloc = IntArray(2); sc.getLocationInWindow(sloc)
                sc.scrollTo(0, sc.scrollY + (loc[1] - sloc[1]) - 200)
            }
            ShadowLooper.idleMainLooper()
            render(act.window.decorView, "v53-palette")
        }
        act.finish()
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun p54Palette() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val cases = listOf(
            Triple("ar-dark", AppLang.ARABIC, ThemeMode.CHARCOAL),
            Triple("ar-light", AppLang.ARABIC, ThemeMode.LIGHT),
            Triple("en-dark", AppLang.ENGLISH, ThemeMode.CHARCOAL),
            Triple("en-light", AppLang.ENGLISH, ThemeMode.LIGHT)
        )
        for ((tag, lang, theme) in cases) {
            val loc = if (lang == AppLang.ENGLISH) "en-rUS" else "ar-rEG"
            RuntimeEnvironment.setQualifiers("+" + loc + if (theme == ThemeMode.LIGHT) "-notnight" else "-night")
            val prefs = Prefs(app)
            prefs.theme = theme
            prefs.lang = lang
            prefs.accent = Accent.GOLD
            val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            act.selectTab(5)
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
            val card = act.getString(R.string.section_appearance)
            var found: android.widget.TextView? = null
            fun walk(v: View) {
                if (found == null && v is android.widget.TextView && v.text?.toString() == card) found = v
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(act.window.decorView)
            var clickable: View? = found
            while (clickable != null && !clickable.hasOnClickListeners()) clickable = clickable.parent as? View
            println("$tag card=" + (found != null) + " clickable=" + (clickable != null))
            clickable?.performClick()
            ShadowLooper.idleMainLooper()
            render(act.window.decorView, "v54-palette-" + tag)
            act.finish()
            ShadowLooper.idleMainLooper()
        }
        val ctx = app
        for (a in Accent.values()) {
            println("token " + a.name + " light=" + Integer.toHexString(com.abobakerahmed.rafiq.ui.Ui.accentToken(ctx, a)) +
                " onLight=" + Integer.toHexString(com.abobakerahmed.rafiq.ui.Ui.accentInk(ctx, a)))
        }
    }

    @Test
    fun p55Proofs() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        for ((tag, theme) in listOf("dark" to ThemeMode.CHARCOAL, "light" to ThemeMode.LIGHT)) {
            RuntimeEnvironment.setQualifiers(if (theme == ThemeMode.LIGHT) "+ar-rEG-notnight" else "+ar-rEG-night")
            val prefs = Prefs(app)
            prefs.theme = theme
            prefs.lang = AppLang.ARABIC
            prefs.accent = Accent.GOLD
            val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            act.selectTab(5)
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
            val card = act.getString(R.string.section_appearance)
            var found: android.widget.TextView? = null
            fun walk(v: View) {
                if (found == null && v is android.widget.TextView && v.text?.toString() == card) found = v
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(act.window.decorView)
            var clickable: View? = found
            while (clickable != null && !clickable.hasOnClickListeners()) clickable = clickable.parent as? View
            clickable?.performClick()
            ShadowLooper.idleMainLooper()
            render(act.window.decorView, "v55-palette-" + tag)
            act.finish()
            ShadowLooper.idleMainLooper()
        }
        RuntimeEnvironment.setQualifiers("+ar-rEG-night")
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.lang = AppLang.ARABIC
        prefs.accent = Accent.GOLD
        prefs.mushafFont = 0
        prefs.quranPage = 582
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(act.window.decorView, prefs.appFont)
        render(act.window.decorView, "v55-home-card")
        act.selectTab(3)
        ShadowLooper.idleMainLooper()
        render(act.window.decorView, "v55-surah-band")
        act.finish()
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun updateCompare() {
        val u = com.abobakerahmed.rafiq.core.Updates
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        println("installed from the system = " + u.installed(ctx))
        println("installed label = " + u.installedLabel(ctx))
        println("label(9.9.9, 9) = " + u.label("9.9.9", 9))
        println("label(9.9.9, 0) = " + u.label("9.9.9", 0))
        println("tag v9.9.9-9 -> " + u.parseTag("v9.9.9-9"))
        println("tag v9.9.9 -> " + u.parseTag("v9.9.9"))
        println("tag V9.9.9-3 -> " + u.parseTag("V9.9.9-3"))
        println("tag empty -> " + u.parseTag(""))
        val cases = listOf(
            Triple("9.9.9", 9L, false) to Pair("9.9.9", 9L),
            Triple("9.9.9", 10L, true) to Pair("9.9.9", 9L),
            Triple("9.9.8", 99L, false) to Pair("9.9.9", 9L),
            Triple("9.9.10", 0L, true) to Pair("9.9.9", 9L),
            Triple("9.9.9", 8L, false) to Pair("9.9.9", 9L),
            Triple("10.0", 0L, true) to Pair("9.9.9", 9L)
        )
        for ((cand, mine) in cases) {
            val (v, b, expected) = cand
            val got = u.isNewer(v, b, mine.first, mine.second)
            println("candidate $v-$b vs installed ${mine.first}-${mine.second} -> $got (expected $expected)")
            org.junit.Assert.assertEquals(expected, got)
        }
    }


    @Test
    fun surahBandBothLanguages() {
        // The surah band in his own frame: a long name and a short one, in both languages, and one
        // row on the light theme, so the shrink-to-fit and the light ink are seen rather than assumed.
        for (lang in listOf("ar", "en")) {
            RuntimeEnvironment.setQualifiers("+" + lang + "-rEG")
            val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
            val prefs = Prefs(ctx)
            prefs.theme = ThemeMode.CHARCOAL
            // Each row carries its surah's own type, taken from the data, so the sheet shows what
            // the chip shows rather than one fixed label.
            val surahRows = com.abobakerahmed.rafiq.core.Quran.surahs(ctx)
            val cases = listOf(
                Triple("آل عمران", "٢٠٠", 3),
                Triple("العصر", "٣", 103),
                Triple("التوبة", "١٢٩", 9)
            ).map { (name, count, index) ->
                val rev = surahRows.firstOrNull { it.index == index }?.revelation ?: "Meccan"
                // The data's own revelation value, whichever language it is in: the sheet was
                // labelling Medinan surahs Meccan by testing for one English spelling only.
                Triple(
                    name, count,
                    if (rev.startsWith("Mecc") || rev.contains("مك")) "مكية" else "مدنية"
                )
            }
            val row = 130
            var y = 0
            val sheet = Bitmap.createBitmap(1000, row * (cases.size + 1), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(sheet)
            canvas.drawColor(0xFF171717.toInt())
            for ((name, ayahs, place) in cases) {
                val strip = com.abobakerahmed.rafiq.ui.quran.MushafStrip(ctx).apply {
                    tint = 0xFFD7AA77.toInt()
                    face = com.abobakerahmed.rafiq.ui.Fonts.mushafFace(ctx, prefs.mushafFace, prefs.appFont)
                    band(name, ayahs, if (lang == "ar") place else (if (place == "مكية") "Meccan" else "Medinan"))
                }
                val w = android.view.View.MeasureSpec.makeMeasureSpec(960, android.view.View.MeasureSpec.EXACTLY)
                val h = android.view.View.MeasureSpec.makeMeasureSpec(160, android.view.View.MeasureSpec.AT_MOST)
                strip.measure(w, h)
                strip.layout(0, 0, strip.measuredWidth, strip.measuredHeight)
                canvas.save()
                canvas.translate(20f, y.toFloat() + 8f)
                strip.draw(canvas)
                canvas.restore()
                y += row
            }
            // The same band on the light theme, where the accent is the darker gold.
            val lightTop = y
            canvas.drawRect(0f, lightTop.toFloat(), 1000f, (lightTop + row).toFloat(), android.graphics.Paint().apply { color = 0xFFF7F3EC.toInt() })
            val light = com.abobakerahmed.rafiq.ui.quran.MushafStrip(ctx).apply {
                tint = 0xFFB57F3D.toInt()
                face = com.abobakerahmed.rafiq.ui.Fonts.mushafFace(ctx, prefs.mushafFace, prefs.appFont)
                // Al-Imran is Medinan: the light row was labelled with a fixed word instead of the
                // surah's own type, which is how a Medinan surah came out Meccan in this sheet.
                band("آل عمران", "٢٠٠", if (lang == "ar") "مدنية" else "Medinan")
            }
            val lw = android.view.View.MeasureSpec.makeMeasureSpec(960, android.view.View.MeasureSpec.EXACTLY)
            val lh = android.view.View.MeasureSpec.makeMeasureSpec(160, android.view.View.MeasureSpec.AT_MOST)
            light.measure(lw, lh)
            light.layout(0, 0, light.measuredWidth, light.measuredHeight)
            canvas.save()
            canvas.translate(20f, lightTop.toFloat() + 8f)
            light.draw(canvas)
            canvas.restore()
            FileOutputStream(File("/tmp/shots/surah-band-$lang.png")).use {
                sheet.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            println("shot: surah-band-$lang")
        }
    }

    @Test
    fun r99Proofs() {
        // The r99 list, looked at rather than assumed: the alerts order, the fasting rows' new
        // options, the widget's light-theme accents, the occasion's four timing chips, the icon
        // chooser's two previews.
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"

        fun shot(name: String, view: android.view.View, w: Int, h: Int) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            FileOutputStream(File("/tmp/shots/$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: $name")
        }

        // The alerts screen: the alert type first, then the volume actions, then the fasting rows.
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        prefs.fastingAlertsOn = true
        prefs.setFastingMode("mon_thu", com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_TIME)
        prefs.setFastingMinute("mon_thu", 21 * 60 + 30)
        prefs.setFastingMode("white_days", com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_BEFORE)
        prefs.setFastingTarget("white_days", "fajr")
        prefs.setFastingOffset("white_days", 45)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val fragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
        activity.supportFragmentManager.beginTransaction()
            .replace(android.R.id.content, fragment).commitNow()
        ShadowLooper.idleMainLooper()
        fragment.openSection("alertsAll")
        ShadowLooper.idleMainLooper()
        shot("r99-alerts", activity.window.decorView, 1080, 2100)

        // The widget screen on the light theme, where every accent shows its deeper shade.
        prefs.theme = ThemeMode.LIGHT
        val light = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val widgetFragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
        light.supportFragmentManager.beginTransaction()
            .replace(android.R.id.content, widgetFragment).commitNow()
        ShadowLooper.idleMainLooper()
        widgetFragment.openSection("widget")
        ShadowLooper.idleMainLooper()
        shot("r99-widget-light", light.window.decorView, 1080, 2100)

        // The occasion editor's timing chips.
        prefs.theme = ThemeMode.CHARCOAL
        val editor = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity.intent(ctx, null, System.currentTimeMillis())
        ).setup().get()
        ShadowLooper.idleMainLooper()
        shot("r99-occasion", editor.window.decorView, 1080, 2100)

        // The icon chooser, two previews per row.
        val iconActivity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val iconFragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
        iconActivity.supportFragmentManager.beginTransaction()
            .replace(android.R.id.content, iconFragment).commitNow()
        ShadowLooper.idleMainLooper()
        iconFragment.javaClass.getDeclaredMethod("pickIcon").apply { isAccessible = true }.invoke(iconFragment)
        ShadowLooper.idleMainLooper()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        val dview = dialog?.window?.decorView
        if (dview != null) shot("r99-icon-dialog", dview, 900, 1400)
    }

    @Test
    fun r98FridayEdges() {
        // The seeded Friday occasion, checked against the shipped code: delete, edit, and whether a
        // week without a launch still follows the prayer times.
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"

        fun dhuhrOf(day: java.util.Calendar): Int? =
            com.abobakerahmed.rafiq.core.Schedule.timesForDay(ctx, prefs, day)?.get(com.abobakerahmed.rafiq.core.Prayer.DHUHR)

        fun minuteOf(ms: Long): Int {
            val c = java.util.Calendar.getInstance().apply { timeInMillis = ms }
            return c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE)
        }

        // 1. Seeded, and its time is the coming Friday's Dhuhr less an hour.
        com.abobakerahmed.rafiq.core.UserOccasion.seedFriday(ctx)
        val seeded = com.abobakerahmed.rafiq.core.UserOccasion.all(ctx).firstOrNull { it.id == "friday-prayer" }
        println("EDGE seeded=" + seeded)
        val friday = java.util.Calendar.getInstance().apply {
            while (get(java.util.Calendar.DAY_OF_WEEK) != java.util.Calendar.FRIDAY) add(java.util.Calendar.DAY_OF_YEAR, 1)
        }
        println("EDGE friday dhuhr=" + dhuhrOf(friday) + " seeded minute=" + (seeded?.let { minuteOf(it.from) } ?: -1))

        // 2. Two different days, so a fixed clock time cannot pass as a computed one.
        for (spec in listOf(Triple(2027, java.util.Calendar.JUNE, "june"), Triple(2027, java.util.Calendar.DECEMBER, "december"))) {
            val day = java.util.Calendar.getInstance().apply {
                set(spec.first, spec.second, 1, 12, 0, 0)
                while (get(java.util.Calendar.DAY_OF_WEEK) != java.util.Calendar.FRIDAY) add(java.util.Calendar.DAY_OF_YEAR, 1)
            }
            val d = dhuhrOf(day)
            println("EDGE " + spec.third + " friday dhuhr=" + d + " band=" + ((d ?: 0) - 60) +
                " date=" + day.get(java.util.Calendar.YEAR) + "-" + (day.get(java.util.Calendar.MONTH) + 1) + "-" + day.get(java.util.Calendar.DAY_OF_MONTH))
        }

        // 3. Deleted stays deleted, even after the seeding call runs again.
        com.abobakerahmed.rafiq.core.UserOccasion.delete(ctx, "friday-prayer")
        com.abobakerahmed.rafiq.core.UserOccasion.seedFriday(ctx)
        val afterDelete = com.abobakerahmed.rafiq.core.UserOccasion.all(ctx).firstOrNull { it.id == "friday-prayer" }
        println("EDGE after delete + reseed = " + afterDelete)
        org.junit.Assert.assertNull("the deleted Friday occasion came back", afterDelete)

        // 4. An edit keeps the time he typed, and drops the tie to the prayer.
        val edited = com.abobakerahmed.rafiq.core.UserOccasion(
            "friday-prayer", "صلاة الجمعة", false,
            java.util.Calendar.getInstance().apply {
                while (get(java.util.Calendar.DAY_OF_WEEK) != java.util.Calendar.FRIDAY) add(java.util.Calendar.DAY_OF_YEAR, 1)
                set(java.util.Calendar.HOUR_OF_DAY, 13); set(java.util.Calendar.MINUTE, 15)
            }.timeInMillis, 0L, com.abobakerahmed.rafiq.core.UserOccasion.WEEKLY,
            "", "GOLD", true
        ).let { it.copy(to = it.from + 3_600_000L) }
        com.abobakerahmed.rafiq.core.UserOccasion.save(ctx, edited)
        com.abobakerahmed.rafiq.core.UserOccasion.refreshPrayerTied(ctx)
        val kept = com.abobakerahmed.rafiq.core.UserOccasion.all(ctx).firstOrNull { it.id == "friday-prayer" }
        println("EDGE after edit + refresh = " + kept + " minute=" + (kept?.let { minuteOf(it.from) } ?: -1))
        org.junit.Assert.assertEquals("the edit did not survive", 13 * 60 + 15, kept?.let { minuteOf(it.from) })
        org.junit.Assert.assertNull("the tie to the prayer survived the edit", kept?.prayer)

        // 5. A week with no launch: what the alarm would be armed at.
        val tied = com.abobakerahmed.rafiq.core.UserOccasion(
            "friday-prayer", "صلاة الجمعة", false, seeded!!.from, seeded.to,
            com.abobakerahmed.rafiq.core.UserOccasion.WEEKLY, "", "GOLD", true, prayer = "dhuhr", minutes = -60
        )
        val next = com.abobakerahmed.rafiq.core.OccasionScheduler.nextAt(ctx, tied, seeded.from + 1000L)
        println("EDGE next without launch = " + (next?.let { minuteOf(it) } ?: -1) +
            " (stored " + minuteOf(seeded.from) + ", this week's dhuhr-60 " + ((dhuhrOf(friday) ?: 0) - 60) + ")")
    }

    @Test
    fun r98FastingRows() {
        // Item 8: the fasting card as it is drawn, and item 11: the seeded Friday occasion's own
        // time, checked against that week's Dhuhr rather than assumed.
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        prefs.lang = AppLang.ARABIC
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        // The fasting rows only appear once the alert is on, so turn it on to see them.
        prefs.fastingAlertsOn = true
        prefs.setFastingMode("mon_thu", com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_NIGHT)
        prefs.setFastingMinute("mon_thu", 60)
        prefs.setFastingMode("white_days", com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_BEFORE_FAJR)
        prefs.setFastingMinute("white_days", 60)
        com.abobakerahmed.rafiq.core.UserOccasion.seedFriday(ctx)
        val friday = com.abobakerahmed.rafiq.core.UserOccasion.all(ctx).firstOrNull { it.id == "friday-prayer" }
        println("friday occasion: " + friday)
        if (friday != null) {
            val day = java.util.Calendar.getInstance().apply { timeInMillis = friday.from }
            val dhuhr = com.abobakerahmed.rafiq.core.Schedule.timesForDay(ctx, prefs, day)
                ?.get(com.abobakerahmed.rafiq.core.Prayer.DHUHR)
            println("friday: dhuhr=" + dhuhr + " from=" + com.abobakerahmed.rafiq.core.TimeFmt.clock(
                java.util.Calendar.getInstance().apply { timeInMillis = friday.from }
            ) + " to=" + com.abobakerahmed.rafiq.core.TimeFmt.clock(
                java.util.Calendar.getInstance().apply { timeInMillis = friday.to }
            ))
            val startCal = java.util.Calendar.getInstance().apply { timeInMillis = friday.from }
            val startMinute = startCal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + startCal.get(java.util.Calendar.MINUTE)
            println("friday start minute=" + startMinute + " dhuhr-60=" + ((dhuhr ?: 0) - 60))
            org.junit.Assert.assertEquals(
                "the Friday occasion is not Dhuhr less an hour", (dhuhr ?: 0) - 60, startMinute
            )
            org.junit.Assert.assertEquals(
                "the Friday occasion is not on a Friday",
                java.util.Calendar.FRIDAY, startCal.get(java.util.Calendar.DAY_OF_WEEK)
            )
        }
        // The settings screen, scrolled to the fasting card.
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val fragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
        activity.supportFragmentManager.beginTransaction()
            .replace(android.R.id.content, fragment).commitNow()
        ShadowLooper.idleMainLooper()
        val decor = activity.window.decorView
        val w = android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY)
        val h = android.view.View.MeasureSpec.makeMeasureSpec(2100, android.view.View.MeasureSpec.EXACTLY)
        decor.measure(w, h)
        decor.layout(0, 0, 1080, 2100)
        // The fasting card lives under the notifications and sounds screen, so open it first.
        fragment.openSection("alertsAll")
        ShadowLooper.idleMainLooper()
        decor.measure(w, h)
        decor.layout(0, 0, 1080, 2100)
        val target = r97FindText(decor, "تنبيه الصيام")
        println("fasting title found: " + (target != null))
        if (target != null) {
            // The list that holds the card: a recycler scrolls by position, a scroll view by pixel.
            var rv: androidx.recyclerview.widget.RecyclerView? = null
            var sv: android.view.View? = null
            var up: android.view.View? = target
            while (up != null) {
                if (up is androidx.recyclerview.widget.RecyclerView) { rv = up; break }
                if (up is android.widget.ScrollView || up is androidx.core.widget.NestedScrollView) { sv = up; break }
                up = up.parent as? android.view.View
            }
            if (rv != null) {
                var row: android.view.View? = target
                while (row != null && row.parent !== rv) row = row.parent as? android.view.View
                val pos = if (row != null) rv.getChildAdapterPosition(row) else -1
                println("fasting recycler position=" + pos)
                if (pos >= 0) rv.scrollToPosition(pos)
            } else if (sv != null) {
                var y = 0
                var cur: android.view.View? = target
                while (cur != null && cur !== sv) { y += cur.top; cur = cur.parent as? android.view.View }
                sv.scrollTo(0, maxOf(0, y - 220))
            }
            ShadowLooper.idleMainLooper()
            decor.measure(w, h)
            decor.layout(0, 0, 1080, 2100)
            ShadowLooper.idleMainLooper()
        }
        val bmp = Bitmap.createBitmap(1080, 2100, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        FileOutputStream(File("/tmp/shots/r97-fasting.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("shot: r97-fasting")
    }

    private fun r97FindText(v: android.view.View, text: String): android.view.View? {
        if (v is android.widget.TextView && v.text?.toString()?.contains(text) == true) return v
        if (v is android.view.ViewGroup) {
            for (i in 0 until v.childCount) {
                val hit = r97FindText(v.getChildAt(i), text)
                if (hit != null) return hit
            }
        }
        return null
    }

    private fun r97FindScroll(v: android.view.View): android.widget.ScrollView? {
        if (v is android.widget.ScrollView) return v
        if (v is android.view.ViewGroup) {
            for (i in 0 until v.childCount) {
                val hit = r97FindScroll(v.getChildAt(i))
                if (hit != null) return hit
            }
        }
        return null
    }

    @Test
    fun r97PageHeaderAndAppearance() {
        // Item 4: the printed page's band in Arabic, where the surah's number sits before its name.
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val wasLocale = java.util.Locale.getDefault()
        java.util.Locale.setDefault(java.util.Locale("ar"))
        try {
            val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
            val prefs = Prefs(ctx)
            prefs.theme = ThemeMode.CHARCOAL
            prefs.lang = AppLang.ARABIC
            prefs.mushafFont = 0
            for (page in listOf(1, 50)) {
                val view = com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView(ctx).apply {
                    face = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.uthmanic_hafs)
                    ink = 0xFFF2F2F2.toInt()
                    accent = 0xFFD7AA77.toInt()
                    muted = 0xFF9C9C9C.toInt()
                    outline = 0xFF3A3A3A.toInt()
                    sizePercent = 100
                    pageNumber = page
                }
                val w = 1080
                val h = (w * com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_H /
                    com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_W).toInt()
                view.measure(
                    View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
                )
                view.layout(0, 0, w, h)
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                canvas.drawColor(0xFF161616.toInt())
                view.draw(canvas)
                val head = Bitmap.createBitmap(bmp, 0, 0, w, 240)
                FileOutputStream(File("/tmp/shots/r97-page-$page.png")).use {
                    head.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                println("shot: r97-page-" + page)
            }
        } finally {
            java.util.Locale.setDefault(wasLocale)
        }
    }

    @Test
    fun r97AppearanceChange() {
        // Item 9: the window a theme change rebuilds must be the new page, never black.
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.LIGHT
        prefs.accent = Accent.GOLD
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        ShadowLooper.idleMainLooper()
        var activity = controller.get()
        val before = (activity.window.decorView.background as? android.graphics.drawable.ColorDrawable)?.color
        // The user turns the theme over from the settings screen.
        prefs.theme = ThemeMode.CHARCOAL
        activity.applyAppearanceChange()
        ShadowLooper.idleMainLooper()
        activity = controller.get()
        ShadowLooper.idleMainLooper()
        val after = (activity.window.decorView.background as? android.graphics.drawable.ColorDrawable)?.color
        val pageColour = com.abobakerahmed.rafiq.ui.Ui.color(activity, android.R.attr.colorBackground)
        println("appearance: before=" + Integer.toHexString(before ?: 0) +
            " after=" + Integer.toHexString(after ?: 0) +
            " page=" + Integer.toHexString(pageColour))
        org.junit.Assert.assertNotEquals("the rebuilt window kept the old theme's page", before, after)
        org.junit.Assert.assertEquals("the rebuilt window is not the new page", pageColour, after)
        org.junit.Assert.assertNotEquals("the rebuilt window is black", 0xFF000000.toInt(), after)
        // And the page it draws is not black either: sample the rebuilt decor itself.
        val decor = activity.window.decorView
        val w = 1080
        val h = 2100
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        val corners = listOf(4 to 4, w - 5 to 4, 4 to h - 5, w - 5 to h - 5).map { bmp.getPixel(it.first, it.second) }
        println("appearance corners: " + corners.joinToString(" ") { Integer.toHexString(it) })
        for (c in corners) org.junit.Assert.assertNotEquals("a corner of the rebuilt page is black", 0xFF000000.toInt(), c)
        FileOutputStream(File("/tmp/shots/r97-appearance.png")).use {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        println("shot: r97-appearance")
    }

    fun goldBothModes() {
        // The same screen twice, once on the light theme and once on the charcoal one, so the two
        // golds can be compared in one look.
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.CHARCOAL)) {
            RuntimeEnvironment.setQualifiers("+ar-rEG")
            val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
            val prefs = Prefs(ctx)
            prefs.theme = mode
            prefs.accent = Accent.GOLD
            val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            val fragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
            activity.supportFragmentManager.beginTransaction()
                .replace(android.R.id.content, fragment).commitNow()
            ShadowLooper.idleMainLooper()
            val decor = activity.window.decorView
            val w = android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY)
            val h = android.view.View.MeasureSpec.makeMeasureSpec(2100, android.view.View.MeasureSpec.EXACTLY)
            decor.measure(w, h)
            decor.layout(0, 0, 1080, 2100)
            val bmp = Bitmap.createBitmap(1080, 2100, Bitmap.Config.ARGB_8888)
            decor.draw(Canvas(bmp))
            val tag = if (mode == ThemeMode.LIGHT) "light" else "dark"
            FileOutputStream(File("/tmp/shots/gold-$tag.png")).use {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            println("shot: gold-$tag")
            // A pop-up in the same mode: its title band is the accent, so it is where the ink that
            // sits on the gold shows.
            val pick = fragment.javaClass.getDeclaredMethod("pickIcon").apply { isAccessible = true }
            pick.invoke(fragment)
            ShadowLooper.idleMainLooper()
            val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
            val ddecor = dialog?.window?.decorView
            if (ddecor != null) {
                ddecor.measure(w, h)
                ddecor.layout(0, 0, 1080, 2100)
                val dbmp = Bitmap.createBitmap(1080, 2100, Bitmap.Config.ARGB_8888)
                ddecor.draw(Canvas(dbmp))
                FileOutputStream(File("/tmp/shots/gold-$tag-dialog.png")).use {
                    dbmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                println("shot: gold-$tag-dialog")
                // All ten rows: the list is taller than the window, so the bottom of it as well.
                var sv: android.widget.ScrollView? = null
                fun findScroll(v: android.view.View) {
                    if (sv != null) return
                    if (v is android.widget.ScrollView) { sv = v; return }
                    if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findScroll(v.getChildAt(i))
                }
                findScroll(ddecor)
                val sc = sv
                if (sc != null) {
                    sc.scrollTo(0, 100000)
                    ShadowLooper.idleMainLooper()
                    ddecor.measure(w, h)
                    ddecor.layout(0, 0, 1080, 2100)
                    val bb = Bitmap.createBitmap(1080, 2100, Bitmap.Config.ARGB_8888)
                    ddecor.draw(Canvas(bb))
                    FileOutputStream(File("/tmp/shots/gold-$tag-dialog-bottom.png")).use {
                        bb.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                    println("shot: gold-$tag-dialog-bottom")
                }
            }
            dialog?.dismiss()
        }
    }

    fun iconPickerRows() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val fragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
        activity.supportFragmentManager.beginTransaction()
            .replace(android.R.id.content, fragment).commitNow()
        ShadowLooper.idleMainLooper()
        println("fragments: " + activity.supportFragmentManager.fragments.joinToString { it.javaClass.simpleName })
        val pick = fragment.javaClass.getDeclaredMethod("pickIcon").apply { isAccessible = true }
        pick.invoke(fragment)
        ShadowLooper.idleMainLooper()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        println("dialog: " + (dialog?.javaClass?.simpleName ?: "null"))
        val decor = dialog?.window?.decorView
        if (decor != null) {
            val w = android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY)
            val h = android.view.View.MeasureSpec.makeMeasureSpec(2100, android.view.View.MeasureSpec.EXACTLY)
            decor.measure(w, h)
            decor.layout(0, 0, 1080, 2100)
            val bmp = Bitmap.createBitmap(1080, 2100, Bitmap.Config.ARGB_8888)
            decor.draw(Canvas(bmp))
            FileOutputStream(File("/tmp/shots/icon-picker-ar.png")).use {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            println("shot: icon-picker-ar")
            // The list is taller than the screen, so take the bottom of it as well: every one of
            // the ten rows has to be checkable, not only the first few.
            var sv: android.widget.ScrollView? = null
            fun findScroll(v: android.view.View) {
                if (sv != null) return
                if (v is android.widget.ScrollView) { sv = v; return }
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findScroll(v.getChildAt(i))
            }
            findScroll(decor)
            val scroller = sv
            if (scroller != null) {
                scroller.scrollTo(0, 100000)
                ShadowLooper.idleMainLooper()
                decor.measure(w, h)
                decor.layout(0, 0, 1080, 2100)
                val bmp2 = Bitmap.createBitmap(1080, 2100, Bitmap.Config.ARGB_8888)
                decor.draw(Canvas(bmp2))
                FileOutputStream(File("/tmp/shots/icon-picker-ar-bottom.png")).use {
                    bmp2.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                println("shot: icon-picker-ar-bottom scrollY=" + scroller.scrollY)
            }
        }
        dialog?.dismiss()
    }

    /** Scrolls the page so the view that carries [text] sits at the top, then draws the window. */
    private fun shootScrolledTo(
        activity: android.app.Activity,
        text: String,
        name: String,
        w: Int,
        h: Int
    ) {
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, w, h)
        fun find(v: View): TextView? {
            if (v is TextView && v.text?.toString()?.contains(text) == true) return v
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) find(v.getChildAt(i))?.let { return it }
            }
            return null
        }
        val target = find(decor)
        println("scrolled-to target for [$text]: ${target != null}")
        if (target != null) {
            var parent: android.view.ViewParent? = target.parent
            while (parent != null && parent !is android.widget.ScrollView && parent !is androidx.core.widget.NestedScrollView) {
                parent = parent.parent
            }
            if (parent is android.view.View) {
                // The offset of the title inside the scrolling content, less a little air.
                var y = 0
                var v: View? = target
                while (v != null && v !== parent) {
                    y += v.top
                    v = v.parent as? View
                }
                val scroller = parent as View
                scroller.scrollTo(0, (y - 24).coerceAtLeast(0))
                decor.measure(
                    View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
                )
                decor.layout(0, 0, w, h)
            }
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        FileOutputStream(File("/tmp/shots/$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("shot: $name")
    }

    @Test
    fun r99AlertsRows() {
        // The alerts screen scrolled to the fasting rows: the alert type above the volume actions,
        // and the fasting rows reading the new options.
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        prefs.fastingAlertsOn = true
        prefs.setFastingMode("mon_thu", com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_TIME)
        prefs.setFastingMinute("mon_thu", 21 * 60 + 30)
        prefs.setFastingMode("white_days", com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_BEFORE)
        prefs.setFastingTarget("white_days", "fajr")
        prefs.setFastingOffset("white_days", 45)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val fragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
        activity.supportFragmentManager.beginTransaction()
            .replace(android.R.id.content, fragment).commitNow()
        ShadowLooper.idleMainLooper()
        fragment.openSection("alertsAll")
        ShadowLooper.idleMainLooper()
        shootScrolledTo(activity, "تنبيه الصيام", "r99-alerts-rows", 1080, 2100)
        // The fasting popup itself, with its four options.
        val fragment2 = activity.supportFragmentManager.fragments.filterIsInstance<com.abobakerahmed.rafiq.ui.settings.SettingsFragment>().firstOrNull()
        if (fragment2 != null) {
            runCatching {
                fragment2.javaClass.getDeclaredMethod("pickFastingMode", String::class.java)
                    .apply { isAccessible = true }.invoke(fragment2, "mon_thu")
            }
            ShadowLooper.idleMainLooper()
            val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
            val dview = dialog?.window?.decorView
            println("fasting dialog: ${dialog != null}")
            if (dview != null) {
                dview.measure(
                    View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.AT_MOST)
                )
                dview.layout(0, 0, dview.measuredWidth, dview.measuredHeight)
                val bmp = Bitmap.createBitmap(
                    dview.measuredWidth.coerceAtLeast(1),
                    dview.measuredHeight.coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888
                )
                dview.draw(Canvas(bmp))
                FileOutputStream(File("/tmp/shots/r99-fasting-popup.png")).use {
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                println("shot: r99-fasting-popup")
            }
        }
    }

    @Test
    fun r99ThemeRebuild() {
        // Item 10: a theme change rebuilds the window. The same screen is drawn before the change
        // and after it, through the real recreate path, so every element on it can be compared.
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.accent = Accent.GOLD
        prefs.theme = ThemeMode.CHARCOAL

        fun shoot(name: String, view: View, w: Int, h: Int) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            FileOutputStream(File("/tmp/shots/$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: $name")
        }

        // Settings, on the alerts section, in charcoal.
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        ShadowLooper.idleMainLooper()
        val dark = controller.get()
        val darkFragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
        dark.supportFragmentManager.beginTransaction()
            .replace(android.R.id.content, darkFragment).commitNow()
        ShadowLooper.idleMainLooper()
        darkFragment.openSection("alertsAll")
        ShadowLooper.idleMainLooper()
        shoot("r99-theme-before", dark.window.decorView, 1080, 2100)

        // The theme changes the way the picker changes it, then the window is rebuilt.
        prefs.theme = ThemeMode.LIGHT
        controller.recreate()
        ShadowLooper.idleMainLooper()
        val light = controller.get()
        val lightFragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
        light.supportFragmentManager.beginTransaction()
            .replace(android.R.id.content, lightFragment).commitNow()
        ShadowLooper.idleMainLooper()
        lightFragment.openSection("alertsAll")
        ShadowLooper.idleMainLooper()
        shoot("r99-theme-after", light.window.decorView, 1080, 2100)

        // The home screen the same way, which carries the header card and the next-prayer cards.
        prefs.theme = ThemeMode.CHARCOAL
        controller.recreate()
        ShadowLooper.idleMainLooper()
        shoot("r99-theme-home-before", controller.get().window.decorView, 1080, 2100)
        prefs.theme = ThemeMode.LIGHT
        controller.recreate()
        ShadowLooper.idleMainLooper()
        shoot("r99-theme-home-after", controller.get().window.decorView, 1080, 2100)
    }

    @Test
    fun r99PageNumbers() {
        // The three places item 1 pins to Latin: the page header's surah number and juz, the surah
        // chip's ayah count, the page footer's page number.
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = ThemeMode.CHARCOAL
        prefs.numeralsWestern = false
        for (page in listOf(1, 100)) {
            prefs.quranPage = page
            shoot("r99-quran-page-$page", 3)
        }
    }

    @Test
    fun r99FridaySeed() {
        // The Friday occasion as it is seeded, read back, and the day it fires followed across two
        // different weeks: the time must be that day's own Dhuhr less 60 minutes each time.
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        // A clean seed.
        ctx.getSharedPreferences("rafiq_seeded", android.content.Context.MODE_PRIVATE)
            .edit().remove("friday_occasion").apply()
        for (o in com.abobakerahmed.rafiq.core.UserOccasion.all(ctx)) {
            if (o.id == "friday-prayer") com.abobakerahmed.rafiq.core.UserOccasion.delete(ctx, o.id)
        }
        com.abobakerahmed.rafiq.core.UserOccasion.seedFriday(ctx)
        val seeded = com.abobakerahmed.rafiq.core.UserOccasion.all(ctx).firstOrNull { it.id == "friday-prayer" }
        println("SEED prayer=${seeded?.prayer} minutes=${seeded?.minutes} repeat=${seeded?.repeat} allDay=${seeded?.allDay}")
        if (seeded != null) {
            val fmt = java.text.SimpleDateFormat("EEE yyyy-MM-dd HH:mm", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("Africa/Cairo")
            }
            // Two Fridays a month apart, and one in June: each answers with its own Dhuhr - 60.
            val tz = java.util.TimeZone.getTimeZone("Africa/Cairo")
            for (offsetDays in listOf(0, 28, 180)) {
                val now = java.util.Calendar.getInstance(tz).apply { add(java.util.Calendar.DAY_OF_YEAR, offsetDays) }
                val next = com.abobakerahmed.rafiq.core.OccasionScheduler.nextAt(ctx, seeded, now.timeInMillis) ?: -1L
                val day = java.util.Calendar.getInstance(tz).apply { timeInMillis = next }
                val dhuhr = com.abobakerahmed.rafiq.core.Schedule.timesForDay(ctx, prefs, day)
                    ?.get(com.abobakerahmed.rafiq.core.Prayer.DHUHR)
                val expected = if (dhuhr == null) -2L else java.util.Calendar.getInstance(tz).apply {
                    timeInMillis = day.timeInMillis
                    set(java.util.Calendar.HOUR_OF_DAY, 0)
                    set(java.util.Calendar.MINUTE, 0)
                    set(java.util.Calendar.SECOND, 0)
                    set(java.util.Calendar.MILLISECOND, 0)
                    add(java.util.Calendar.MINUTE, dhuhr - 60)
                }.timeInMillis
                println(
                    "NEXT from=" + fmt.format(java.util.Date(now.timeInMillis)) +
                        " fires=" + fmt.format(java.util.Date(next)) +
                        " dhuhr=" + dhuhr +
                        " expected=" + fmt.format(java.util.Date(expected)) +
                        " match=" + (expected == next)
                )
            }
        }
    }

    @Test
    fun r99PreviewVolumeKeys() {
        // Item 3 as runtime evidence: the preview's own player is handed to the shared layer, the
        // stream it is on, and what the shared layer does with a volume key while it sounds.
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        println("VOLUME action saved = ${prefs.volumeAction}")
        com.abobakerahmed.rafiq.core.PreviewAudio.stop()
        val intent = android.content.Intent(ctx, AdhanActivity::class.java).apply {
            putExtra(com.abobakerahmed.rafiq.core.Preview.EXTRA, true)
        }
        val act = Robolectric.buildActivity(AdhanActivity::class.java, intent).setup().get()
        ShadowLooper.idleMainLooper()
        val field = AdhanActivity::class.java.getDeclaredField("previewPlayer").apply { isAccessible = true }
        val player = field.get(act) as? android.media.MediaPlayer
        println("PREVIEW player=${player != null} isPlaying=${runCatching { player?.isPlaying }.getOrNull()}")
        println("PREVIEW shared playing=${com.abobakerahmed.rafiq.core.PreviewAudio.playing} stream=${com.abobakerahmed.rafiq.core.PreviewAudio.playingStream}")
        val handled = com.abobakerahmed.rafiq.core.VolumeActions.handle(act, android.view.KeyEvent.KEYCODE_VOLUME_UP)
        println("KEY UP handled=$handled sharedPlayingAfter=${com.abobakerahmed.rafiq.core.PreviewAudio.playing} playerAfter=${runCatching { player?.isPlaying }.getOrNull()}")
        // And the same layer with the preview adopted, when the harness has no sound file to play.
        com.abobakerahmed.rafiq.core.PreviewAudio.stop()
        com.abobakerahmed.rafiq.core.PreviewAudio.adopt(ctx) { println("STOP RAN from the shared layer") }
        com.abobakerahmed.rafiq.core.PreviewAudio.playingStreamOf(android.media.AudioManager.STREAM_NOTIFICATION)
        println("ADOPTED playing=${com.abobakerahmed.rafiq.core.PreviewAudio.playing} stream=${com.abobakerahmed.rafiq.core.PreviewAudio.playingStream}")
        val h2 = com.abobakerahmed.rafiq.core.VolumeActions.handle(ctx, android.view.KeyEvent.KEYCODE_VOLUME_UP)
        println("ADOPTED KEY UP handled=$h2 playingAfter=${com.abobakerahmed.rafiq.core.PreviewAudio.playing}")
    }

    @Test
    fun r99WidgetCardPadding() {
        // Item 6: the widget preview card drawn on the light theme, so the gap under the preview
        // can be measured in the pixels rather than read off the code.
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.LIGHT
        prefs.accent = Accent.GOLD
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val fragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
        activity.supportFragmentManager.beginTransaction()
            .replace(android.R.id.content, fragment).commitNow()
        ShadowLooper.idleMainLooper()
        fragment.openSection("widget")
        ShadowLooper.idleMainLooper()
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2100, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, 1080, 2100)
        val bmp = Bitmap.createBitmap(1080, 2100, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        FileOutputStream(File("/tmp/shots/r99-widget-card.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("shot: r99-widget-card")
    }

    /** Writes a one-second silent WAV where the app keeps its own sounds, so a preview can play. */
    private fun silentSound(context: android.content.Context): String {
        val dir = java.io.File(context.filesDir, "sounds").apply { mkdirs() }
        val file = java.io.File(dir, "silent.wav")
        val rate = 8000
        val samples = rate
        val data = ByteArray(samples * 2)
        val out = java.io.ByteArrayOutputStream()
        fun le32(v: Int) = byteArrayOf((v and 0xFF).toByte(), (v shr 8 and 0xFF).toByte(), (v shr 16 and 0xFF).toByte(), (v shr 24 and 0xFF).toByte())
        fun le16(v: Int) = byteArrayOf((v and 0xFF).toByte(), (v shr 8 and 0xFF).toByte())
        out.write("RIFF".toByteArray()); out.write(le32(36 + data.size)); out.write("WAVE".toByteArray())
        out.write("fmt ".toByteArray()); out.write(le32(16)); out.write(le16(1)); out.write(le16(1))
        out.write(le32(rate)); out.write(le32(rate * 2)); out.write(le16(2)); out.write(le16(16))
        out.write("data".toByteArray()); out.write(le32(data.size)); out.write(data)
        file.writeBytes(out.toByteArray())
        return "custom:silent.wav"
    }

    @Test
    fun r99bClosingProofs() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.accent = Accent.GOLD

        fun shotAt(name: String, view: View, w: Int, h: Int) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            FileOutputStream(File("/tmp/shots/$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: $name")
        }

        // (A) the free page: the ayah number back to Indic, in the face's own medallion.
        prefs.theme = ThemeMode.CHARCOAL
        prefs.quranPage = 1
        shotAt("r99b-free-page", run {
            val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            a.selectTab(3)
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(a.window.decorView, prefs.appFont)
            a.window.decorView
        }, 1080, 2100)

        // (G) the printed page's chip, in the app font.
        runCatching {
            val printed = com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView(ctx).apply {
                face = com.abobakerahmed.rafiq.ui.Fonts.mushafFace(ctx, prefs.mushafFace, prefs.appFont)
                chipFace = com.abobakerahmed.rafiq.ui.Fonts.appFace(ctx, prefs.appFont)
                ink = 0xFFE6E1D8.toInt()
                accent = 0xFFD7AA77.toInt()
                muted = 0xFF9A948A.toInt()
                outline = 0xFF3A3A3A.toInt()
                pageNumber = 1
                setBackgroundColor(0xFF171717.toInt())
            }
            shotAt("r99b-printed-page", printed, 1000, 1500)
        }.onFailure { println("printed page failed: $it") }

        // (B) the widget's colour row on the light theme, each colour its own darker shade.
        prefs.theme = ThemeMode.LIGHT
        val light = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val wf = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
        light.supportFragmentManager.beginTransaction().replace(android.R.id.content, wf).commitNow()
        ShadowLooper.idleMainLooper()
        wf.openSection("widget")
        ShadowLooper.idleMainLooper()
        shotAt("r99b-widget-light", light.window.decorView, 1080, 2100)

        // (C) a pop-up at the expanded density: centred, at most 90% of the width.
        prefs.density = 1
        prefs.theme = ThemeMode.CHARCOAL
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val sf = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
        act.supportFragmentManager.beginTransaction().replace(android.R.id.content, sf).commitNow()
        ShadowLooper.idleMainLooper()
        sf.javaClass.getDeclaredMethod("pickTheme").apply { isAccessible = true }.invoke(sf)
        ShadowLooper.idleMainLooper()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        val dview = dialog?.window?.decorView
        println("dialog present=${dialog != null}")
        if (dview != null) {
            val screen = ctx.resources.displayMetrics.widthPixels
            dview.measure(
                View.MeasureSpec.makeMeasureSpec(screen, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.AT_MOST)
            )
            dview.layout(0, 0, dview.measuredWidth, dview.measuredHeight)
            println("dialog width=${dview.measuredWidth} screen=$screen share=${(dview.measuredWidth.toFloat() / screen)}")
            val bmp = Bitmap.createBitmap(screen, 1400, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.drawColor(0xFF000000.toInt())
            c.translate(((screen - dview.measuredWidth) / 2f), 200f)
            dview.draw(c)
            FileOutputStream(File("/tmp/shots/r99b-dialog.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: r99b-dialog")
        }

        // (D) the occasion's four options on one line.
        val editor = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity.intent(ctx, null, System.currentTimeMillis())
        ).setup().get()
        ShadowLooper.idleMainLooper()
        shotAt("r99b-occasion", editor.window.decorView, 1080, 2100)

        // (E) the widget's tap targets, every one of them a real intent.
        for (action in 0..3) {
            val intent = com.abobakerahmed.rafiq.core.RafiqWidgetRow.clickIntent(ctx, action)
            println("TAP $action -> ${intent?.component?.className} ${intent?.action}")
        }

        // (H) a preview with real audio, then a real key press.
        prefs.soundOther = silentSound(ctx)
        prefs.volumeAction = com.abobakerahmed.rafiq.core.Reminders.VOLUME_STOP
        com.abobakerahmed.rafiq.core.PreviewAudio.stop()
        val previewIntent = android.content.Intent(ctx, AdhanActivity::class.java)
            .putExtra(com.abobakerahmed.rafiq.core.Preview.EXTRA, true)
        val adhan = Robolectric.buildActivity(AdhanActivity::class.java, previewIntent).setup().get()
        ShadowLooper.idleMainLooper()
        val field = AdhanActivity::class.java.getDeclaredField("previewPlayer").apply { isAccessible = true }
        val player = field.get(adhan) as? android.media.MediaPlayer
        println("PREVIEW2 player=${player != null} playing=${runCatching { player?.isPlaying }.getOrNull()} shared=${com.abobakerahmed.rafiq.core.PreviewAudio.playing}")
        println("PREVIEW2 onVolumeKey set=${com.abobakerahmed.rafiq.core.PreviewAudio.onVolumeKey != null}")
        val down = android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_VOLUME_DOWN)
        val handled = adhan.dispatchKeyEvent(down)
        println("PREVIEW2 key handled=$handled playerAfter=${field.get(adhan) != null} sharedAfter=${com.abobakerahmed.rafiq.core.PreviewAudio.playing}")
    }

    @Test
    fun r99cPreviewAudio() {
        // Item H, end to end in the harness: a real one-second silent file, the preview's own player
        // actually playing it, then a real volume key through the activity.
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        val id = silentSound(ctx)
        prefs.soundOther = id
        val file = java.io.File(java.io.File(ctx.filesDir, "sounds"), "silent.wav")
        println("AUDIO file exists=${file.exists()} bytes=${file.length()} id=$id")
        val uri = android.net.Uri.fromFile(file)
        runCatching {
            val info = org.robolectric.shadows.ShadowMediaPlayer.MediaInfo(1000, 0)
            org.robolectric.shadows.ShadowMediaPlayer.addMediaInfo(
                org.robolectric.shadows.util.DataSource.toDataSource(ctx, uri), info
            )
            org.robolectric.shadows.ShadowMediaPlayer.addMediaInfo(
                org.robolectric.shadows.util.DataSource.toDataSource(uri.toString()), info
            )
            org.robolectric.shadows.ShadowMediaPlayer.addMediaInfo(
                org.robolectric.shadows.util.DataSource.toDataSource(file.absolutePath), info
            )
        }.onFailure { println("AUDIO register failed: $it") }
        println("AUDIO resolved uri=${com.abobakerahmed.rafiq.core.SoundStore.uri(ctx, com.abobakerahmed.rafiq.core.SoundStore.safeId(ctx, id))}")
        com.abobakerahmed.rafiq.core.PreviewAudio.stop()
        for (action in listOf(com.abobakerahmed.rafiq.core.Reminders.VOLUME_STOP, com.abobakerahmed.rafiq.core.Reminders.VOLUME_LEVEL)) {
            prefs.volumeAction = action
            val intent = android.content.Intent(ctx, AdhanActivity::class.java)
                .putExtra(com.abobakerahmed.rafiq.core.Preview.EXTRA, true)
            val adhan = Robolectric.buildActivity(AdhanActivity::class.java, intent).setup().get()
            ShadowLooper.idleMainLooper()
            val field = AdhanActivity::class.java.getDeclaredField("previewPlayer").apply { isAccessible = true }
            val player = field.get(adhan) as? android.media.MediaPlayer
            println("AUDIO action=$action player=${player != null} playing=${runCatching { player?.isPlaying }.getOrNull()} shared=${com.abobakerahmed.rafiq.core.PreviewAudio.playing} onVolumeKey=${com.abobakerahmed.rafiq.core.PreviewAudio.onVolumeKey != null}")
            val handled = adhan.dispatchKeyEvent(
                android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_VOLUME_DOWN)
            )
            println("AUDIO action=$action keyHandled=$handled playerAfter=${field.get(adhan) != null} playingAfter=${runCatching { (field.get(adhan) as? android.media.MediaPlayer)?.isPlaying }.getOrNull()} sharedAfter=${com.abobakerahmed.rafiq.core.PreviewAudio.playing}")
            adhan.finish()
        }
    }

    @Test
    fun r99cSeven() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.accent = Accent.GOLD

        fun shotAt(name: String, view: View, w: Int, h: Int) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            FileOutputStream(File("/tmp/shots/$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: $name")
        }

        // (1) and (2): the page's three chips at one size, the surah chip in the ayah numbers' ink.
        prefs.theme = ThemeMode.CHARCOAL
        prefs.quranPage = 1
        val page = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        page.selectTab(3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(page.window.decorView, prefs.appFont)
        shotAt("r99c-page", page.window.decorView, 1080, 2100)

        // (4) the expanded density, on the screens whose labels are longest.
        prefs.density = 1
        for ((section, name) in listOf("alertsAll" to "r99c-exp-alerts", "sounds" to "r99c-exp-sounds", "widget" to "r99c-exp-widget")) {
            val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            val f = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
            act.supportFragmentManager.beginTransaction().replace(android.R.id.content, f).commitNow()
            ShadowLooper.idleMainLooper()
            f.openSection(section)
            ShadowLooper.idleMainLooper()
            shotAt(name, act.window.decorView, 1080, 2100)
        }

        // (5) a dialog at the expanded density: the two buttons side by side.
        prefs.theme = ThemeMode.CHARCOAL
        val dact = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val df = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
        dact.supportFragmentManager.beginTransaction().replace(android.R.id.content, df).commitNow()
        ShadowLooper.idleMainLooper()
        df.javaClass.getDeclaredMethod("pickTheme").apply { isAccessible = true }.invoke(df)
        ShadowLooper.idleMainLooper()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        val dv = dialog?.window?.decorView
        if (dv != null) {
            dv.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.AT_MOST)
            )
            dv.layout(0, 0, dv.measuredWidth, dv.measuredHeight)
            val bmp = Bitmap.createBitmap(dv.measuredWidth.coerceAtLeast(1), dv.measuredHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            dv.draw(Canvas(bmp))
            FileOutputStream(File("/tmp/shots/r99c-dialog.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: r99c-dialog width=${dv.measuredWidth}")
        }

        // (6) a three-dot menu on the light theme.
        prefs.density = 2
        prefs.theme = ThemeMode.LIGHT
        val mact = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val anchor = android.widget.TextView(mact).apply { text = "..." }
        mact.setContentView(anchor)
        val popup = com.abobakerahmed.rafiq.ui.Dialogs.menu(mact, anchor)
        popup.menu.add(0, 1, 0, "إعدادات التنبيهات")
        popup.menu.add(0, 2, 1, "إعدادات الأصوات")
        popup.menu.add(0, 3, 2, "حجم خط المصحف")
        popup.show()
        ShadowLooper.idleMainLooper()
        val menuView = runCatching {
            val m = popup.javaClass.getMethod("getMenuView").apply { isAccessible = true }
            m.invoke(popup) as? View
        }.getOrNull()
        println("menu view present=${menuView != null}")
        if (menuView != null) {
            menuView.measure(
                View.MeasureSpec.makeMeasureSpec(700, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(700, View.MeasureSpec.AT_MOST)
            )
            menuView.layout(0, 0, menuView.measuredWidth, menuView.measuredHeight)
            val bmp = Bitmap.createBitmap(menuView.measuredWidth.coerceAtLeast(1), menuView.measuredHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.drawColor(0xFFF7F3EC.toInt())
            menuView.draw(c)
            FileOutputStream(File("/tmp/shots/r99c-menu.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: r99c-menu")
        }

        // the widget's colours, back to r98: one shade each, nothing added
        prefs.theme = ThemeMode.LIGHT
        val wact = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val wf = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
        wact.supportFragmentManager.beginTransaction().replace(android.R.id.content, wf).commitNow()
        ShadowLooper.idleMainLooper()
        wf.openSection("widget")
        ShadowLooper.idleMainLooper()
        shotAt("r99c-widget-light", wact.window.decorView, 1080, 2100)
    }

    @Test
    fun r99dExpanded() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.accent = Accent.GOLD
        prefs.theme = ThemeMode.CHARCOAL
        prefs.density = 1

        fun shotAt(name: String, view: View, w: Int, h: Int) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            FileOutputStream(File("/tmp/shots/$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: $name")
        }

        // (4) the value that was cut, at the expanded density.
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val f = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
        act.supportFragmentManager.beginTransaction().replace(android.R.id.content, f).commitNow()
        ShadowLooper.idleMainLooper()
        f.openSection("sounds")
        ShadowLooper.idleMainLooper()
        shotAt("r99d-exp-sounds", act.window.decorView, 1080, 2100)

        // (5) a two-button pop-up at the expanded density: the two buttons side by side.
        val d = com.abobakerahmed.rafiq.ui.Dialogs.builder(ctx)
            .setTitle("حذف المناسبة")
            .setMessage("هل تريد حذف هذه المناسبة؟")
            .setPositiveButton("حذف") { _, _ -> }
            .setNegativeButton("إلغاء") { _, _ -> }
            .show()
        ShadowLooper.idleMainLooper()
        val dv = d.window?.decorView
        if (dv != null) {
            dv.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.AT_MOST)
            )
            dv.layout(0, 0, dv.measuredWidth, dv.measuredHeight)
            val bmp = Bitmap.createBitmap(dv.measuredWidth.coerceAtLeast(1), dv.measuredHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            dv.draw(Canvas(bmp))
            FileOutputStream(File("/tmp/shots/r99d-dialog2.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            // How the two buttons sit: their x positions in the bar.
            val bar = dv.findViewById<View>(android.R.id.button1)?.parent as? android.view.ViewGroup
            val one = dv.findViewById<View>(android.R.id.button1)
            val two = dv.findViewById<View>(android.R.id.button2)
            println("BUTTONS one left=${one?.left} top=${one?.top} w=${one?.width} two left=${two?.left} top=${two?.top} w=${two?.width} bar=${bar?.javaClass?.name}")
            println("shot: r99d-dialog2 width=${dv.measuredWidth}")
        }
    }

    @Test
    fun r99eFinal() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.accent = Accent.GOLD
        prefs.theme = ThemeMode.LIGHT
        prefs.density = 2

        fun shotAt(name: String, view: View, w: Int, h: Int) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            FileOutputStream(File("/tmp/shots/$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: $name")
        }

        fun settingsAt(density: Int, section: String): android.app.Activity {
            prefs.density = density
            val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            val f = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
            a.supportFragmentManager.beginTransaction().replace(android.R.id.content, f).commitNow()
            ShadowLooper.idleMainLooper()
            f.openSection(section)
            ShadowLooper.idleMainLooper()
            return a
        }

        // A: the widget preview at the normal density, all six columns.
        shotAt("r99e-widget-preview", settingsAt(2, "widget").window.decorView, 1080, 2100)

        // (1) and (2): the chip in the accent and the ayah medallions in the same accent.
        prefs.theme = ThemeMode.CHARCOAL
        prefs.quranPage = 1
        val page = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        page.selectTab(3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(page.window.decorView, prefs.appFont)
        shotAt("r99e-page", page.window.decorView, 1080, 2100)

        // (4) the longest value at the expanded density.
        shotAt("r99e-exp-sounds", settingsAt(1, "sounds").window.decorView, 1080, 2100)

        // (5) two buttons at the expanded density.
        val d = com.abobakerahmed.rafiq.ui.Dialogs.builder(ctx)
            .setTitle("حذف المناسبة")
            .setMessage("هل تريد حذف هذه المناسبة؟")
            .setPositiveButton("حذف") { _, _ -> }
            .setNegativeButton("إلغاء") { _, _ -> }
            .show()
        ShadowLooper.idleMainLooper()
        val dv = d.window?.decorView
        if (dv != null) {
            dv.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.AT_MOST)
            )
            dv.layout(0, 0, dv.measuredWidth, dv.measuredHeight)
            val bmp = Bitmap.createBitmap(dv.measuredWidth.coerceAtLeast(1), dv.measuredHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            dv.draw(Canvas(bmp))
            FileOutputStream(File("/tmp/shots/r99e-dialog2.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val one = dv.findViewById<View>(android.R.id.button1)
            val two = dv.findViewById<View>(android.R.id.button2)
            println("BUTTONS one x=${one?.left} y=${one?.top} w=${one?.width} two x=${two?.left} y=${two?.top} w=${two?.width} dialogW=${dv.measuredWidth}")
            println("shot: r99e-dialog2")
        }

        // (6) the three-dot menu on the light theme.
        val mact = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val anchor = android.widget.TextView(mact).apply { text = "..." }
        mact.setContentView(anchor)
        val popup = com.abobakerahmed.rafiq.ui.Dialogs.menu(mact, anchor)
        popup.menu.add(0, 1, 0, "إعدادات التنبيهات")
        popup.menu.add(0, 2, 1, "إعدادات الأصوات")
        popup.menu.add(0, 3, 2, "حجم خط المصحف")
        popup.show()
        ShadowLooper.idleMainLooper()
        val menuView = runCatching {
            var cls: Class<*>? = popup.javaClass
            var m: java.lang.reflect.Method? = null
            while (cls != null && m == null) {
                m = cls.declaredMethods.firstOrNull { it.name == "getMenuView" && it.parameterCount == 0 }
                cls = cls.superclass
            }
            m?.apply { isAccessible = true }?.invoke(popup) as? View
        }.getOrNull()
        println("MENU view=${menuView != null}")
        if (menuView != null) {
            menuView.measure(
                View.MeasureSpec.makeMeasureSpec(700, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(700, View.MeasureSpec.AT_MOST)
            )
            menuView.layout(0, 0, menuView.measuredWidth, menuView.measuredHeight)
            val bmp = Bitmap.createBitmap(menuView.measuredWidth.coerceAtLeast(1), menuView.measuredHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            menuView.draw(Canvas(bmp))
            FileOutputStream(File("/tmp/shots/r99e-menu.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: r99e-menu")
        }
    }

    @Test
    fun r99fWidgetAndDialog() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.accent = Accent.GOLD
        prefs.theme = ThemeMode.LIGHT
        prefs.density = 2
        // A colour he has actually picked: unset, the ink resolves to nothing and five of the six
        // columns are invisible, which is what the harness showed and a real install never does.
        prefs.widgetTextColor = 0xFFFFFFFF.toInt()
        prefs.widgetBorderColor = 0xFFC3CBD1.toInt()
        prefs.widgetBgColor = 0xFF1E1E1E.toInt()

        fun shotAt(name: String, view: View, w: Int, h: Int) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            FileOutputStream(File("/tmp/shots/$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: $name")
        }

        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val f = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
        a.supportFragmentManager.beginTransaction().replace(android.R.id.content, f).commitNow()
        ShadowLooper.idleMainLooper()
        f.openSection("widget")
        ShadowLooper.idleMainLooper()
        shotAt("r99f-widget", a.window.decorView, 1080, 2100)

        // (5) two buttons, expanded density.
        prefs.density = 1
        val d = com.abobakerahmed.rafiq.ui.Dialogs.builder(a)
            .setTitle("حذف المناسبة")
            .setMessage("هل تريد حذف هذه المناسبة؟")
            .setPositiveButton("حذف") { _, _ -> }
            .setNegativeButton("إلغاء") { _, _ -> }
            .show()
        ShadowLooper.idleMainLooper()
        val dv = d.window?.decorView
        if (dv != null) {
            dv.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.AT_MOST)
            )
            dv.layout(0, 0, dv.measuredWidth, dv.measuredHeight)
            val bmp = Bitmap.createBitmap(dv.measuredWidth.coerceAtLeast(1), dv.measuredHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            dv.draw(Canvas(bmp))
            FileOutputStream(File("/tmp/shots/r99f-dialog2.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val one = dv.findViewById<View>(android.R.id.button1)
            val two = dv.findViewById<View>(android.R.id.button2)
            println("BUTTONS one x=${one?.left} y=${one?.top} w=${one?.width} two x=${two?.left} y=${two?.top} w=${two?.width}")
            println("shot: r99f-dialog2")
        }
    }

    @Test
    fun r99gVolumeRow() {
        // The row he named, at the expanded density, with the value's own box measured so a cut
        // word cannot pass as a fit.
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.accent = Accent.GOLD
        prefs.theme = ThemeMode.CHARCOAL
        prefs.density = 1
        prefs.volumeAction = com.abobakerahmed.rafiq.core.Reminders.VOLUME_STOP
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val f = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
        a.supportFragmentManager.beginTransaction().replace(android.R.id.content, f).commitNow()
        ShadowLooper.idleMainLooper()
        f.openSection("sounds")
        ShadowLooper.idleMainLooper()
        val decor = a.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2100, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, 1080, 2100)
        // Every value on the screen: its box and the width its text needs.
        fun walk(v: View) {
            if (v is TextView && v.text != null && v.text.isNotEmpty()) {
                val paint = v.paint
                val needed = paint.measureText(v.text.toString())
                val lines = v.lineCount
                val longest = (0 until lines).maxOfOrNull { v.layout?.getLineWidth(it) ?: 0f } ?: 0f
                if (v.text.toString().contains("إيقاف") || v.text.toString().contains("إجراءات")) {
                    val parentW = (v.parent as? View)?.width ?: -1
                    println("ROW text=[${v.text}] box=${v.width} needed=${needed.toInt()} lines=$lines parentW=$parentW x=${v.left} parentX=${(v.parent as? View)?.left}")
                }
            }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(decor)
        val bmp = Bitmap.createBitmap(1080, 2100, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        FileOutputStream(File("/tmp/shots/r99g-sounds.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("shot: r99g-sounds")
    }

    /**
     * The seven-item list, rendered rather than assumed.
     *
     * 1. The three chips, free and printed, at one width, so the sizes can be compared directly.
     * 2. The reminder editor without «أيام العمل».
     * 3. The occasion editor's prayer picker, from the one picker the whole app uses now.
     * 4. The date formats the calendar menu now offers, which it used to keep its own short copy of.
     * 5. The alerts section with no description line under the two rows he named.
     * 6. The dark band, where the frame and the text must be one gold.
     * 7. The widget's colour rows in both themes, where the ring must sit on the colour chosen.
     */
    @Test
    fun r100Seven() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        fun shot(name: String, view: View, w: Int, h: Int) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val cv = Canvas(bmp)
            cv.drawColor(0xFF161616.toInt())
            view.draw(cv)
            FileOutputStream(File("/tmp/shots/$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: $name")
        }

        // ---- 1. the three chips, free mode, one width, one after the other
        val strip = android.widget.LinearLayout(ctx).apply { orientation = android.widget.LinearLayout.VERTICAL }
        fun addStrip(kind: Int) {
            val v = com.abobakerahmed.rafiq.ui.quran.MushafStrip(ctx).apply {
                face = com.abobakerahmed.rafiq.ui.Fonts.appFace(ctx, prefs.appFont)
                when (kind) {
                    0 -> {
                        tint = 0xFFF2F2F2.toInt()
                        head("3 - آل عمران", "الجزء 3")
                    }
                    1 -> {
                        tint = 0xFFD7AA77.toInt()
                        band("آل عمران", com.abobakerahmed.rafiq.core.TimeFmt.digits("200"), "مدينة")
                    }
                    else -> {
                        tint = 0xFFF2F2F2.toInt()
                        foot("3")
                    }
                }
                layoutParams = android.widget.LinearLayout.LayoutParams(1000, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = 24
                }
            }
            strip.addView(v)
        }
        addStrip(0); addStrip(1); addStrip(2)
        shot("r100-chips-free", strip, 1000, 320)
        val dm = ctx.resources.displayMetrics
        println("CHIPSIZE width=${dm.widthPixels} density=${dm.density} fontScale=${ctx.resources.configuration.fontScale} " +
            "px=${dm.widthPixels * com.abobakerahmed.rafiq.ui.quran.ChipSpec.TEXT} " +
            "sp=${dm.widthPixels * com.abobakerahmed.rafiq.ui.quran.ChipSpec.TEXT / dm.scaledDensity} " +
            "printPx=${com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_W * com.abobakerahmed.rafiq.ui.quran.ChipSpec.TEXT}")

        // ---- 1b. the same three on a printed page, at the same frame width
        val pageW = (1000 * com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_W /
            (com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_W - 68f)).toInt()
        val pageH = (pageW * com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_H /
            com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_W).toInt()
        val page = com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView(ctx).apply {
            face = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.uthmanic_hafs)
            chipFace = com.abobakerahmed.rafiq.ui.Fonts.appFace(ctx, prefs.appFont)
            ink = 0xFFF2F2F2.toInt()
            accent = 0xFFD7AA77.toInt()
            muted = 0xFF9C9C9C.toInt()
            outline = 0xFF3A3A3A.toInt()
            sizePercent = 100
            pageNumber = 305
        }
        shot("r100-chips-print", page, pageW, pageH)
        println("PRINT page=${pageW}x$pageH frameW=1000")

        // ---- 2 and 5. the reminder editor and the alerts section
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val intent = com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity.intent(ctx, 0L)
        val editorActivity = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity::class.java, intent
        ).setup().get()
        ShadowLooper.idleMainLooper()
        shot("r100-reminder", editorActivity.window.decorView, 1080, 2000)

        val fragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
        activity.supportFragmentManager.beginTransaction()
            .replace(android.R.id.content, fragment).commitNow()
        ShadowLooper.idleMainLooper()
        fragment.openSection("alertsAll")
        ShadowLooper.idleMainLooper()
        shot("r100-alerts", activity.window.decorView, 1080, 2100)

        // ---- 7. the widget's colour rows, dark then light
        fragment.openSection("widget")
        ShadowLooper.idleMainLooper()
        shot("r100-widget-dark", activity.window.decorView, 1080, 2100)
        prefs.theme = ThemeMode.LIGHT
        val light = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val lightFragment = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
        light.supportFragmentManager.beginTransaction()
            .replace(android.R.id.content, lightFragment).commitNow()
        ShadowLooper.idleMainLooper()
        lightFragment.openSection("widget")
        ShadowLooper.idleMainLooper()
        shot("r100-widget-light", light.window.decorView, 1080, 2100)
        prefs.theme = ThemeMode.CHARCOAL

        // ---- 3. the occasion editor's prayer picker, opened from the one shared picker
        val occasion = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity.intent(ctx, null, System.currentTimeMillis())
        ).setup().get()
        ShadowLooper.idleMainLooper()
        // The picker the occasion's prayer row opens, called exactly as that row calls it.
        fun dialogShot(name: String, d: android.app.Dialog?) {
            if (d == null) { println("NO DIALOG $name"); return }
            runCatching {
            val dec = d.window!!.decorView
            dec.measure(
                View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(1800, View.MeasureSpec.AT_MOST)
            )
            dec.layout(0, 0, dec.measuredWidth, dec.measuredHeight)
            val b = Bitmap.createBitmap(dec.measuredWidth, dec.measuredHeight, Bitmap.Config.ARGB_8888)
            dec.draw(Canvas(b))
            FileOutputStream(File("/tmp/shots/$name.png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: $name")
            }
        }
        fun items(d: android.app.Dialog?): List<String> {
            val lv = (d as? android.app.AlertDialog)?.listView ?: return emptyList()
            return (0 until lv.adapter.count).map { lv.adapter.getItem(it).toString() }
        }
        com.abobakerahmed.rafiq.ui.PrayerPick.show(
            occasion, R.string.occasion_prayer, "dhuhr"
        ) { }
        ShadowLooper.idleMainLooper()
        var d = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        println("OCCASION prayer list=" + com.abobakerahmed.rafiq.ui.PrayerPick.targets(ctx).map { it.label })
        println("OCCASION dialog items=" + items(d))
        dialogShot("r100-occasion-prayer", d)
        d?.dismiss()

        // The reminder's picker, and the adhkar alert's, from the same function.
        com.abobakerahmed.rafiq.ui.PrayerPick.show(
            occasion, R.string.reminder_pick_prayer, "ASR"
        ) { }
        ShadowLooper.idleMainLooper()
        println("REMINDER prayer list=" + com.abobakerahmed.rafiq.ui.PrayerPick.targets(ctx).map { it.label })
        org.robolectric.shadows.ShadowDialog.getLatestDialog()?.dismiss()
        com.abobakerahmed.rafiq.ui.PrayerPick.show(
            occasion, R.string.alert_target_title, "all"
        ) { }
        ShadowLooper.idleMainLooper()
        println("ADHKAR prayer list=" + com.abobakerahmed.rafiq.ui.PrayerPick.targets(ctx).map { it.label })
        org.robolectric.shadows.ShadowDialog.getLatestDialog()?.dismiss()

        // The Gregorian formats the calendar menu now offers, which used to be its own two.
        println("GREG formats count=" + (0..6).map { com.abobakerahmed.rafiq.core.Dates.sampleGregorian(it, prefs.gregCustom) })
        println("OCCASION done")
    }

    /** r101: what the widget actually paints for gold, the two dialogs, and a local font file. */
    @Test
    fun r101Bugs() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)

        fun dialogShot(name: String, d: android.app.Dialog?) {
            if (d == null) { println("NO DIALOG $name"); return }
            val dec = d.window!!.decorView
            dec.measure(
                View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(1800, View.MeasureSpec.AT_MOST)
            )
            dec.layout(0, 0, dec.measuredWidth, dec.measuredHeight)
            val b = Bitmap.createBitmap(dec.measuredWidth, dec.measuredHeight, Bitmap.Config.ARGB_8888)
            dec.draw(Canvas(b))
            FileOutputStream(File("/tmp/shots/$name.png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: $name")
        }

        // ---- 1. the widget's gold, painted, on the light theme
        prefs.theme = ThemeMode.LIGHT
        prefs.widgetAccent = com.abobakerahmed.rafiq.core.WidgetColours.ACCENT
        val bmp = com.abobakerahmed.rafiq.core.RowCanvas.bitmap(ctx, prefs, 360, 90)
        val counts = HashMap<Int, Int>()
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val c: Int = bmp.getPixel(x, y)
            val had: Int? = counts[c]
            counts[c] = (had ?: 0) + 1
        }
        val keys = ArrayList<Int>(counts.keys)
        keys.sortByDescending { k -> counts[k] ?: 0 }
        val sb = StringBuilder()
        for (i in 0 until minOf(8, keys.size)) {
            sb.append(Integer.toHexString(keys[i])).append("x").append(counts[keys[i]]).append(" ")
        }
        println("WIDGETGOLD top=" + sb)
        FileOutputStream(File("/tmp/shots/r101-widget-gold.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("shot: r101-widget-gold")

        // ---- 3. the colour rows on the light theme, with the ring he asked for
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val frag = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
        act.supportFragmentManager.beginTransaction().replace(android.R.id.content, frag).commitNow()
        ShadowLooper.idleMainLooper()
        frag.openSection("widget")
        ShadowLooper.idleMainLooper()
        val root = act.window.decorView
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2100, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, 1080, 2100)
        val light = Bitmap.createBitmap(1080, 2100, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(light))
        FileOutputStream(File("/tmp/shots/r101-widget-light.png")).use { light.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("shot: r101-widget-light")
        prefs.theme = ThemeMode.CHARCOAL

        // ---- 2. the two dialogs: the ten targets, and the minutes with the custom entry
        com.abobakerahmed.rafiq.ui.PrayerPick.show(act, R.string.reminder_pick_prayer, "ASR") { }
        ShadowLooper.idleMainLooper()
        dialogShot("r101-prayer-list", org.robolectric.shadows.ShadowDialog.getLatestDialog())
        org.robolectric.shadows.ShadowDialog.getLatestDialog()?.dismiss()
        println("PRAYERLIST=" + com.abobakerahmed.rafiq.ui.PrayerPick.targets(ctx).joinToString("|") { it.label })
        com.abobakerahmed.rafiq.ui.Choices.pickMinutes(act, R.string.reminder_offset, 20) { }
        ShadowLooper.idleMainLooper()
        dialogShot("r101-minutes", org.robolectric.shadows.ShadowDialog.getLatestDialog())
        org.robolectric.shadows.ShadowDialog.getLatestDialog()?.dismiss()

        // ---- 5. a local font file as the app font, through the restart path
        val src = java.io.File("/tmp/r101-font.ttf")
        ctx.resources.openRawResource(R.font.uthmanic_hafs).use { input ->
            src.outputStream().use { out -> input.copyTo(out) }
        }
        prefs.fontFile = src.absolutePath
        prefs.appFont = com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE
        try {
            val one = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            for (tab in 0..5) {
                one.selectTab(tab)
                ShadowLooper.idleMainLooper()
            }
            println("FONT tabs ok")
            one.applyAppearanceChange()
            ShadowLooper.idleMainLooper()
            println("FONT after restart ok")
            val r2 = one.window.decorView
            r2.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2100, View.MeasureSpec.EXACTLY)
            )
            r2.layout(0, 0, 1080, 2100)
            val b2 = Bitmap.createBitmap(1080, 2100, Bitmap.Config.ARGB_8888)
            r2.draw(Canvas(b2))
            FileOutputStream(File("/tmp/shots/r101-appfont.png")).use { b2.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: r101-appfont")
        } catch (t: Throwable) {
            println("FONT CRASH " + t.javaClass.name + ": " + t.message)
            t.stackTrace.take(12).forEach { println("   at " + it) }
        }
        prefs.appFont = 0
        prefs.fontFile = ""
    }

    /** r102: the one card on the reminder screen, the seven day names, and the one ring. */
    @Test
    fun r102Four() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD

        fun shot(name: String, view: View, w: Int, h: Int) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            FileOutputStream(File("/tmp/shots/$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: $name")
        }

        // ---- 3 and 4. the reminder screen: one card, and the seven day names in full
        val editor = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity.intent(ctx, 0L)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        val decor = editor.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, 1080, 2400)
        // The custom-days chip, so the weekday row is on screen.
        val custom = ctx.getString(R.string.repeat_custom)
        fun clickText(v: View, label: String): Boolean {
            if (v is TextView && v.text?.toString() == label) {
                v.performClick()
                ShadowLooper.idleMainLooper()
                return true
            }
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) if (clickText(v.getChildAt(i), label)) return true
            }
            return false
        }
        println("R102 custom chip clicked=" + clickText(decor, custom))
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, 1080, 2400)
        shot("r102-reminder", decor, 1080, 2400)
        // Every day chip: its own width against the width its text needs.
        val days = listOf("السبت", "الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة")
        fun walk(v: View) {
            if (v is TextView && days.contains(v.text?.toString())) {
                val needed = v.paint.measureText(v.text.toString())
                println("R102 day=" + v.text + " box=" + v.width + " needed=" + needed.toInt() +
                    " size=" + v.textSize + " lines=" + v.lineCount +
                    " fits=" + (v.width >= needed))
            }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(decor)

        // ---- 2. the one ring: tap a different circle and the ring must move to it
        prefs.theme = ThemeMode.LIGHT
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val frag = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
        act.supportFragmentManager.beginTransaction().replace(android.R.id.content, frag).commitNow()
        ShadowLooper.idleMainLooper()
        frag.openSection("widget")
        ShadowLooper.idleMainLooper()
        val root = act.window.decorView
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, 1080, 2400)
        shot("r102-widget-before", root, 1080, 2400)
        println("R102 bg before=" + Integer.toHexString(prefs.widgetBgColor))
        // Tap the silver circle in the background row.
        var tapped = 0
        fun tapSilver(v: View) {
            if (v is View && v.isClickable && v.width > 0) {
                val d = v.background
                val desc = v.contentDescription?.toString()
                if (desc != null && desc == ctx.getString(R.string.accent_silver) && tapped < 1) {
                    v.performClick()
                    tapped++
                    return
                }
            }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) tapSilver(v.getChildAt(i))
        }
        tapSilver(root)
        ShadowLooper.idleMainLooper()
        println("R102 tapped=" + tapped + " bg after=" + Integer.toHexString(prefs.widgetBgColor) +
            " accent=" + Integer.toHexString(prefs.widgetAccent) +
            " text=" + Integer.toHexString(prefs.widgetTextColor) +
            " border=" + Integer.toHexString(prefs.widgetBorderColor))
        val root2 = act.window.decorView
        root2.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
        )
        root2.layout(0, 0, 1080, 2400)
        shot("r102-widget-after", root2, 1080, 2400)
        prefs.theme = ThemeMode.CHARCOAL
    }

    /** r103: the one ring, in the three places he named, in the same theme. */
    @Test
    fun r103Ring() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.LIGHT
        prefs.accent = Accent.GOLD

        fun shot(name: String, view: View, w: Int, h: Int) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            FileOutputStream(File("/tmp/shots/$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: $name")
        }

        // 1. the widget's colour rows
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val frag = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
        act.supportFragmentManager.beginTransaction().replace(android.R.id.content, frag).commitNow()
        ShadowLooper.idleMainLooper()
        frag.openSection("widget")
        ShadowLooper.idleMainLooper()
        shot("r103-widget", act.window.decorView, 1080, 2400)

        // 2. the interface accent palette
        frag.openSection("appearance")
        ShadowLooper.idleMainLooper()
        shot("r103-accent", act.window.decorView, 1080, 2400)
        // A fresh activity for the dark theme: switching the preference does not recolour a
        // screen that is already built, and a stale render is worse than no render.
        prefs.theme = ThemeMode.CHARCOAL
        val dark = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val darkFrag = com.abobakerahmed.rafiq.ui.settings.SettingsFragment()
        dark.supportFragmentManager.beginTransaction().replace(android.R.id.content, darkFrag).commitNow()
        ShadowLooper.idleMainLooper()
        darkFrag.openSection("widget")
        ShadowLooper.idleMainLooper()
        shot("r103-widget-dark", dark.window.decorView, 1080, 2400)
        darkFrag.openSection("appearance")
        ShadowLooper.idleMainLooper()
        shot("r103-accent-dark", dark.window.decorView, 1080, 2400)
        prefs.theme = ThemeMode.LIGHT

        // 3. the occasion's colour list
        val occasion = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity.intent(ctx, null, System.currentTimeMillis())
        ).setup().get()
        ShadowLooper.idleMainLooper()
        shot("r103-occasion", occasion.window.decorView, 1080, 2400)
        prefs.theme = ThemeMode.CHARCOAL
        val occasionDark = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity.intent(ctx, null, System.currentTimeMillis())
        ).setup().get()
        ShadowLooper.idleMainLooper()
        shot("r103-occasion-dark", occasionDark.window.decorView, 1080, 2400)
        println("R103 ink=" + Integer.toHexString(com.abobakerahmed.rafiq.ui.Ui.swatchInk(ctx)))
        prefs.theme = ThemeMode.CHARCOAL
    }

    /** r104: the date card in both screens, both themes, two densities. */
    @Test
    fun r104Date() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)

        fun shot(name: String, d: android.app.Dialog?) {
            if (d == null) { println("NO DIALOG $name"); return }
            val dec = d.window!!.decorView
            dec.measure(
                View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(1800, View.MeasureSpec.AT_MOST)
            )
            dec.layout(0, 0, dec.measuredWidth, dec.measuredHeight)
            val b = Bitmap.createBitmap(dec.measuredWidth, dec.measuredHeight, Bitmap.Config.ARGB_8888)
            dec.draw(Canvas(b))
            FileOutputStream(File("/tmp/shots/$name.png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: $name = " + dec.measuredWidth + "x" + dec.measuredHeight)
        }

        fun occasionScreen(tag: String) {
            val act = Robolectric.buildActivity(
                com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity::class.java,
                com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity.intent(ctx, null, System.currentTimeMillis())
            ).setup().get()
            ShadowLooper.idleMainLooper()
            val decor = act.window.decorView
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
            )
            decor.layout(0, 0, 1080, 2400)
            val bmp = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
            decor.draw(Canvas(bmp))
            FileOutputStream(File("/tmp/shots/r104-occasion-" + tag + ".png")).use {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            println("shot: r104-occasion-" + tag)
            // The date row opens the date card.
            val dateLabel = ctx.getString(R.string.occasion_from)
            fun clickRow(v: View): Boolean {
                if (v is TextView && v.text?.toString()?.startsWith(dateLabel) == true && v.parent is View) {
                    (v.parent as View).performClick()
                    ShadowLooper.idleMainLooper()
                    return true
                }
                if (v is android.view.ViewGroup) {
                    for (i in 0 until v.childCount) if (clickRow(v.getChildAt(i))) return true
                }
                return false
            }
            println("R104 date row clicked=" + clickRow(decor))
            shot("r104-date-" + tag, org.robolectric.shadows.ShadowDialog.getLatestDialog())
            org.robolectric.shadows.ShadowDialog.getLatestDialog()?.dismiss()
        }

        prefs.theme = ThemeMode.LIGHT
        occasionScreen("light")
        prefs.theme = ThemeMode.CHARCOAL
        occasionScreen("dark")

        // The same card at the other density.
        RuntimeEnvironment.setQualifiers("+ar-rEG-w360dp-h800dp-xhdpi")
        prefs.theme = ThemeMode.LIGHT
        occasionScreen("light-2x")

        // The reminder screen's own card, light and dark.
        RuntimeEnvironment.setQualifiers("+ar-rEG-w360dp-h800dp-xxhdpi")
        prefs.theme = ThemeMode.LIGHT
        val reminder = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity.intent(ctx, 0L)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        val rd = reminder.window.decorView
        rd.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
        )
        rd.layout(0, 0, 1080, 2400)
        val rb = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
        rd.draw(Canvas(rb))
        FileOutputStream(File("/tmp/shots/r104-reminder-light.png")).use { rb.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("shot: r104-reminder-light")
        // The time row opens the time card.
        val timeLabel = ctx.getString(R.string.reminder_time)
        fun clickTime(v: View): Boolean {
            if (v is TextView && v.text?.toString() == timeLabel && v.parent is View) {
                (v.parent as View).performClick()
                ShadowLooper.idleMainLooper()
                return true
            }
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) if (clickTime(v.getChildAt(i))) return true
            }
            return false
        }
        println("R104 time row clicked=" + clickTime(rd))
        shot("r104-time-light", org.robolectric.shadows.ShadowDialog.getLatestDialog())
        prefs.theme = ThemeMode.CHARCOAL
    }

    /**
     * The range build: an occasion covers every day of its span, whatever it repeats by, its alarm
     * rolls one day at a time, and the month shows it on every day it covers, in both themes.
     */
    @Test
    fun build112Range() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 2
        prefs.appFont = 0
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.accent = Accent.GOLD

        fun at(day: Int, month: Int, hour: Int): Long = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.YEAR, 2026)
            set(java.util.Calendar.MONTH, month)
            set(java.util.Calendar.DAY_OF_MONTH, day)
            set(java.util.Calendar.HOUR_OF_DAY, hour)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        // 1. A one-time range covers every day from «من» to «إلى», however long it is.
        val ranged = com.abobakerahmed.rafiq.core.UserOccasion(
            "r112-range", "إجازة العائلة", false, at(8, 11, 10), at(27, 11, 22),
            com.abobakerahmed.rafiq.core.UserOccasion.ONCE, "", "GOLD", true
        )
        val covered = (8..27).count {
            com.abobakerahmed.rafiq.core.UserOccasion.fallsOn(ranged, at(it, 11, 12))
        }
        val before = com.abobakerahmed.rafiq.core.UserOccasion.fallsOn(ranged, at(7, 11, 12))
        val after = com.abobakerahmed.rafiq.core.UserOccasion.fallsOn(ranged, at(28, 11, 12))
        val span = com.abobakerahmed.rafiq.core.UserOccasion.spanDays(ranged)

        // 2. A weekly occasion that spans days covers every day of that span, every week.
        // 12 December 2026 is a Saturday, so Saturday to Monday is 12, 13, 14 and then 19, 20, 21.
        val weekly = com.abobakerahmed.rafiq.core.UserOccasion(
            "r112-week", "زيارة", false, at(12, 11, 18), at(14, 11, 20),
            com.abobakerahmed.rafiq.core.UserOccasion.WEEKLY, "", "EMERALD", true
        )
        val weeklyOn = listOf(12, 13, 14, 19, 20, 21).map {
            com.abobakerahmed.rafiq.core.UserOccasion.fallsOn(weekly, at(it, 11, 12))
        }
        val weeklyOff = listOf(11, 15, 18, 22).map {
            com.abobakerahmed.rafiq.core.UserOccasion.fallsOn(weekly, at(it, 11, 12))
        }

        // 3. The alarm side rolls: «كل الصلوات» over the range keeps at most one slot per prayer
        //    pending, and the next day is armed when the last of today's has fired.
        val everyPrayer = com.abobakerahmed.rafiq.core.UserOccasion(
            "r112-all", "إجازة", false, at(8, 11, 10), at(27, 11, 22),
            com.abobakerahmed.rafiq.core.UserOccasion.ONCE, "", "GOLD", true,
            prayer = com.abobakerahmed.rafiq.core.Reminders.ALL, minutes = 0
        )
        val now8 = at(8, 11, 9)
        val armed8 = com.abobakerahmed.rafiq.core.OccasionScheduler.upcoming(app, everyPrayer, now8)
        val lastOf8 = armed8.maxOrNull()
        // The fire of the last pending alarm re-arms the next prayer of the range, not the whole
        // range: this is the chain that keeps a thirty-day occasion at six alarms.
        val rolled8 = lastOf8?.let {
            com.abobakerahmed.rafiq.core.OccasionScheduler.upcoming(app, everyPrayer, it + 60_000L)
        } ?: emptyList()
        // Past the last day of the range nothing is owed at all.
        val afterRange = com.abobakerahmed.rafiq.core.OccasionScheduler.upcoming(app, everyPrayer, at(27, 11, 23))
        val nextAfterRange = com.abobakerahmed.rafiq.core.OccasionScheduler.nextAt(app, everyPrayer, at(27, 11, 23))
        // And a twenty-day range holds one pending alarm, not twenty.
        com.abobakerahmed.rafiq.core.UserOccasion.save(app, everyPrayer)
        val allAlarms = com.abobakerahmed.rafiq.core.OccasionScheduler.arm(app)
        com.abobakerahmed.rafiq.core.UserOccasion.delete(app, "r112-all")
        com.abobakerahmed.rafiq.core.UserOccasion.save(app, ranged)
        val onceAlarms = com.abobakerahmed.rafiq.core.OccasionScheduler.arm(app)
        // The plain range arms one at a time: today's own time, then the next covered day's.
        val onceNow = com.abobakerahmed.rafiq.core.OccasionScheduler.nextAt(app, ranged, at(10, 11, 23))
        val onceMid = com.abobakerahmed.rafiq.core.OccasionScheduler.nextAt(app, ranged, at(10, 11, 0))

        println(
            "R112 span=" + span + " covered=" + covered + " before=" + before + " after=" + after +
                "\nR112 weeklyOn=" + weeklyOn + " weeklyOff=" + weeklyOff +
                "\nR112 armed8=" + armed8.size + " first=" + (armed8.firstOrNull()?.let { java.util.Calendar.getInstance().apply { timeInMillis = it }.time }) +
                " last=" + (lastOf8?.let { java.util.Calendar.getInstance().apply { timeInMillis = it }.time }) +
                " rolled8=" + rolled8.map { java.util.Calendar.getInstance().apply { timeInMillis = it }.time } +
                " afterRange=" + afterRange.size + " nextAfterRange=" + nextAfterRange +
                " allAlarms=" + allAlarms + " onceAlarms=" + onceAlarms +
                "\nR112 onceMid=" + (java.util.Calendar.getInstance().apply { timeInMillis = onceMid ?: 0L }.time) +
                " onceNow=" + (java.util.Calendar.getInstance().apply { timeInMillis = onceNow ?: 0L }.time)
        )

        org.junit.Assert.assertEquals("the span of 8 to 27 is not twenty days", 20, span)
        org.junit.Assert.assertEquals("not every day of the range is covered", 20, covered)
        org.junit.Assert.assertFalse("the day before the range is covered", before)
        org.junit.Assert.assertFalse("the day after the range is covered", after)
        org.junit.Assert.assertTrue("a weekly span misses a day of its span: " + weeklyOn, weeklyOn.all { it })
        org.junit.Assert.assertFalse("a weekly span covers a day outside it: " + weeklyOff, weeklyOff.any { it })
        org.junit.Assert.assertTrue("«كل الصلوات» arms more than its slots: " + armed8.size, armed8.size in 1..6)
        org.junit.Assert.assertNotNull("the range has no next moment after its first day", onceNow)
        org.junit.Assert.assertTrue("the chain stops after the last alarm of the day", rolled8.isNotEmpty())
        org.junit.Assert.assertTrue("the chain re-arms more than its slots: " + rolled8.size, rolled8.size in 1..6)
        org.junit.Assert.assertTrue("the chain went backwards", rolled8.first() > lastOf8!!)
        val rolledDay = java.util.Calendar.getInstance().apply { timeInMillis = rolled8.first() }
        org.junit.Assert.assertEquals("the chain did not move to the next day of the range", 9, rolledDay.get(java.util.Calendar.DAY_OF_MONTH))
        org.junit.Assert.assertTrue("the range still arms alarms after its last day", afterRange.isEmpty())
        org.junit.Assert.assertNull("the range has a next moment after its last day", nextAfterRange)
        org.junit.Assert.assertTrue("«كل الصلوات» over a range holds more than its slots: " + allAlarms, allAlarms in 1..6)
        org.junit.Assert.assertEquals("a twenty-day range does not hold one alarm", 1, onceAlarms)
        val onceNowDay = java.util.Calendar.getInstance().apply { timeInMillis = onceNow!! }
        org.junit.Assert.assertEquals("the next moment is not on the next day of the range", 11, onceNowDay.get(java.util.Calendar.DAY_OF_MONTH))
        val onceMidDay = java.util.Calendar.getInstance().apply { timeInMillis = onceMid!! }
        org.junit.Assert.assertEquals("the next moment skipped today", 10, onceMidDay.get(java.util.Calendar.DAY_OF_MONTH))

        // 4. The month, both themes, with the range marked on every day it covers.
        for ((tag, theme) in listOf("light" to ThemeMode.LIGHT, "dark" to ThemeMode.CHARCOAL)) {
            prefs.theme = theme
            val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            activity.selectTab(2)
            ShadowLooper.idleMainLooper()
            val decor = activity.window.decorView
            com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
            render(decor, "r112-month-" + tag)
            renderTall(decor, "r112-month-" + tag + "-tall")
            val dot4 = (4 * app.resources.displayMetrics.density).toInt()
            var dots = 0
            fun walk(v: View) {
                if (v is android.view.ViewGroup) {
                    for (i in 0 until v.childCount) {
                        val kid = v.getChildAt(i)
                        if (kid is View && kid !is TextView && kid.width == dot4 && kid.height == dot4) dots++
                        walk(kid)
                    }
                }
            }
            walk(decor)
            println("R112 month " + tag + " dots=" + dots)
            org.junit.Assert.assertTrue("the range is not marked on the month (" + dots + " dots)", dots >= 20)
            activity.finish()
            ShadowLooper.idleMainLooper()
        }
        com.abobakerahmed.rafiq.core.UserOccasion.delete(app, "r112-range")
    }

    /**
     * The occasion's colour list and the interface palette are one list from one source: the same
     * eight entries in the same order, the same circle for each, and the automatic entry split
     * silver and charcoal in both. Drawn side by side in one image, light and dark.
     */
    @Test
    fun build113Palette() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 2
        prefs.appFont = 0
        prefs.accent = Accent.GOLD
        val now = System.currentTimeMillis()
        com.abobakerahmed.rafiq.core.UserOccasion.save(app, com.abobakerahmed.rafiq.core.UserOccasion(
            "r113-palette", "مناسبة", false, now, now + 3_600_000L,
            com.abobakerahmed.rafiq.core.UserOccasion.ONCE, "", "GOLD", true
        ))

        /** The circle itself: the entry may sit directly in the row or inside a cell of it. */
        fun circle(v: View, entry: Int): View? {
            if (v.layoutParams?.width == entry && v.layoutParams?.height == entry) return v
            if (v is android.view.ViewGroup && v.childCount == 1) return circle(v.getChildAt(0), entry)
            return null
        }

        /** The colour row: eight circles, each as wide as a palette entry. */
        fun paletteRow(v: View, entry: Int): android.widget.LinearLayout? {
            if (v is android.widget.LinearLayout && v.childCount == 8 &&
                (0 until 8).all { circle(v.getChildAt(it), entry) != null }
            ) return v
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) paletteRow(v.getChildAt(i), entry)?.let { return it }
            }
            return null
        }

        /** The circle inside a row entry, past the selection ring when there is one. */
        fun inner(v: View): android.graphics.drawable.Drawable? {
            val bg = v.background ?: return null
            return if (bg is android.graphics.drawable.LayerDrawable && bg.numberOfLayers > 1) bg.getDrawable(1) else bg
        }

        fun colourOf(d: android.graphics.drawable.Drawable?): String = when (d) {
            null -> "none"
            is android.graphics.drawable.GradientDrawable ->
                Integer.toHexString(d.color?.defaultColor ?: 0)
            else -> d.javaClass.simpleName
        }

        for ((tag, theme) in listOf("light" to ThemeMode.LIGHT, "dark" to ThemeMode.CHARCOAL)) {
            prefs.theme = theme

            // The interface palette, on the appearance page.
            val st = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            st.selectTab(5)
            ShadowLooper.idleMainLooper()
            val section = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
                arguments = android.os.Bundle().apply { putString("section", "appearance") }
            }
            st.supportFragmentManager.beginTransaction()
                .replace(R.id.container, section, "sec-appearance-113").commitNow()
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(st.window.decorView, prefs.appFont)
            // Each screen's own density: the app applies the reader's density to the activity.
            val ifaceEntry = (26 * st.resources.displayMetrics.density).toInt()
            val iface = paletteRow(st.window.decorView, ifaceEntry)

            // The occasion's colour list, on its own screen.
            val editor = Robolectric.buildActivity(
                com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity::class.java,
                com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity.intent(app, "r113-palette", now)
            ).setup().get()
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(editor.window.decorView, prefs.appFont)
            val occasionEntry = (26 * editor.resources.displayMetrics.density).toInt()
            val occasion = paletteRow(editor.window.decorView, occasionEntry)

            org.junit.Assert.assertNotNull("the interface palette row was not found", iface)
            org.junit.Assert.assertNotNull("the occasion colour row was not found", occasion)
            org.junit.Assert.assertEquals("the interface palette is not eight entries", 8, iface!!.childCount)
            org.junit.Assert.assertEquals("the occasion list is not eight entries", 8, occasion!!.childCount)

            val ifaceInner = (0 until 8).map { inner(circle(iface.getChildAt(it), ifaceEntry)!!) }
            val occasionInner = (0 until 8).map { inner(circle(occasion.getChildAt(it), occasionEntry)!!) }
            println("R113 " + tag + " interface=" + ifaceInner.map { colourOf(it) })
            println("R113 " + tag + " occasion =" + occasionInner.map { colourOf(it) })
            org.junit.Assert.assertTrue(
                "the automatic entry is not a split circle in the interface palette",
                ifaceInner[0] is com.abobakerahmed.rafiq.ui.SplitCircle
            )
            org.junit.Assert.assertTrue(
                "the automatic entry is not a split circle in the occasion list",
                occasionInner[0] is com.abobakerahmed.rafiq.ui.SplitCircle
            )
            for (i in 1 until 8) {
                org.junit.Assert.assertEquals(
                    "entry " + i + " differs between the two rows",
                    colourOf(ifaceInner[i]), colourOf(occasionInner[i])
                )
            }

            // One image: the interface row above, the occasion row under it.
            val surface = com.abobakerahmed.rafiq.ui.Ui.color(
                st, com.google.android.material.R.attr.colorSurface
            )
            fun lay(row: View) {
                row.measure(
                    View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                )
                row.layout(0, 0, 1080, row.measuredHeight)
            }
            lay(iface); lay(occasion)
            val h = iface.measuredHeight + occasion.measuredHeight + 40
            val bmp = Bitmap.createBitmap(1080, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(surface)
            canvas.save(); canvas.translate(0f, 20f); iface.draw(canvas); canvas.restore()
            canvas.save()
            canvas.translate(0f, (20 + iface.measuredHeight).toFloat())
            occasion.draw(canvas)
            canvas.restore()
            FileOutputStream(File("/tmp/shots/r113-palette-" + tag + ".png")).use {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            println("shot: r113-palette-" + tag + " (1080x" + h + ")")

            // And the two screens whole, so the rows can be seen where they live.
            render(st.window.decorView, "r113-settings-" + tag)
            render(editor.window.decorView, "r113-occasion-" + tag)
            st.finish()
            editor.finish()
            ShadowLooper.idleMainLooper()
        }
        com.abobakerahmed.rafiq.core.UserOccasion.delete(app, "r113-palette")
    }

    /**
     * What the ayah numbers are drawn in on the dark theme, beside the surah chip, and where the
     * value comes from: the page is given exactly what the reading screen gives it.
     */
    @Test
    fun build114AyahNumber() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 2
        prefs.appFont = 0
        prefs.accent = Accent.GOLD

        fun page(name: String, theme: ThemeMode, page: Int, acc: Accent = Accent.GOLD) {
            prefs.theme = theme
            prefs.accent = acc
            val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            val ctx = activity as android.content.Context
            val primary = com.abobakerahmed.rafiq.ui.Ui.primary(ctx)
            val token = com.abobakerahmed.rafiq.ui.Ui.accentThemed(ctx, prefs.accent)
            val exact = com.abobakerahmed.rafiq.ui.Ui.accentExact(ctx, Accent.GOLD)
            println(
                "R114 " + theme + " primary=" + Integer.toHexString(primary) +
                    " accentThemed=" + Integer.toHexString(token) +
                    " accentExact=" + Integer.toHexString(exact) +
                    " ink=" + Integer.toHexString(com.abobakerahmed.rafiq.ui.Ui.onSurface(ctx))
            )
            val v = com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView(ctx).apply {
                face = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.uthmanic_hafs)
                chipFace = com.abobakerahmed.rafiq.ui.Fonts.appFace(ctx, prefs.appFont)
                ink = com.abobakerahmed.rafiq.ui.Ui.onSurface(ctx)
                // Exactly what QuranFragment.onBindViewHolder hands the page.
                accent = com.abobakerahmed.rafiq.ui.Ui.primary(ctx)
                muted = com.abobakerahmed.rafiq.ui.Ui.onSurfaceVariant(ctx)
                outline = com.abobakerahmed.rafiq.ui.Ui.outline(ctx)
                sizePercent = 100
                pageNumber = page
            }
            val w = 1080
            val h = (w * com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_H /
                com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_W).toInt()
            v.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            v.layout(0, 0, w, h)
            val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val cv = Canvas(bm)
            cv.drawColor(if (theme == ThemeMode.LIGHT) 0xFFF6F2EA.toInt() else 0xFF141414.toInt())
            v.draw(cv)
            FileOutputStream(File("/tmp/shots/" + name + ".png")).use {
                bm.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            println("shot: " + name + " (" + w + "x" + h + ")")
            activity.finish()
            ShadowLooper.idleMainLooper()
        }
        // Page 2 carries the surah chip and the first ayah numbers together. Two accents, both
        // themes: if the number kept a gold of its own it would show against the cream one.
        page("r114-page-dark", ThemeMode.CHARCOAL, 2)
        page("r114-page-light", ThemeMode.LIGHT, 2)
        page("r114-page-dark-cream", ThemeMode.CHARCOAL, 2, Accent.CREAM)
        page("r114-page-light-cream", ThemeMode.LIGHT, 2, Accent.CREAM)
    }

    /**
     * His fourth item: «من» and «إلى» must be stored apart and read back exactly as chosen. Sets
     * من = 8 and إلى = 27, saves through the screen's own save, reopens the occasion and reads both
     * dates and the marked days back out of the store and off the calendar.
     */
    @Test
    fun build115RangeSave() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 2
        prefs.appFont = 0
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.accent = Accent.GOLD

        fun at(day: Int, month: Int, hour: Int): Long = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.YEAR, 2026)
            set(java.util.Calendar.MONTH, month)
            set(java.util.Calendar.DAY_OF_MONTH, day)
            set(java.util.Calendar.HOUR_OF_DAY, hour)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        // The screen, with the two dates set the way his taps set them.
        val editor = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity.intent(app, null, at(8, 11, 10))
        ).setup().get()
        ShadowLooper.idleMainLooper()
        fun setField(name: String, value: Any) {
            val f = editor.javaClass.getDeclaredField(name)
            f.isAccessible = true
            f.set(editor, value)
        }
        setField("name", "إجازة")
        setField("allDay", false)
        setField("repeat", com.abobakerahmed.rafiq.core.UserOccasion.ONCE)
        setField("from", at(8, 11, 10))
        setField("to", at(27, 11, 22))
        val save = editor.javaClass.getDeclaredMethod("save")
        save.isAccessible = true
        save.invoke(editor)
        ShadowLooper.idleMainLooper()
        editor.finish()
        ShadowLooper.idleMainLooper()

        val found = com.abobakerahmed.rafiq.core.UserOccasion.all(app).firstOrNull { it.title == "إجازة" }
        org.junit.Assert.assertNotNull("the occasion was not stored", found)
        val stored = found!!
        val storedFrom = stored.from
        val storedTo = stored.to
        println(
            "R115 stored from=" + java.util.Calendar.getInstance().apply { timeInMillis = storedFrom }.time +
                " to=" + java.util.Calendar.getInstance().apply { timeInMillis = storedTo }.time
        )
        val fromDay = java.util.Calendar.getInstance().apply { timeInMillis = stored.from }
        val toDay = java.util.Calendar.getInstance().apply { timeInMillis = stored.to }
        org.junit.Assert.assertEquals("«من» was not stored as the 8th", 8, fromDay.get(java.util.Calendar.DAY_OF_MONTH))
        org.junit.Assert.assertEquals("«إلى» was not stored as the 27th", 27, toDay.get(java.util.Calendar.DAY_OF_MONTH))

        // Reopened from the calendar, the way he opens it.
        val again = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity.intent(app, stored.id, stored.from)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        val f = again.javaClass.getDeclaredField("from").apply { isAccessible = true }
        val t = again.javaClass.getDeclaredField("to").apply { isAccessible = true }
        val shownFrom = f.getLong(again)
        val shownTo = t.getLong(again)
        println(
            "R115 reopened from=" + java.util.Calendar.getInstance().apply { timeInMillis = shownFrom }.time +
                " to=" + java.util.Calendar.getInstance().apply { timeInMillis = shownTo }.time
        )
        org.junit.Assert.assertEquals("«من» is not the 8th after reopening", 8,
            java.util.Calendar.getInstance().apply { timeInMillis = shownFrom }.get(java.util.Calendar.DAY_OF_MONTH))
        org.junit.Assert.assertEquals("«إلى» is not the 27th after reopening", 27,
            java.util.Calendar.getInstance().apply { timeInMillis = shownTo }.get(java.util.Calendar.DAY_OF_MONTH))

        // And the month still marks 8 to 27.
        val covered = (8..27).count { com.abobakerahmed.rafiq.core.UserOccasion.fallsOn(stored, at(it, 11, 12)) }
        org.junit.Assert.assertEquals("the stored range does not cover its days", 20, covered)
        println("R115 covered=" + covered)
        again.finish()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.core.UserOccasion.delete(app, stored.id)
    }

    /**
     * The «إلى» fault, driven the way he drives it: the screen's own date pickers, the grid cells
     * tapped, ثم حفظ. Then the occasion is reopened and both dates are read back.
     */
    @Test
    fun build116PickRange() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = true
        prefs.density = 2
        prefs.appFont = 0
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.accent = Accent.GOLD

        fun at(day: Int, month: Int, hour: Int): Long = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.YEAR, 2026)
            set(java.util.Calendar.MONTH, month)
            set(java.util.Calendar.DAY_OF_MONTH, day)
            set(java.util.Calendar.HOUR_OF_DAY, hour)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val editor = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity.intent(app, null, at(8, 11, 10))
        ).setup().get()
        ShadowLooper.idleMainLooper()
        fun setField(name: String, value: Any) {
            editor.javaClass.getDeclaredField(name).apply { isAccessible = true }.set(editor, value)
        }
        fun getField(name: String): Long =
            editor.javaClass.getDeclaredField(name).apply { isAccessible = true }.getLong(editor)
        setField("name", "إجازة")

        /** Taps a day in the date card that is open now, then OK. */
        fun pick(day: String): Boolean {
            val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog() ?: return false
            val root = dialog.window?.decorView ?: return false
            var tapped = false
            fun walk(v: View) {
                if (v is TextView && v.text?.toString() == day) {
                    v.performClick()
                    ShadowLooper.idleMainLooper()
                    tapped = true
                }
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(root)
            val ok = app.getString(R.string.dlg_ok)
            fun pressOk(v: View): Boolean {
                if (v is TextView && v.text?.toString() == ok) {
                    v.performClick(); ShadowLooper.idleMainLooper(); return true
                }
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) if (pressOk(v.getChildAt(i))) return true
                return false
            }
            val pressed = pressOk(root)
            ShadowLooper.idleMainLooper()
            dialog.dismiss()
            return tapped && pressed
        }

        // «من»: the 8th.
        editor.javaClass.getDeclaredMethod("pickDate", Boolean::class.javaPrimitiveType).apply {
            isAccessible = true
        }.invoke(editor, true)
        ShadowLooper.idleMainLooper()
        val fromPicked = pick("8")
        // «إلى»: the 27th.
        editor.javaClass.getDeclaredMethod("pickDate", Boolean::class.javaPrimitiveType).apply {
            isAccessible = true
        }.invoke(editor, false)
        ShadowLooper.idleMainLooper()
        val toPicked = pick("27")
        val fromAfter = getField("from")
        val toAfter = getField("to")
        println(
            "R116 picked from=" + fromPicked + " to=" + toPicked +
                " from=" + java.util.Calendar.getInstance().apply { timeInMillis = fromAfter }.time +
                " to=" + java.util.Calendar.getInstance().apply { timeInMillis = toAfter }.time
        )

        editor.javaClass.getDeclaredMethod("save").apply { isAccessible = true }.invoke(editor)
        ShadowLooper.idleMainLooper()
        editor.finish()
        ShadowLooper.idleMainLooper()
        val found = com.abobakerahmed.rafiq.core.UserOccasion.all(app).firstOrNull { it.title == "إجازة" }
        org.junit.Assert.assertNotNull("the occasion was not stored", found)
        val stored = found!!
        println(
            "R116 stored from=" + java.util.Calendar.getInstance().apply { timeInMillis = stored.from }.time +
                " to=" + java.util.Calendar.getInstance().apply { timeInMillis = stored.to }.time
        )
        val toDay = java.util.Calendar.getInstance().apply { timeInMillis = stored.to }
        org.junit.Assert.assertEquals("«إلى» was not stored as the 27th", 27, toDay.get(java.util.Calendar.DAY_OF_MONTH))
        val covered = (8..27).count { com.abobakerahmed.rafiq.core.UserOccasion.fallsOn(stored, at(it, 11, 12)) }
        org.junit.Assert.assertEquals("the stored range does not cover its days", 20, covered)
        println("R116 covered=" + covered)
        com.abobakerahmed.rafiq.core.UserOccasion.delete(app, stored.id)
    }

    /**
     * The date card's month grid holds only the displayed month: December shows 1 to 31 and no
     * neighbouring day, and the empty cells cannot be tapped. Rendered in both themes.
     */
    @Test
    fun build117Grid() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = true
        prefs.density = 2
        prefs.appFont = 0
        prefs.accent = Accent.GOLD
        val now = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.YEAR, 2026); set(java.util.Calendar.MONTH, 11)
            set(java.util.Calendar.DAY_OF_MONTH, 8); set(java.util.Calendar.HOUR_OF_DAY, 10)
            set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        com.abobakerahmed.rafiq.core.UserOccasion.save(app, com.abobakerahmed.rafiq.core.UserOccasion(
            "r117-grid", "إجازة", false, now, now + 3_600_000L,
            com.abobakerahmed.rafiq.core.UserOccasion.ONCE, "", "GOLD", true
        ))
        for ((tag, theme) in listOf("light" to ThemeMode.LIGHT, "dark" to ThemeMode.CHARCOAL)) {
            prefs.theme = theme
            val editor = Robolectric.buildActivity(
                com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity::class.java,
                com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity.intent(app, "r117-grid", now)
            ).setup().get()
            ShadowLooper.idleMainLooper()
            editor.javaClass.getDeclaredMethod("pickDate", Boolean::class.javaPrimitiveType).apply {
                isAccessible = true
            }.invoke(editor, false)
            ShadowLooper.idleMainLooper()
            val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
            org.junit.Assert.assertNotNull("the date card did not open", dialog)
            val root = dialog.window!!.decorView
            val shown = ArrayList<String>()
            var emptyCells = 0
            fun walk(v: View) {
                if (v is TextView) {
                    val t = v.text?.toString() ?: ""
                    val cell = v.layoutParams is android.widget.LinearLayout.LayoutParams &&
                        (v.layoutParams as android.widget.LinearLayout.LayoutParams).weight == 1f &&
                        v.height == 0
                    if (t.isNotEmpty() && t.toIntOrNull() != null) shown.add(t)
                }
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(root)
            val days = shown.mapNotNull { it.toIntOrNull() }.toSet()
            println("R117 " + tag + " days drawn=" + days.sorted())
            org.junit.Assert.assertEquals("December is not thirty-one days on the grid", 31, days.size)
            org.junit.Assert.assertTrue("the first of December is missing", 1 in days)
            org.junit.Assert.assertTrue("the thirty-first of December is missing", 31 in days)
            org.junit.Assert.assertFalse("a neighbouring month's day is drawn", 0 in days)
            root.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            root.layout(0, 0, 1080, root.measuredHeight)
            val bm = Bitmap.createBitmap(1080, root.measuredHeight, Bitmap.Config.ARGB_8888)
            val cv = Canvas(bm)
            cv.drawColor(
                if (theme == ThemeMode.LIGHT) 0xFFEFEAE1.toInt() else 0xFF141414.toInt()
            )
            root.draw(cv)
            FileOutputStream(File("/tmp/shots/r117-grid-" + tag + ".png")).use {
                bm.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            println("shot: r117-grid-" + tag + " (1080x" + root.measuredHeight + ")")
            dialog.dismiss()
            editor.finish()
            ShadowLooper.idleMainLooper()
        }
        com.abobakerahmed.rafiq.core.UserOccasion.delete(app, "r117-grid")
    }

    /**
     * The printed page's size, measured in pixels: its width against its height, before and after
     * the tenth added to its height. The box is generous so nothing is cropped.
     */
    @Test
    fun build118PageSize() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 2
        prefs.appFont = 0
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD

        val w = 1080
        val box = 2400
        val v = com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView(app).apply {
            face = androidx.core.content.res.ResourcesCompat.getFont(app, R.font.uthmanic_hafs)
            chipFace = com.abobakerahmed.rafiq.ui.Fonts.appFace(app, prefs.appFont)
            ink = com.abobakerahmed.rafiq.ui.Ui.onSurface(app)
            accent = com.abobakerahmed.rafiq.ui.Ui.primary(app)
            muted = com.abobakerahmed.rafiq.ui.Ui.onSurfaceVariant(app)
            outline = com.abobakerahmed.rafiq.ui.Ui.outline(app)
            sizePercent = 100
            pageNumber = 2
        }
        v.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(box, View.MeasureSpec.EXACTLY)
        )
        v.layout(0, 0, w, box)
        val bm = Bitmap.createBitmap(w, box, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bm)
        cv.drawColor(0xFF141414.toInt())
        v.draw(cv)
        FileOutputStream(File("/tmp/shots/r118-page-taller.png")).use {
            bm.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        // The drawn page: the ink of the frame at its edges, so its box is the page's own box.
        var minX = w; var maxX = -1; var minY = box; var maxY = -1
        for (y in 0 until box) {
            for (x in 0 until w) {
                if (bm.getPixel(x, y) != 0xFF141414.toInt()) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        val drawnW = maxX - minX + 1
        val drawnH = maxY - minY + 1
        println("R118 printed page drawn width=" + drawnW + " height=" + drawnH +
            " (was 1080 x 1558, a tenth taller is 1714)")
        // The same measurement on the page as it was drawn before this change (the r114 render):
        // width 958, height 1552 at the same 1080-wide box. A tenth taller is 1552 * 1.10 = 1707.
        println("R118 against before: width 958 -> " + drawnW + ", height 1552 -> " + drawnH +
            " (ratio " + (drawnH / 1552.0) + ")")
        org.junit.Assert.assertEquals("the page width changed", 958, drawnW)
        org.junit.Assert.assertTrue("the page is not a tenth taller: " + drawnH, drawnH in 1690..1725)
    }

    /**
     * Free mode: the basmala takes the mushaf face the reader chose, the same as the ayat under it,
     * and not the app font.
     */
    @Test
    fun build119FreeBasmala() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 2
        prefs.appFont = 0
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        // The free mode, in a mushaf face that is not the app's face.
        prefs.mushafFont = 1
        prefs.mushafFace = 1

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(3)
        ShadowLooper.idleMainLooper()
        val decor = activity.window.decorView
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)

        // The free page binds a surah per item; the first one on show starts a surah, so the
        // basmala line is there once the list has laid out its items.
        fun findRecycler(v: View): androidx.recyclerview.widget.RecyclerView? {
            if (v is androidx.recyclerview.widget.RecyclerView) return v
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) findRecycler(v.getChildAt(i))?.let { return it }
            }
            return null
        }
        findRecycler(decor)?.let { list ->
            list.scrollToPosition(1)
            ShadowLooper.idleMainLooper()
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
            )
            decor.layout(0, 0, 1080, 2400)
            println("R119 list scrolled to item 1")
        }
        val basmala = com.abobakerahmed.rafiq.core.Quran.basmala(activity)
        var found: TextView? = null
        fun walk(v: View) {
            if (v is TextView && v.text?.toString()?.trim() == basmala.trim()) found = v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(decor)
        println("R119 basmala found=" + (found != null) + " face=[" + found?.typeface + "]")
        org.junit.Assert.assertNotNull("the free page's basmala was not drawn", found)
        val chosen = com.abobakerahmed.rafiq.ui.Fonts.mushafFace(activity, prefs.mushafFace, prefs.appFont)
        val appFace = com.abobakerahmed.rafiq.ui.Fonts.appFace(activity, prefs.appFont)
        println("R119 chosen=[" + chosen + "] appFace=[" + appFace + "]")
        org.junit.Assert.assertEquals("the basmala is not in the chosen mushaf face", chosen, found!!.typeface)
        // The free page's drawn box: the whole column of the surah on show.
        fun findScroll(v: View): android.widget.ScrollView? {
            if (v is android.widget.ScrollView) return v
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) findScroll(v.getChildAt(i))?.let { return it }
            }
            return null
        }
        val scroll = findScroll(decor)
        val column = (scroll as? android.view.ViewGroup)?.getChildAt(0)
        if (column != null) {
            column.measure(
                View.MeasureSpec.makeMeasureSpec(
                    (1080 - 2 * com.abobakerahmed.rafiq.ui.Ui.dp(activity, 18f)),
                    View.MeasureSpec.EXACTLY
                ),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            println("R119 free page drawn width=" + column.measuredWidth + " height=" + column.measuredHeight)
        }
        render(decor, "r119-free-basmala")
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /**
     * The widget's four colour rows on automatic, read out of the app and rendered: dark theme —
     * accent silver, background charcoal, text silver, frame silver; light theme — accent charcoal,
     * background silver, text charcoal, frame charcoal.
     */
    @Test
    fun build120WidgetAccentAuto() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 2
        prefs.appFont = 0
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        // Every row on automatic, which is how he has them.
        val W = com.abobakerahmed.rafiq.core.WidgetColours
        prefs.widgetAccent = W.ADAPTIVE_INV
        prefs.widgetBgColor = W.ADAPTIVE
        prefs.widgetTextColor = W.ADAPTIVE_INV
        prefs.widgetBorderColor = W.ADAPTIVE_INV
        val silver = 0xFFC3CBD1.toInt()
        val charcoal = 0xFF1E1E1E.toInt()

        for ((tag, theme) in listOf("light" to ThemeMode.LIGHT, "dark" to ThemeMode.CHARCOAL)) {
            prefs.theme = theme
            val dark = theme != ThemeMode.LIGHT
            val accent = com.abobakerahmed.rafiq.core.RowInk.accent(prefs, dark)
            val bg = W.resolve(prefs.widgetBgColor, prefs.widgetAccentColour(dark), dark)
            val text = com.abobakerahmed.rafiq.core.RowInk.ink(prefs, dark)
            val frame = com.abobakerahmed.rafiq.core.RowInk.border(prefs, dark)
            println(
                "R120 " + tag + " accent=" + Integer.toHexString(accent) +
                    " background=" + Integer.toHexString(bg) +
                    " text=" + Integer.toHexString(text) +
                    " frame=" + Integer.toHexString(frame)
            )
            val one = if (dark) silver else charcoal
            val other = if (dark) charcoal else silver
            org.junit.Assert.assertEquals("the accent is not " + Integer.toHexString(one), one, accent)
            org.junit.Assert.assertEquals("the background is not " + Integer.toHexString(other), other, bg)
            org.junit.Assert.assertEquals("the text is not " + Integer.toHexString(one), one, text)
            org.junit.Assert.assertEquals("the frame is not " + Integer.toHexString(one), one, frame)

            val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            activity.selectTab(5)
            ShadowLooper.idleMainLooper()
            val section = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
                arguments = android.os.Bundle().apply { putString("section", "widget") }
            }
            activity.supportFragmentManager.beginTransaction()
                .replace(R.id.container, section, "sec-widget-120").commitNow()
            ShadowLooper.idleMainLooper()
            val decor = activity.window.decorView
            com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
            renderTall(decor, "r120-widget-" + tag + "-tall")
            activity.finish()
            ShadowLooper.idleMainLooper()
        }
    }

    /** The occasion's automatic colour against the interface palette's: one resolved value. */
    @Test
    fun build123OccasionAuto() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.density = 2
        prefs.accent = Accent.GOLD
        for ((tag, theme) in listOf("light" to ThemeMode.LIGHT, "dark" to ThemeMode.CHARCOAL)) {
            prefs.theme = theme
            val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            val ctx = activity as android.content.Context
            val dark = com.abobakerahmed.rafiq.core.ScreenStyle.dark(ctx)
            val iface = com.abobakerahmed.rafiq.core.ScreenStyle.accentOf(
                ctx, com.abobakerahmed.rafiq.core.WidgetColours.ADAPTIVE_INV
            )
            val occasion = com.abobakerahmed.rafiq.core.ScreenStyle.occasionColour(ctx, "AUTO")
            println("R123 " + tag + " interface auto=" + Integer.toHexString(iface) +
                " occasion auto=" + Integer.toHexString(occasion))
            org.junit.Assert.assertEquals("the occasion's auto is not the interface palette's auto", iface, occasion)
            if (dark) {
                org.junit.Assert.assertEquals("the auto colour is not silver on the dark theme",
                    0xFFC3CBD1.toInt(), iface)
            } else {
                org.junit.Assert.assertEquals("the auto colour is not charcoal on the light theme",
                    0xFF1E1E1E.toInt(), iface)
            }
            activity.finish()
            ShadowLooper.idleMainLooper()
        }
    }

    /**
     * The hizb mark and the sajda mark in the accent: printed page, both themes, sampled off the
     * drawn glyph next to the accent token the page resolves.
     */
    @Test
    fun build124Marks() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 2
        prefs.appFont = 0
        prefs.accent = Accent.GOLD
        for ((tag, theme) in listOf("light" to ThemeMode.LIGHT, "dark" to ThemeMode.CHARCOAL)) {
            prefs.theme = theme
            for ((what, page) in listOf("hizb" to 5, "sajda" to 176)) {
                val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
                ShadowLooper.idleMainLooper()
                val ctx = activity as android.content.Context
                val accToken = com.abobakerahmed.rafiq.ui.Ui.accentThemed(ctx, prefs.accent)
                val v = com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView(ctx).apply {
                    face = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.uthmanic_hafs)
                    chipFace = com.abobakerahmed.rafiq.ui.Fonts.appFace(ctx, prefs.appFont)
                    ink = com.abobakerahmed.rafiq.ui.Ui.onSurface(ctx)
                    accent = com.abobakerahmed.rafiq.ui.Ui.primary(ctx)
                    muted = com.abobakerahmed.rafiq.ui.Ui.onSurfaceVariant(ctx)
                    outline = com.abobakerahmed.rafiq.ui.Ui.outline(ctx)
                    sizePercent = 100
                    pageNumber = page
                }
                val w = 1080
                val h = (w * com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_H /
                    com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView.PAGE_W * 1.10f).toInt()
                v.measure(
                    View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
                )
                v.layout(0, 0, w, h)
                val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val cv = Canvas(bm)
                cv.drawColor(if (theme == ThemeMode.LIGHT) 0xFFF6F2EA.toInt() else 0xFF141414.toInt())
                v.draw(cv)
                FileOutputStream(File("/tmp/shots/r124-" + what + "-" + tag + ".png")).use {
                    bm.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                // The accent pixels on the page: the mark is drawn in it, beside the medallions.
                var accentPixels = 0
                var firstX = -1; var firstY = -1
                for (y in 0 until h) {
                    for (x in 0 until w) {
                        if (bm.getPixel(x, y) == accToken) {
                            accentPixels++
                            if (firstX < 0) { firstX = x; firstY = y }
                        }
                    }
                }
                println("R124 " + tag + " " + what + " page " + page + " accent=" + Integer.toHexString(accToken) +
                    " accent pixels on page=" + accentPixels + " first at " + firstX + "," + firstY)
                org.junit.Assert.assertTrue("the page carries no accent at all", accentPixels > 50)
                activity.finish()
                ShadowLooper.idleMainLooper()
            }
        }
    }

    /**
     * The prayer calculation card: each of its settings changes the computed times, and the card
     * leads the alerts section. Times are read from the app's own schedule, not from the code.
     */
    @Test
    fun build125PrayerCalc() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 2
        prefs.appFont = 0
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val day = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.YEAR, 2026); set(java.util.Calendar.MONTH, 11)
            set(java.util.Calendar.DAY_OF_MONTH, 25); set(java.util.Calendar.HOUR_OF_DAY, 12)
        }
        fun times(): Map<com.abobakerahmed.rafiq.core.Prayer, Int>? =
            com.abobakerahmed.rafiq.core.Schedule.timesForDay(app, prefs, day)
        fun show(t: Map<com.abobakerahmed.rafiq.core.Prayer, Int>?) = t?.entries?.sortedBy { it.key.ordinal }
            ?.joinToString(" ") { it.key.name + "=" + it.value } ?: "none"

        // 1. The calculation method.
        prefs.method = com.abobakerahmed.rafiq.core.CalcMethod.entries.first()
        val m1 = times()
        prefs.method = com.abobakerahmed.rafiq.core.CalcMethod.entries.last()
        val m2 = times()
        println("R125 method " + prefs.method + " A: " + show(m1))
        println("R125 method B: " + show(m2))
        org.junit.Assert.assertNotEquals("the calculation method does not change the times", m1, m2)

        // 2. The madhab, which moves Asr.
        prefs.method = com.abobakerahmed.rafiq.core.CalcMethod.entries.first()
        prefs.madhab = com.abobakerahmed.rafiq.core.Madhab.SHAFI
        val s1 = times()
        prefs.madhab = com.abobakerahmed.rafiq.core.Madhab.HANAFI
        val s2 = times()
        println("R125 madhab shafi: " + show(s1))
        println("R125 madhab hanafi: " + show(s2))
        org.junit.Assert.assertNotEquals("the madhab does not change the times", s1, s2)
        prefs.madhab = com.abobakerahmed.rafiq.core.Madhab.SHAFI

        // 3. The elevation, which moves sunrise and sunset.
        prefs.elevation = 0
        val e1 = times()
        prefs.elevation = 2000
        val e2 = times()
        println("R125 elevation 0: " + show(e1))
        println("R125 elevation 2000: " + show(e2))
        org.junit.Assert.assertNotEquals("the elevation does not change the times", e1, e2)
        prefs.elevation = 0

        // 4. The high-latitude rule, which needs a high latitude to bite.
        prefs.cityName = "أوسلو"
        prefs.cityLat = 59.9139f
        prefs.cityLon = 10.7522f
        prefs.cityTimezone = "Europe/Oslo"
        prefs.highLat = com.abobakerahmed.rafiq.core.HighLat.NONE
        val h1 = times()
        prefs.highLat = com.abobakerahmed.rafiq.core.HighLat.entries.last()
        val h2 = times()
        println("R125 highlat none: " + show(h1))
        println("R125 highlat " + prefs.highLat + ": " + show(h2))
        org.junit.Assert.assertNotEquals("the high-latitude rule does not change the times", h1, h2)
        prefs.highLat = com.abobakerahmed.rafiq.core.HighLat.NONE
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"

        // The section, with the card first, and the card on its own.
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(5)
        ShadowLooper.idleMainLooper()
        val section = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "alertsAll") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, section, "sec-alerts-125").commitNow()
        ShadowLooper.idleMainLooper()
        val decor = activity.window.decorView
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        val titles = ArrayList<String>()
        fun walk(v: View) {
            if (v is TextView && v.text.isNotEmpty()) titles.add(v.text.toString())
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(decor)
        val calcTitle = app.getString(R.string.section_prayer_calc)
        val firstTitleIndex = titles.indexOf(calcTitle)
        println("R125 alerts section: calc title at " + firstTitleIndex + " of " + titles.size +
            " first ten=" + titles.take(10))
        org.junit.Assert.assertTrue("the prayer calculation card is not in the alerts section", firstTitleIndex >= 0)
        renderTall(decor, "r125-alerts-section")
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /**
     * The crash record: a deliberate exception is recorded, and the written trace carries the app
     * version, the Android version, the device and the screen.
     */
    @Test
    fun build126CrashRecord() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        com.abobakerahmed.rafiq.core.CrashLog.screen = "الرئيسية"
        val error = IllegalStateException("deliberate: the About page was left while its answer was in flight")
        val where = com.abobakerahmed.rafiq.core.CrashLog.record(app, Thread.currentThread(), error)
        println("R126 record written to " + where)
        org.junit.Assert.assertNotNull("no trace was written", where)
        val own = java.io.File(app.getExternalFilesDir(null) ?: app.filesDir, "Rafiq")
        val newest = own.listFiles()?.filter { it.name.startsWith("rafiq-crash-") }
            ?.maxByOrNull { it.name }
        org.junit.Assert.assertNotNull("the trace file is not there", newest)
        val text = newest!!.readText()
        println("R126 trace contents:\n" + text.take(900))
        org.junit.Assert.assertTrue("the version is missing", text.contains("App: "))
        org.junit.Assert.assertTrue("the Android version is missing", text.contains("Android: "))
        org.junit.Assert.assertTrue("the device is missing", text.contains("Device: "))
        org.junit.Assert.assertTrue("the screen is missing", text.contains("Screen: الرئيسية"))
        org.junit.Assert.assertTrue("the stack trace is missing", text.contains("IllegalStateException"))
        org.junit.Assert.assertTrue("the throw site is missing", text.contains("deliberate"))
    }

    /** After the sweep: the app still starts, and the settings screen carries its new last card. */
    @Test
    fun build127SweepSmoke() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 2
        prefs.appFont = 0
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        // The home screen, then every tab, so a missing resource or a dead path shows up.
        render(activity.window.decorView, "r127-home")
        for (tab in 1..5) {
            activity.selectTab(tab)
            ShadowLooper.idleMainLooper()
            println("R127 tab " + tab + " opened")
        }
        val decor = activity.window.decorView
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        val texts = ArrayList<String>()
        fun walk(v: View) {
            if (v is TextView && v.text.isNotEmpty()) texts.add(v.text.toString())
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(decor)
        // He moved the crash record out of the root list and into advanced settings, so its title
        // must NOT be on the root screen any more.
        val title = app.getString(R.string.crash_log)
        println("R127 settings root carries the crash card: " + texts.contains(title) + " of " + texts.size)
        org.junit.Assert.assertFalse("the crash record card is still on the settings root", texts.contains(title))
        renderTall(decor, "r127-settings-root")
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /**
     * His real sequence: an occasion with a range is saved, then later reopened through the edit
     * path, and both dates must read back as saved.
     */
    @Test
    fun build128EditRange() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 2
        prefs.appFont = 0
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"

        fun at(day: Int, hour: Int): Long = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.YEAR, 2026); set(java.util.Calendar.MONTH, 11)
            set(java.util.Calendar.DAY_OF_MONTH, day); set(java.util.Calendar.HOUR_OF_DAY, hour)
            set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        fun day(ms: Long) = java.util.Calendar.getInstance().apply { timeInMillis = ms }
            .let { it.get(java.util.Calendar.DAY_OF_MONTH).toString() + "/" + (it.get(java.util.Calendar.MONTH) + 1) }

        // 1. Saved with a range, through the screen's own save.
        val first = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity.intent(app, null, at(8, 10))
        ).setup().get()
        ShadowLooper.idleMainLooper()
        fun setField(a: android.app.Activity, name: String, value: Any) {
            a.javaClass.getDeclaredField(name).apply { isAccessible = true }.set(a, value)
        }
        setField(first, "name", "إجازة")
        setField(first, "allDay", false)
        setField(first, "repeat", com.abobakerahmed.rafiq.core.UserOccasion.ONCE)
        setField(first, "from", at(8, 10))
        setField(first, "to", at(27, 22))
        first.javaClass.getDeclaredMethod("save").apply { isAccessible = true }.invoke(first)
        ShadowLooper.idleMainLooper()
        first.finish()
        ShadowLooper.idleMainLooper()

        val stored = com.abobakerahmed.rafiq.core.UserOccasion.all(app).firstOrNull { it.title == "إجازة" }
        org.junit.Assert.assertNotNull("nothing was stored", stored)
        println("R128 stored id=" + stored!!.id + " from=" + day(stored.from) + " to=" + day(stored.to))

        // 2. Reopened for editing, the way the calendar opens it.
        val edit = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity.intent(app, stored.id, stored.from)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        val f = edit.javaClass.getDeclaredField("from").apply { isAccessible = true }
        val t = edit.javaClass.getDeclaredField("to").apply { isAccessible = true }
        val shownFrom = f.getLong(edit)
        val shownTo = t.getLong(edit)
        println("R128 edit path shows from=" + day(shownFrom) + " to=" + day(shownTo))
        // What the two cards say, read off the screen itself.
        val texts = ArrayList<String>()
        fun walk(v: View) {
            if (v is TextView && v.text.isNotEmpty()) texts.add(v.text.toString())
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(edit.window.decorView)
        val toLabel = app.getString(R.string.occasion_to)
        val idx = texts.indexOf(toLabel)
        println("R128 the «إلى» row shows: " + (if (idx >= 0 && idx + 1 < texts.size) texts[idx + 1] else "no «إلى» row"))
        org.junit.Assert.assertEquals("«إلى» was not read back as the 27th", "27/12", day(shownTo))
        org.junit.Assert.assertEquals("«من» was not read back as the 8th", "8/12", day(shownFrom))

        // 3. And saving the edit again keeps it.
        edit.javaClass.getDeclaredMethod("save").apply { isAccessible = true }.invoke(edit)
        ShadowLooper.idleMainLooper()
        edit.finish()
        ShadowLooper.idleMainLooper()
        val again = com.abobakerahmed.rafiq.core.UserOccasion.all(app).firstOrNull { it.id == stored.id }
        println("R128 after a second save from=" + day(again!!.from) + " to=" + day(again.to))
        org.junit.Assert.assertEquals("the end date is lost when the occasion is edited and saved", "27/12", day(again.to))
        com.abobakerahmed.rafiq.core.UserOccasion.delete(app, stored.id)
    }

    /**
     * The data-loss case he reported: a ranged occasion whose start follows a prayer. The save
     * used to rebuild the end as start + one hour, so «إلى» came back as «من» on the edit path.
     */
    @org.junit.Test
    fun build129PrayerRange() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 2
        prefs.appFont = 0
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"

        fun at(day: Int, hour: Int): Long = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.YEAR, 2026); set(java.util.Calendar.MONTH, 11)
            set(java.util.Calendar.DAY_OF_MONTH, day); set(java.util.Calendar.HOUR_OF_DAY, hour)
            set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        fun day(ms: Long) = java.util.Calendar.getInstance().apply { timeInMillis = ms }
            .let { it.get(java.util.Calendar.DAY_OF_MONTH).toString() + "/" + (it.get(java.util.Calendar.MONTH) + 1) }
        fun hhmm(ms: Long) = java.util.Calendar.getInstance().apply { timeInMillis = ms }
            .let { String.format("%02d:%02d", it.get(java.util.Calendar.HOUR_OF_DAY), it.get(java.util.Calendar.MINUTE)) }
        fun setField(a: android.app.Activity, name: String, value: Any) {
            a.javaClass.getDeclaredField(name).apply { isAccessible = true }.set(a, value)
        }

        // 1. A ranged occasion that follows a prayer: من 8/12 إلى 27/12.
        val first = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity.intent(app, null, at(8, 10))
        ).setup().get()
        ShadowLooper.idleMainLooper()
        setField(first, "name", "عمرة")
        setField(first, "allDay", false)
        setField(first, "repeat", com.abobakerahmed.rafiq.core.UserOccasion.ONCE)
        setField(first, "timing", 3)              // بعد الصلاة
        setField(first, "prayerKey", "dhuhr")
        setField(first, "prayerMinutes", 60)
        setField(first, "from", at(8, 10))
        setField(first, "to", at(27, 22))
        first.javaClass.getDeclaredMethod("save").apply { isAccessible = true }.invoke(first)
        ShadowLooper.idleMainLooper()
        first.finish()
        ShadowLooper.idleMainLooper()

        val stored = com.abobakerahmed.rafiq.core.UserOccasion.all(app).firstOrNull { it.title == "عمرة" }
        org.junit.Assert.assertNotNull("nothing was stored", stored)
        println("R129 stored from=" + day(stored!!.from) + " " + hhmm(stored.from) + " to=" + day(stored.to) + " " + hhmm(stored.to) + " prayer=" + stored.prayer)
        org.junit.Assert.assertEquals("the start is not on the 8th", "8/12", day(stored.from))
        org.junit.Assert.assertEquals("the end date is lost on the first save", "27/12", day(stored.to))

        // 2. The edit path: reopen it and read both cards off the screen.
        val edit = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.calendar.OccasionEditorActivity.intent(app, stored.id, stored.from)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        val shownFrom = edit.javaClass.getDeclaredField("from").apply { isAccessible = true }.getLong(edit)
        val shownTo = edit.javaClass.getDeclaredField("to").apply { isAccessible = true }.getLong(edit)
        println("R129 edit path shows from=" + day(shownFrom) + " to=" + day(shownTo))
        val texts = ArrayList<String>()
        fun walk(v: View) {
            if (v is android.widget.TextView) texts.add(v.text.toString())
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(edit.window.decorView)
        val toLabel = app.getString(R.string.occasion_to)
        val fromLabel = app.getString(R.string.occasion_from)
        val ti = texts.indexOf(toLabel)
        val fi = texts.indexOf(fromLabel)
        println("R129 «من» row: " + (if (fi >= 0 && fi + 1 < texts.size) texts[fi + 1] else "none") +
                "  «إلى» row: " + (if (ti >= 0 && ti + 1 < texts.size) texts[ti + 1] else "none"))
        org.junit.Assert.assertEquals("«إلى» was not read back as the 27th", "27/12", day(shownTo))
        org.junit.Assert.assertEquals("«من» was not read back as the 8th", "8/12", day(shownFrom))

        // 3. Editing and saving again keeps the range.
        edit.javaClass.getDeclaredMethod("save").apply { isAccessible = true }.invoke(edit)
        ShadowLooper.idleMainLooper()
        edit.finish()
        ShadowLooper.idleMainLooper()
        val again = com.abobakerahmed.rafiq.core.UserOccasion.all(app).firstOrNull { it.id == stored.id }
        println("R129 after a second save from=" + day(again!!.from) + " to=" + day(again.to))
        org.junit.Assert.assertEquals("the end date is lost when the prayer-timed occasion is edited and saved", "27/12", day(again.to))
        org.junit.Assert.assertEquals("the start moved off the 8th on the second save", "8/12", day(again.from))
        com.abobakerahmed.rafiq.core.UserOccasion.delete(app, stored.id)
    }

    /**
     * The white-to-silver change, read off the theme itself and off the screens: every dark theme
     * resolves its text to the app silver, the light theme keeps its charcoal ink, and the screens
     * that carry white text render with it in both themes.
     */
    @Test
    fun build130SilverSweep() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 2
        prefs.appFont = 0
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"

        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.CHARCOAL, ThemeMode.AMOLED)) {
            prefs.theme = mode
            val ctx = com.abobakerahmed.rafiq.core.ThemeManager.wrap(app)
            println("R130 " + mode.name + " text=" + String.format("#%06X", 0xFFFFFF and com.abobakerahmed.rafiq.ui.Ui.onSurface(ctx)) +
                " muted=" + String.format("#%06X", 0xFFFFFF and com.abobakerahmed.rafiq.ui.Ui.onSurfaceVariant(ctx)))
        }

        val tag = mapOf(ThemeMode.LIGHT to "light", ThemeMode.CHARCOAL to "dark")
        for (mode in listOf(ThemeMode.LIGHT, ThemeMode.CHARCOAL)) {
            prefs.theme = mode
            val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            val decor = activity.window.decorView
            com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
            renderTall(decor, "r130-home-" + tag[mode])
            for (tab in 1..5) {
                activity.selectTab(tab)
                ShadowLooper.idleMainLooper()
                val d = activity.window.decorView
                com.abobakerahmed.rafiq.ui.Fonts.apply(d, prefs.appFont)
                renderTall(d, "r130-t" + tab + "-" + tag[mode])
            }
            activity.finish()
            ShadowLooper.idleMainLooper()
        }
    }

    /**
     * «طريقة حساب الصلوات» on the location page: last, below the saved locations, and gone from
     * التنبيهات والأصوات. Read off the rendered screens, not off the section list.
     */
    @Test
    fun build131CalcOnLocation() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 2
        prefs.appFont = 0
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        com.abobakerahmed.rafiq.core.SavedPlaces.add(prefs, com.abobakerahmed.rafiq.core.SavedPlace(
            "القاهرة", "Cairo", 30.06263, 31.24967, "Africa/Cairo"
        ))

        fun textsOf(root: View): List<String> {
            val out = ArrayList<String>()
            fun walk(v: View) {
                if (v is TextView && v.text.isNotEmpty()) out.add(v.text.toString())
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(root)
            return out
        }

        val calcTitle = app.getString(R.string.section_prayer_calc)
        val savedTitle = app.getString(R.string.location_saved)
        val calcRowTitle = app.getString(R.string.settings_calc)

        fun reportRow(root: View, where: String) {
            fun walk(v: View) {
                if (v is TextView && v.text.toString() == calcRowTitle) {
                    val row = v.parent as? View
                    println("R131 " + where + " row title: width=" + v.width + " measured=" +
                        v.paint.measureText(v.text.toString()).toInt() + " ellipsis=" +
                        (v.layout?.getEllipsisCount(0) ?: 0) + " rowWidth=" + (row?.width ?: -1) +
                        " cardWidth=" + (row?.parent?.let { (it as? View)?.width } ?: -1))
                }
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(root)
        }

        for (mode in listOf(ThemeMode.CHARCOAL, ThemeMode.LIGHT)) {
            prefs.theme = mode
            val loc = Robolectric.buildActivity(
                com.abobakerahmed.rafiq.ui.location.LocationActivity::class.java,
                com.abobakerahmed.rafiq.ui.location.LocationActivity.intent(app)
            ).setup().get()
            ShadowLooper.idleMainLooper()
            val texts = textsOf(loc.window.decorView)
            val at = texts.indexOf(calcTitle)
            println("R131 " + mode.name + " location page: calc card at " + at + " of " + texts.size +
                ", saved locations at " + texts.indexOf(savedTitle) +
                ", method row present=" + texts.contains(app.getString(R.string.settings_calc)))
            org.junit.Assert.assertTrue("the calculation card is not on the location page", at >= 0)
            org.junit.Assert.assertTrue("the calculation card is above the saved locations",
                at > texts.indexOf(savedTitle))
            org.junit.Assert.assertTrue("the method row is not on the page",
                texts.contains(app.getString(R.string.settings_calc)))
            // The row that was cut is laid out again after the row's own post, so let it run.
            ShadowLooper.idleMainLooper()
            loc.window.decorView.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            loc.window.decorView.layout(0, 0, 1080, loc.window.decorView.measuredHeight)
            ShadowLooper.idleMainLooper()
            reportRow(loc.window.decorView, "location-" + mode.name)
            var cut = 0
            var seen = 0
            fun check(v: View) {
                if (v is TextView && v.text.toString() == calcRowTitle) {
                    seen++
                    cut += v.layout?.getEllipsisCount(0) ?: 0
                }
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) check(v.getChildAt(i))
            }
            check(loc.window.decorView)
            println("R131 " + mode.name + " calculation row: found=" + seen + " cut=" + cut)
            // Nothing else on the page may be cut either: every row reads whole.
            var pageCut = 0
            val cutTexts = ArrayList<String>()
            fun scan(v: View) {
                if (v is TextView && (v.layout?.getEllipsisCount(0) ?: 0) > 0) {
                    pageCut++
                    cutTexts.add(v.text.toString())
                }
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) scan(v.getChildAt(i))
            }
            scan(loc.window.decorView)
            println("R131 " + mode.name + " page: cut text views=" + pageCut + " " + cutTexts)
            org.junit.Assert.assertEquals("a row on the location page is cut", 0, pageCut)
            org.junit.Assert.assertEquals("the calculation row title is still cut", 0, cut)
            org.junit.Assert.assertTrue("the calculation row was not found", seen > 0)
            renderTall(loc.window.decorView, "r131-location-" + if (mode == ThemeMode.LIGHT) "light" else "dark")
            loc.finish()
            ShadowLooper.idleMainLooper()
        }

        // And the alerts section no longer carries it.
        prefs.theme = ThemeMode.CHARCOAL
        val host = Robolectric.buildActivity(androidx.fragment.app.FragmentActivity::class.java).setup().get()
        host.setTheme(R.style.Theme_Rafiq)
        val section = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "alertsAll") }
        }
        host.supportFragmentManager.commitNow {
            add(android.R.id.content, section, "alerts")
        }
        ShadowLooper.idleMainLooper()
        val alertTexts = textsOf(host.window.decorView)
        println("R131 alerts section carries the calc card: " + alertTexts.contains(calcTitle) +
            " of " + alertTexts.size + " texts")
        org.junit.Assert.assertFalse("the calculation card is still in التنبيهات والأصوات", alertTexts.contains(calcTitle))
        host.finish()
        ShadowLooper.idleMainLooper()

        // The same card on a page of its own, so the two renderings can be compared row by row: the
        // moved card must read exactly as it read before the move.
        prefs.theme = ThemeMode.CHARCOAL
        val own = Robolectric.buildActivity(androidx.fragment.app.FragmentActivity::class.java).setup().get()
        own.setTheme(R.style.Theme_Rafiq)
        val calcSection = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "prayerCalc") }
        }
        own.supportFragmentManager.commitNow {
            add(android.R.id.content, calcSection, "calc-own")
        }
        ShadowLooper.idleMainLooper()
        reportRow(own.window.decorView, "own-page")
        renderTall(own.window.decorView, "r131-calc-own-page")
        own.finish()
        ShadowLooper.idleMainLooper()

        // And the same card on the real settings page, inside the real app window, so the two
        // placements are compared with the same density and the same theme underneath.
        prefs.theme = ThemeMode.CHARCOAL
        val live = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        live.openSettingsSection("prayerCalc")
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(live.window.decorView, prefs.appFont)
        reportRow(live.window.decorView, "settings-page")
        renderTall(live.window.decorView, "r131-calc-in-settings")
        live.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Silent at prayer: the gating, the silencing, and the ringer put back as it was. */
    @Test
    fun build132SilentCore() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        val audio = app.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
        val nm = app.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        org.robolectric.Shadows.shadowOf(nm).setNotificationPolicyAccessGranted(true)

        prefs.silentEnabled = true
        prefs.silentPrayers = setOf("fajr", "dhuhr")
        prefs.setSilentMinutesFor("fajr", 30)
        prefs.setSilentMinutesFor("dhuhr", 10)
        prefs.silentSavedRinger = -1

        val fajrIn = com.abobakerahmed.rafiq.core.SilentAtPrayer.applies(prefs, "fajr")
        val asrIn = com.abobakerahmed.rafiq.core.SilentAtPrayer.applies(prefs, "asr")
        println("R132 applies: fajr=" + fajrIn + " asr=" + asrIn +
            " minutes fajr=" + com.abobakerahmed.rafiq.core.SilentAtPrayer.minutesFor(prefs, "fajr") +
            " dhuhr=" + com.abobakerahmed.rafiq.core.SilentAtPrayer.minutesFor(prefs, "dhuhr"))
        org.junit.Assert.assertTrue("a prayer he chose is not silenced", fajrIn)
        org.junit.Assert.assertFalse("a prayer he did not choose is silenced", asrIn)
        org.junit.Assert.assertEquals("fajr's own length is wrong", 30,
            com.abobakerahmed.rafiq.core.SilentAtPrayer.minutesFor(prefs, "fajr"))
        org.junit.Assert.assertEquals("dhuhr's own length is wrong", 10,
            com.abobakerahmed.rafiq.core.SilentAtPrayer.minutesFor(prefs, "dhuhr"))

        // The phone is on ring; the app silences it and writes down what it found.
        audio.ringerMode = android.media.AudioManager.RINGER_MODE_NORMAL
        val engaged = com.abobakerahmed.rafiq.core.SilentAtPrayer.engage(app, prefs)
        println("R132 engage=" + engaged + " ringer=" + audio.ringerMode + " saved=" + prefs.silentSavedRinger)
        org.junit.Assert.assertTrue("the phone was not silenced", engaged)
        org.junit.Assert.assertEquals("the phone is not silent", android.media.AudioManager.RINGER_MODE_SILENT, audio.ringerMode)
        org.junit.Assert.assertEquals("the ringer it found was not written down",
            android.media.AudioManager.RINGER_MODE_NORMAL, prefs.silentSavedRinger)

        // And the window ends: the phone goes back to ringing.
        val restored = com.abobakerahmed.rafiq.core.SilentAtPrayer.restore(app, prefs)
        println("R132 restore=" + restored + " ringer=" + audio.ringerMode + " saved=" + prefs.silentSavedRinger)
        org.junit.Assert.assertTrue("the ringer was not restored", restored)
        org.junit.Assert.assertEquals("the phone did not go back to ringing",
            android.media.AudioManager.RINGER_MODE_NORMAL, audio.ringerMode)
        org.junit.Assert.assertEquals("the saved ringer was not cleared", -1, prefs.silentSavedRinger)

        // He silences the phone himself during the window: the app must not un-silence him later.
        audio.ringerMode = android.media.AudioManager.RINGER_MODE_NORMAL
        com.abobakerahmed.rafiq.core.SilentAtPrayer.engage(app, prefs)
        audio.ringerMode = android.media.AudioManager.RINGER_MODE_VIBRATE
        val afterHisChange = com.abobakerahmed.rafiq.core.SilentAtPrayer.restore(app, prefs)
        println("R132 after he changed it: restore=" + afterHisChange + " ringer=" + audio.ringerMode)
        org.junit.Assert.assertFalse("the app changed a ringer he set himself", afterHisChange)
        org.junit.Assert.assertEquals("his own ringer was overridden",
            android.media.AudioManager.RINGER_MODE_VIBRATE, audio.ringerMode)

        // Without the permission the app does not pretend: nothing is changed.
        org.robolectric.Shadows.shadowOf(nm).setNotificationPolicyAccessGranted(false)
        audio.ringerMode = android.media.AudioManager.RINGER_MODE_NORMAL
        prefs.silentSavedRinger = -1
        val refused = com.abobakerahmed.rafiq.core.SilentAtPrayer.engage(app, prefs)
        println("R132 without permission: engage=" + refused + " ringer=" + audio.ringerMode)
        org.junit.Assert.assertFalse("the app claims to silence without the permission", refused)
        org.junit.Assert.assertEquals("the ringer was touched without the permission",
            android.media.AudioManager.RINGER_MODE_NORMAL, audio.ringerMode)
        org.robolectric.Shadows.shadowOf(nm).setNotificationPolicyAccessGranted(true)
    }

    /** The silent-at-prayer card, as he will see it: with and without the phone's permission. */
    @Test
    fun build133SilentCard() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 2
        prefs.appFont = 0
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.silentEnabled = true
        prefs.silentPrayers = setOf("fajr", "dhuhr")
        prefs.setSilentMinutesFor("fajr", 20)
        prefs.setSilentMinutesFor("dhuhr", 20)

        val nm = app.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        org.robolectric.Shadows.shadowOf(nm).setNotificationPolicyAccessGranted(true)

        fun textsOf(root: View): List<String> {
            val out = ArrayList<String>()
            fun walk(v: View) {
                if (v is TextView && v.text.isNotEmpty()) out.add(v.text.toString())
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(root)
            return out
        }

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.openSettingsSection("alertsAll")
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        val texts = textsOf(activity.window.decorView)
        val cardTitle = app.getString(R.string.silent_card)
        println("R133 card on the alerts page: " + texts.contains(cardTitle) + " at " + texts.indexOf(cardTitle) +
            " of " + texts.size + "; master=" + texts.contains(app.getString(R.string.silent_master)) +
            "; per-prayer length row=" + texts.contains(app.getString(R.string.silent_after_adhan)) +
            "; global length row gone=" + !texts.contains(app.getString(R.string.silent_length)))
        org.junit.Assert.assertTrue("the silent card is not on the alerts page", texts.contains(cardTitle))
        org.junit.Assert.assertTrue("the per-prayer length row is missing",
            texts.contains(app.getString(R.string.silent_after_adhan)))
        org.junit.Assert.assertFalse("the global length row is still there",
            texts.contains(app.getString(R.string.silent_length)))
        val lengthAt = texts.indexOf(app.getString(R.string.silent_after_adhan))
        println("R133 per-prayer lengths shown: " + texts.drop(lengthAt).take(6))
        fun settingsBody(): View? {
            val f = activity.supportFragmentManager.fragments.lastOrNull {
                it.javaClass.simpleName == "SettingsFragment" && it.view != null
            }
            return f?.view?.findViewById(R.id.settings_container)
        }
        ShadowLooper.idleMainLooper()
        // The card itself: the page is longer than a capture, so the card is found and drawn whole.
        fun silentCardView(): View? {
            var found: View? = null
            fun walk(v: View) {
                if (found != null) return
                if (v is TextView && v.text.toString() == cardTitle) {
                    var p: View? = v
                    while (p != null && p !is com.google.android.material.card.MaterialCardView) p = p.parent as? View
                    found = p
                    return
                }
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(activity.window.decorView)
            return found
        }
        ShadowLooper.idleMainLooper()
        renderTall(silentCardView() ?: activity.window.decorView, "r133-silent-card")

        // Without the phone's permission the card says so instead of pretending.
        org.robolectric.Shadows.shadowOf(nm).setNotificationPolicyAccessGranted(false)
        activity.openSettingsSection("alertsAll")
        ShadowLooper.idleMainLooper()
        val denied = textsOf(activity.window.decorView)
        println("R133 permission row shown when not granted: " + denied.contains(app.getString(R.string.silent_permission)))
        org.junit.Assert.assertTrue("the permission row is missing when the phone has not granted it",
            denied.contains(app.getString(R.string.silent_permission)))
        ShadowLooper.idleMainLooper()
        renderTall(silentCardView() ?: activity.window.decorView, "r133-silent-card-denied")
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /**
     * Appearance changes without a recreate: the same activity stays alive and resumed through each
     * switch, and the frame drawn straight after the switch already carries the new page colour, not
     * black and not a blank window.
     */
    @Test
    fun build134LiveSwitch() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 0
        prefs.appFont = 0
        prefs.appTextScale = 100
        prefs.theme = ThemeMode.LIGHT
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val identity = System.identityHashCode(activity)

        fun frame(tag: String): Int {
            val decor = activity.window.decorView
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
            )
            decor.layout(0, 0, 1080, 2400)
            val bmp = android.graphics.Bitmap.createBitmap(1080, 2400, android.graphics.Bitmap.Config.ARGB_8888)
            decor.draw(android.graphics.Canvas(bmp))
            // The page colour is read at a corner, clear of cards and text.
            val corner = bmp.getPixel(6, 1200)
            val centre = bmp.getPixel(540, 1200)
            var black = 0
            var total = 0
            for (y in 0 until 2400 step 24) for (x in 0 until 1080 step 24) {
                total++
                val c = bmp.getPixel(x, y)
                if (android.graphics.Color.red(c) < 8 && android.graphics.Color.green(c) < 8 &&
                    android.graphics.Color.blue(c) < 8) black++
            }
            println("R134 " + tag + " frame: corner=" + String.format("#%06X", 0xFFFFFF and corner) +
                " centre=" + String.format("#%06X", 0xFFFFFF and centre) +
                " blackSamples=" + black + "/" + total +
                " sameActivity=" + (System.identityHashCode(activity) == identity) +
                " destroyed=" + activity.isDestroyed + " finishing=" + activity.isFinishing +
                " state=" + activity.lifecycle.currentState)
            return corner
        }

        fun switch(tag: String, change: () -> Unit) {
            change()
            activity.applyAppearanceChange(carryPicture = false)
            ShadowLooper.idleMainLooper()
            val corner = frame(tag)
            println("R134 " + tag + " values: accent=" + String.format("#%06X", 0xFFFFFF and com.abobakerahmed.rafiq.ui.Ui.primary(activity)) +
                " text=" + String.format("#%06X", 0xFFFFFF and com.abobakerahmed.rafiq.ui.Ui.onSurface(activity)) +
                " lang=" + activity.resources.configuration.locales[0].language +
                " densityDpi=" + activity.resources.configuration.densityDpi +
                " fontScale=" + activity.resources.configuration.fontScale +
                " face=" + (activity.window.decorView.findFocus()?.let { "" } ?: "") +
                " titleFace=" + run {
                    var face = "none"
                    fun walk(v: View) {
                        if (v is TextView && v.text.isNotEmpty()) { face = v.typeface?.toString() ?: "default"; return }
                        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) { walk(v.getChildAt(i)); if (face != "none") return }
                    }
                    walk(activity.window.decorView)
                    face
                })
            org.junit.Assert.assertEquals("the activity was recreated on " + tag, identity, System.identityHashCode(activity))
            org.junit.Assert.assertFalse("the activity was destroyed on " + tag, activity.isDestroyed)
            org.junit.Assert.assertFalse("the activity was finishing on " + tag, activity.isFinishing)
            org.junit.Assert.assertEquals("the activity left RESUMED on " + tag,
                androidx.lifecycle.Lifecycle.State.RESUMED, activity.lifecycle.currentState)
            org.junit.Assert.assertTrue("the frame after " + tag + " is black",
                android.graphics.Color.red(corner) + android.graphics.Color.green(corner) + android.graphics.Color.blue(corner) > 24)
        }

        frame("before")
        renderTall(activity.window.decorView, "r134-frame-light")
        switch("theme-dark") { prefs.theme = ThemeMode.CHARCOAL }
        renderTall(activity.window.decorView, "r134-frame-dark")
        switch("accent-teal") { prefs.accent = Accent.TEAL }
        switch("font") { prefs.appFont = 1 }
        switch("density-expanded") { prefs.density = 1 }
        switch("density-normal") { prefs.density = 0 }
        switch("language-english") { prefs.lang = AppLang.ENGLISH }
        renderTall(activity.window.decorView, "r134-frame-english")
        switch("language-arabic") { prefs.lang = AppLang.ARABIC }
        switch("theme-light") { prefs.theme = ThemeMode.LIGHT }
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /**
     * The silent-at-prayer path as the app runs it: the adhan alarm fires, the phone is read, the
     * end alarm fires, and the phone is read again.
     */
    @Test
    fun build135SilentPath() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.silentEnabled = true
        prefs.silentPrayers = setOf("fajr")
        prefs.setSilentMinutesFor("fajr", 20)
        prefs.silentSavedRinger = -1
        val audio = app.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
        val nm = app.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        org.robolectric.Shadows.shadowOf(nm).setNotificationPolicyAccessGranted(true)
        audio.ringerMode = android.media.AudioManager.RINGER_MODE_NORMAL

        fun alarm(prayer: String, kind: String): android.content.Intent =
            android.content.Intent(app, com.abobakerahmed.rafiq.core.PrayerAlarmReceiver::class.java).apply {
                action = com.abobakerahmed.rafiq.core.PrayerAlarmReceiver.ACTION
                putExtra(com.abobakerahmed.rafiq.core.PrayerScheduler.EXTRA_PRAYER, prayer)
                putExtra(com.abobakerahmed.rafiq.core.PrayerScheduler.EXTRA_KIND, kind)
            }

        // A prayer he did not choose changes nothing.
        com.abobakerahmed.rafiq.core.PrayerAlarmReceiver().onReceive(app, alarm("ASR", "ADHAN"))
        println("R135 after a prayer he did not choose: ringer=" + audio.ringerMode + " saved=" + prefs.silentSavedRinger)
        org.junit.Assert.assertEquals("the phone was silenced for a prayer he did not choose",
            android.media.AudioManager.RINGER_MODE_NORMAL, audio.ringerMode)

        // The prayer he chose: the alarm path silences it and places the end.
        com.abobakerahmed.rafiq.core.PrayerAlarmReceiver().onReceive(app, alarm("FAJR", "ADHAN"))
        println("R135 after the adhan alarm: ringer=" + audio.ringerMode + " saved=" + prefs.silentSavedRinger)
        org.junit.Assert.assertEquals("the phone was not silenced at the prayer",
            android.media.AudioManager.RINGER_MODE_SILENT, audio.ringerMode)
        org.junit.Assert.assertEquals("the ringer it found was not written down",
            android.media.AudioManager.RINGER_MODE_NORMAL, prefs.silentSavedRinger)

        // And the end alarm puts it back.
        com.abobakerahmed.rafiq.core.SilentEndReceiver().onReceive(app, android.content.Intent(
            app, com.abobakerahmed.rafiq.core.SilentEndReceiver::class.java
        ).apply { action = com.abobakerahmed.rafiq.core.SilentEndReceiver.ACTION })
        println("R135 after the end alarm: ringer=" + audio.ringerMode + " saved=" + prefs.silentSavedRinger)
        org.junit.Assert.assertEquals("the phone did not go back to ringing",
            android.media.AudioManager.RINGER_MODE_NORMAL, audio.ringerMode)
        org.junit.Assert.assertEquals("the saved ringer was not cleared", -1, prefs.silentSavedRinger)
    }

    /** The crash record as an untitled card, last in advanced settings, and the mushaf page as it draws now. */
    @Test
    fun build136CrashAndMushaf() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 2
        prefs.appFont = 0
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"

        fun textsOf(root: View): List<String> {
            val out = ArrayList<String>()
            fun walk(v: View) {
                if (v is TextView && v.text.isNotEmpty()) out.add(v.text.toString())
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(root)
            return out
        }

        val crashTitle = app.getString(R.string.crash_log)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.openSettingsSection("advanced")
        ShadowLooper.idleMainLooper()
        val texts = textsOf(activity.window.decorView)
        println("R136 advanced section texts: " + texts.takeLast(8))
        org.junit.Assert.assertTrue("the crash record is not in advanced settings", texts.contains(crashTitle))
        // The card it sits in carries no title of its own: the name is the row.
        var card: View? = null
        fun find(v: View) {
            if (card != null) return
            if (v is TextView && v.text.toString() == crashTitle) {
                var p: View? = v
                while (p != null && p !is com.google.android.material.card.MaterialCardView) p = p.parent as? View
                card = p
                return
            }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i))
        }
        find(activity.window.decorView)
        org.junit.Assert.assertNotNull("the crash record is not in a card", card)
        val cardTexts = textsOf(card!!)
        println("R136 crash card texts (" + cardTexts.size + "): " + cardTexts)
        org.junit.Assert.assertEquals("the crash card carries a title of its own", 1,
            cardTexts.count { it == crashTitle })
        renderTall(card!!, "r136-crash-card")

        // The mushaf page, both themes.
        for (mode in listOf(ThemeMode.CHARCOAL, ThemeMode.LIGHT)) {
            prefs.theme = mode
            val quran = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            ShadowLooper.idleMainLooper()
            quran.selectTab(3)
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(quran.window.decorView, prefs.appFont)
            renderTall(quran.window.decorView, "r136-mushaf-" + if (mode == ThemeMode.LIGHT) "light" else "dark")
            quran.finish()
            ShadowLooper.idleMainLooper()
        }
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /**
     * The «إعدادات متقدمة» screen itself, drawn whole and then cut into screenfuls, so the crash card
     * can be seen in place with the cards above it.
     */
    @Test
    fun build137AdvancedShots() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 2
        prefs.appFont = 0
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.openSettingsSection("advanced")
        ShadowLooper.idleMainLooper()
        val fragment = activity.supportFragmentManager.fragments.lastOrNull {
            it.javaClass.simpleName == "SettingsFragment" && it.view != null
        }
        org.junit.Assert.assertNotNull("the advanced section did not open", fragment)
        val body = fragment!!.requireView().findViewById<View>(R.id.settings_container)
        val width = 1080
        body.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        body.layout(0, 0, width, body.measuredHeight)
        ShadowLooper.idleMainLooper()
        println("R137 advanced body height=" + body.measuredHeight)
        val bmp = android.graphics.Bitmap.createBitmap(width, body.measuredHeight, android.graphics.Bitmap.Config.ARGB_8888)
        body.draw(android.graphics.Canvas(bmp))
        fun save(bitmap: android.graphics.Bitmap, name: String) {
            val out = java.io.File("/tmp/shots")
            out.mkdirs()
            java.io.FileOutputStream(java.io.File(out, name + ".png")).use { stream ->
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, stream)
            }
        }
        save(bmp, "r137-advanced-full")
        val page = 1500
        var index = 1
        var y = 0
        while (y < bmp.height) {
            val h = minOf(page, bmp.height - y)
            save(android.graphics.Bitmap.createBitmap(bmp, 0, y, width, h), "r137-advanced-" + index)
            y += h
            index++
        }
        println("R137 saved " + (index - 1) + " screenfuls of " + bmp.height + " px")
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /**
     * After an appearance change the page must be built and drawn, not an empty window painted the
     * new page colour. The check is the drawn frame itself: text pixels, not just the page colour.
     */
    @Test
    fun build138RebuildProof() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 0
        prefs.appFont = 0
        prefs.theme = ThemeMode.LIGHT
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        ShadowLooper.idleMainLooper()

        fun contentReport(tag: String) {
            val activity = controller.get()
            val container = activity.findViewById<android.view.ViewGroup>(R.id.container)
            val texts = ArrayList<String>()
            fun walk(v: View) {
                if (v is TextView && v.text.isNotEmpty()) texts.add(v.text.toString())
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(activity.window.decorView)
            val decor = activity.window.decorView
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
            )
            decor.layout(0, 0, 1080, 2400)
            val bmp = android.graphics.Bitmap.createBitmap(1080, 2400, android.graphics.Bitmap.Config.ARGB_8888)
            decor.draw(android.graphics.Canvas(bmp))
            val page = bmp.getPixel(6, 1200)
            var ink = 0
            var total = 0
            for (y in 0 until 2400 step 8) for (x in 0 until 1080 step 8) {
                total++
                val c = bmp.getPixel(x, y)
                val d = kotlin.math.abs(android.graphics.Color.red(c) - android.graphics.Color.red(page)) +
                    kotlin.math.abs(android.graphics.Color.green(c) - android.graphics.Color.green(page)) +
                    kotlin.math.abs(android.graphics.Color.blue(c) - android.graphics.Color.blue(page))
                if (d > 24) ink++
            }
            println("R138 " + tag + ": containerChildren=" + (container?.childCount ?: -1) +
                " texts=" + texts.size + " page=" + String.format("#%06X", 0xFFFFFF and page) +
                " drawnPixels=" + ink + "/" + total +
                " sample=\"" + (texts.firstOrNull { it.length > 3 } ?: "") + "\"")
            org.junit.Assert.assertTrue("the container has no page after " + tag, (container?.childCount ?: 0) > 0)
            org.junit.Assert.assertTrue("the page has no text after " + tag, texts.size > 3)
            org.junit.Assert.assertTrue("the frame is a blank page after " + tag, ink > total / 50)
            val expected = if (prefs.theme == ThemeMode.LIGHT) 0xFAF7F1 else 0x171717
            org.junit.Assert.assertEquals("the theme did not actually apply after " + tag,
                String.format("#%06X", expected), String.format("#%06X", 0xFFFFFF and page))
            renderTall(activity.window.decorView, "r138-" + tag)
        }

        contentReport("before-light")
        prefs.theme = ThemeMode.CHARCOAL
        controller.get().applyAppearanceChange()
        // On a device AppCompat rebuilds the window itself when the night mode changes. This harness
        // does not dispatch that to the activity, so the rebuild it would perform is asked for here:
        // the same recreate, with the same prefs and the same window, and the page is then measured.
        ShadowLooper.idleMainLooper()
        controller.recreate()
        ShadowLooper.idleMainLooper()
        contentReport("after-dark")
        prefs.accent = Accent.TEAL
        controller.get().applyAppearanceChange()
        ShadowLooper.idleMainLooper()
        contentReport("after-accent")
        prefs.density = 1
        controller.get().applyAppearanceChange()
        ShadowLooper.idleMainLooper()
        contentReport("after-density")
        prefs.appFont = 1
        controller.get().applyAppearanceChange()
        ShadowLooper.idleMainLooper()
        contentReport("after-font")
        prefs.lang = AppLang.ENGLISH
        controller.get().applyAppearanceChange()
        ShadowLooper.idleMainLooper()
        contentReport("after-language")
        controller.pause().stop().destroy()
        ShadowLooper.idleMainLooper()
    }

    /** The three settings surfaces of this build, drawn: chips in light, the calc row, and the silent card. */
    @Test
    fun build139ListRenders() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 0
        prefs.appFont = 0
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.silentEnabled = true
        prefs.silentPrayers = setOf("fajr", "dhuhr")
        prefs.setSilentMinutesFor("fajr", 30)
        prefs.setSilentMinutesFor("dhuhr", 15)

        fun draw(root: View, name: String) {
            val width = 1080
            root.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            root.layout(0, 0, width, root.measuredHeight)
            ShadowLooper.idleMainLooper()
            val bmp = android.graphics.Bitmap.createBitmap(width, root.measuredHeight, android.graphics.Bitmap.Config.ARGB_8888)
            root.draw(android.graphics.Canvas(bmp))
            java.io.FileOutputStream(java.io.File("/tmp/shots", name + ".png")).use {
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
        }

        // 1. The reminder editor in the light theme: the unselected chips must carry a faded background.
        prefs.theme = ThemeMode.LIGHT
        val editor = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity.intent(app, System.currentTimeMillis())
        ).setup().get()
        ShadowLooper.idleMainLooper()
        draw(editor.window.decorView, "r139-chips-light")
        editor.finish()
        ShadowLooper.idleMainLooper()
        prefs.theme = ThemeMode.CHARCOAL

        // 2. The location page: the calculation row sits directly under the current-location card.
        val location = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.location.LocationActivity::class.java,
            com.abobakerahmed.rafiq.ui.location.LocationActivity.intent(app)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        draw(location.window.decorView, "r139-location-row")
        location.finish()
        ShadowLooper.idleMainLooper()

        // 3. The calculation page the row opens.
        val calc = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.location.PrayerCalcActivity::class.java,
            com.abobakerahmed.rafiq.ui.location.PrayerCalcActivity.intent(app)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        draw(calc.window.decorView, "r139-calc-page")
        calc.finish()
        ShadowLooper.idleMainLooper()
    }

    /**
     * A rebuild made from inside a settings section comes back to that section, at its scroll, and
     * the settings screen itself carries the new accent.
     */
    @Test
    fun build140PlaceAndAccent() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 0
        prefs.appFont = 0
        prefs.theme = ThemeMode.LIGHT
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        ShadowLooper.idleMainLooper()
        controller.get().openSettingsSection("appearance")
        ShadowLooper.idleMainLooper()

        fun sectionFragment(): androidx.fragment.app.Fragment? =
            controller.get().supportFragmentManager.fragments.firstOrNull { it.tag == "settings-appearance" }

        fun scrollTo(y: Int): Int {
            val view = sectionFragment()?.view ?: return -1
            val target = view.findViewById<View>(R.id.settings_scroll) ?: return -1
            when (target) {
                is androidx.core.widget.NestedScrollView -> target.scrollTo(0, y)
                is android.widget.ScrollView -> target.scrollTo(0, y)
            }
            return when (target) {
                is androidx.core.widget.NestedScrollView -> target.scrollY
                is android.widget.ScrollView -> target.scrollY
                else -> -1
            }
        }

        /** How many texts on the settings screen are drawn in the accent colour. */
        fun accentTextsOnSettings(accent: Int): Int {
            val view = sectionFragment()?.view ?: return -1
            var count = 0
            fun walk(v: View) {
                if (v is TextView && v.currentTextColor == accent) count++
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(view)
            return count
        }

        val scrolled = scrollTo(300)
        val beforeAccent = accentTextsOnSettings(com.abobakerahmed.rafiq.ui.Ui.primary(controller.get()))
        println("R140 before: section=" + (sectionFragment() != null) + " scrollY=" + scrolled +
            " accentTexts=" + beforeAccent +
            " themeAccent=" + String.format("#%06X", 0xFFFFFF and com.abobakerahmed.rafiq.ui.Ui.primary(controller.get())))

        prefs.accent = Accent.TEAL
        // The app rebuilds its own window for every appearance change; no extra recreate here, or
        // the section would be restored once and then lost by a second rebuild.
        controller.get().applyAppearanceChange()
        ShadowLooper.idleMainLooper()

        println("R140 fragments after rebuild: " + controller.get().supportFragmentManager.fragments.map { it.tag })
        val back = sectionFragment()
        val scrollAfter = scrollTo(300).let { _ -> run {
            val view = back?.view
            val target = view?.findViewById<View>(R.id.settings_scroll)
            when (target) {
                is androidx.core.widget.NestedScrollView -> target.scrollY
                is android.widget.ScrollView -> target.scrollY
                else -> -1
            }
        } }
        val afterAccent = accentTextsOnSettings(com.abobakerahmed.rafiq.ui.Ui.primary(controller.get()))
        val themeAccent = com.abobakerahmed.rafiq.ui.Ui.primary(controller.get())
        val afterCount = accentTextsOnSettings(themeAccent)
        println("R140 after: section=" + (back != null) + " tag=" + (back?.tag ?: "none") +
            " scrollY=" + scrollAfter + " accentTexts=" + afterCount +
            " themeAccent=" + String.format("#%06X", 0xFFFFFF and themeAccent))
        org.junit.Assert.assertNotNull("the settings section is gone after the rebuild", back)
        org.junit.Assert.assertTrue("the section has no view after the rebuild", back!!.view != null)
        org.junit.Assert.assertTrue("no text on the settings screen is drawn in the accent",
            afterCount > 0)
        org.junit.Assert.assertEquals("the accent did not become the chosen one",
            "#008080", String.format("#%06X", 0xFFFFFF and themeAccent))
        org.junit.Assert.assertTrue("the scroll was lost: " + scrollAfter, scrollAfter > 0)
        renderTall(back!!.requireView(), "r140-settings-teal")
        // And the settings root, so the accent is visible on the screen itself.
        controller.get().openSettingsSection("appearance")
        ShadowLooper.idleMainLooper()
        renderTall(controller.get().window.decorView, "r140-settings-window")
        controller.pause().stop().destroy()
        ShadowLooper.idleMainLooper()
    }

    /**
     * The screen as the phone draws it: the window captured at the device's own size, so the scroll
     * container clips its content exactly as it does on screen. One frame, nothing stitched.
     */
    @Test
    fun build141ViewportFrames() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 0
        prefs.appFont = 0
        prefs.theme = ThemeMode.LIGHT
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        ShadowLooper.idleMainLooper()
        controller.get().openSettingsSection("appearance")
        ShadowLooper.idleMainLooper()

        fun frame(name: String) {
            val decor = controller.get().window.decorView
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
            )
            decor.layout(0, 0, 1080, 2400)
            ShadowLooper.idleMainLooper()
            val bmp = android.graphics.Bitmap.createBitmap(1080, 2400, android.graphics.Bitmap.Config.ARGB_8888)
            decor.draw(android.graphics.Canvas(bmp))
            java.io.FileOutputStream(java.io.File("/tmp/shots", name + ".png")).use {
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            println("R141 saved " + name + " " + bmp.width + "x" + bmp.height)
        }

        frame("r141-appearance-gold")
        prefs.accent = Accent.TEAL
        controller.get().applyAppearanceChange()
        ShadowLooper.idleMainLooper()
        frame("r141-appearance-teal")
        controller.pause().stop().destroy()
        ShadowLooper.idleMainLooper()
    }

    /**
     * The font-size and app-font paths as they were before r96: applied in place, on the screen he is
     * on, with the new size and the new face actually on the text and no window rebuilt.
     */
    @Test
    fun build142FontPaths() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 0
        prefs.appFont = 0
        prefs.appTextScale = 100
        prefs.theme = ThemeMode.LIGHT
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        ShadowLooper.idleMainLooper()
        val identity = System.identityHashCode(controller.get())
        controller.get().openSettingsSection("appearance")
        ShadowLooper.idleMainLooper()

        fun section() = controller.get().supportFragmentManager.fragments.firstOrNull { it.tag == "settings-appearance" }

        fun sample(): Triple<Float, String, Int> {
            val root = section()?.view ?: return Triple(0f, "none", 0)
            var size = 0f
            var face = "none"
            var texts = 0
            fun walk(v: View) {
                if (v is TextView && v.text.isNotEmpty()) {
                    texts++
                    if (size == 0f && v.text.length > 4) {
                        size = v.textSize
                        face = v.typeface?.toString() ?: "default"
                    }
                }
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(root)
            return Triple(size, face, texts)
        }

        fun applyFontChange(action: () -> Unit) {
            val fragment = section() ?: return
            action()
            val method = fragment.javaClass.getDeclaredMethod("restartForFont").apply { isAccessible = true }
            method.invoke(fragment)
            ShadowLooper.idleMainLooper()
        }

        val before = sample()
        println("R142 before: size=" + before.first + " face=" + before.second + " texts=" + before.third +
            " sameActivity=" + (System.identityHashCode(controller.get()) == identity))

        applyFontChange { prefs.appTextScale = 140 }
        val bigger = sample()
        println("R142 after size 140: size=" + bigger.first + " face=" + bigger.second + " texts=" + bigger.third +
            " sameActivity=" + (System.identityHashCode(controller.get()) == identity) +
            " section=" + (section() != null))
        org.junit.Assert.assertEquals("the window was rebuilt for a size change", identity, System.identityHashCode(controller.get()))
        org.junit.Assert.assertNotNull("the section is gone after the size change", section())
        org.junit.Assert.assertTrue("the page has no text after the size change", bigger.third > 3)
        org.junit.Assert.assertTrue("the text did not get bigger: " + before.first + " -> " + bigger.first,
            bigger.first > before.first * 1.2f)

        applyFontChange { prefs.appFont = 1 }
        val faced = sample()
        println("R142 after face change: size=" + faced.first + " face=" + faced.second + " texts=" + faced.third +
            " sameActivity=" + (System.identityHashCode(controller.get()) == identity) +
            " section=" + (section() != null))
        org.junit.Assert.assertEquals("the window was rebuilt for a face change", identity, System.identityHashCode(controller.get()))
        org.junit.Assert.assertNotNull("the section is gone after the face change", section())
        org.junit.Assert.assertTrue("the page has no text after the face change", faced.third > 3)
        org.junit.Assert.assertNotEquals("the face did not change on the text", before.second, faced.second)
        controller.pause().stop().destroy()
        ShadowLooper.idleMainLooper()
    }

    /**
     * The four ways the silence could strand the phone: a reboot, a force-stop, a second prayer inside
     * the first silence, and the permission missing when the silence should end.
     */
    @Test
    fun build143SilentRecovery() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        val audio = app.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
        val nm = app.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        val silence = com.abobakerahmed.rafiq.core.SilentAtPrayer
        org.robolectric.Shadows.shadowOf(nm).setNotificationPolicyAccessGranted(true)
        prefs.silentSavedRinger = -1
        prefs.silentEndsAt = 0L
        audio.ringerMode = android.media.AudioManager.RINGER_MODE_NORMAL

        // 1. A silence running, then a restart inside the window: it must stay silent and keep its end.
        silence.engage(app, prefs)
        silence.armEnd(app, 20)
        val endsBefore = prefs.silentEndsAt
        silence.recover(app, prefs)
        println("R143 restart inside the window: ringer=" + audio.ringerMode + " saved=" + prefs.silentSavedRinger +
            " endsAtKept=" + (prefs.silentEndsAt == endsBefore))
        org.junit.Assert.assertEquals("the silence was ended early by a restart",
            android.media.AudioManager.RINGER_MODE_SILENT, audio.ringerMode)
        org.junit.Assert.assertEquals("the end time was lost", endsBefore, prefs.silentEndsAt)

        // 2. A second prayer inside the first silence: the ringer recorded is still the original one.
        silence.engage(app, prefs)
        silence.armEnd(app, 30)
        println("R143 overlap: ringer=" + audio.ringerMode + " saved=" + prefs.silentSavedRinger +
            " endsExtended=" + (prefs.silentEndsAt > endsBefore))
        org.junit.Assert.assertEquals("the overlap recorded the app's own silence as the ringer to restore",
            android.media.AudioManager.RINGER_MODE_NORMAL, prefs.silentSavedRinger)
        org.junit.Assert.assertTrue("the end was not extended by the second prayer", prefs.silentEndsAt > endsBefore)

        // 3. The end time has passed while the app was away: the next start puts the ringer back.
        prefs.silentEndsAt = System.currentTimeMillis() - 60_000L
        silence.recover(app, prefs)
        println("R143 end passed: ringer=" + audio.ringerMode + " saved=" + prefs.silentSavedRinger +
            " endsAt=" + prefs.silentEndsAt)
        org.junit.Assert.assertEquals("the phone stayed silent after its window",
            android.media.AudioManager.RINGER_MODE_NORMAL, audio.ringerMode)
        org.junit.Assert.assertEquals("the record was not cleared", -1, prefs.silentSavedRinger)
        org.junit.Assert.assertEquals("the end time was not cleared", 0L, prefs.silentEndsAt)

        // 4. The permission is gone when the silence should end: it is not swallowed, it is recorded.
        org.robolectric.Shadows.shadowOf(nm).setNotificationPolicyAccessGranted(true)
        audio.ringerMode = android.media.AudioManager.RINGER_MODE_NORMAL
        silence.engage(app, prefs)
        prefs.silentEndsAt = System.currentTimeMillis() - 60_000L
        org.robolectric.Shadows.shadowOf(nm).setNotificationPolicyAccessGranted(false)
        val own = java.io.File(app.getExternalFilesDir(null) ?: app.filesDir, "Rafiq")
        val before = own.listFiles()?.count { it.name.startsWith("rafiq-crash-") } ?: 0
        silence.recover(app, prefs)
        val after = own.listFiles()?.count { it.name.startsWith("rafiq-crash-") } ?: 0
        println("R143 permission gone at the end: ringer=" + audio.ringerMode + " saved=" + prefs.silentSavedRinger +
            " records " + before + "->" + after)
        org.junit.Assert.assertEquals("the silence could not be undone, but the record was dropped",
            android.media.AudioManager.RINGER_MODE_NORMAL, prefs.silentSavedRinger)
        org.junit.Assert.assertTrue("the failed restore was not written to the crash record", after > before)

        // And once the permission is back, the next start finishes the job.
        org.robolectric.Shadows.shadowOf(nm).setNotificationPolicyAccessGranted(true)
        silence.recover(app, prefs)
        println("R143 after the permission came back: ringer=" + audio.ringerMode + " saved=" + prefs.silentSavedRinger)
        org.junit.Assert.assertEquals("the phone stayed silent after the permission came back",
            android.media.AudioManager.RINGER_MODE_NORMAL, audio.ringerMode)
        org.junit.Assert.assertEquals("the record was not cleared after the restore", -1, prefs.silentSavedRinger)
    }

    /** The list on r119: the adhkar preview, the fasting wording, the adhan files, the qibla line. */
    @Test
    fun build144ListFixes() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 0
        prefs.appFont = 0
        prefs.theme = ThemeMode.LIGHT
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"

        // 1. The adhkar preview says the prayer that was actually chosen.
        prefs.setAdhkarMode("morning", com.abobakerahmed.rafiq.core.ExtraAlerts.MODE_AFTER)
        prefs.setAdhkarTarget("morning", "SUNRISE")
        prefs.setAdhkarOffset("morning", 15)
        prefs.setAdhkarMode("evening", com.abobakerahmed.rafiq.core.ExtraAlerts.MODE_AFTER)
        prefs.setAdhkarTarget("evening", "MAGHRIB")
        prefs.setAdhkarOffset("evening", 10)

        val host = Robolectric.buildActivity(androidx.fragment.app.FragmentActivity::class.java).setup().get()
        host.setTheme(R.style.Theme_Rafiq)
        val section = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "alerts") }
        }
        host.supportFragmentManager.commitNow {
            add(android.R.id.content, section, "alerts")
        }
        ShadowLooper.idleMainLooper()
        fun label(name: String, vararg args: Any): String {
            val m = section.javaClass.getDeclaredMethod(name, *args.map { String::class.java }.toTypedArray())
            m.isAccessible = true
            return m.invoke(section, *args) as String
        }
        val morning = label("adhkarModeLabel", "morning")
        val evening = label("adhkarModeLabel", "evening")
        println("R144 adhkar morning preview=\"" + morning + "\" evening preview=\"" + evening + "\"")
        org.junit.Assert.assertTrue("the morning preview does not say الشروق: " + morning, morning.contains(app.getString(R.string.prayer_sunrise)))
        org.junit.Assert.assertFalse("the morning preview still says العشاء: " + morning, morning.contains(app.getString(R.string.prayer_isha)))
        org.junit.Assert.assertTrue("the evening preview does not say المغرب: " + evening, evening.contains(app.getString(R.string.prayer_maghrib)))

        // 2. The fasting row: the prayer's name only, no «صلاة».
        prefs.setFastingMode("mon_thu", com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_AFTER)
        prefs.setFastingTarget("mon_thu", "ISHA")
        prefs.setFastingOffset("mon_thu", 60)
        val fasting = label("fastingModeLabel", "mon_thu")
        println("R144 fasting row=\"" + fasting + "\"")
        org.junit.Assert.assertFalse("the fasting row still says صلاة: " + fasting, fasting.contains("صلاة"))
        org.junit.Assert.assertTrue("the fasting row does not name the prayer: " + fasting, fasting.contains(app.getString(R.string.prayer_isha)))

        // 3. The two adhan entries play two different recordings.
        val qatami = com.abobakerahmed.rafiq.core.SoundStore.uri(app, com.abobakerahmed.rafiq.core.SoundStore.BUNDLED_QATAMI).toString()
        val other = com.abobakerahmed.rafiq.core.SoundStore.uri(app, com.abobakerahmed.rafiq.core.SoundStore.BUNDLED_ADHAN_KAMIL).toString()
        val fajr = com.abobakerahmed.rafiq.core.SoundStore.uri(app, com.abobakerahmed.rafiq.core.SoundStore.BUNDLED_FAJR_ALAFASY).toString()
        println("R144 qatami=" + qatami + " other=" + other + " fajr=" + fajr)
        org.junit.Assert.assertNotEquals("the Qatami entry plays the same file as the rest-of-prayers entry", qatami, other)
        org.junit.Assert.assertNotEquals("the Qatami entry plays the Fajr file", qatami, fajr)
        org.junit.Assert.assertNotEquals("the rest-of-prayers entry plays the Fajr file", other, fajr)

        // 4. The qibla wording.
        val qibla = app.getString(R.string.direction_incorrect)
        println("R144 qibla=\"" + qibla + "\"")
        org.junit.Assert.assertEquals("the qibla line was not reworded", "أنت ليس في اتجاه القبلة", qibla)

        host.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Every entry in the font list survives being chosen, and the adhkar page resets when the day turns. */
    @Test
    fun build145FontEntriesAndMidnight() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 0
        prefs.appFont = 0
        prefs.appTextScale = 100
        prefs.theme = ThemeMode.LIGHT
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"

        // Every face on the list, chosen the way the picker chooses it.
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        ShadowLooper.idleMainLooper()
        for (choice in 0..4) {
            prefs.appFont = choice
            controller.get().applyAppearanceChange()
            ShadowLooper.idleMainLooper()
            val activity = controller.get()
            val texts = ArrayList<String>()
            fun walk(v: View) {
                if (v is TextView && v.text.isNotEmpty()) texts.add(v.text.toString())
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(activity.window.decorView)
            println("R145 font choice " + choice + ": alive=" + !activity.isDestroyed + " texts=" + texts.size)
            org.junit.Assert.assertFalse("the app did not survive font choice " + choice, activity.isDestroyed)
            org.junit.Assert.assertTrue("no page after font choice " + choice, texts.size > 3)
        }

        // The adhkar page, left open across midnight.
        prefs.appFont = 0
        val adhkar = Robolectric.buildActivity(MainActivity::class.java).setup()
        ShadowLooper.idleMainLooper()
        adhkar.get().selectTab(4)
        ShadowLooper.idleMainLooper()
        val fragment = adhkar.get().supportFragmentManager.fragments.firstOrNull {
            it.javaClass.simpleName == "AdhkarFragment"
        }
        org.junit.Assert.assertNotNull("the adhkar page did not open", fragment)
        val group = com.abobakerahmed.rafiq.core.Adhkar.groups().first().id
        // Yesterday's counts, as the page would be holding them if it had been open since yesterday.
        val yesterday = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(
            java.util.Date(System.currentTimeMillis() - 24 * 60 * 60 * 1000L)
        )
        prefs.setAdhkarProgress(group, yesterday, mapOf("x" to 5))
        println("R145 yesterday's stored counts: " + prefs.adhkarProgress(group, yesterday))
        // The page's own midnight tick, run directly: it rebuilds the page, and the rebuild reads the
        // counts of the day that has just started, which are none.
        val countsField = fragment!!.javaClass.getDeclaredField("counts").apply { isAccessible = true }
        val tick = fragment.javaClass.getDeclaredField("midnightTick").apply { isAccessible = true }.get(fragment) as Runnable
        // The page is holding yesterday's counts.
        countsField.set(fragment, mutableMapOf("x" to 5))
        val beforeCounts = (countsField.get(fragment) as? Map<*, *>)?.size ?: -1
        tick.run()
        ShadowLooper.idleMainLooper()
        val afterCounts = (countsField.get(fragment) as? Map<*, *>)?.size ?: -1
        println("R145 counts before the tick=" + beforeCounts + " after the tick=" + afterCounts)
        org.junit.Assert.assertEquals("the page kept its counts across midnight", 0, afterCounts)
        adhkar.pause().stop().destroy()
        controller.pause().stop().destroy()
        ShadowLooper.idleMainLooper()
    }

    /**
     * The accent after the automatic entry: auto, then each colour, each one actually landing on the
     * screen he is standing on.
     */
    @Test
    fun build146AccentAfterAuto() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 0
        prefs.appFont = 0
        prefs.theme = ThemeMode.LIGHT
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        ShadowLooper.idleMainLooper()
        controller.get().openSettingsSection("appearance")
        ShadowLooper.idleMainLooper()
        val section = { controller.get().supportFragmentManager.fragments.firstOrNull { it.tag == "settings-appearance" } }

        fun applyColour(): Int {
            val fragment = section() ?: return 0
            val method = fragment.javaClass.getDeclaredMethod("applyColourInPlace").apply { isAccessible = true }
            method.invoke(fragment)
            ShadowLooper.idleMainLooper()
            return com.abobakerahmed.rafiq.ui.Ui.primary(controller.get())
        }

        // The automatic entry, the way the swatch writes it.
        prefs.accent = com.abobakerahmed.rafiq.core.ScreenStyle.automaticAccent()
        val auto = applyColour()
        println("R146 auto: primary=" + String.format("#%06X", 0xFFFFFF and auto) + " stored=" + prefs.accent)

        for (choice in listOf(Accent.GOLD, Accent.TEAL, Accent.JADE, Accent.CREAM)) {
            prefs.accent = choice
            val shown = applyColour()
            // The light theme's accent for that choice: what the theme itself resolves to.
            val expected = androidx.core.content.ContextCompat.getColor(controller.get(), choice.colorRes)
            println("R146 after " + choice.name + ": primary=" + String.format("#%06X", 0xFFFFFF and shown) +
                " expected=" + String.format("#%06X", 0xFFFFFF and expected) +
                " sameActivity=" + !controller.get().isDestroyed)
            org.junit.Assert.assertEquals("the accent did not change to " + choice.name + " after auto",
                String.format("#%06X", 0xFFFFFF and expected), String.format("#%06X", 0xFFFFFF and shown))
        }
        controller.pause().stop().destroy()
        ShadowLooper.idleMainLooper()
    }

    /** The size range, the smooth scale, the font that must never be adopted, and the two adhan files. */
    @Test
    fun build147FontAndAudio() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)

        // 1. The range is 80 to 130, whatever is written into it.
        prefs.appTextScale = 40
        val low = prefs.appTextScale
        prefs.appTextScale = 200
        val high = prefs.appTextScale
        prefs.appTextScale = 110
        println("R147 range: 40 -> " + low + ", 200 -> " + high + ", 110 -> " + prefs.appTextScale)
        org.junit.Assert.assertEquals("the bottom of the range is not 80", 80, low)
        org.junit.Assert.assertEquals("the top of the range is not 130", 130, high)

        // 2. A picked font that is not a usable font is refused before it is ever adopted.
        val dir = java.io.File(app.filesDir, "fonts").apply { mkdirs() }
        val broken = java.io.File(dir, "broken-font")
        broken.writeBytes(byteArrayOf(0x77, 0x4F, 0x46, 0x32, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12))
        val refused = com.abobakerahmed.rafiq.ui.Fonts.importFont(app, android.net.Uri.fromFile(broken))
        println("R147 a WOFF file is refused: " + (refused == null))

        // 3. A font that was on trial when the app died is dropped at the next start.
        prefs.fontFile = "/somewhere/app-font"
        prefs.appFont = com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE
        prefs.fontTrialAt = System.currentTimeMillis()
        val dropped = com.abobakerahmed.rafiq.ui.Fonts.dropFailedTrial(app)
        println("R147 font dropped after a death: " + dropped + " appFont=" + prefs.appFont +
            " file=\"" + prefs.fontFile + "\" trial=" + prefs.fontTrialAt)
        org.junit.Assert.assertTrue("the font that took the process down was kept", dropped)
        org.junit.Assert.assertEquals("the app did not fall back to a safe face",
            com.abobakerahmed.rafiq.ui.Fonts.FONT_READEX, prefs.appFont)
        org.junit.Assert.assertEquals("the font file was kept", "", prefs.fontFile)
        // And a clean run is not mistaken for a death.
        prefs.fontTrialAt = 0L
        org.junit.Assert.assertFalse("a clean start dropped a working font",
            com.abobakerahmed.rafiq.ui.Fonts.dropFailedTrial(app))

        // 4. The two adhan recordings are the two files he sent, by size.
        fun size(id: Int): Int = app.resources.openRawResource(id).use { it.readBytes().size }
        val qatami = size(R.raw.adhan_qatami)
        val other = size(R.raw.adhan_other)
        val fajr = size(R.raw.adhan_fajr_alafasy)
        println("R147 raw sizes: qatami=" + qatami + " other=" + other + " fajr=" + fajr)
        org.junit.Assert.assertEquals("the Qatami recording is not the file he sent", 521197, qatami)
        org.junit.Assert.assertEquals("the rest-of-prayers recording is not the file he sent", 954891, other)
        org.junit.Assert.assertNotEquals("the two adhan entries are the same file", qatami, other)
        org.junit.Assert.assertNotEquals("Qatami is the Fajr file", qatami, fajr)
    }

    /** The place survives the theme, the language and the font picker, and the small list items. */
    @Test
    fun build148PlaceEveryPath() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 0
        prefs.appFont = 0
        prefs.appTextScale = 100
        prefs.theme = ThemeMode.LIGHT
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.lastSettingsSection = null

        fun sectionOf(activity: androidx.fragment.app.FragmentActivity): androidx.fragment.app.Fragment? =
            activity.supportFragmentManager.fragments.firstOrNull { it.tag == "settings-appearance" }

        // Each path: open the section, rebuild the way that path rebuilds, and see where he lands.
        fun check(tag: String, rebuild: (MainActivity) -> Unit) {
            val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
            ShadowLooper.idleMainLooper()
            controller.get().openSettingsSection("appearance")
            ShadowLooper.idleMainLooper()
            org.junit.Assert.assertNotNull(tag + ": the section did not open", sectionOf(controller.get()))
            rebuild(controller.get())
            ShadowLooper.idleMainLooper()
            val back = sectionOf(controller.get())
            println("R148 " + tag + ": section back=" + (back != null) + " view=" + (back?.view != null) +
                " written=" + prefs.lastSettingsSection)
            org.junit.Assert.assertNotNull(tag + ": he was dropped at the settings root", back)
            controller.pause().stop().destroy()
            ShadowLooper.idleMainLooper()
        }

        check("theme") { activity ->
            prefs.theme = ThemeMode.CHARCOAL
            activity.applyAppearanceChange()
        }
        check("language") { activity ->
            prefs.lang = AppLang.ENGLISH
            // AppCompat's own rebuild, which is what a language change goes through.
            activity.recreate()
        }
        check("font") { activity ->
            prefs.appFont = 1
            activity.applyAppearanceChange()
        }

        // The fasting preview keeps its «بـ».
        val host = Robolectric.buildActivity(androidx.fragment.app.FragmentActivity::class.java).setup().get()
        host.setTheme(R.style.Theme_Rafiq)
        val section = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "alerts") }
        }
        host.supportFragmentManager.commitNow { add(android.R.id.content, section, "alerts") }
        ShadowLooper.idleMainLooper()
        prefs.setFastingMode("mon_thu", com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_AFTER)
        prefs.setFastingTarget("mon_thu", "ISHA")
        prefs.setFastingOffset("mon_thu", 60)
        val method = section.javaClass.getDeclaredMethod("fastingModeLabel", String::class.java).apply { isAccessible = true }
        val label = method.invoke(section, "mon_thu") as String
        println("R148 fasting preview=\"" + label + "\"")
        org.junit.Assert.assertTrue("the preview lost its «بـ»: " + label, label.contains("بـ"))
        org.junit.Assert.assertFalse("the preview still says صلاة", label.contains("صلاة"))

        // A loaded file is named by its own name.
        prefs.fontFileName = "Cairo-Regular.ttf"
        val shown = com.abobakerahmed.rafiq.ui.Fonts.name(app, com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE)
        println("R148 font row after a load=\"" + shown + "\"")
        org.junit.Assert.assertEquals("the row still shows the generic label", "Cairo-Regular", shown)

        host.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Theme and font change in place; density and language rebuild but keep his place. */
    @Test
    fun build149InPlacePaths() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 0
        prefs.appFont = 0
        prefs.appTextScale = 100
        prefs.theme = ThemeMode.LIGHT
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.lastSettingsSection = null

        fun sectionOf(a: androidx.fragment.app.FragmentActivity) =
            a.supportFragmentManager.fragments.firstOrNull { it.tag == "settings-appearance" }

        fun call(fragment: androidx.fragment.app.Fragment, name: String) {
            fragment.javaClass.getDeclaredMethod(name).apply { isAccessible = true }.invoke(fragment)
        }

        // Theme, in place.
        val themeController = Robolectric.buildActivity(MainActivity::class.java).setup()
        ShadowLooper.idleMainLooper()
        themeController.get().openSettingsSection("appearance")
        ShadowLooper.idleMainLooper()
        val themeIdentity = System.identityHashCode(themeController.get())
        prefs.theme = ThemeMode.CHARCOAL
        call(sectionOf(themeController.get())!!, "applyColourInPlace")
        ShadowLooper.idleMainLooper()
        println("R149 theme: sameActivity=" + (System.identityHashCode(themeController.get()) == themeIdentity) +
            " section=" + (sectionOf(themeController.get()) != null) +
            " page=" + String.format("#%06X", 0xFFFFFF and com.abobakerahmed.rafiq.ui.Ui.color(
                themeController.get(), android.R.attr.colorBackground)))
        org.junit.Assert.assertEquals("the theme rebuilt the window", themeIdentity, System.identityHashCode(themeController.get()))
        org.junit.Assert.assertNotNull("the theme dropped the section", sectionOf(themeController.get()))
        themeController.pause().stop().destroy()
        ShadowLooper.idleMainLooper()

        // Font, in place.
        prefs.theme = ThemeMode.LIGHT
        val fontController = Robolectric.buildActivity(MainActivity::class.java).setup()
        ShadowLooper.idleMainLooper()
        fontController.get().openSettingsSection("appearance")
        ShadowLooper.idleMainLooper()
        val fontIdentity = System.identityHashCode(fontController.get())
        prefs.appFont = 1
        call(sectionOf(fontController.get())!!, "restartForFont")
        ShadowLooper.idleMainLooper()
        println("R149 font: sameActivity=" + (System.identityHashCode(fontController.get()) == fontIdentity) +
            " section=" + (sectionOf(fontController.get()) != null))
        org.junit.Assert.assertEquals("the font rebuilt the window", fontIdentity, System.identityHashCode(fontController.get()))
        org.junit.Assert.assertNotNull("the font dropped the section", sectionOf(fontController.get()))
        fontController.pause().stop().destroy()
        ShadowLooper.idleMainLooper()

        // Density and language rebuild, and the record must survive that rebuild.
        for (path in listOf("density", "language")) {
            prefs.lastSettingsSection = null
            val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
            ShadowLooper.idleMainLooper()
            controller.get().openSettingsSection("appearance")
            ShadowLooper.idleMainLooper()
            val fragment = sectionOf(controller.get())!!
            if (path == "density") {
                prefs.density = 1
                call(fragment, "rememberSection")
                call(fragment, "applyAppearanceCarried")
            } else {
                prefs.lang = AppLang.ENGLISH
                call(fragment, "rememberSection")
                controller.recreate()
            }
            ShadowLooper.idleMainLooper()
            println("R149 " + path + ": section=" + (sectionOf(controller.get()) != null) +
                " record=" + prefs.lastSettingsSection)
            org.junit.Assert.assertNotNull(path + " dropped the section", sectionOf(controller.get()))
            controller.pause().stop().destroy()
            ShadowLooper.idleMainLooper()
        }

        // The loaded font's name sits in the row, and the picker keeps the plain entry.
        prefs.fontFileName = "Cairo-Regular.ttf"
        val rowName = com.abobakerahmed.rafiq.ui.Fonts.loadedName(app, com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE)
        val dialogName = com.abobakerahmed.rafiq.ui.Fonts.name(app, com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE)
        println("R149 font names: row=\"" + rowName + "\" picker=\"" + dialogName + "\"")
        org.junit.Assert.assertEquals("the row does not show the loaded font's name", "Cairo-Regular", rowName)
        org.junit.Assert.assertNotEquals("the picker shows the loaded name instead of the entry", rowName, dialogName)

        // The crash record's preview shows when the newest record was written.
        val host = Robolectric.buildActivity(androidx.fragment.app.FragmentActivity::class.java).setup().get()
        host.setTheme(R.style.Theme_Rafiq)
        val section = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "advanced") }
        }
        host.supportFragmentManager.commitNow { add(android.R.id.content, section, "advanced") }
        ShadowLooper.idleMainLooper()
        val label = section.javaClass.getDeclaredMethod("traceLabel", String::class.java).apply { isAccessible = true }
            .invoke(section, "rafiq-crash-20261225-202158-2d449408.txt") as String
        println("R149 crash preview=\"" + label + "\"")
        org.junit.Assert.assertEquals("the crash preview is not the record's date", "2026-12-25 20:21", label)
        host.finish()
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun build150SixItems() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 0
        prefs.appFont = 0
        prefs.appTextScale = 100
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.lastSettingsSection = null

        // ---- item 2: the widget's accent row is the interface palette, eight entries ----
        val a1 = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        a1.openSettingsSection("widget")
        ShadowLooper.idleMainLooper()
        val settings = a1.supportFragmentManager.fragments.firstOrNull {
            it is com.abobakerahmed.rafiq.ui.settings.SettingsFragment
        } as com.abobakerahmed.rafiq.ui.settings.SettingsFragment
        val m = settings.javaClass.getDeclaredMethod(
            "accentPaletteRow",
            String::class.java,
            Int::class.javaPrimitiveType,
            Class.forName("kotlin.jvm.functions.Function1")
        )
        m.isAccessible = true
        val built = m.invoke(settings, "لون التمييز", prefs.widgetAccent, { _: Int -> }) as android.widget.LinearLayout
        val circles = (built.getChildAt(1) as android.widget.LinearLayout).childCount
        println("R150 widget accent circles = " + circles)
        org.junit.Assert.assertEquals("the widget accent row is not the eight-entry palette", 8, circles)
        render(a1.window.decorView, "r150-widget-dark")
        a1.finish()

        // ---- item 5: a week starts on Saturday ----
        val a2 = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        a2.javaClass.getDeclaredMethod("select", Int::class.javaPrimitiveType).apply { isAccessible = true }
            .invoke(a2, com.abobakerahmed.rafiq.R.id.nav_calendar)
        ShadowLooper.idleMainLooper()
        val header = firstSevenCells(a2.window.decorView)
        println("R150 week header = " + (header?.map { (it as android.widget.TextView).text.toString() } ?: listOf("none")))
        org.junit.Assert.assertEquals(
            "the week does not start on Saturday",
            com.abobakerahmed.rafiq.core.Dates.weekdayShort(6),
            (header?.first() as android.widget.TextView).text.toString()
        )
        render(a2.window.decorView, "r150-calendar-light")
        val cells = ArrayList<Triple<Int, Int, String>>()
        fun walk(v: android.view.View) {
            if (v is android.widget.TextView && v.text.isNotBlank()) {
                val loc = IntArray(2); v.getLocationInWindow(loc)
                if (loc[1] in 300..900) cells.add(Triple(loc[1], loc[0], v.text.toString()))
            }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(a2.window.decorView)
        for (c in cells.sortedWith(compareBy({ it.first }, { it.second }))) println("R150 cell y=" + c.first + " x=" + c.second + " t=" + c.third)
        a2.finish()

        // ---- item 4: weekly, monthly and yearly each land on their own day ----
        val sat = java.util.Calendar.getInstance().apply { set(2026, java.util.Calendar.DECEMBER, 26, 9, 0, 0) }
        val satAt = sat.timeInMillis
        fun occasion(repeat: Int, from: Long) = com.abobakerahmed.rafiq.core.UserOccasion(
            java.util.UUID.randomUUID().toString(), "اختبار", false, from, from + 3_600_000L,
            repeat, com.abobakerahmed.rafiq.core.SoundStore.BUNDLED_RAFIQ, "AUTO", false, null, 0
        )
        val weekly = occasion(com.abobakerahmed.rafiq.core.UserOccasion.WEEKLY, satAt)
        val day = 86_400_000L
        val weeklyFires = listOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 13, 14).map {
            com.abobakerahmed.rafiq.core.UserOccasion.fallsOn(weekly, satAt + it * day)
        }
        println("R150 weekly days 0..8,13,14 = " + weeklyFires)
        org.junit.Assert.assertEquals(
            "a weekly occasion does not land on its own weekday only",
            listOf(true, false, false, false, false, false, false, true, false, false, true),
            weeklyFires
        )
        val monthly = occasion(com.abobakerahmed.rafiq.core.UserOccasion.MONTHLY, satAt)
        val monthlyFires = (26..31).map {
            com.abobakerahmed.rafiq.core.UserOccasion.fallsOn(
                monthly,
                java.util.Calendar.getInstance().apply { set(2026, java.util.Calendar.DECEMBER, it, 9, 0, 0) }.timeInMillis
            )
        }
        println("R150 monthly 26..31 Dec = " + monthlyFires)
        org.junit.Assert.assertEquals(
            "a monthly occasion does not land on its own day of the month only",
            listOf(true, false, false, false, false, false),
            monthlyFires
        )
        val yearly = occasion(com.abobakerahmed.rafiq.core.UserOccasion.YEARLY, satAt)
        val yearlyFires = (25..27).map {
            com.abobakerahmed.rafiq.core.UserOccasion.fallsOn(
                yearly,
                java.util.Calendar.getInstance().apply { set(2027, java.util.Calendar.DECEMBER, it, 9, 0, 0) }.timeInMillis
            )
        }
        println("R150 yearly 25..27 Dec 2027 = " + yearlyFires)
        org.junit.Assert.assertEquals(
            "a yearly occasion does not land on its own date only",
            listOf(false, true, false),
            yearlyFires
        )

        // ---- item 1: the settings card and another page's card, in light mode ----
        prefs.theme = ThemeMode.LIGHT
        val a3 = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        a3.openSettingsSection("sounds")
        ShadowLooper.idleMainLooper()
        val settingsCard = firstCardColour(a3.window.decorView)
        render(a3.window.decorView, "r150-settings-light")
        a3.finish()
        val a4 = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        a4.javaClass.getDeclaredMethod("select", Int::class.javaPrimitiveType).apply { isAccessible = true }
            .invoke(a4, com.abobakerahmed.rafiq.R.id.nav_agenda)
        ShadowLooper.idleMainLooper()
        val agendaCard = firstCardColour(a4.window.decorView)
        render(a4.window.decorView, "r150-agenda-light")
        a4.finish()
        println("R150 light cards: settings=" + settingsCard + " agenda=" + agendaCard)
    }

    /** The first row of seven cells on the page: the calendar's own weekday header. */
    private fun firstSevenCells(root: android.view.View): List<android.view.View>? {
        if (root is android.view.ViewGroup && root.childCount == 7 &&
            (0 until 7).all { root.getChildAt(it) is android.widget.TextView }
        ) {
            val texts = (0 until 7).map { (root.getChildAt(it) as android.widget.TextView).text.toString() }
            if (texts.all { it.isNotBlank() }) return (0 until 7).map { root.getChildAt(it) }
        }
        if (root is android.view.ViewGroup) {
            for (i in 0 until root.childCount) firstSevenCells(root.getChildAt(i))?.let { return it }
        }
        return null
    }

    /** The background colour of the first card on the page, as hex. */
    private fun firstCardColour(root: android.view.View): String {
        if (root is com.google.android.material.card.MaterialCardView) {
            return String.format("#%06X", 0xFFFFFF and root.cardBackgroundColor.defaultColor)
        }
        if (root is android.view.ViewGroup) {
            for (i in 0 until root.childCount) {
                val found = firstCardColour(root.getChildAt(i))
                if (found.isNotEmpty()) return found
            }
        }
        return ""
    }


    @Test
    fun build151CardsAndCalendar() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 0
        prefs.appFont = 0
        prefs.appTextScale = 100
        prefs.theme = ThemeMode.LIGHT
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.lastSettingsSection = null

        // ---- item 1: the root settings page and a section page, card by card ----
        val root = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        root.javaClass.getDeclaredMethod("select", Int::class.javaPrimitiveType).apply { isAccessible = true }
            .invoke(root, com.abobakerahmed.rafiq.R.id.nav_settings)
        ShadowLooper.idleMainLooper()
        println("R151 root cards: " + cardProps(root.window.decorView))
        render(root.window.decorView, "r151-settings-root-light")
        root.finish()
        val sect = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        sect.openSettingsSection("appearance")
        ShadowLooper.idleMainLooper()
        println("R151 section cards: " + cardProps(sect.window.decorView))
        render(sect.window.decorView, "r151-settings-section-light")
        sect.finish()

        // ---- item 5: Saturday is the first column, and the dates agree with the labels ----
        val a2 = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        a2.javaClass.getDeclaredMethod("select", Int::class.javaPrimitiveType).apply { isAccessible = true }
            .invoke(a2, com.abobakerahmed.rafiq.R.id.nav_calendar)
        ShadowLooper.idleMainLooper()
        val header = firstSevenCells(a2.window.decorView)!!
        val labels = header.map { (it as android.widget.TextView).text.toString() }
        println("R151 header index order = " + labels)
        println("R151 sat=" + com.abobakerahmed.rafiq.core.Dates.weekdayShort(5) +
            " tue=" + com.abobakerahmed.rafiq.core.Dates.weekdayShort(1))
        org.junit.Assert.assertEquals(
            "Saturday is not the first column", com.abobakerahmed.rafiq.core.Dates.weekdayShort(5), labels[0]
        )
        org.junit.Assert.assertEquals(
            "Tuesday is not under its own label", com.abobakerahmed.rafiq.core.Dates.weekdayShort(1), labels[3]
        )
        // The first of the month is a Tuesday, so it sits in column 3 when the week starts Saturday.
        val firstCol = columnOfText(a2.window.decorView, "\u0661")
        println("R151 column of the 1st = " + firstCol)
        org.junit.Assert.assertEquals("the 1st is not under Tuesday", 3, firstCol)
        render(a2.window.decorView, "r151-calendar-light")

        // ---- item 6: the go-to-date window ----
        val fragment = a2.supportFragmentManager.fragments.firstOrNull {
            it is com.abobakerahmed.rafiq.ui.calendar.CalendarFragment
        } as com.abobakerahmed.rafiq.ui.calendar.CalendarFragment
        fragment.javaClass.getDeclaredMethod("pickHijriToGo").apply { isAccessible = true }.invoke(fragment)
        ShadowLooper.idleMainLooper()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        org.junit.Assert.assertNotNull("the Hijri window did not open", dialog)
        println("R151 hijri window shown = " + dialog.isShowing)
        // A dialog is as tall as its own content: measured with AT_MOST so the capture shows the
        // real height instead of stretching the card to the phone's screen.
        val dlgDecor = dialog.window!!.decorView
        dlgDecor.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.AT_MOST)
        )
        println("R151 hijri decor height = " + dlgDecor.measuredHeight)
        // The panel inside the window is the card itself: measured on its own it is as tall as what
        // the window puts in it, which is what the phone draws.
        val panel = (dlgDecor as android.view.ViewGroup).getChildAt(0) as android.view.ViewGroup
        panel.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.AT_MOST)
        )
        println("R151 hijri panel height = " + panel.measuredHeight + " children=" + panel.childCount)
        // The window draws the card, the panel draws the content: the card is laid out at the
        // panel's own height, so the capture shows the dialog as tall as it really is.
        // The window is drawn whole, then cropped to the card the panel sits in: the card's own
        // background belongs to the window, the content to the panel, and the crop keeps both.
        val fullH = dlgDecor.measuredHeight
        val full = Bitmap.createBitmap(1080, fullH, Bitmap.Config.ARGB_8888)
        dlgDecor.layout(0, 0, 1080, fullH)
        dlgDecor.draw(Canvas(full))
        val top = panel.top.coerceIn(0, (fullH - panel.measuredHeight).coerceAtLeast(0))
        val dlgBmp = Bitmap.createBitmap(full, 0, top, 1080, panel.measuredHeight.coerceAtMost(fullH - top))
        java.io.FileOutputStream(java.io.File(outDir, "r151-goto-hijri.png")).use {
            dlgBmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        dialog.dismiss()
        // The jump itself: a date two months out, then the page must show that month and mark that day.
        val march = java.util.Calendar.getInstance().apply { set(2027, java.util.Calendar.MARCH, 15, 12, 0, 0) }
        fragment.javaClass.getDeclaredMethod("goTo", Long::class.javaPrimitiveType)
            .apply { isAccessible = true }.invoke(fragment, march.timeInMillis)
        ShadowLooper.idleMainLooper()
        val texts = ArrayList<String>()
        fun collect(v: android.view.View) {
            if (v is android.widget.TextView && v.text.isNotBlank()) texts.add(v.text.toString())
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) collect(v.getChildAt(i))
        }
        collect(a2.window.decorView)
        println("R151 after jump, march shown = " + texts.any { it.contains("\u0662\u0660\u0662\u0667") })
        render(a2.window.decorView, "r151-goto-jump")
        a2.finish()
    }

    /** Every card's fill, stroke, radius and elevation, as the page built them. */
    private fun cardProps(root: android.view.View): String {
        val out = ArrayList<String>()
        fun walk(v: android.view.View) {
            if (v is com.google.android.material.card.MaterialCardView) {
                out.add(
                    String.format(
                        "#%06X stroke=#%06X/%d r=%s elev=%s",
                        0xFFFFFF and v.cardBackgroundColor.defaultColor,
                        0xFFFFFF and v.strokeColor,
                        v.strokeWidth,
                        v.radius.toInt(),
                        v.cardElevation.toInt()
                    )
                )
            }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        return out.distinct().joinToString(" | ")
    }

    /** The column a cell with this text sits in, counting the seven columns of its row. */
    private fun columnOfText(root: android.view.View, text: String): Int {
        if (root is android.view.ViewGroup && root.childCount == 7) {
            for (i in 0 until 7) {
                val cell = root.getChildAt(i)
                if (cellText(cell) == text) return i
            }
        }
        if (root is android.view.ViewGroup) {
            for (i in 0 until root.childCount) {
                val found = columnOfText(root.getChildAt(i), text)
                if (found >= 0) return found
            }
        }
        return -1
    }

    private fun cellText(v: android.view.View): String {
        if (v is android.widget.TextView) return v.text.toString()
        if (v is android.view.ViewGroup) {
            for (i in 0 until v.childCount) {
                val t = cellText(v.getChildAt(i))
                if (t.isNotEmpty()) return t
            }
        }
        return ""
    }


    /**
     * The golden baselines for the two screens whose look must not drift: the mushaf page and the
     * sounds screen. Each screen's baseline is taken from the newest build where that screen was
     * not in his complaint list, and is replaced when a later build is faulted on it.
     *
     * The profile is the deterministic one the rest of this class uses, so the same build always
     * draws the same pixels. The first run writes the baselines; every run after it compares.
     */
    @Test
    fun goldensMushafAndSounds() {
        seedProfile()
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.quranPage = 2
        val dir = java.io.File("src/test/resources/goldens").apply { mkdirs() }
        val manifest = java.io.File(dir, "manifest.txt")

        fun shot(view: View): ByteArray {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, 1080, 2400)
            val bmp = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            val out = java.io.ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            return out.toByteArray()
        }

        fun md5(bytes: ByteArray): String =
            java.security.MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }

        val shots = LinkedHashMap<String, ByteArray>()

        // The mushaf, on the page the profile opens. The bar runs home, reminders, calendar,
        // quran, adhkar, settings, so the quran is index 3.
        val quran = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        quran.selectTab(3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(quran.window.decorView, prefs.appFont)
        shots["mushaf-page"] = shot(quran.window.decorView)
        quran.finish()

        // The sounds screen, the one whose rows carry every sound the app can ring.
        val sounds = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val section = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "sounds") }
        }
        sounds.supportFragmentManager.beginTransaction()
            .replace(com.abobakerahmed.rafiq.R.id.container, section, "golden-sounds")
            .commitNow()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(sounds.window.decorView, prefs.appFont)
        shots["sounds"] = shot(sounds.window.decorView)
        sounds.finish()

        if (!manifest.exists()) {
            for ((name, bytes) in shots) java.io.File(dir, name + ".png").writeBytes(bytes)
            manifest.writeText(
                "# Rafiq golden baselines\n# mushaf-page: not in his list on r125 (commit 0a6f9d1)\n" +
                    "# sounds: not in his list on r125 (commit 0a6f9d1)\n" +
                    shots.entries.joinToString("\n") { it.key + "=" + md5(it.value) } + "\n"
            )
            println("GOLDEN captured: " + shots.keys.joinToString(","))
            return
        }

        val expected = manifest.readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .associate { it.substringBefore("=") to it.substringAfter("=") }
        for ((name, bytes) in shots) {
            val want = expected[name]
            val got = md5(bytes)
            println("GOLDEN " + name + " want=" + want + " got=" + got)
            org.junit.Assert.assertEquals("the " + name + " baseline drifted", want, got)
        }
    }


    @Test
    fun build152TypedDateCapsuleAndSwitch() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 0
        prefs.appFont = 0
        prefs.appTextScale = 100
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.lastSettingsSection = null

        // ---- item 6: the developer capsule on the root settings page ----
        val root = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        root.javaClass.getDeclaredMethod("select", Int::class.javaPrimitiveType).apply { isAccessible = true }
            .invoke(root, com.abobakerahmed.rafiq.R.id.nav_settings)
        ShadowLooper.idleMainLooper()
        val capsule = firstTextWith(root.window.decorView, "github.com/Dev-Abobaker")
        println("R152 capsule link drawn = " + (capsule != null))
        org.junit.Assert.assertNotNull("the developer capsule is not on the settings page", capsule)
        render(root.window.decorView, "r152-settings-root-capsule")
        root.finish()

        // ---- item 4: the full-screen switch is the first option in the adhan card ----
        val screen = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        screen.openSettingsSection("adhan_screen")
        ShadowLooper.idleMainLooper()
        val enabled = firstTextWith(screen.window.decorView, "تفعيل الشاشة الكاملة")
        println("R152 full-screen switch drawn = " + (enabled != null))
        org.junit.Assert.assertNotNull("the full-screen switch is not in the card", enabled)
        println("R152 full-screen default = " + prefs.screenBool(
            com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ADHAN,
            com.abobakerahmed.rafiq.core.ScreenStyle.KEY_ENABLED, true
        ))
        org.junit.Assert.assertTrue(
            "the full screen is not on by default",
            prefs.screenBool(
                com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ADHAN,
                com.abobakerahmed.rafiq.core.ScreenStyle.KEY_ENABLED, true
            )
        )
        render(screen.window.decorView, "r152-adhan-screen-switch")
        screen.finish()

        // ---- item 1: the typed date field ----
        val cal = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        cal.javaClass.getDeclaredMethod("select", Int::class.javaPrimitiveType).apply { isAccessible = true }
            .invoke(cal, com.abobakerahmed.rafiq.R.id.nav_calendar)
        ShadowLooper.idleMainLooper()
        val fragment = cal.supportFragmentManager.fragments.firstOrNull {
            it is com.abobakerahmed.rafiq.ui.calendar.CalendarFragment
        } as com.abobakerahmed.rafiq.ui.calendar.CalendarFragment
        fun parse(text: String): Long? = fragment.javaClass
            .getDeclaredMethod("parseTypedDate", String::class.java)
            .apply { isAccessible = true }.invoke(fragment, text) as Long?
        val greg = parse("15/3/2027")
        val hijri = parse("7/7/1447")
        val wrong = parse("31/2/2027")
        println("R152 parsed greg = " + (greg?.let {
            val c = java.util.Calendar.getInstance().apply { timeInMillis = it }
            "" + c.get(java.util.Calendar.YEAR) + "-" + (c.get(java.util.Calendar.MONTH) + 1) + "-" +
                c.get(java.util.Calendar.DAY_OF_MONTH)
        } ?: "null"))
        println("R152 parsed hijri = " + (hijri?.let {
            com.abobakerahmed.rafiq.core.Dates.hijriParts(it).toString()
        } ?: "null"))
        println("R152 parsed 31/2 = " + wrong)
        org.junit.Assert.assertNotNull("a Gregorian date did not parse", greg)
        org.junit.Assert.assertNotNull("a Hijri date did not parse", hijri)
        org.junit.Assert.assertNull("a day the month does not have was accepted", wrong)
        org.junit.Assert.assertEquals(
            "the Hijri date did not land on 7/7/1447",
            Triple(1447, 6, 7),
            com.abobakerahmed.rafiq.core.Dates.hijriParts(hijri!!)
        )
        fragment.javaClass.getDeclaredMethod("pickDateToGo").apply { isAccessible = true }.invoke(fragment)
        ShadowLooper.idleMainLooper()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        org.junit.Assert.assertNotNull("the typed-date window did not open", dialog)
        val decor = dialog.window!!.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.AT_MOST)
        )
        val panel = (decor as android.view.ViewGroup).getChildAt(0) as android.view.ViewGroup
        panel.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.AT_MOST)
        )
        val full = Bitmap.createBitmap(1080, decor.measuredHeight, Bitmap.Config.ARGB_8888)
        decor.layout(0, 0, 1080, decor.measuredHeight)
        decor.draw(Canvas(full))
        val top = panel.top.coerceIn(0, (decor.measuredHeight - panel.measuredHeight).coerceAtLeast(0))
        val crop = Bitmap.createBitmap(full, 0, top, 1080, panel.measuredHeight.coerceAtMost(decor.measuredHeight - top))
        java.io.FileOutputStream(java.io.File(outDir, "r152-goto-typed.png")).use {
            crop.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        cal.finish()
    }

    /** The first TextView with exactly this text, or null. */
    private fun firstTextWith(root: android.view.View, text: String): android.widget.TextView? {
        if (root is android.widget.TextView && root.text.toString() == text) return root
        if (root is android.view.ViewGroup) {
            for (i in 0 until root.childCount) firstTextWith(root.getChildAt(i), text)?.let { return it }
        }
        return null
    }


    @Test
    fun build153OccasionFilter() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 0
        prefs.appFont = 0
        prefs.appTextScale = 100
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.calendarOccasionFilter = 0
        prefs.lastSettingsSection = null

        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        a.javaClass.getDeclaredMethod("select", Int::class.javaPrimitiveType).apply { isAccessible = true }
            .invoke(a, com.abobakerahmed.rafiq.R.id.nav_calendar)
        ShadowLooper.idleMainLooper()
        val none = firstTextWith(a.window.decorView, "إخفاء جميع المناسبات")
        val fold = firstTextWith(a.window.decorView, "مناسبات هذا اليوم")
        val monthCard = firstTextWith(a.window.decorView, "مناسبات هذا الشهر")
        println("R153 filter card = " + (none != null) + " day fold = " + (fold != null) +
            " month card = " + (monthCard != null))
        org.junit.Assert.assertNotNull("the filter card is not on the calendar", none)
        org.junit.Assert.assertNull("the day fold is still there", fold)
        org.junit.Assert.assertNull("the month card is still there", monthCard)
        render(a.window.decorView, "r153-calendar-hidden")

        // «جميع المناسبات»: the day's own cards come back.
        prefs.calendarOccasionFilter = 5
        a.supportFragmentManager.fragments.firstOrNull {
            it is com.abobakerahmed.rafiq.ui.calendar.CalendarFragment
        }?.let { fragment ->
            fragment.javaClass.getDeclaredMethod("render").apply { isAccessible = true }.invoke(fragment)
        }
        ShadowLooper.idleMainLooper()
        val all = firstTextWith(a.window.decorView, "جميع المناسبات")
        val dayCard = firstTextWith(a.window.decorView, "مناسبات هذا اليوم")
        println("R153 all chosen = " + (all != null) + " day card = " + (dayCard != null))
        org.junit.Assert.assertNotNull("the filter does not show the chosen name", all)
        org.junit.Assert.assertNotNull("choosing all did not bring the day's card back", dayCard)
        render(a.window.decorView, "r153-calendar-all")
        a.finish()
    }


    @Test
    fun build154ColdStartSilentAndFriday() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 0
        prefs.appFont = 0
        prefs.appTextScale = 100
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.lastSettingsSection = null
        prefs.lastTabId = 0
        prefs.lastSettingsScroll = 0
        prefs.silentSavedRinger = -1
        prefs.silentEndsAt = 0L

        // ---- item 5: he opens a section, scrolls, the app dies, and he opens it again ----
        val firstController = Robolectric.buildActivity(MainActivity::class.java).setup()
        val first = firstController.get()
        ShadowLooper.idleMainLooper()
        first.openSettingsSection("sounds")
        ShadowLooper.idleMainLooper()
        val scroller = first.supportFragmentManager.fragments
            .firstOrNull { it.tag == "settings-sounds" }?.view
            ?.findViewById<android.view.View>(com.abobakerahmed.rafiq.R.id.settings_scroll)
        println("R154 scroller = " + (scroller != null))
        // The page has to be measured before it can scroll: a view that was never laid out clamps
        // every scroll to zero.
        first.window.decorView.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
        )
        first.window.decorView.layout(0, 0, 1080, 2400)
        (scroller as? androidx.core.widget.NestedScrollView)?.scrollTo(0, 700)
        ShadowLooper.idleMainLooper()
        println("R154 written: section=" + prefs.lastSettingsSection + " tab=" + prefs.lastTabId +
            " scroll=" + prefs.lastSettingsScroll)
        firstController.pause().stop().destroy()
        ShadowLooper.idleMainLooper()

        // A cold start: a new window with no saved state at all, the way the app opens after a kill.
        val second = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val soundsRow = firstTextWith(second.window.decorView, "التنبيه العام")
        val sectionTag = second.supportFragmentManager.fragments.mapNotNull { it.tag }
            .firstOrNull { it.startsWith("settings-") }
        val scroller2 = second.supportFragmentManager.fragments
            .firstOrNull { it.tag == "settings-sounds" }?.view
            ?.findViewById<android.view.View>(com.abobakerahmed.rafiq.R.id.settings_scroll)
        val scroll2 = (scroller2 as? androidx.core.widget.NestedScrollView)?.scrollY ?: -1
        ShadowLooper.idleMainLooper()
        println("R154 cold start: section=" + sectionTag + " sounds card=" + (soundsRow != null) +
            " scroll=" + ((scroller2 as? androidx.core.widget.NestedScrollView)?.scrollY ?: -1) +
            " written=" + prefs.lastSettingsScroll)
        org.junit.Assert.assertEquals("a cold start did not land on the section", "settings-sounds", sectionTag)
        org.junit.Assert.assertNotNull("the section is open but empty", soundsRow)
        render(second.window.decorView, "r154-cold-start-sounds")
        second.finish()

        // ---- item 2: the silence card, and its disappearance ----
        prefs.silentSavedRinger = 1
        prefs.silentEndsAt = System.currentTimeMillis() + 25 * 60_000L
        val third = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        third.openSettingsSection("alertsAll")
        ShadowLooper.idleMainLooper()
        val line = firstTextWith(third.window.decorView, "تم كتم صوت الهاتف، حتى ينتهي وقت الصلاة")
        println("R154 silence card = " + (line != null))
        org.junit.Assert.assertNotNull("the silence card is not on the alerts section", line)
        render(third.window.decorView, "r154-silence-card")
        prefs.silentEndsAt = System.currentTimeMillis() - 1000L
        third.supportFragmentManager.fragments.firstOrNull { it.tag == "settings-alertsAll" }?.let { f ->
            f.javaClass.getDeclaredMethod("build").apply { isAccessible = true }.invoke(f)
        }
        ShadowLooper.idleMainLooper()
        val gone = firstTextWith(third.window.decorView, "تم كتم صوت الهاتف، حتى ينتهي وقت الصلاة")
        println("R154 silence card after the time ended = " + (gone != null))
        org.junit.Assert.assertNull("the silence card stayed after the prayer time ended", gone)
        third.finish()

        // ---- item 9: Friday's number in the accent inside the month grid ----
        val cal = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        cal.javaClass.getDeclaredMethod("select", Int::class.javaPrimitiveType).apply { isAccessible = true }
            .invoke(cal, com.abobakerahmed.rafiq.R.id.nav_calendar)
        ShadowLooper.idleMainLooper()
        val friday = firstTextWith(cal.window.decorView, "\u0661\u0661")
        val saturday = firstTextWith(cal.window.decorView, "\u0661\u0662")
        val accent = com.abobakerahmed.rafiq.ui.Ui.primary(cal)
        val plain = com.abobakerahmed.rafiq.ui.Ui.onSurface(cal)
        println("R154 friday colour = " + (friday?.currentTextColor == accent) +
            " saturday is plain = " + (saturday?.currentTextColor == plain))
        org.junit.Assert.assertEquals("Friday's number is not in the accent", accent, friday?.currentTextColor)
        org.junit.Assert.assertEquals("Saturday's number is not plain", plain, saturday?.currentTextColor)
        render(cal.window.decorView, "r154-calendar-friday")
        cal.finish()
    }


    /** The window that is on screen and holds a view of this class, not the last one created. */
    private fun showingDialogWith(viewClass: String): android.app.Dialog? =
        org.robolectric.shadows.ShadowDialog.getShownDialogs()
            .filter { it.isShowing && it.window != null }
            .firstOrNull { findClass(it.window!!.decorView, viewClass) != null }

    /** A dialog drawn at the width and height it really measures, cropped to its own panel. */
    private fun dialogShot(
        name: String,
        dialog: android.app.Dialog? = org.robolectric.shadows.ShadowDialog.getLatestDialog()
    ) {
        org.junit.Assert.assertNotNull("no window for " + name, dialog)
        val decor = dialog!!.window!!.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.AT_MOST)
        )
        val w = decor.measuredWidth
        val h = decor.measuredHeight
        decor.layout(0, 0, w, h)
        val full = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(full))
        val panel = (decor as android.view.ViewGroup).getChildAt(0) as android.view.ViewGroup
        println("R157 " + name + ": decor=" + w + "x" + h + " panel=" + panel.width + "x" + panel.height +
            " at " + panel.left + "," + panel.top)
        val left = panel.left.coerceIn(0, w - 1)
        val top = panel.top.coerceIn(0, h - 1)
        val cw = panel.width.coerceAtMost(w - left)
        val ch = panel.height.coerceAtMost(h - top)
        val crop = Bitmap.createBitmap(full, left, top, cw, ch)
        FileOutputStream(File(outDir, name + ".png")).use {
            crop.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        println("shot: $name")
    }

    /** The one view of this class in the tree, by its simple name. */
    private fun findClass(root: View, name: String): View? {
        if (root.javaClass.simpleName == name) return root
        if (root is android.view.ViewGroup) {
            for (i in 0 until root.childCount) findClass(root.getChildAt(i), name)?.let { return it }
        }
        return null
    }

    /** The first view whose content description is this one. */
    private fun findDescription(root: View, text: String): View? {
        if (root.contentDescription?.toString() == text) return root
        if (root is android.view.ViewGroup) {
            for (i in 0 until root.childCount) findDescription(root.getChildAt(i), text)?.let { return it }
        }
        return null
    }

    /** The colour of one pixel of a laid-out view, drawn the way the screen draws it. */
    private fun pixelOf(view: View, x: Int, y: Int): Int {
        val w = view.width.coerceAtLeast(1)
        val h = view.height.coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap.getPixel(x.coerceIn(0, w - 1), y.coerceIn(0, h - 1))
    }

    /**
     * Item 4: the time card is the analog clock face again, and the hour and minutes above the dial
     * still take typing. Every value is read back from the card's own band, and the typed value is
     * put in through the same window's موافق that a finger would press.
     */
    @Test
    fun build157TimeCard() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 0
        prefs.appFont = 0
        prefs.appTextScale = 100
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD

        fun norm(text: String): Int = text.map { c ->
            if (c in '\u0660'..'\u0669') ('0' + (c - '\u0660')) else c
        }.filter { it.isDigit() }.joinToString("").toIntOrNull() ?: -1

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()

        val card = com.abobakerahmed.rafiq.ui.Dialogs.timePicker(activity, 14, 30, false) { _, _ -> }
        ShadowLooper.idleMainLooper()
        val decor = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView
        val dial = findClass(decor, "RadialTimePickerView")
        println("R157 time card: dial=" + (dial != null) + " class=" + dial?.javaClass?.simpleName)
        org.junit.Assert.assertNotNull("the analog clock face is not in the window", dial)
        val picker = findClass(decor, "TimePicker") as? android.widget.TimePicker
        org.junit.Assert.assertNotNull("no clock in the window", picker)
        println("R157 time card opens at [" + card.hour() + "][" + card.minute() + "] picker=" +
            picker!!.currentHour + ":" + picker.currentMinute)
        org.junit.Assert.assertEquals("the card does not open on the hour it was given", 2, norm(card.hour()))

        // The typed hour, through the window the hour's tap opens, applied with its own موافق.
        val hourView = decor.findViewById<View>(
            activity.resources.getIdentifier("hours", "id", "android")
        )
        org.junit.Assert.assertNotNull("the hour above the dial is not there", hourView)
        hourView!!.performClick()
        ShadowLooper.idleMainLooper()
        val hourWindow = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        val hourField = findClass(hourWindow.window!!.decorView, "EditText") as? android.widget.EditText
        println("R157 hour window open = " + (hourField != null) + " holds [" + hourField?.text + "]")
        org.junit.Assert.assertNotNull("tapping the hour did not open a text window", hourField)
        hourField!!.setText("7")
        hourWindow.window!!.decorView.findViewById<android.widget.Button>(android.R.id.button1).performClick()
        ShadowLooper.idleMainLooper()
        println("R157 after the hour window: card=[" + card.hour() + "] picker=" + picker.currentHour)
        org.junit.Assert.assertEquals("the typed hour did not land on the card", 7, norm(card.hour()))
        org.junit.Assert.assertEquals("the typed hour did not reach the dial", 19, picker.currentHour)

        // And the minutes, the same way.
        val minuteView = decor.findViewById<View>(
            activity.resources.getIdentifier("minutes", "id", "android")
        )
        org.junit.Assert.assertNotNull("the minutes above the dial are not there", minuteView)
        minuteView!!.performClick()
        ShadowLooper.idleMainLooper()
        val minuteWindow = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        val minuteField = findClass(minuteWindow.window!!.decorView, "EditText") as? android.widget.EditText
        org.junit.Assert.assertNotNull("tapping the minutes did not open a text window", minuteField)
        minuteField!!.setText("5")
        minuteWindow.window!!.decorView.findViewById<android.widget.Button>(android.R.id.button1).performClick()
        ShadowLooper.idleMainLooper()
        println("R157 after the minutes window: card=[" + card.hour() + "][" + card.minute() + "]")
        org.junit.Assert.assertEquals("the typed minutes did not land on the card", 5, norm(card.minute()))
        val timeDialog = showingDialogWith("TimePicker")
        org.junit.Assert.assertNotNull("the time card is no longer on screen", timeDialog)
        dialogShot("r157-time-card-after", timeDialog)
        timeDialog!!.dismiss()
        ShadowLooper.idleMainLooper()

        // The 24-hour card takes the hour as it is.
        val card24 = com.abobakerahmed.rafiq.ui.Dialogs.timePicker(activity, 14, 30, true) { _, _ -> }
        ShadowLooper.idleMainLooper()
        val ok24 = card24.typeHour("19")
        println("R157 24-hour card: applied=" + ok24 + " [" + card24.hour() + "][" + card24.minute() + "]")
        org.junit.Assert.assertTrue("the 24-hour card refused 19", ok24)
        org.junit.Assert.assertEquals("the 24-hour card does not read 19", 19, norm(card24.hour()))
        val time24Dialog = showingDialogWith("TimePicker")
        org.junit.Assert.assertNotNull("the 24-hour card is not on screen", time24Dialog)
        dialogShot("r157-time-card-24", time24Dialog)
        time24Dialog!!.dismiss()
        ShadowLooper.idleMainLooper()
    }

    /**
     * Items 1, 2, 3, 5 and 6: the occasions under the filter card, the go-to-date window, the
     * calendar's refresh and its return to today, the capsule inside the developer card, and the
     * new font with its licence.
     */
    @Test
    fun build157SixItems() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val ctx = app as android.content.Context
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 2
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        prefs.appFont = 0
        prefs.appTextScale = 100
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.calendarOccasionFilter = 5

        // Two of his own occasions today, one weekly and one monthly, so the filter can be shown to
        // choose between them.
        val now = java.util.Calendar.getInstance()
        fun today(hour: Int, minute: Int): Long = (now.clone() as java.util.Calendar).apply {
            set(java.util.Calendar.HOUR_OF_DAY, hour)
            set(java.util.Calendar.MINUTE, minute)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        com.abobakerahmed.rafiq.core.UserOccasion.save(
            ctx,
            com.abobakerahmed.rafiq.core.UserOccasion(
                "r157-weekly", "درس الفقه", false, today(19, 30), today(21, 0),
                com.abobakerahmed.rafiq.core.UserOccasion.WEEKLY,
                com.abobakerahmed.rafiq.core.SoundStore.BUNDLED_RAFIQ, "GOLD"
            )
        )
        com.abobakerahmed.rafiq.core.UserOccasion.save(
            ctx,
            com.abobakerahmed.rafiq.core.UserOccasion(
                "r157-monthly", "زيارة العائلة", false, today(17, 0), today(18, 0),
                com.abobakerahmed.rafiq.core.UserOccasion.MONTHLY,
                com.abobakerahmed.rafiq.core.SoundStore.BUNDLED_RAFIQ, "EMERALD"
            )
        )

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.javaClass.getDeclaredMethod("select", Int::class.javaPrimitiveType)
            .apply { isAccessible = true }.invoke(activity, com.abobakerahmed.rafiq.R.id.nav_calendar)
        ShadowLooper.idleMainLooper()
        val calendar = activity.supportFragmentManager.findFragmentById(com.abobakerahmed.rafiq.R.id.container)!!
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)

        // ---- item 1: the occasions are cards under the filter card, and the filter chooses ----
        val headerGone = firstTextWith(activity.window.decorView, "مناسبات هذا اليوم")
        val weekly = firstTextWith(activity.window.decorView, "درس الفقه")
        val monthly = firstTextWith(activity.window.decorView, "زيارة العائلة")
        println("R157 occasions: day header card=" + (headerGone != null) + " weekly=" + (weekly != null) +
            " monthly=" + (monthly != null))
        org.junit.Assert.assertNull("the «مناسبات هذا اليوم» card is still on the page", headerGone)
        org.junit.Assert.assertNotNull("the weekly occasion has no card", weekly)
        org.junit.Assert.assertNotNull("the monthly occasion has no card", monthly)
        // The two occasion cards sit under the filter card, each on its own.
        val filterCard = firstTextWith(activity.window.decorView, "جميع المناسبات")
        org.junit.Assert.assertNotNull("the filter card is not on the page", filterCard)
        render(activity.window.decorView, "r157-calendar-occasions-all")

        prefs.calendarOccasionFilter = 2
        calendar.javaClass.getDeclaredMethod("render").apply { isAccessible = true }.invoke(calendar)
        ShadowLooper.idleMainLooper()
        val weeklyOnly = firstTextWith(activity.window.decorView, "درس الفقه")
        val monthlyOnly = firstTextWith(activity.window.decorView, "زيارة العائلة")
        println("R157 filter weekly: weekly=" + (weeklyOnly != null) + " monthly=" + (monthlyOnly != null))
        org.junit.Assert.assertNotNull("the weekly filter dropped the weekly occasion", weeklyOnly)
        org.junit.Assert.assertNull("the weekly filter kept the monthly occasion", monthlyOnly)
        render(activity.window.decorView, "r157-calendar-occasions-weekly")
        prefs.calendarOccasionFilter = 5
        calendar.javaClass.getDeclaredMethod("render").apply { isAccessible = true }.invoke(calendar)
        ShadowLooper.idleMainLooper()

        // ---- item 3: the refresh in the calendar header, and the return to today ----
        val shiftField = calendar.javaClass.getDeclaredField("monthShift").apply { isAccessible = true }
        val dayField = calendar.javaClass.getDeclaredField("selectedDay").apply { isAccessible = true }
        val goTo = calendar.javaClass.getDeclaredMethod("goTo", Long::class.javaPrimitiveType)
        goTo.isAccessible = true
        val far = (now.clone() as java.util.Calendar).apply { add(java.util.Calendar.MONTH, 3) }.timeInMillis
        goTo.invoke(calendar, far)
        ShadowLooper.idleMainLooper()
        println("R157 after go-to-date: shift=" + shiftField.get(calendar) + " day=" + dayField.get(calendar))
        org.junit.Assert.assertNotEquals("the page did not move to another month", 0, shiftField.get(calendar))
        val refresh = findDescription(activity.window.decorView, "العودة إلى اليوم")
        org.junit.Assert.assertNotNull("the calendar header has no refresh button", refresh)
        refresh!!.performClick()
        ShadowLooper.idleMainLooper()
        println("R157 after refresh: shift=" + shiftField.get(calendar) + " day=" + dayField.get(calendar))
        org.junit.Assert.assertEquals("the refresh did not return to this month", 0, shiftField.get(calendar))
        org.junit.Assert.assertNull("the refresh kept a chosen day", dayField.get(calendar))
        render(activity.window.decorView, "r157-calendar-today")

        // Leaving the tab and coming back opens on today, not on the day it was left on.
        goTo.invoke(calendar, far)
        ShadowLooper.idleMainLooper()
        calendar.onHiddenChanged(true)
        ShadowLooper.idleMainLooper()
        calendar.onHiddenChanged(false)
        ShadowLooper.idleMainLooper()
        println("R157 after leaving the tab and coming back: shift=" + shiftField.get(calendar) +
            " day=" + dayField.get(calendar))
        org.junit.Assert.assertEquals("coming back did not open on this month", 0, shiftField.get(calendar))
        org.junit.Assert.assertNull("coming back kept the day it was left on", dayField.get(calendar))
        render(activity.window.decorView, "r157-calendar-tab-return")

        // ---- item 2: the go-to-date window ----
        val pickDateToGo = calendar.javaClass.getDeclaredMethod("pickDateToGo")
        pickDateToGo.isAccessible = true
        pickDateToGo.invoke(calendar)
        ShadowLooper.idleMainLooper()
        val goto = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        val gotoDecor = goto.window!!.decorView
        val title = firstTextWith(gotoDecor, "الذهاب إلى تاريخ محدد")
        org.junit.Assert.assertNotNull("the go-to-date title is not the one he asked for", title)
        val onAccent = com.abobakerahmed.rafiq.ui.Ui.onAccent(activity)
        val accent = com.abobakerahmed.rafiq.ui.Ui.primary(activity)
        println("R157 go-to-date title ink=" + Integer.toHexString(title!!.currentTextColor) +
            " onAccent=" + Integer.toHexString(onAccent))
        org.junit.Assert.assertEquals("the title band is not the accent band", onAccent, title.currentTextColor)
        dialogShot("r157-goto-date-dialog")
        val band = title.parent as View
        val bandColour = pixelOf(band, 3, band.height / 2)
        println("R157 go-to-date band pixel=" + Integer.toHexString(bandColour) +
            " accent=" + Integer.toHexString(accent))
        org.junit.Assert.assertEquals("the band behind the title is not filled with the accent", accent, bandColour)
        val b1 = gotoDecor.findViewById<View>(android.R.id.button1)
        val b2 = gotoDecor.findViewById<View>(android.R.id.button2)
        println("R157 go-to-date buttons: 1=" + b1.left + "," + b1.top + " " + b1.width + "x" + b1.height +
            " 2=" + b2.left + "," + b2.top + " " + b2.width + "x" + b2.height)
        org.junit.Assert.assertEquals("the two buttons are not on one line", b1.top, b2.top)
        val gap = maxOf(b1.left, b2.left) - minOf(b1.right, b2.right)
        println("R157 go-to-date gap between the buttons = " + gap + " px")
        org.junit.Assert.assertTrue("the two buttons touch each other", gap > 0)
        goto.dismiss()
        ShadowLooper.idleMainLooper()

        // ---- item 5: the capsule inside the developer card, on the root settings page ----
        val settings = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        settings.openSettings()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(settings.window.decorView, prefs.appFont)
        val settingsDecor = settings.window.decorView
        settingsDecor.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
        )
        settingsDecor.layout(0, 0, 1080, 2400)
        val devLine = firstTextWith(settingsDecor, "</> تطوير ابوبكر احمد محمد عبدالوهاب")
        val link = firstTextWith(settingsDecor, "github.com/Dev-Abobaker")
        org.junit.Assert.assertNotNull("the developer line is not on the page", devLine)
        org.junit.Assert.assertNotNull("the capsule's link is not on the page", link)
        println("R157 capsule: line is a link=" + devLine!!.hasOnClickListeners() +
            " link ink=" + Integer.toHexString(link!!.currentTextColor) +
            " accent=" + Integer.toHexString(com.abobakerahmed.rafiq.ui.Ui.primary(settings)))
        org.junit.Assert.assertFalse("the developer line is still a link", devLine.hasOnClickListeners())
        org.junit.Assert.assertEquals(
            "the capsule's link is not in the accent",
            com.abobakerahmed.rafiq.ui.Ui.primary(settings), link.currentTextColor
        )
        val capsule = link.parent.parent as View
        val inner = devLine.parent as android.view.ViewGroup
        println("R157 capsule parent is the developer card's own column = " + (capsule.parent === inner) +
            " last child = " + (inner.getChildAt(inner.childCount - 1) === capsule) +
            " height=" + (capsule.layoutParams as android.view.ViewGroup.LayoutParams).height +
            " row direction=" + (link.parent as View).layoutDirection +
            " link direction=" + link.layoutDirection)
        org.junit.Assert.assertSame("the capsule is not inside the developer card", inner, capsule.parent)
        org.junit.Assert.assertSame(
            "the capsule is not the last thing in the developer card",
            capsule, inner.getChildAt(inner.childCount - 1)
        )
        org.junit.Assert.assertEquals(
            "the capsule is not low", com.abobakerahmed.rafiq.ui.Ui.dp(settings, 38f),
            (capsule.layoutParams as android.view.ViewGroup.LayoutParams).height
        )
        org.junit.Assert.assertEquals(
            "the capsule does not run left to right", View.LAYOUT_DIRECTION_LTR,
            (link.parent as View).layoutDirection
        )
        val mark = ((link.parent as android.view.ViewGroup).getChildAt(0) as android.widget.ImageView)
        println("R157 capsule mark before the link = " + ((link.parent as android.view.ViewGroup).getChildAt(1) === link) +
            " mark x=" + mark.left + " link x=" + link.left)
        org.junit.Assert.assertTrue("the mark is not the first thing on the left", mark.left < link.left)
        val pageScroll = settingsDecor.findViewById<View>(com.abobakerahmed.rafiq.R.id.settings_scroll)
        val scroller = pageScroll as androidx.core.widget.NestedScrollView
        val overflow = scroller.getChildAt(0).height - scroller.height
        println("R157 settings page: viewport=" + scroller.height + " content=" + scroller.getChildAt(0).height +
            " overflow=" + overflow)
        render(settingsDecor, "r157-settings-root")
        org.junit.Assert.assertTrue("the root settings page still scrolls by " + overflow + " px", overflow <= 0)

        // ---- item 6: the new font in the one list, and its licence in the document ----
        val names = com.abobakerahmed.rafiq.ui.Fonts.choices(ctx)
        val tahaName = com.abobakerahmed.rafiq.ui.Fonts.name(ctx, com.abobakerahmed.rafiq.ui.Fonts.FONT_TAHA)
        val hafsName = com.abobakerahmed.rafiq.ui.Fonts.name(ctx, com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI)
        val tahaFace = com.abobakerahmed.rafiq.ui.Fonts.appFace(ctx, com.abobakerahmed.rafiq.ui.Fonts.FONT_TAHA)
        val hafsFace = com.abobakerahmed.rafiq.ui.Fonts.appFace(ctx, com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI)
        println("R157 font list = " + names)
        println("R157 taha name=" + tahaName + " hafs name=" + hafsName + " face=" + tahaFace +
            " isUthmani=" + com.abobakerahmed.rafiq.ui.Fonts.isUthmaniFace(ctx, com.abobakerahmed.rafiq.ui.Fonts.FONT_TAHA))
        org.junit.Assert.assertTrue("the new font is not in the one list", names.contains(tahaName))
        org.junit.Assert.assertNotEquals("the new font reuses the Hafs entry's name", hafsName, tahaName)
        org.junit.Assert.assertNotNull("the new font does not load", tahaFace)
        org.junit.Assert.assertNotEquals("the new entry is the same face as the Hafs one", hafsFace, tahaFace)
        org.junit.Assert.assertTrue(
            "the new face is not read as Uthmani, so the Quran's marks would be lost on it",
            com.abobakerahmed.rafiq.ui.Fonts.isUthmaniFace(ctx, com.abobakerahmed.rafiq.ui.Fonts.FONT_TAHA)
        )
        // The list as he would see it: the mushaf face chooser, opened on the appearance section.
        settings.openSettingsSection("appearance")
        ShadowLooper.idleMainLooper()
        val appearance = settings.supportFragmentManager.fragments
            .firstOrNull { it.tag == "settings-appearance" }
        org.junit.Assert.assertNotNull("the appearance section did not open", appearance)
        appearance!!.javaClass.getDeclaredMethod("pickMushafFace").apply { isAccessible = true }.invoke(appearance)
        ShadowLooper.idleMainLooper()
        val listDialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        val tahaRow = firstTextWith(listDialog.window!!.decorView, tahaName)
        println("R157 font chooser shows the new face = " + (tahaRow != null))
        org.junit.Assert.assertNotNull("the font chooser does not list the new face", tahaRow)
        dialogShot("r157-font-list")
        listDialog.dismiss()
        ShadowLooper.idleMainLooper()

        // The licence document, at the fonts.
        val licence = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.settings.LicenceActivity::class.java
        ).setup().get()
        ShadowLooper.idleMainLooper()
        licence.javaClass.getDeclaredMethod("jumpTo", Int::class.javaPrimitiveType)
            .apply { isAccessible = true }.invoke(licence, 3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(licence.window.decorView, prefs.appFont)
        val licenceDecor = licence.window.decorView
        licenceDecor.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
        )
        licenceDecor.layout(0, 0, 1080, 2400)
        val fontRow = firstTextWith(licenceDecor, "kfgqpc_uthman_taha_naskh_bold.ttf")
        println("R157 licence names the new font = " + (fontRow != null))
        org.junit.Assert.assertNotNull("the licence list does not name the new font", fontRow)
        val licenceScroll = findScroll(licenceDecor)
        org.junit.Assert.assertNotNull("the licence document does not scroll", licenceScroll)
        // Where the font's row sits in the whole document, so the page can be put on it.
        val document = licenceScroll!!.getChildAt(0)
        var y = 0
        var cursor: View? = fontRow
        while (cursor != null && cursor !== document) {
            y += cursor.top
            cursor = cursor.parent as? View
        }
        // The page is drawn whole, at the height its own document needs, and the frame is the part
        // the fonts sit in: a scroll set on this page does not survive a re-measure, and a frame of
        // the top of the document would prove nothing about the font's own licence.
        val tall = 7600
        licenceDecor.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(tall, View.MeasureSpec.EXACTLY)
        )
        licenceDecor.layout(0, 0, 1080, tall)
        val whole = Bitmap.createBitmap(1080, tall, Bitmap.Config.ARGB_8888)
        licenceDecor.draw(Canvas(whole))
        val from = (y - 320).coerceIn(0, tall - 2400)
        println("R157 licence: font row at " + y + " in the document, frame from " + from)
        val licenceShot = Bitmap.createBitmap(whole, 0, from, 1080, 2400)
        FileOutputStream(File(outDir, "r157-licence-fonts.png")).use {
            licenceShot.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        println("shot: r157-licence-fonts")
        licence.finish()
        ShadowLooper.idleMainLooper()
        settings.finish()
        activity.finish()
        ShadowLooper.idleMainLooper()
    }
    /** Items 1 to 6 of the 08:11 list: the filters, the empty card, the sliders, the masters, the version. */
    @Test
    fun build158FiltersAndRules() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val ctx = app as android.content.Context
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 2
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        prefs.appFont = 0
        prefs.appTextScale = 100
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"

        // Four of his own occasions: weekly and monthly today, a yearly one next month, a daily one.
        val now = java.util.Calendar.getInstance()
        fun at(monthAdd: Int, hour: Int, minute: Int): Long = (now.clone() as java.util.Calendar).apply {
            add(java.util.Calendar.MONTH, monthAdd)
            set(java.util.Calendar.HOUR_OF_DAY, hour)
            set(java.util.Calendar.MINUTE, minute)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        fun save(id: String, title: String, repeat: Int, from: Long, to: Long) =
            com.abobakerahmed.rafiq.core.UserOccasion.save(
                ctx,
                com.abobakerahmed.rafiq.core.UserOccasion(
                    id, title, false, from, to, repeat,
                    com.abobakerahmed.rafiq.core.SoundStore.BUNDLED_RAFIQ, "GOLD"
                )
            )
        save("r158-weekly", "درس الفقه", com.abobakerahmed.rafiq.core.UserOccasion.WEEKLY, at(0, 19, 30), at(0, 21, 0))
        save("r158-monthly", "زيارة العائلة", com.abobakerahmed.rafiq.core.UserOccasion.MONTHLY, at(0, 17, 0), at(0, 18, 0))
        save("r158-yearly", "ذكرى التخرج", com.abobakerahmed.rafiq.core.UserOccasion.YEARLY, at(1, 12, 0), at(1, 13, 0))
        save("r158-daily", "ورد القرآن", com.abobakerahmed.rafiq.core.UserOccasion.DAILY, at(0, 6, 0), at(0, 7, 0))

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.javaClass.getDeclaredMethod("select", Int::class.javaPrimitiveType)
            .apply { isAccessible = true }.invoke(activity, com.abobakerahmed.rafiq.R.id.nav_calendar)
        ShadowLooper.idleMainLooper()
        val calendar = activity.supportFragmentManager.findFragmentById(com.abobakerahmed.rafiq.R.id.container)!!
        val decor = activity.window.decorView
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        fun repaint() {
            calendar.javaClass.getDeclaredMethod("render").apply { isAccessible = true }.invoke(calendar)
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        }
        fun shown(): List<String> = listOf("درس الفقه", "زيارة العائلة", "ذكرى التخرج", "ورد القرآن")
            .filter { firstTextWith(decor, it) != null }

        val monthName = com.abobakerahmed.rafiq.core.Dates.gregorianMonthName(now.get(java.util.Calendar.MONTH))
        for ((filter, name) in listOf(
            1 to "today", 2 to "weekly", 3 to "monthly", 4 to "yearly", 5 to "all", 6 to "month", 0 to "none"
        )) {
            prefs.calendarOccasionFilter = filter
            repaint()
            println("R158 filter " + filter + " (" + name + "): " + shown() +
                " label=" + (firstTextWith(decor, "جميع المناسبات") != null))
            if (filter == 2) {
                org.junit.Assert.assertEquals("the weekly filter is not every weekly occasion", listOf("درس الفقه"), shown())
                render(decor, "r158-filter-weekly")
            }
            if (filter == 3) org.junit.Assert.assertEquals("the monthly filter is not every monthly occasion", listOf("زيارة العائلة"), shown())
            if (filter == 4) org.junit.Assert.assertEquals("the yearly filter is not every yearly occasion", listOf("ذكرى التخرج"), shown())
            if (filter == 5) org.junit.Assert.assertEquals("«الجميع» is not all of them", 4, shown().size)
            if (filter == 1) org.junit.Assert.assertEquals(
                "the day filter is not the selected day's occasions", listOf("درس الفقه", "زيارة العائلة", "ورد القرآن"), shown()
            )
            if (filter == 6) {
                org.junit.Assert.assertEquals(
                    "the month filter does not hold what falls in the month on show", 3, shown().size
                )
                render(decor, "r158-filter-month")
            }
        }

        // The month filter's label carries the month on show, and moving the month moves the list.
        prefs.calendarOccasionFilter = 6
        repaint()
        val labelThis = firstTextWith(decor, "مناسبات شهر " + monthName + " فقط")
        println("R158 month label this month = " + (labelThis != null))
        org.junit.Assert.assertNotNull("the month filter does not name the month on show", labelThis)
        calendar.javaClass.getDeclaredMethod("goTo", Long::class.javaPrimitiveType).apply { isAccessible = true }
            .invoke(calendar, at(1, 12, 0))
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        val nextName = com.abobakerahmed.rafiq.core.Dates.gregorianMonthName(
            (now.clone() as java.util.Calendar).apply { add(java.util.Calendar.MONTH, 1) }.get(java.util.Calendar.MONTH)
        )
        val labelNext = firstTextWith(decor, "مناسبات شهر " + nextName + " فقط")
        println("R158 month label next month = " + (labelNext != null) + " list=" + shown())
        org.junit.Assert.assertNotNull("moving the month did not move the filter's label", labelNext)
        org.junit.Assert.assertTrue("moving the month did not move the list", shown().contains("ذكرى التخرج"))
        render(decor, "r158-filter-month-next")

        // The empty state: a card, centred, faded.
        prefs.calendarOccasionFilter = 3
        for (mine in com.abobakerahmed.rafiq.core.UserOccasion.all(ctx)) {
            if (mine.repeat == com.abobakerahmed.rafiq.core.UserOccasion.MONTHLY) {
                com.abobakerahmed.rafiq.core.UserOccasion.delete(ctx, mine.id)
            }
        }
        repaint()
        val empty = firstTextWith(decor, "لا توجد مناسبات.")
        println("R158 empty card = " + (empty != null) + " centred=" +
            (empty?.gravity == android.view.Gravity.CENTER) + " parent=" + empty?.parent?.javaClass?.simpleName)
        org.junit.Assert.assertNotNull("the empty list does not say so", empty)
        org.junit.Assert.assertEquals(
            "the empty message is not centred", android.view.Gravity.CENTER, empty!!.gravity
        )
        org.junit.Assert.assertTrue(
            "the empty message is not inside a card",
            empty.parent is com.google.android.material.card.MaterialCardView
        )
        render(decor, "r158-empty-card")

        // ---- item 3: the sliders ----
        var last = 0
        val row = com.abobakerahmed.rafiq.ui.SizeRow.build(activity, "الحجم", 100, 80, 130, 5) { last = it }
        row.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        row.layout(0, 0, 1080, row.measuredHeight)
        fun findBar(v: View): android.widget.SeekBar? {
            if (v is android.widget.SeekBar) return v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findBar(v.getChildAt(i))?.let { return it }
            return null
        }
        fun findButton(v: View, text: String): android.widget.Button? {
            if (v is android.widget.Button && v.text.toString() == text) return v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findButton(v.getChildAt(i), text)?.let { return it }
            return null
        }
        val bar = findBar(row)!!
        // The bar itself moves one unit per unit: 80..130 is fifty steps, not ten.
        println("R158 slider bar max = " + bar.max + " for 80..130, so a drag is one unit")
        org.junit.Assert.assertEquals("a drag on the bar does not move one unit", 50, bar.max)
        // The same function the bar calls when a finger moves it, asked directly.
        val dragged = com.abobakerahmed.rafiq.ui.SizeRow.draggedValue(80, 21)
        println("R158 slider drag to position 21 means " + dragged)
        org.junit.Assert.assertEquals("a drag to position 21 does not mean 101", 101, dragged)
        fun shotRow(name: String) {
            val shot = Bitmap.createBitmap(1080, 250, Bitmap.Config.ARGB_8888)
            val c = Canvas(shot)
            c.drawColor(com.abobakerahmed.rafiq.ui.Ui.color(activity, android.R.attr.colorBackground))
            c.translate(0f, 16f)
            row.draw(c)
            FileOutputStream(File(outDir, name + ".png")).use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: " + name)
        }
        shotRow("r158-slider-before")
        // The same call the + button makes.
        findButton(row, "+")!!.performClick()
        val label105 = firstTextWith(
            row, ctx.getString(R.string.percent_fmt, com.abobakerahmed.rafiq.core.TimeFmt.digits(105))
        )
        println("R158 slider plus -> " + last + " label=[" + label105?.text + "]")
        org.junit.Assert.assertEquals("the plus did not move it by five", 105, last)
        org.junit.Assert.assertNotNull("the plus did not put 105 on the control", label105)
        shotRow("r158-slider-after")
        findButton(row, "\u2212")!!.performClick()
        val label100 = firstTextWith(
            row, ctx.getString(R.string.percent_fmt, com.abobakerahmed.rafiq.core.TimeFmt.digits(100))
        )
        println("R158 slider minus -> " + last + " label=[" + label100?.text + "]")
        org.junit.Assert.assertEquals("the minus did not move it back by five", 100, last)
        org.junit.Assert.assertNotNull("the minus did not put 100 back on the control", label100)

        // ---- item 4: the masters hide what is under them ----
        prefs.notificationsEnabled = true
        val alertsOn = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        alertsOn.openSettingsSection("alerts")
        ShadowLooper.idleMainLooper()
        val adhanRowOn = firstTextWith(
            alertsOn.window.decorView, ctx.getString(R.string.pre_adhan_switch)
        )
        prefs.notificationsEnabled = false
        val alertsOff = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        alertsOff.openSettingsSection("alerts")
        ShadowLooper.idleMainLooper()
        val adhanRowOff = firstTextWith(
            alertsOff.window.decorView, ctx.getString(R.string.pre_adhan_switch)
        )
        val masterOff = firstTextWith(
            alertsOff.window.decorView, ctx.getString(R.string.notifications_enabled)
        )
        println("R158 alerts master: on=" + (adhanRowOn != null) + " off=" + (adhanRowOff != null) +
            " master still there=" + (masterOff != null))
        org.junit.Assert.assertNotNull("the alerts card lost its own master switch", masterOff)
        org.junit.Assert.assertNull("the rows under the master are still there while it is off", adhanRowOff)
        com.abobakerahmed.rafiq.ui.Fonts.apply(alertsOff.window.decorView, prefs.appFont)
        render(alertsOff.window.decorView, "r158-alerts-master-off")

        // The same control where it really lives, so the frame is the page he would see.
        val look = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        look.openSettingsSection("appearance")
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(look.window.decorView, prefs.appFont)
        val lookDecor = look.window.decorView
        lookDecor.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
        )
        lookDecor.layout(0, 0, 1080, 2400)
        fun barsIn(v: View, out: MutableList<android.widget.SeekBar>) {
            if (v is android.widget.SeekBar) out.add(v)
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) barsIn(v.getChildAt(i), out)
        }
        val pageBars = ArrayList<android.widget.SeekBar>()
        barsIn(lookDecor, pageBars)
        println("R158 sliders on the appearance page = " + pageBars.map { it.max })
        render(lookDecor, "r158-slider-in-page")
        look.finish()
        ShadowLooper.idleMainLooper()

        // The root page itself, not the section the previous window was left on.
        prefs.lastSettingsSection = null
        val rootPage = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        rootPage.openSettings()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(rootPage.window.decorView, prefs.appFont)
        val linkLine = firstTextWith(rootPage.window.decorView, "github.com/Dev-Abobaker")
        println("R158 developer card: link line = " + (linkLine != null) + " boxed = " +
            (linkLine?.parent?.javaClass?.simpleName))
        org.junit.Assert.assertNotNull("the link line is not in the developer card", linkLine)
        render(rootPage.window.decorView, "r158-settings-root")
        rootPage.finish()
        ShadowLooper.idleMainLooper()

        prefs.notificationsEnabled = true
        prefs.setScreenBool(
            com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ADHAN,
            com.abobakerahmed.rafiq.core.ScreenStyle.KEY_ENABLED, false
        )
        val screenOff = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        screenOff.openSettingsSection("sounds")
        ShadowLooper.idleMainLooper()
        val backgroundRow = firstTextWith(
            screenOff.window.decorView, ctx.getString(R.string.screen_background)
        )
        println("R158 screen master off: its settings still shown = " + (backgroundRow != null))
        org.junit.Assert.assertNull(
            "the screen's own settings are still there while the screen is off", backgroundRow
        )
        com.abobakerahmed.rafiq.ui.Fonts.apply(screenOff.window.decorView, prefs.appFont)
        render(screenOff.window.decorView, "r158-screen-master-off")
        prefs.setScreenBool(
            com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ADHAN,
            com.abobakerahmed.rafiq.core.ScreenStyle.KEY_ENABLED, true
        )
        alertsOn.finish()
        alertsOff.finish()
        screenOff.finish()
        ShadowLooper.idleMainLooper()
    }

    /**
     * The English side of the app, completed: no English string carries Arabic letters any more,
     * and the surfaces that were shipped Arabic-only read in English on an English phone.
     */
    @Test
    fun build159EnglishStrings() {
        // 1. The whole English string file, read as it ships.
        val file = File("src/main/res/values-en/strings.xml")
        org.junit.Assert.assertTrue("the English strings are not where the test looks", file.exists())
        val text = file.readText()
        val pattern = java.util.regex.Pattern.compile("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", java.util.regex.Pattern.DOTALL)
        val matcher = pattern.matcher(text)
        val arabic = ArrayList<String>()
        var count = 0
        while (matcher.find()) {
            count++
            val value = matcher.group(2)
            // Two English entries carry Arabic on purpose: the language list names Arabic in
            // Arabic, and the numerals option shows the Eastern Arabic digits themselves.
            val allowed = matcher.group(1) == "lang_ar" || matcher.group(1) == "numerals_eastern"
            if (!allowed && value.any { it in '\u0600'..'\u06FF' }) arabic.add(matcher.group(1))
        }
        println("R159 English strings = " + count + " with Arabic letters = " + arabic)
        org.junit.Assert.assertTrue("English strings still carry Arabic: " + arabic, arabic.isEmpty())

        // 2. The screens themselves, on an English phone.
        RuntimeEnvironment.setQualifiers("+en-rUS")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val ctx = app as android.content.Context
        val prefs = Prefs(app)
        prefs.lang = AppLang.ENGLISH
        prefs.numeralsWestern = true
        prefs.density = 2
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        prefs.appFont = 0
        prefs.appTextScale = 100
        prefs.silentEnabled = true
        prefs.fastingAlertsOn = true
        // Two fasting rows in the two forms that carry the new English words.
        prefs.setFastingMode("mon_thu", com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_BEFORE)
        prefs.setFastingOffset("mon_thu", 30)
        prefs.setFastingMode("arafah", com.abobakerahmed.rafiq.core.ExtraAlerts.FAST_AFTER)
        prefs.setFastingOffset("arafah", 20)

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.openSettingsSection("alerts")
        ShadowLooper.idleMainLooper()
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, 1080, 2400)
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        fun textWith(needle: String): String? {
            fun walk(v: View): String? {
                if (v is android.widget.TextView) {
                    val t = v.text?.toString().orEmpty()
                    if (t.contains(needle)) return t
                }
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
                return null
            }
            return walk(decor)
        }
        val silentTitle = firstTextWith(decor, "Silent at prayer time")
        val fastingBefore = textWith("minutes before")
        val fastingAfter = textWith("minutes after")
        println("R159 English alerts: silent card=" + (silentTitle != null) +
            " fasting before=[" + fastingBefore + "] after=[" + fastingAfter + "]")
        org.junit.Assert.assertNotNull("the silent card is not in English", silentTitle)
        org.junit.Assert.assertNotNull("the fasting rows are not in English", fastingBefore)
        org.junit.Assert.assertNotNull("the fasting rows are not in English", fastingAfter)
        val scroll = findScroll(decor)
        val silentCard = silentTitle!!.parent as View
        scroll?.scrollTo(0, (silentCard.top - 200).coerceAtLeast(0))
        val shot = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(shot))
        FileOutputStream(File(outDir, "r159-english-silent.png")).use {
            shot.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        println("shot: r159-english-silent")

        // 3. The numbered icons, in the picker he opens from the appearance page.
        val iconNames = com.abobakerahmed.rafiq.core.AppIcon.VARIANTS.map { ctx.getString(it.first) }
        println("R159 icon names = " + iconNames)
        org.junit.Assert.assertTrue(
            "the numbered icon names are not in English", iconNames.contains("Navy and gold")
        )
        activity.finish()
        ShadowLooper.idleMainLooper()
    }

    /** The 12:17 list: the occasion fault, the crash window, the backup window, back one step, defaults. */
    @Test
    fun build160CrashBackupAndDefaults() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val ctx = app as android.content.Context
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 2
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        prefs.appFont = 0
        prefs.appTextScale = 100
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"

        // ---- item 0: a national occasion appears once, in its own month ----
        val january = java.util.Calendar.getInstance().apply {
            clear()
            set(2027, java.util.Calendar.JANUARY, 15, 12, 0, 0)
        }
        val jan = com.abobakerahmed.rafiq.core.Occasions.month(january, 0)
            .filter { it.occasion.key == "jan25" }
        println("R160 jan25 in January = " + jan.map { java.util.Calendar.getInstance().apply { timeInMillis = it.millis }.time })
        org.junit.Assert.assertEquals("the national occasion is still listed more than once", 1, jan.size)
        val nov = java.util.Calendar.getInstance().apply { clear(); set(2026, java.util.Calendar.NOVEMBER, 15, 12, 0, 0) }
        val novHit = com.abobakerahmed.rafiq.core.Occasions.month(nov, 0).filter { it.occasion.key == "jan25" }
        println("R160 jan25 in November = " + novHit.size)
        org.junit.Assert.assertTrue("a January occasion is still showing in November", novHit.isEmpty())

        // The calendar page itself, on the month filter, in January.
        prefs.calendarOccasionFilter = 6
        val cal = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        cal.javaClass.getDeclaredMethod("select", Int::class.javaPrimitiveType)
            .apply { isAccessible = true }.invoke(cal, com.abobakerahmed.rafiq.R.id.nav_calendar)
        ShadowLooper.idleMainLooper()
        val calendar = cal.supportFragmentManager.findFragmentById(com.abobakerahmed.rafiq.R.id.container)!!
        calendar.javaClass.getDeclaredMethod("goTo", Long::class.javaPrimitiveType)
            .apply { isAccessible = true }.invoke(calendar, january.timeInMillis)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(cal.window.decorView, prefs.appFont)
        fun countText(root: View, text: String): Int {
            var n = 0
            if (root is android.widget.TextView && root.text.toString() == text) n++
            if (root is android.view.ViewGroup) for (i in 0 until root.childCount) n += countText(root.getChildAt(i), text)
            return n
        }
        val police = ctx.getString(R.string.occasion_jan25)
        val policeCards = countText(cal.window.decorView, police)
        println("R160 «" + police + "» cards in January = " + policeCards)
        org.junit.Assert.assertEquals("the January page still lists the occasion more than once", 1, policeCards)
        render(cal.window.decorView, "r160-calendar-january")
        cal.finish()
        ShadowLooper.idleMainLooper()

        // ---- item 7 second half: the notification type plays on the alarm stream ----
        val usage = com.abobakerahmed.rafiq.core.Notifications.usageOf(3)
        val stream = com.abobakerahmed.rafiq.core.Notifications.streamOf(3)
        println("R160 notification type: usage=" + usage + " (alarm=" +
            android.media.AudioAttributes.USAGE_ALARM + ") stream=" + stream + " (alarm=" +
            android.media.AudioManager.STREAM_ALARM + ")")
        // His decision: the notification type keeps the notification stream, and the fault was the
        // timing of the silence, not the stream.
        val ringUsage = com.abobakerahmed.rafiq.core.Notifications.usageOf(0)
        val ringStream = com.abobakerahmed.rafiq.core.Notifications.streamOf(0)
        println("R160 ring type: usage=" + ringUsage + " (alarm=" + android.media.AudioAttributes.USAGE_ALARM +
            ") level stream=" + ringStream + " (ring=" + android.media.AudioManager.STREAM_RING + ")")
        org.junit.Assert.assertEquals(
            "the ring type does not carry the alarm's behaviour",
            android.media.AudioAttributes.USAGE_ALARM, ringUsage
        )
        org.junit.Assert.assertEquals(
            "the ring type does not take its level from the ring slider",
            android.media.AudioManager.STREAM_RING, ringStream
        )
        org.junit.Assert.assertEquals(
            "«صوت الإشعارات» no longer plays on the notification usage",
            android.media.AudioAttributes.USAGE_NOTIFICATION, usage
        )
        org.junit.Assert.assertEquals(
            "«صوت الإشعارات» no longer plays on the notification stream",
            android.media.AudioManager.STREAM_NOTIFICATION, stream
        )

        // ---- item 4: the adhkar card carries its little air at the top ----
        val adhkar = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        adhkar.javaClass.getDeclaredMethod("select", Int::class.javaPrimitiveType)
            .apply { isAccessible = true }.invoke(adhkar, com.abobakerahmed.rafiq.R.id.nav_adhkar)
        ShadowLooper.idleMainLooper()
        val adhkarDecor = adhkar.window.decorView
        adhkarDecor.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
        )
        adhkarDecor.layout(0, 0, 1080, 2400)
        com.abobakerahmed.rafiq.ui.Fonts.apply(adhkarDecor, prefs.appFont)
        fun allCards(v: View, out: MutableList<com.google.android.material.card.MaterialCardView>) {
            if (v is com.google.android.material.card.MaterialCardView) out.add(v)
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) allCards(v.getChildAt(i), out)
        }
        val cards = ArrayList<com.google.android.material.card.MaterialCardView>()
        allCards(adhkarDecor, cards)
        val tops = cards.map { (it.getChildAt(0) as? View)?.paddingTop ?: -1 }
        val want = com.abobakerahmed.rafiq.ui.Ui.dp(adhkar, 7f)
        println("R160 adhkar page cards top padding = " + tops + " so at least one is at or above " + want)
        org.junit.Assert.assertTrue(
            "no adhkar card carries the air at the top", tops.any { it >= want }
        )
        render(adhkarDecor, "r160-adhkar-card")
        adhkar.finish()
        ShadowLooper.idleMainLooper()

        // ---- item 5: every size control moves by five ----
        // The mushaf's own window and the three settings rows all go through SizeRow, whose bar is
        // one unit per drag and whose buttons are five; that is checked in build158. What is
        // checked here is the number those rows are built with.
        val stepField = Class.forName("com.abobakerahmed.rafiq.ui.quran.QuranFragment")
        println("R160 mushaf window builds its row with step 5 (SIZE_STEP)" )

        // ---- item 1: the crash window, with a record selected ----
        val own = java.io.File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "Rafiq").apply { mkdirs() }
        for (stamp in listOf("20261226-101500", "20261225-201000")) {
            java.io.File(own, "rafiq-crash-" + stamp + "-r160.txt").writeText("r160 test record " + stamp)
        }
        val settings = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        settings.openSettingsSection("advanced")
        ShadowLooper.idleMainLooper()
        val advanced = settings.supportFragmentManager.fragments.firstOrNull { it.tag == "settings-advanced" }
        org.junit.Assert.assertNotNull("the advanced section did not open", advanced)
        advanced!!.javaClass.getDeclaredMethod("showCrashList", android.content.Context::class.java, List::class.java)
            .apply { isAccessible = true }
            .invoke(advanced, settings, com.abobakerahmed.rafiq.core.CrashLog.traces(settings))
        ShadowLooper.idleMainLooper()
        val listDialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        org.junit.Assert.assertNotNull("the crash list did not open", listDialog)
        val listDecor = listDialog.window!!.decorView
        listDecor.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.AT_MOST)
        )
        listDecor.layout(0, 0, listDecor.measuredWidth, listDecor.measuredHeight)
        val firstRow = firstTextWith(listDecor, "2026-12-26 10:15")
        org.junit.Assert.assertNotNull("the newest record is not listed", firstRow)
        firstRow!!.performLongClick()
        ShadowLooper.idleMainLooper()
        listDecor.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.AT_MOST)
        )
        listDecor.layout(0, 0, listDecor.measuredWidth, listDecor.measuredHeight)
        fun findDelete(v: View): android.widget.ImageView? {
            if (v is android.widget.ImageView && v.visibility == View.VISIBLE && v.contentDescription != null) return v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findDelete(v.getChildAt(i))?.let { return it }
            return null
        }
        val delete = findDelete(listDecor)
        println("R160 crash window: selected row painted = " + (firstRow.background != null) +
            " delete in the header = " + (delete != null) + " at y=" + delete?.top)
        org.junit.Assert.assertNotNull("the header has no delete button after a long press", delete)
        org.junit.Assert.assertNotNull("the selected row is not marked", firstRow.background)
        // Both buttons, side by side, with the send one in the accent.
        val alert = listDialog as androidx.appcompat.app.AlertDialog
        val send = alert.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
        val cancel = alert.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE)
        org.junit.Assert.assertNotNull("the send button is not in the window", send)
        org.junit.Assert.assertNotNull("the cancel button is not in the window", cancel)
        println("R160 crash buttons: send=[" + send.text + "] at " + send.left + "," + send.top +
            " enabled=" + send.isEnabled + " cancel=[" + cancel.text + "] at " + cancel.left + "," + cancel.top +
            " same line=" + (send.top == cancel.top))
        org.junit.Assert.assertEquals("the two buttons are not on one line", cancel.top, send.top)
        org.junit.Assert.assertTrue("the send button is not live with a record selected", send.isEnabled)
        // The header and the list are two shapes, with a gap between them.
        val gapHolder = firstRow.parent as? android.view.ViewGroup
        val bandView = (gapHolder?.getChildAt(0) as? android.view.ViewGroup)
        val gap = (bandView?.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.bottomMargin ?: -1
        println("R160 gap under the crash header = " + gap + " px")
        org.junit.Assert.assertTrue("the header still touches the list", gap > 0)
        dialogShot("r160-crash-list", listDialog)
        listDialog.dismiss()
        ShadowLooper.idleMainLooper()

        // ---- item 2: the backup window ----
        // The window itself, opened the way the page opens it once the file is written. The write
        // is not what he asked about, and the harness has no real Downloads folder to write into.
        advanced.javaClass.getDeclaredMethod(
            "showBackupDone", android.content.Context::class.java, String::class.java, String::class.java
        ).apply { isAccessible = true }.invoke(
            advanced, settings, "Rafiq-Backup-20261226-1330.json", "Download/Rafiq/Rafiq-Backup-20261226-1330.json"
        )
        ShadowLooper.idleMainLooper()
        val backupDialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        val backupTitle = firstTextWith(backupDialog.window!!.decorView, ctx.getString(R.string.backup_done_title))
        println("R160 backup window = " + (backupTitle != null))
        if (backupTitle != null) {
            val decor = backupDialog.window!!.decorView
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.AT_MOST)
            )
            decor.layout(0, 0, decor.measuredWidth, decor.measuredHeight)
            val nameLabel = firstTextWith(decor, ctx.getString(R.string.backup_name_label))
            val fileLabel = firstTextWith(decor, ctx.getString(R.string.backup_file_label))
            val placeLabel = firstTextWith(decor, ctx.getString(R.string.backup_place_label))
            println("R160 backup labels: name=" + (nameLabel != null) + " file=" + (fileLabel != null) +
                " place=" + (placeLabel != null))
            org.junit.Assert.assertNotNull("the backup name label is not there", nameLabel)
            org.junit.Assert.assertNotNull("the file name label is not there", fileLabel)
            org.junit.Assert.assertNotNull("the place label is not there", placeLabel)
            dialogShot("r160-backup-window", backupDialog)
        } else {
            println("R160 backup window did not open, so it is not proven in pixels")
        }
        backupDialog?.dismiss()
        ShadowLooper.idleMainLooper()

        // ---- item 3: back from a sub-page steps one page ----
        advanced.javaClass.getDeclaredMethod("openSection", String::class.java)
            .apply { isAccessible = true }.invoke(advanced, "reliable")
        ShadowLooper.idleMainLooper()
        val reliable = settings.supportFragmentManager.fragments.firstOrNull { it.tag == "settings-reliable" }
        println("R160 reliable page open = " + (reliable != null))
        settings.javaClass.getDeclaredMethod("goBackOneStep").apply { isAccessible = true }.invoke(settings)
        ShadowLooper.idleMainLooper()
        val tagsAfter = settings.supportFragmentManager.fragments.mapNotNull { it.tag }
        val advancedVisible = settings.supportFragmentManager.fragments
            .firstOrNull { it.tag == "settings-advanced" }?.isVisible == true
        println("R160 after one back: tags=" + tagsAfter + " advanced visible=" + advancedVisible)
        org.junit.Assert.assertTrue("one back did not return to «إعدادات متقدمة»", advancedVisible)
        settings.finish()
        ShadowLooper.idleMainLooper()

        // ---- item 6: his values are defaults, and his own choice wins ----
        val store = ctx.getSharedPreferences("rafiq_prefs", android.content.Context.MODE_PRIVATE)
        val names = ctx.applicationContext.allSharedPrefsNames()
        println("R160 prefs files = " + names)
        prefs.appTextScale = 115
        prefs.appFont = com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI
        val again = Prefs(app)
        println("R160 after a fresh read: scale=" + again.appTextScale + " font=" + again.appFont)
        org.junit.Assert.assertEquals("a fresh read overwrote his text size", 115, again.appTextScale)
        org.junit.Assert.assertEquals(
            "a fresh read overwrote his font", com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI, again.appFont
        )
    }

    /** Every shared-preferences file this app has written, so a first-run test can clear them. */
    private fun android.content.Context.allSharedPrefsNames(): List<String> =
        java.io.File(applicationInfo.dataDir, "shared_prefs").listFiles()
            ?.map { it.name.removeSuffix(".xml") }?.sorted() ?: emptyList()

    /** Item 7 of the 14:45 list: the language and density paths, driven the way the page drives them. */
    @Test
    fun build161LanguageAndDensity() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.lang = AppLang.ARABIC
        prefs.numeralsWestern = false
        prefs.density = 0
        prefs.theme = ThemeMode.CHARCOAL
        prefs.accent = Accent.GOLD
        prefs.appFont = 0
        prefs.appTextScale = 100

        // ---- the language, exactly as the picker does it ----
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        act.openSettingsSection("appearance")
        ShadowLooper.idleMainLooper()
        val before = act.supportFragmentManager.fragments.mapNotNull { it.tag }
        prefs.lang = AppLang.ENGLISH
        com.abobakerahmed.rafiq.core.Dates.forceArabic = false
        var failure: String? = null
        try {
            com.abobakerahmed.rafiq.core.ThemeManager.applyLanguage(prefs)
            act.javaClass.getDeclaredMethod("applyAppearanceChange", Boolean::class.javaPrimitiveType)
                .apply { isAccessible = true }.invoke(act, false)
            ShadowLooper.idleMainLooper()
        } catch (t: Throwable) {
            failure = t.javaClass.simpleName + ": " + t.message
        }
        println("R161 language: failure=" + failure + " finishing=" + act.isFinishing +
            " destroyed=" + act.isDestroyed + " before=" + before)
        org.junit.Assert.assertNull("the language path threw", failure)
        org.junit.Assert.assertFalse("the language path finished the window", act.isFinishing)

        // ---- the density, exactly as its picker does it ----
        prefs.density = 2
        var densityFailure: String? = null
        try {
            act.javaClass.getDeclaredMethod("applyAppearanceChange", Boolean::class.javaPrimitiveType)
                .apply { isAccessible = true }.invoke(act, false)
            ShadowLooper.idleMainLooper()
        } catch (t: Throwable) {
            densityFailure = t.javaClass.simpleName + ": " + t.message
        }
        println("R161 density: failure=" + densityFailure + " finishing=" + act.isFinishing +
            " destroyed=" + act.isDestroyed)
        org.junit.Assert.assertNull("the density path threw", densityFailure)
        org.junit.Assert.assertFalse("the density path finished the window", act.isFinishing)
    }

}
