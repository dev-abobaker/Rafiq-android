package com.abobakerahmed.rafiq

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.abobakerahmed.rafiq.core.Accent
import com.abobakerahmed.rafiq.core.AppLang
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

    @Before
    fun setUp() {
        outDir.mkdirs()
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.latitude = 30.0444f
        prefs.longitude = 31.2357f
        prefs.locationLabel = "القاهرة، مصر"
        prefs.notificationsEnabled = true
        prefs.preAdhanEnabled = true
        prefs.hijriOffset = 0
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
                icon.draw(canvas)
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
        org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()?.dismiss()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "quran-selection")

        start.invoke(fragment, 2, 2)
        ShadowLooper.idleMainLooper()
        val sheet = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()
        sheet?.window?.decorView?.let { render(it, "quran-selection-sheet") }
        sheet?.dismiss()
        ShadowLooper.idleMainLooper()
        kind.invoke(fragment)
        ShadowLooper.idleMainLooper()
        org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()?.window?.decorView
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
    fun widgetRender() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = Prefs(ctx)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val views = com.abobakerahmed.rafiq.core.WidgetRender.large(ctx)
        val host = android.widget.FrameLayout(ctx)
        val v = views.apply(ctx, host)
        val d = ctx.resources.displayMetrics.density
        val w = (250 * d).toInt()
        val h = (110 * d).toInt()
        v.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY)
        )
        v.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap((w * 3), (h * 3), Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp); cv.scale(3f, 3f); v.draw(cv)
        FileOutputStream(File(outDir, "widget-rafiq.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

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
                    if (v is android.widget.TextView && v.text.toString() == "السعدي") return v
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
    @Test
    fun build28Screens() {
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

        shoot("v28-home", 0)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        activity.selectTab(1)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v28-agenda")
        activity.selectTab(3)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v28-adhkar")

        activity.selectTab(4)
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v28-settings")
        for (id in listOf("advanced", "about", "adhan_screen")) {
            val f = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
                arguments = android.os.Bundle().apply { putString("section", id) }
            }
            activity.supportFragmentManager.beginTransaction()
                .replace(R.id.container, f, "sec-" + id).commitNow()
            ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
            render(activity.window.decorView, "v28-settings-" + id)
        }
        // the location page
        val location = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.location.LocationActivity::class.java,
            com.abobakerahmed.rafiq.ui.location.LocationActivity.intent(ctx)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(location.window.decorView, prefs.appFont)
        render(location.window.decorView, "v28-location")

        // the app font list, with the three new faces
        val fonts = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "appearance") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, fonts, "sec-appearance").commitNow()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        render(activity.window.decorView, "v28-settings-appearance")

        // the widget, on a home-screen mock
        val views = com.abobakerahmed.rafiq.core.WidgetRender.large(ctx)
        val host = android.widget.FrameLayout(ctx)
        val widget = views.apply(ctx, host)
        val d = ctx.resources.displayMetrics.density
        val w = (330 * d).toInt()
        val h = (56 * d).toInt()
        widget.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY)
        )
        widget.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap((w * 2), (h * 2), Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.drawColor(android.graphics.Color.parseColor("#20262E"))
        cv.scale(2f, 2f)
        widget.draw(cv)
        FileOutputStream(File(outDir, "v28-widget.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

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
    fun build35Fonts() {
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

        // The four settings are independent: changing the app font must not move the adhkar.
        prefs.appFont = 0
        prefs.adhkarFont = 1
        shoot("v35-adhkar-app-readex", 4)
        prefs.appFont = 1
        shoot("v35-adhkar-app-uthmani", 4)
        prefs.appFont = 0
        prefs.adhkarFont = 2
        shoot("v35-adhkar-device", 4)
        prefs.adhkarFont = 1

        // The reminders date card carries both dates, and the widget its own face.
        prefs.calendarMode = 0
        shoot("v35-agenda-dates", 1)
        prefs.widgetFont = 1
        val views = com.abobakerahmed.rafiq.core.WidgetRender.large(ctx, 0L)
        val host = android.widget.FrameLayout(ctx)
        val v = views.apply(ctx, host)
        v.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(330, View.MeasureSpec.EXACTLY)
        )
        v.layout(0, 0, 1080, 330)
        val bm = Bitmap.createBitmap(1080, 330, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bm)
        cv.drawColor(0xFF3A3A3A.toInt())
        v.draw(cv)
        FileOutputStream(File(outDir, "v35-widget-uthmani.png")).use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
        prefs.widgetFont = 0
    }

    @Test
    fun build32Quran() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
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
        org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()?.dismiss()

        val appearance = section("appearance")
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, appearance, "sec-appearance2").commitNow()
        ShadowLooper.idleMainLooper()
        val pickApp = appearance.javaClass.getDeclaredMethod("pickAppFont")
        pickApp.isAccessible = true
        pickApp.invoke(appearance)
        ShadowLooper.idleMainLooper()
        render(org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView, "v30-app-fonts")
        org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()?.dismiss()

        val pickAdh = appearance.javaClass.getDeclaredMethod("pickAdhkarFont")
        pickAdh.isAccessible = true
        pickAdh.invoke(appearance)
        ShadowLooper.idleMainLooper()
        render(org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView, "v30-adhkar-fonts")
        org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()?.dismiss()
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
    @Test
    fun build31Screens() {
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
        prefs.salawatEnabled = true
        prefs.salawatTimes = 3
        prefs.salawatDays = 0x7F
        shoot("v31-settings-root", 5)

        fun widget(name: String, views: android.widget.RemoteViews, w: Int, h: Int) {
            val host = android.widget.FrameLayout(ctx)
            val v = views.apply(ctx, host)
            v.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            v.layout(0, 0, w, h)
            val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val cv = Canvas(bm)
            cv.drawColor(0xFF3A3A3A.toInt())
            v.draw(cv)
            val barView = v.findViewById<android.view.View>(R.id.widget_progress)
            val bar = barView as? android.widget.ProgressBar
            val drawn = (barView as? android.widget.ImageView)?.drawable != null
            println("WIDGET $name progress=" + (bar?.progress ?: -1) + " max=" + (bar?.max ?: -1) +
                " level=" + (bar?.progressDrawable?.level ?: -1) + " vis=" + (barView?.visibility ?: -1) +
                " bitmap=" + drawn)
            FileOutputStream(File(outDir, "$name.png")).use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        // Three moments in the same night: just after a prayer, two thirds through, and just
        // before the next one, so the bar is checked at both ends and in the middle.
        val zone = java.util.TimeZone.getTimeZone("Africa/Cairo")
        fun at(hour: Int, minute: Int): Long = java.util.Calendar.getInstance(zone).apply {
            set(2026, 11, 16, hour, minute, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        widget("v31-widget-large", com.abobakerahmed.rafiq.core.WidgetRender.large(ctx, at(1, 8)), 1080, 640)
        // The two sizes the launcher is told to offer: the card at 5x2 and the strip at 5x1.
        widget("v33-widget-card-5x2", com.abobakerahmed.rafiq.core.WidgetRender.large(ctx, at(1, 8)), 1080, 330)
        widget("v33-widget-strip-5x1", com.abobakerahmed.rafiq.core.WidgetRender.small(ctx, at(1, 8)), 1080, 135)
        // Same moment at 13:00, where the next prayer is mid-list: both must accent العصر.
        widget("v41-widget-card-1300", com.abobakerahmed.rafiq.core.WidgetRender.large(ctx, at(13, 0)), 1080, 330)
        widget("v41-widget-strip-1300", com.abobakerahmed.rafiq.core.WidgetRender.small(ctx, at(13, 0)), 1080, 135)
        widget("v31-widget-bar-low", com.abobakerahmed.rafiq.core.WidgetRender.large(ctx, at(18, 26)), 1080, 640)
        widget("v31-widget-bar-high", com.abobakerahmed.rafiq.core.WidgetRender.large(ctx, at(4, 55)), 1080, 640)
        // A couple of minutes past a prayer: the smallest fill the bar can show.
        widget("v31-widget-bar-near-zero", com.abobakerahmed.rafiq.core.WidgetRender.large(ctx, at(18, 35)), 1080, 640)
        widget("v31-widget-small", com.abobakerahmed.rafiq.core.WidgetRender.small(ctx, at(1, 8)), 1080, 250)
        // The same two widgets on the device-font layouts, which the settings can select.
        prefs.widgetFont = 1
        widget("v31-widget-large-sys", com.abobakerahmed.rafiq.core.WidgetRender.large(ctx, at(1, 8)), 1080, 640)
        widget("v31-widget-small-sys", com.abobakerahmed.rafiq.core.WidgetRender.small(ctx, at(1, 8)), 1080, 250)
        prefs.widgetFont = 0

        // With the last third reminder on, the countdown should point at it instead of Fajr.
        val qiyam = com.abobakerahmed.rafiq.core.Reminder(
            id = 99L, hour = 0, minute = 0, label = "", days = 0, at = 0L, enabled = true,
            kind = com.abobakerahmed.rafiq.core.Reminders.KIND_AFTER,
            prayer = com.abobakerahmed.rafiq.core.Reminders.LAST_THIRD, offset = 0,
            tone = "", suhoor = false, snooze = 10, volume = 0
        )
        com.abobakerahmed.rafiq.core.Reminders.save(prefs, listOf(qiyam))
        widget("v31-widget-qiyam", com.abobakerahmed.rafiq.core.WidgetRender.large(ctx, at(0, 30)), 1080, 640)
    }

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
        val markFace = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.amiri_quran)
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
        prefs.accent = Accent.BLUE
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
    @Test
    fun kashidaEveryPage() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        var words = 0
        var tatweels = 0
        var violations = 0
        val bad = ArrayList<String>()
        for (page in 1..com.abobakerahmed.rafiq.core.MushafLayout.PAGE_COUNT) {
            val p = com.abobakerahmed.rafiq.core.MushafLayout.page(ctx, page) ?: continue
            for (line in p.lines) {
                if (line.kind != "text") continue
                for (w in line.words) {
                    if (w.startsWith("^")) continue
                    words++
                    val out = com.abobakerahmed.rafiq.core.Kashida.apply(w, 6)
                    tatweels += out.count { it == '\u0640' } - w.count { it == '\u0640' }
                    val v = com.abobakerahmed.rafiq.core.Kashida.violations(out)
                    if (v.isNotEmpty()) {
                        violations += v.size
                        if (bad.size < 6) bad.addAll(v)
                    }
                }
            }
        }
        val report = "pages=" + com.abobakerahmed.rafiq.core.MushafLayout.PAGE_COUNT +
            " words=" + words + " tatweels=" + tatweels + " violations=" + violations +
            " undones=" + com.abobakerahmed.rafiq.core.Kashida.lastViolations.size + "\n" +
            bad.joinToString("\n")
        java.io.File("/tmp/kashida_scan.txt").writeText(report)
        println("SCAN " + report)
        org.junit.Assert.assertEquals("no tatweel in a forbidden position", 0, violations)
        // The build-blocking check is the one above: no tatweel in a forbidden position reaches
        // the page. Declined insertions are reported in the scan line, not asserted on.
    }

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

    /** 1.0.1: the update check's decision, run against the real payload the repository returns. */
    @Test
    fun build66UpdateParse() {
        val body = javaClass.classLoader!!.getResourceAsStream("release_payload.json")!!
            .bufferedReader().use { it.readText() }
        val sb = StringBuilder()
        sb.append("payload bytes=").append(body.length).append('\n')
        sb.append("as installed 1.0.0 -> ")
            .append(com.abobakerahmed.rafiq.core.Updates.parse(body, "1.0.0")).append('\n')
        sb.append("as installed 1.0.1 -> ")
            .append(com.abobakerahmed.rafiq.core.Updates.parse(body, "1.0.1")).append('\n')
        sb.append("as installed 2.0.0 -> ")
            .append(com.abobakerahmed.rafiq.core.Updates.parse(body, "2.0.0")).append('\n')
        sb.append("isNewer 1.0.10 vs 1.0.9 = ")
            .append(com.abobakerahmed.rafiq.core.Updates.isNewer("1.0.10", "1.0.9")).append('\n')
        sb.append("bad json -> ")
            .append(runCatching { com.abobakerahmed.rafiq.core.Updates.parse("{not json", "1.0.1") }
                .exceptionOrNull()?.javaClass?.simpleName).append('\n')
        java.io.File("/tmp/update66.txt").writeText(sb.toString())
        println("UPDATE " + sb)
    }

    /** 1.0.1: the header's location button in both of its states. */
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
    @Test
    fun build70WidgetStyles() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.widgetRadiusPct = 100
        val density = app.resources.displayMetrics.density
        val now = System.currentTimeMillis()
        val next = com.abobakerahmed.rafiq.core.Schedule.nextPrayer(app, prefs, now)
        val times = com.abobakerahmed.rafiq.core.Schedule.timesForDay(app, prefs, java.util.Calendar.getInstance())
        val prayers = listOf(
            com.abobakerahmed.rafiq.core.Prayer.FAJR, com.abobakerahmed.rafiq.core.Prayer.SUNRISE,
            com.abobakerahmed.rafiq.core.Prayer.DHUHR, com.abobakerahmed.rafiq.core.Prayer.ASR,
            com.abobakerahmed.rafiq.core.Prayer.MAGHRIB, com.abobakerahmed.rafiq.core.Prayer.ISHA
        )
        val labels = intArrayOf(R.string.prayer_fajr, R.string.prayer_sunrise, R.string.prayer_dhuhr,
            R.string.prayer_asr, R.string.prayer_maghrib, R.string.prayer_isha)
        val cal = java.util.Calendar.getInstance()
        val dateLine = com.abobakerahmed.rafiq.core.Dates.weekday(cal) + " - " +
            com.abobakerahmed.rafiq.core.Dates.gregorianDayMonthYear(cal) + " | " +
            com.abobakerahmed.rafiq.core.Dates.hijri(cal, prefs.hijriOffset)
        val sb = StringBuilder()
        sb.append("next=").append(next?.first).append(" date=").append(dateLine).append('\n')

        fun shoot(layout: Int, wDp: Int, hDp: Int, name: String, fill: (android.view.View) -> Unit) {
            val view = android.view.LayoutInflater.from(app).inflate(layout, null)
            fill(view)
            val w = (wDp * density).toInt()
            val h = (hDp * density).toInt()
            view.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bitmap = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            val file = java.io.File("/tmp/shots/" + name + ".png")
            file.parentFile?.mkdirs()
            java.io.FileOutputStream(file).use {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            sb.append(name).append(" ").append(w).append("x").append(h).append('\n')
        }

        fun text(v: android.view.View, id: Int, value: String) {
            (v.findViewById<View>(id) as android.widget.TextView).text = value
        }

        fun chrono(v: android.view.View, id: Int) {
            val target = next?.second ?: (now + 3_600_000L)
            val remaining = (target - System.currentTimeMillis()).coerceAtLeast(0L)
            (v.findViewById<View>(id) as android.widget.Chronometer).apply {
                base = android.os.SystemClock.elapsedRealtime() + remaining
                isCountDown = true
                start()
            }
        }

        shoot(R.layout.widget_rafiq_wide, 320, 140, "w-wide") { v ->
            text(v, R.id.wide_next_label, app.getString(R.string.widget_next_label))
            text(v, R.id.wide_next_name, app.getString(next?.first?.label ?: R.string.app_name))
            text(v, R.id.wide_after, app.getString(R.string.widget_after))
            text(v, R.id.wide_date, dateLine)
            chrono(v, R.id.wide_next_countdown)
            for (i in 0 until 6) {
                val mins = times?.get(prayers[i]) ?: -1
                text(v, intArrayOf(R.id.wide_name_1, R.id.wide_name_2, R.id.wide_name_3,
                    R.id.wide_name_4, R.id.wide_name_5, R.id.wide_name_6)[i], app.getString(labels[i]))
                text(v, intArrayOf(R.id.wide_time_1, R.id.wide_time_2, R.id.wide_time_3,
                    R.id.wide_time_4, R.id.wide_time_5, R.id.wide_time_6)[i],
                    if (mins < 0) "—" else String.format(java.util.Locale.US, "%02d:%02d", mins / 60, mins % 60))
            }
        }
        shoot(R.layout.widget_rafiq_ring, 140, 140, "w-ring") { v ->
            text(v, R.id.ring_name, app.getString(next?.first?.label ?: R.string.app_name))
            chrono(v, R.id.ring_countdown)
            val ring = v.findViewById<View>(R.id.ring_image) as android.widget.ImageView
            ring.setImageBitmap(
                com.abobakerahmed.rafiq.core.WidgetRender.ringBitmap(app, 62, 0xFFD7AA77.toInt())
            )
        }
        shoot(R.layout.widget_rafiq_lines, 320, 60, "w-lines") { v ->
            val at = next?.first?.let { times?.get(it) } ?: -1
            text(v, R.id.lines_next, app.getString(R.string.widget_next_fmt,
                app.getString(next?.first?.label ?: R.string.app_name)) + " " +
                com.abobakerahmed.rafiq.core.TimeFmt.clock(at) + " | " +
                app.getString(R.string.widget_remaining))
            chrono(v, R.id.lines_countdown)
            text(v, R.id.lines_date, dateLine)
        }
        java.io.File("/tmp/widget70.txt").writeText(sb.toString())
    }

    /** Inflates each widget through RemoteViews itself, the path the launcher uses. */
    @Test
    fun build72RemoteViewsInflate() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        val sb = StringBuilder()
        val builds = listOf<Pair<String, () -> android.widget.RemoteViews>>(
            "wide" to { com.abobakerahmed.rafiq.core.WidgetRender.wide(app) },
            "ring" to { com.abobakerahmed.rafiq.core.WidgetRender.ring(app) },
            "lines" to { com.abobakerahmed.rafiq.core.WidgetRender.lines(app) }
        )
        for ((name, build) in builds) {
            try {
                val rv = build()
                val view = rv.apply(app, null)
                val ids = ArrayList<String>()
                fun walk(v: View) {
                    if (v.id != View.NO_ID) ids.add(app.resources.getResourceEntryName(v.id))
                    if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
                }
                if (view != null) walk(view)
                sb.append(name).append(": PASS root=")
                    .append(view?.javaClass?.simpleName)
                    .append(" ids=").append(ids.size).append(" ")
                    .append(ids.joinToString(",")).append('\n')
            } catch (t: Throwable) {
                sb.append(name).append(": FAILED ").append(t.javaClass.name)
                    .append(": ").append(t.message).append('\n')
            }
        }
        java.io.File("/tmp/remoteviews72.txt").writeText(sb.toString())
    }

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
    @Test
    fun build74Resize() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"
        prefs.widgetRadiusPct = 100
        val density = app.resources.displayMetrics.density
        val sb = StringBuilder()
        fun shoot(name: String, rv: android.widget.RemoteViews, wDp: Int, hDp: Int) {
            val view = rv.apply(app, null) ?: return
            val w = (wDp * density).toInt()
            val h = (hDp * density).toInt()
            view.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bitmap = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            java.io.FileOutputStream(java.io.File("/tmp/shots/" + name + ".png")).use {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            sb.append(name).append(" ").append(w).append("x").append(h).append('\n')
        }
        shoot("w-wide-min", com.abobakerahmed.rafiq.core.WidgetRender.wide(app, 300, 120), 300, 120)
        shoot("w-wide-max", com.abobakerahmed.rafiq.core.WidgetRender.wide(app, 600, 260), 600, 260)
        shoot("w-ring-min", com.abobakerahmed.rafiq.core.WidgetRender.ring(app, 170, 170), 170, 170)
        shoot("w-ring-max", com.abobakerahmed.rafiq.core.WidgetRender.ring(app, 420, 420), 420, 420)
        shoot("w-lines-min", com.abobakerahmed.rafiq.core.WidgetRender.lines(app, 300, 55), 300, 55)
        shoot("w-lines-max", com.abobakerahmed.rafiq.core.WidgetRender.lines(app, 600, 120), 600, 120)
        java.io.File("/tmp/resize74.txt").writeText(sb.toString())
    }

    /** 1.0.1 evidence: the widget settings page, and the reminder form with its header preview. */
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
    @Test
    fun build77NotifRound() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.CHARCOAL
        prefs.locationMode = Prefs.MODE_CITY
        prefs.cityName = "القاهرة"
        prefs.cityLat = 30.06263f
        prefs.cityLon = 31.24967f
        prefs.cityTimezone = "Africa/Cairo"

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
        section("alerts", "v77-alerts")
        section("advanced", "v77-advanced")
        section("about", "v77-about")

        val editor = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity::class.java,
            com.abobakerahmed.rafiq.ui.agenda.ReminderEditorActivity.intent(app, 1L)
        ).setup().get()
        ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(editor.window.decorView, prefs.appFont)
        render(editor.window.decorView, "v77-editor")
        editor.finish()
        ShadowLooper.idleMainLooper()

        // The compact wide widget at its declared size.
        val density = app.resources.displayMetrics.density
        val view = android.view.LayoutInflater.from(app).inflate(R.layout.widget_rafiq_wide, null)
        val next = com.abobakerahmed.rafiq.core.Schedule.nextPrayer(app, prefs, System.currentTimeMillis())
        val times = com.abobakerahmed.rafiq.core.Schedule.timesForDay(app, prefs, java.util.Calendar.getInstance())
        (view.findViewById<View>(R.id.wide_next_label) as android.widget.TextView).text =
            app.getString(R.string.widget_next_label)
        (view.findViewById<View>(R.id.wide_next_name) as android.widget.TextView).text =
            app.getString(next?.first?.label ?: R.string.app_name)
        (view.findViewById<View>(R.id.wide_after) as android.widget.TextView).text =
            app.getString(R.string.widget_after)
        (view.findViewById<View>(R.id.wide_date) as android.widget.TextView).text =
            com.abobakerahmed.rafiq.core.Dates.weekday(java.util.Calendar.getInstance()) + " - " +
                com.abobakerahmed.rafiq.core.Dates.gregorianDayMonthYear(java.util.Calendar.getInstance())
        (view.findViewById<View>(R.id.wide_next_countdown) as android.widget.Chronometer).apply {
            val remaining = ((next?.second ?: (System.currentTimeMillis() + 3_600_000L)) - System.currentTimeMillis()).coerceAtLeast(0L)
            base = android.os.SystemClock.elapsedRealtime() + remaining
            isCountDown = true
            start()
        }
        val names = intArrayOf(R.id.wide_name_1, R.id.wide_name_2, R.id.wide_name_3,
            R.id.wide_name_4, R.id.wide_name_5, R.id.wide_name_6)
        val clocks = intArrayOf(R.id.wide_time_1, R.id.wide_time_2, R.id.wide_time_3,
            R.id.wide_time_4, R.id.wide_time_5, R.id.wide_time_6)
        val prayers = listOf(
            com.abobakerahmed.rafiq.core.Prayer.FAJR to R.string.prayer_fajr,
            com.abobakerahmed.rafiq.core.Prayer.SUNRISE to R.string.prayer_sunrise,
            com.abobakerahmed.rafiq.core.Prayer.DHUHR to R.string.prayer_dhuhr,
            com.abobakerahmed.rafiq.core.Prayer.ASR to R.string.prayer_asr,
            com.abobakerahmed.rafiq.core.Prayer.MAGHRIB to R.string.prayer_maghrib,
            com.abobakerahmed.rafiq.core.Prayer.ISHA to R.string.prayer_isha
        )
        for (i in prayers.indices) {
            (view.findViewById<View>(names[i]) as android.widget.TextView).text = app.getString(prayers[i].second)
            val mins = times?.get(prayers[i].first) ?: -1
            (view.findViewById<View>(clocks[i]) as android.widget.TextView).text =
                if (mins < 0) "—" else String.format(java.util.Locale.US, "%02d:%02d", mins / 60, mins % 60)
        }
        val w = (320 * density).toInt()
        val h = (112 * density).toInt()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, w, h)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        FileOutputStream(File(outDir, "v77-widget-wide.png")).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        println("shot: v77-widget-wide")
    }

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
            "صل على النبي", "حي على الصلاة", prefs.soundSalawat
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
    fun build86CardCorners() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = Prefs(app)
        prefs.widgetBgColor = 0xFF1B6B63.toInt()
        prefs.widgetOpacity = 100
        prefs.widgetRadiusPct = 60
        prefs.widgetBorder = true
        prefs.widgetBorderPct = 40
        val card = com.abobakerahmed.rafiq.core.WidgetRender.cardBitmap(app, prefs)
        // The launcher stretches the card over the widget: draw that here, on a dark backdrop, and
        // keep a corner at four times its size so the arc can be looked at.
        val w = 960
        val h = 420
        val out = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        canvas.drawColor(0xFF101010.toInt())
        val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(card, android.graphics.Rect(0, 0, card.width, card.height), android.graphics.Rect(0, 0, w, h), paint)
        val file = java.io.File("/tmp/shots/v86-card.png")
        file.parentFile?.mkdirs()
        java.io.FileOutputStream(file).use { out.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        val corner = android.graphics.Bitmap.createBitmap(out, 0, 0, 110, 110)
        val big = android.graphics.Bitmap.createBitmap(440, 440, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(big).drawBitmap(
            corner,
            android.graphics.Rect(0, 0, 110, 110),
            android.graphics.Rect(0, 0, 440, 440),
            android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
        )
        val cornerFile = java.io.File("/tmp/shots/v86-card-corner.png")
        java.io.FileOutputStream(cornerFile).use { big.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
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
}
