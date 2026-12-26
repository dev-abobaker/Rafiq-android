package com.abobakerahmed.rafiq

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.RowCanvas
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * The row widget drawn at real launcher sizes, on a light and a dark home screen and over a
 * photo, so the corners, the digits, the transparency and the border can be looked at as pixels
 * at 1:1 instead of trusted as code.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RowWidgetTest {

    private val outDir = File("/tmp/shots")

    @Before
    fun setUp() {
        outDir.mkdirs()
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.latitude = 30.0444f
        prefs.longitude = 31.2357f
        prefs.locationLabel = "القاهرة، مصر"
        prefs.hijriOffset = 0
        prefs.widgetBgColor = 0xFF1E1E1E.toInt()
        prefs.widgetTextColor = 0xFFF2F2F2.toInt()
        prefs.widgetOpacity = 0
        prefs.widgetRadiusPct = 22
        prefs.widgetBorder = true
        prefs.widgetBorderPct = 30
        prefs.widgetBorderColor = 0x40FFFFFF
        prefs.widgetAccent = 0xFFD7AA77.toInt()
    }

    /** A home screen stand-in: wallpaper plus a couple of icons. */
    private fun homeScreen(w: Int, h: Int, dark: Boolean): Bitmap {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(if (dark) 0xFF101014.toInt() else 0xFFEDEEF1.toInt())
        val icon = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) 0xFF2A2A31.toInt() else 0xFFD7D9DF.toInt()
        }
        val y = h * 0.72f
        var x = w * 0.06f
        repeat(4) {
            canvas.drawRoundRect(RectF(x, y, x + w * 0.13f, y + w * 0.13f), w * 0.03f, w * 0.03f, icon)
            x += w * 0.23f
        }
        return bitmap
    }

    /** A photo stand-in: warm bands and a bright spot, so anything painted behind text shows. */
    private fun photo(w: Int, h: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val bands = intArrayOf(0xFF2B4C7E.toInt(), 0xFF7A4E2D.toInt(), 0xFFC9A227.toInt(), 0xFF356B4F.toInt(), 0xFF6A2C4E.toInt())
        for ((i, colour) in bands.withIndex()) {
            paint.color = colour
            canvas.drawRect(0f, h * i / bands.size.toFloat(), w.toFloat(), h * (i + 1) / bands.size.toFloat(), paint)
        }
        paint.color = 0xCCFFFFFF.toInt()
        canvas.drawCircle(w * 0.78f, h * 0.3f, h * 0.22f, paint)
        return bitmap
    }

    private fun shoot(name: String, widthDp: Int, heightDp: Int, dark: Boolean, marginDp: Int = 12, usePhoto: Boolean = false) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val density = ctx.resources.displayMetrics.density
        val drawn = RowCanvas.bitmap(ctx, Prefs(ctx), widthDp, heightDp)
        val targetW = (widthDp * density).toInt()
        val targetH = (heightDp * density).toInt()
        val widget = if (drawn.width != targetW || drawn.height != targetH)
            Bitmap.createScaledBitmap(drawn, targetW, targetH, true) else drawn
        val margin = (marginDp * density).toInt()
        val sheetW = widget.width + margin * 2
        val sheetH = widget.height + margin * 2
        val sheet = if (usePhoto) photo(sheetW, sheetH) else homeScreen(sheetW, sheetH, dark)
        Canvas(sheet).drawBitmap(widget, margin.toFloat(), margin.toFloat(), Paint(Paint.FILTER_BITMAP_FLAG))
        FileOutputStream(File(outDir, "$name.png")).use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileOutputStream(File(outDir, "$name-only.png")).use { widget.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("row shot $name ${sheet.width}x${sheet.height}")
    }

    @Test
    fun rowWidgetOnHomeScreens() {
        for (width in intArrayOf(360, 411)) {
            for (dark in booleanArrayOf(false, true)) {
                RuntimeEnvironment.setQualifiers(if (dark) "+ar-rEG-night" else "+ar-rEG-notnight")
                shoot("row-ar-${width}dp-${if (dark) "dark" else "light"}", width, 56, dark)
            }
        }
        RuntimeEnvironment.setQualifiers("+en-rUS-notnight")
        shoot("row-en-360dp-light", 360, 56, false)
        RuntimeEnvironment.setQualifiers("+en-rUS-night")
        shoot("row-en-360dp-dark", 360, 56, true)
    }

    /** The setting is transparency now: 0 solid, 100 invisible, and nothing painted behind. */
    @Test
    fun rowWidgetTransparency() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        RuntimeEnvironment.setQualifiers("+ar-rEG-notnight")
        for (pct in intArrayOf(0, 50, 100)) {
            Prefs(ctx).widgetOpacity = pct
            shoot("row-ar-360dp-transparency-$pct", 360, 56, false, 12, usePhoto = true)
        }
        Prefs(ctx).widgetOpacity = 0
    }

    /** Border thickness and border colour are real settings now. */
    @Test
    fun rowWidgetBorder() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        RuntimeEnvironment.setQualifiers("+ar-rEG-night")
        val prefs = Prefs(ctx)
        prefs.widgetBorderColor = 0xFFD7AA77.toInt()
        for (pct in intArrayOf(0, 30, 100)) {
            prefs.widgetBorderPct = pct
            shoot("row-ar-360dp-border-$pct", 360, 56, true)
        }
        prefs.widgetBorderPct = 60
        prefs.widgetBorderColor = 0xFF00A86B.toInt()
        shoot("row-ar-360dp-border-jade", 360, 56, true)
        prefs.widgetBorderColor = 0x40FFFFFF
        prefs.widgetBorderPct = 30
    }

    /** His own colours: cream pill with some transparency, and a gold card. */
    @Test
    fun rowWidgetHisColours() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        RuntimeEnvironment.setQualifiers("+ar-rEG-notnight")
        val prefs = Prefs(ctx)
        prefs.widgetBgColor = 0xFFF2EDE3.toInt()
        prefs.widgetTextColor = 0xFF1B1B1B.toInt()
        prefs.widgetOpacity = 20
        prefs.widgetRadiusPct = 100
        shoot("row-ar-360dp-cream-pill", 360, 56, false)
        prefs.widgetBgColor = 0xFFD7AA77.toInt()
        prefs.widgetTextColor = 0xFF1B1B1B.toInt()
        prefs.widgetRadiusPct = 50
        shoot("row-ar-360dp-gold", 360, 56, false)
        prefs.widgetBgColor = 0xFF1E1E1E.toInt()
        prefs.widgetTextColor = 0xFFF2F2F2.toInt()
        prefs.widgetRadiusPct = 22
        prefs.widgetOpacity = 0
    }

    /** The settings screen he will use: the live preview at the top, then the ordered controls. */
    @Test
    fun widgetSettingsScreen() {
        for ((q, name) in listOf("+ar-rEG" to "row-settings-ar", "+en-rUS" to "row-settings-en")) {
            RuntimeEnvironment.setQualifiers(q)
            val prefs = Prefs(ApplicationProvider.getApplicationContext())
            prefs.theme = com.abobakerahmed.rafiq.core.ThemeMode.CHARCOAL
            val activity = org.robolectric.Robolectric.buildActivity(
                com.abobakerahmed.rafiq.ui.MainActivity::class.java
            ).setup().get()
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            activity.selectTab(4)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            val f = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
                arguments = android.os.Bundle().apply { putString("section", "widget") }
            }
            activity.supportFragmentManager.beginTransaction()
                .replace(R.id.container, f, "sec-widget").commitNow()
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
            val view = activity.window.decorView
            val w = 1080
            val h = 3000
            view.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            FileOutputStream(File(outDir, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("shot: $name")
        }
    }

    /** The about card, so the version line can be read in pixels. */
    @Test
    fun aboutVersion() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = com.abobakerahmed.rafiq.core.ThemeMode.CHARCOAL
        val activity = org.robolectric.Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.MainActivity::class.java
        ).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        activity.selectTab(4)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val f = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "about") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, f, "sec-about").commitNow()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        val view = activity.window.decorView
        val w = 1080
        val h = 2400
        view.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, w, h)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        FileOutputStream(File(outDir, "row-about-version.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("shot: row-about-version")
    }

    /** The app's own colour list, drawn: his eight entries, the automatic one split in two. */
    @Test
    fun theAppColourList() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val prefs = Prefs(ApplicationProvider.getApplicationContext())
        prefs.theme = com.abobakerahmed.rafiq.core.ThemeMode.CHARCOAL
        val activity = org.robolectric.Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.MainActivity::class.java
        ).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        activity.selectTab(4)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val f = com.abobakerahmed.rafiq.ui.settings.SettingsFragment().apply {
            arguments = android.os.Bundle().apply { putString("section", "appearance") }
        }
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.container, f, "sec-appearance").commitNow()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        com.abobakerahmed.rafiq.ui.Fonts.apply(activity.window.decorView, prefs.appFont)
        val view = activity.window.decorView
        val w = 1080
        val h = 2400
        view.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, w, h)
        val bitmap = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bitmap))
        java.io.FileOutputStream(java.io.File(outDir, "app-accent-list.png")).use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
