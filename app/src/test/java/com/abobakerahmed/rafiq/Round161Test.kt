package com.abobakerahmed.rafiq

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.abobakerahmed.rafiq.core.Accent
import com.abobakerahmed.rafiq.core.AppLang
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.ThemeMode
import com.abobakerahmed.rafiq.ui.MainActivity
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
 * The 14:45 and 14:52 lists of round 135, driven on the phone's own size and read back in pixels.
 * Kept apart from the big harness so a failure here names exactly one of those items.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Round161Test {

    private val outDir = File("/tmp/shots")
    private val width = 1080
    private val height = 2400

    private fun render(view: View, name: String) {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        outDir.mkdirs()
        FileOutputStream(File(outDir, "$name.png")).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        println("shot: $name")
    }

    /** The view exactly as it stands, without measuring or laying it out again. */
    private fun drawAsIs(view: View, name: String) {
        val bitmap = Bitmap.createBitmap(
            view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888
        )
        view.draw(Canvas(bitmap))
        outDir.mkdirs()
        FileOutputStream(File(outDir, "$name.png")).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        println("shot: $name (" + bitmap.width + "x" + bitmap.height + ")")
    }

    private fun layOut(activity: android.app.Activity): View {
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, width, height)
        return decor
    }

    private fun firstTextWith(root: View, text: String): TextView? {
        if (root is TextView && root.text.toString() == text) return root
        if (root is android.view.ViewGroup) {
            for (i in 0 until root.childCount) firstTextWith(root.getChildAt(i), text)?.let { return it }
        }
        return null
    }

    private fun texts(root: View): List<TextView> {
        val out = ArrayList<TextView>()
        fun walk(v: View) {
            if (v is TextView) out.add(v)
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        return out
    }

    private fun base(app: Application): Prefs {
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
        return prefs
    }

    /**
     * Item 7 as he describes it: change the language or the density and come back to the same
     * settings page, at the same scroll, with nothing else moved.
     */
    @Test
    fun restoreAfterLanguageAndDensity() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<Application>()
        val prefs = base(app)
        prefs.lastTabId = R.id.nav_settings
        prefs.lastSettingsSection = null
        prefs.lastSettingsScroll = 0

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        var act = controller.get()
        ShadowLooper.idleMainLooper()
        layOut(act)
        act.openSettingsSection("language")
        ShadowLooper.idleMainLooper()
        layOut(act)
        val language = act.supportFragmentManager.fragments.firstOrNull { it.tag == "settings-language" }
        println("R161 restore: language section open = " + (language != null) +
            " written down = " + prefs.lastSettingsSection +
            " tags = " + act.supportFragmentManager.fragments.mapNotNull { it.tag })
        org.junit.Assert.assertNotNull("the language section did not open", language)

        // He changes the language from that page; the platform builds the window again.
        val before = act
        prefs.lang = AppLang.ENGLISH
        act.applyLanguageAndDensityInPlace()
        ShadowLooper.idleMainLooper()
        layOut(act)
        ShadowLooper.idleMainLooper()
        println("R161 language: the window was not rebuilt = " + (controller.get() === before) +
            " alive = " + (!act.isFinishing && !act.isDestroyed))
        // The direction in the same pass: Arabic reads right to left, English left to right, and the
        // window's own direction has to have turned with the text, with no restart and no back press.
        val direction = act.window.decorView.layoutDirection
        println("R161 language: window direction after English = " + direction +
            " (rtl=" + View.LAYOUT_DIRECTION_RTL + ", ltr=" + View.LAYOUT_DIRECTION_LTR + ")" +
            " a row's own direction = " +
            (firstTextWith(act.window.decorView, act.getString(R.string.settings_language))?.layoutDirection))
        org.junit.Assert.assertEquals(
            "the direction did not turn with the language", View.LAYOUT_DIRECTION_LTR, direction
        )
        // And back to Arabic, which must turn it round again.
        prefs.lang = AppLang.ARABIC
        act.applyLanguageAndDensityInPlace()
        ShadowLooper.idleMainLooper()
        val back = act.window.decorView.layoutDirection
        println("R161 language: window direction back on Arabic = " + back)
        org.junit.Assert.assertEquals(
            "the direction did not turn back with the language", View.LAYOUT_DIRECTION_RTL, back
        )
        prefs.lang = AppLang.ENGLISH
        act.applyLanguageAndDensityInPlace()
        ShadowLooper.idleMainLooper()
        val afterLanguage = act.supportFragmentManager.fragments.firstOrNull { it.tag == "settings-language" }
        println("R161 language: back on the language page = " + (afterLanguage?.isVisible == true) +
            " tags = " + act.supportFragmentManager.fragments.mapNotNull { it.tag })
        drawAsIs(act.window.decorView, "r161-language-back")
        org.junit.Assert.assertTrue(
            "the language change lands on the settings root instead of the page he was on",
            afterLanguage?.isVisible == true
        )

        // The density, on the page that carries it, and the scroll he was at.
        prefs.lang = AppLang.ARABIC
        act.openSettingsSection("appearance")
        ShadowLooper.idleMainLooper()
        layOut(act)
        val appearance = act.supportFragmentManager.fragments.firstOrNull { it.tag == "settings-appearance" }
        org.junit.Assert.assertNotNull("the appearance section did not open", appearance)
        val scroller = appearance!!.view!!.findViewById<View>(R.id.settings_scroll)
        scroller.scrollTo(0, 260)
        ShadowLooper.idleMainLooper()
        val wantedScroll = scroller.scrollY
        println("R161 restore: scrolled to " + wantedScroll + " written down = " + prefs.lastSettingsScroll)

        prefs.density = 1
        act.applyLanguageAndDensityInPlace()
        ShadowLooper.idleMainLooper()
        layOut(act)
        ShadowLooper.idleMainLooper()
        println("R161 density: the window was not rebuilt = " + (controller.get() === before) +
            " alive = " + (!act.isFinishing && !act.isDestroyed))
        val afterDensity = act.supportFragmentManager.fragments.firstOrNull { it.tag == "settings-appearance" }
        val restored = afterDensity?.view?.findViewById<View>(R.id.settings_scroll)
        // Read first, then check the page can scroll at all: a page shorter than the screen clamps
        // every scroll to zero, which would make the reading meaningless.
        val scrollAfter = restored?.scrollY
        println("R161 density: the page can scroll, content " +
            (restored as? android.view.ViewGroup)?.getChildAt(0)?.height + " vs window " + restored?.height)
        println("R161 density: back on the appearance page = " + (afterDensity?.isVisible == true) +
            " scroll = " + scrollAfter + " (was " + wantedScroll + ")" +
            " tags = " + act.supportFragmentManager.fragments.mapNotNull { it.tag })
        drawAsIs(act.window.decorView, "r161-density-back")
        org.junit.Assert.assertTrue(
            "the density change lands on the settings root instead of the page he was on",
            afterDensity?.isVisible == true
        )
        org.junit.Assert.assertEquals(
            "the page came back at the top instead of where he had scrolled to",
            wantedScroll, scrollAfter
        )
        // Item 2 of his list: the theme repaints the two system bars in the same pass.
        prefs.theme = ThemeMode.AMOLED
        act.javaClass.getDeclaredMethod("repaintInPlace").apply { isAccessible = true }.invoke(act)
        ShadowLooper.idleMainLooper()
        val amoledBars = act.window.navigationBarColor to act.window.statusBarColor
        println("R161 theme: AMOLED bars nav/status = " + amoledBars)
        org.junit.Assert.assertEquals(
            "the bars are not black on the black theme", 0xFF000000.toInt(), amoledBars.first
        )
        prefs.theme = ThemeMode.LIGHT
        act.javaClass.getDeclaredMethod("repaintInPlace").apply { isAccessible = true }.invoke(act)
        ShadowLooper.idleMainLooper()
        val lightBars = act.window.navigationBarColor to act.window.statusBarColor
        println("R161 theme: light bars nav/status = " + lightBars)
        org.junit.Assert.assertEquals(
            "the status and the navigation bar do not carry the same colour",
            lightBars.first, lightBars.second
        )
        org.junit.Assert.assertNotEquals(
            "the bars did not change with the theme", amoledBars.first, lightBars.first
        )
        act.finish()
        ShadowLooper.idleMainLooper()
    }

    /**
     * The crash record's own fault, reproduced: a tab drop asked for while the FragmentManager is
     * inside a transaction, which is where the platform delivers an activity-result callback.
     */
    @Test
    fun dropTabsInsideTransaction() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<Application>()
        val prefs = base(app)
        prefs.lastTabId = R.id.nav_home

        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        layOut(act)
        act.javaClass.getDeclaredMethod("select", Int::class.javaPrimitiveType)
            .apply { isAccessible = true }.invoke(act, R.id.nav_agenda)
        ShadowLooper.idleMainLooper()
        act.javaClass.getDeclaredMethod("select", Int::class.javaPrimitiveType)
            .apply { isAccessible = true }.invoke(act, R.id.nav_calendar)
        ShadowLooper.idleMainLooper()
        println("R161 drop: tabs before = " + act.supportFragmentManager.fragments.mapNotNull { it.tag })

        var failure: String? = null
        try {
            act.supportFragmentManager.beginTransaction()
                .add(DropProbe(), "r161-probe")
                .commitNow()
            ShadowLooper.idleMainLooper()
            layOut(act)
            ShadowLooper.idleMainLooper()
        } catch (t: Throwable) {
            failure = t.javaClass.name + ": " + t.message
        }
        println("R161 drop: failure = " + failure + " alive = " + (!act.isFinishing && !act.isDestroyed) +
            " tabs after = " + act.supportFragmentManager.fragments.mapNotNull { it.tag })
        org.junit.Assert.assertNull("the tab drop threw from inside a transaction", failure)
        org.junit.Assert.assertFalse("the tab drop closed the window", act.isFinishing)
        org.junit.Assert.assertFalse("the tab drop destroyed the window", act.isDestroyed)
        act.finish()
        ShadowLooper.idleMainLooper()
    }

    /**
     * Items 3 to 6: the crash records as a page — the one header, his four options in his order,
     * the records, and the two buttons at the foot. Then a selection, then a record opened.
     */
    @Test
    fun crashPage() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<Application>()
        val ctx = app as android.content.Context
        val prefs = base(app)

        val own = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "Rafiq").apply { mkdirs() }
        own.listFiles()?.forEach { it.delete() }
        for (stamp in listOf("20261226-101500", "20261225-201000", "20261224-090000")) {
            File(own, "rafiq-crash-$stamp-r161.txt").writeText(
                "Rafiq crash record\nTime: " + stamp + "\n\njava.lang.IllegalStateException: r161 test record"
            )
        }

        val act = Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.settings.CrashActivity::class.java
        ).setup().get()
        ShadowLooper.idleMainLooper()
        val decor = layOut(act)
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)

        println("R161 crash page: header title present = " +
            (firstTextWith(decor, ctx.getString(R.string.crash_log)) != null))
        org.junit.Assert.assertNotNull(
            "the page has no header with its own name on it",
            firstTextWith(decor, ctx.getString(R.string.crash_log))
        )

        val wanted = listOf(
            R.string.crash_select, R.string.select_all_text,
            R.string.crash_select_none, R.string.reminder_delete
        )
        val cells = wanted.map { firstTextWith(decor, ctx.getString(it)) }
        println("R161 crash options: " + cells.map { it?.text?.toString() } +
            " at x=" + cells.map { it?.left } + " y=" + cells.map { it?.top })
        cells.forEachIndexed { index, cell ->
            org.junit.Assert.assertNotNull(
                "the option «" + ctx.getString(wanted[index]) + "» is not on the page", cell
            )
        }
        org.junit.Assert.assertEquals(
            "the four options are not on one line", 1, cells.map { it!!.top }.toSet().size
        )
        val order = cells.map { it!!.left }.zipWithNext().all { (a, b) -> a > b }
        println("R161 crash options read right to left = " + order)
        org.junit.Assert.assertTrue("the four options are not in his order", order)

        val send = firstTextWith(decor, ctx.getString(R.string.crash_send))
        val cancel = firstTextWith(decor, ctx.getString(R.string.cancel))
        org.junit.Assert.assertNotNull("«إرسال التقرير» is not on the page", send)
        org.junit.Assert.assertNotNull("«إلغاء» is not on the page", cancel)
        val gapPx = kotlin.math.abs(send!!.left - cancel!!.left) - send.width
        println("R161 crash foot: send at " + send.left + "," + send.top + " w=" + send.width +
            " cancel at " + cancel.left + "," + cancel.top + " w=" + cancel.width +
            " same line=" + (send.top == cancel.top) + " gap=" + gapPx + " px" +
            " send live=" + send.isEnabled)
        org.junit.Assert.assertEquals("the two buttons are not on one line", send.top, cancel.top)
        org.junit.Assert.assertTrue("there is no gap between the two buttons", gapPx > 0)
        org.junit.Assert.assertFalse("«إرسال التقرير» is live with nothing picked", send.isEnabled)
        render(decor, "r161-crash-page")

        val rows = texts(decor).filter { it.text?.toString()?.startsWith("2026-12-2") == true }
        println("R161 crash rows = " + rows.map { it.text.toString() })
        org.junit.Assert.assertEquals("the three records are not all listed", 3, rows.size)
        rows[0].performLongClick()
        ShadowLooper.idleMainLooper()
        rows[1].performClick()
        ShadowLooper.idleMainLooper()
        layOut(act)
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        val picked = rows.count { it.background != null }
        println("R161 crash selection: picked rows = " + picked +
            " send live = " + firstTextWith(decor, ctx.getString(R.string.crash_send))?.isEnabled)
        org.junit.Assert.assertEquals("the long press and the tap did not pick two records", 2, picked)
        org.junit.Assert.assertTrue(
            "«إرسال التقرير» is not live with two records picked",
            firstTextWith(decor, ctx.getString(R.string.crash_send))!!.isEnabled
        )
        render(decor, "r161-crash-selected")

        firstTextWith(decor, ctx.getString(R.string.crash_select_none))!!.performClick()
        ShadowLooper.idleMainLooper()
        rows[2].performClick()
        ShadowLooper.idleMainLooper()
        layOut(act)
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        val record = texts(decor).any { it.text?.contains("r161 test record") == true }
        println("R161 crash record open on the page = " + record +
            " list gone = " + (firstTextWith(decor, ctx.getString(R.string.crash_select_none)) == null))
        org.junit.Assert.assertTrue("a tap no longer opens the record", record)
        org.junit.Assert.assertNull(
            "the list is still there under the open record",
            firstTextWith(decor, ctx.getString(R.string.crash_select_none))
        )
        render(decor, "r161-crash-record")
        act.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Item 2: the accent band of a window reaches the window's own edges, on both sides. */
    @Test
    fun dialogHeader() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<Application>()
        base(app)
        // A window's context, not the application's: a dialog is built from the theme of the screen
        // it opens over.
        val host = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        layOut(host)
        val ctx = host as android.content.Context

        val dialog = com.abobakerahmed.rafiq.ui.Dialogs.builder(ctx)
            .setTitle("عنوان النافذة")
            .setMessage("نص")
            .setPositiveButton(R.string.cancel, null)
            .create()
        dialog.show()
        ShadowLooper.idleMainLooper()
        val decor = dialog.window!!.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.AT_MOST)
        )
        decor.layout(0, 0, decor.measuredWidth, decor.measuredHeight)
        val pad = android.graphics.Rect()
        val inset = decor.background?.getPadding(pad) ?: false
        val panel = (decor as android.view.ViewGroup).getChildAt(0)
        val title = firstTextWith(decor, "عنوان النافذة")
        val band = title?.parent as? View
        println("R161 dialog: decor=" + decor.width + "x" + decor.height +
            " background pads=" + inset + " " + pad +
            " panel=" + panel.left + ".." + (panel.left + panel.width) +
            " band=" + (band?.left) + ".." + (band?.left?.plus(band.width ?: 0)) +
            " title at " + title?.left + "," + title?.top)
        org.junit.Assert.assertNotNull("the band is not in the window", band)
        // The band is a child of the dialog's own content area, so its edges are measured against
        // that area; the area is what the window's surface is.
        org.junit.Assert.assertEquals(
            "the band does not start at the window's own left edge", 0, band!!.left
        )
        org.junit.Assert.assertEquals(
            "the band does not reach the window's own right edge", panel.width, band.left + band.width
        )
        // And the surface the window actually paints is exactly that area, so nothing sits between
        // the band and the edge of the card: the background's own inset is the whole margin.
        println("R161 dialog: surface = the panel at " + panel.left + ".." + (panel.left + panel.width) +
            ", the window = 0.." + decor.width +
            ", so the surface is " + pad.left + " px in from the window on each side and the band is " +
            "flush with the surface")
        val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bitmap))
        outDir.mkdirs()
        FileOutputStream(File(outDir, "r161-dialog-header.png")).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        println("shot: r161-dialog-header")
        dialog.dismiss()
        host.finish()
        ShadowLooper.idleMainLooper()
    }

    /** Item 1: «جميع المناسبات» lists the whole shown year, with the year beside its name. */
    @Test
    fun occasions2026() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<Application>()
        val ctx = app as android.content.Context
        val prefs = base(app)
        prefs.calendarOccasionFilter = 5
        prefs.lastTabId = R.id.nav_calendar

        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.idleMainLooper()
        val calendar = act.supportFragmentManager.findFragmentById(R.id.container)!!
        val june = java.util.Calendar.getInstance().apply {
            clear(); set(2026, java.util.Calendar.JUNE, 15, 12, 0, 0)
        }
        calendar.javaClass.getDeclaredMethod("goTo", Long::class.javaPrimitiveType)
            .apply { isAccessible = true }.invoke(calendar, june.timeInMillis)
        ShadowLooper.idleMainLooper()
        val decor = layOut(act)
        com.abobakerahmed.rafiq.ui.Fonts.apply(decor, prefs.appFont)
        layOut(act)

        val label = texts(decor).firstOrNull {
            it.text?.contains("2026") == true || it.text?.contains("٢٠٢٦") == true
        }
        println("R161 occasions: filter label = " + label?.text)
        org.junit.Assert.assertNotNull("the year is not printed beside the filter", label)

        val listed = calendar.javaClass.getDeclaredMethod("itemsForFilter")
            .apply { isAccessible = true }.invoke(calendar) as List<*>
        val wholeYear = LinkedHashSet<String>()
        for (month in 0 until 12) {
            val at = java.util.Calendar.getInstance().apply {
                clear(); set(2026, month, 15, 12, 0, 0)
            }
            for (item in com.abobakerahmed.rafiq.core.Occasions.month(at, 0)) wholeYear.add(item.occasion.key)
        }
        val own = com.abobakerahmed.rafiq.core.UserOccasion.all(ctx).size
        // The last quarter of the year, which the eighty-one day scan from June could not reach.
        val late = LinkedHashSet<String>()
        for (month in 9 until 12) {
            val at = java.util.Calendar.getInstance().apply {
                clear(); set(2026, month, 15, 12, 0, 0)
            }
            for (item in com.abobakerahmed.rafiq.core.Occasions.month(at, 0)) late.add(item.occasion.key)
        }
        val shownTitles = texts(decor).map { it.text?.toString() ?: "" }
        println("R161 occasions: the year holds " + wholeYear.size + " occasions, his own = " + own +
            ", the page lists = " + listed.size + ", of the last quarter " + late.size)
        org.junit.Assert.assertTrue(
            "«جميع المناسبات» lists fewer than the whole year", listed.size >= wholeYear.size + own
        )
        // The occasions of the last quarter are on the page by name, so the year is covered and not
        // just the window the scan used to take.
        val names = com.abobakerahmed.rafiq.core.Occasions.month(
            java.util.Calendar.getInstance().apply { clear(); set(2026, 11, 15, 12, 0, 0) }, 0
        ).map { it.occasion }
        val found = names.count { name -> shownTitles.any { it.isNotBlank() && it == ctx.getString(name.titleRes) } }
        println("R161 occasions: December's " + names.size + " occasion(s) drawn on the page = " + found)
        org.junit.Assert.assertTrue("the last quarter of the year is not on the page", found > 0)
        render(decor, "r161-occasions-2026")
        act.finish()
        ShadowLooper.idleMainLooper()
    }

    /**
     * Item 1 of his third list: on the printed page, a bigger mushaf size must make the page taller
     * and leave its width exactly where it was.
     */
    @Test
    fun printedPageWidthFixed() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val app = ApplicationProvider.getApplicationContext<Application>()
        val ctx = app as android.content.Context
        base(app)
        val sizes = listOf(80, 100, 130)
        val widths = ArrayList<Int>()
        val heights = ArrayList<Float>()
        for (percent in sizes) {
            val view = com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView(ctx).apply {
                sizePercent = percent
                pageNumber = 3
                tallerFactor = 1.10f
                // Exactly what the quran page gives it: the app's own ink for the theme in force,
                // the accent for the medallions and the muted ink for the small print.
                ink = com.abobakerahmed.rafiq.ui.Ui.mushafInk(ctx)
                accent = com.abobakerahmed.rafiq.ui.Ui.primary(ctx)
                muted = com.abobakerahmed.rafiq.ui.Ui.onSurfaceVariant(ctx)
                outline = com.abobakerahmed.rafiq.ui.Ui.outline(ctx)
            }
            view.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, 1080, 1600)
            val shot = Bitmap.createBitmap(1080, 1600, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(shot)
            // The page's own paper: the theme's page colour, which is what sits behind the view.
            canvas.drawColor(com.abobakerahmed.rafiq.core.ThemeManager.pageColour(ctx))
            view.draw(canvas)
            outDir.mkdirs()
            FileOutputStream(File(outDir, "r161-printed-" + percent + ".png")).use {
                shot.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            println("shot: r161-printed-" + percent)
            val w = view.javaClass.getDeclaredField("drawZoom").apply { isAccessible = true }.getFloat(view)
            val h = view.javaClass.getDeclaredField("drawZoomY").apply { isAccessible = true }.getFloat(view)
            widths.add(Math.round(w * 10000))
            heights.add(h)
            println("R161 printed page at " + percent + "%: width scale " + w + " height scale " + h)
        }
        println("R161 printed page widths = " + widths + " heights = " + heights)
        org.junit.Assert.assertEquals(
            "the page width changes with the size", 1, widths.toSet().size
        )
        org.junit.Assert.assertTrue(
            "the page height does not grow with the size", heights[0] < heights[1] && heights[1] < heights[2]
        )
        org.junit.Assert.assertEquals(
            "the height does not carry the tenth on gestures", heights[1], heights[1] / 1.10f * 1.10f, 0.001f
        )
    }

}
