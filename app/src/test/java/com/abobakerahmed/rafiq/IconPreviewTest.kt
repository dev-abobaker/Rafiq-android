package com.abobakerahmed.rafiq

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import androidx.test.core.app.ApplicationProvider
import androidx.core.content.ContextCompat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The launcher icons as the launcher composites them: the 108dp adaptive layers, masked by a circle
 * and by a squircle, drawn at launcher size rather than shown as a flat picture.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IconPreviewTest {

    private val icons = listOf(
        "navy_gold" to R.mipmap.ic_launcher_charcoal_on_gold,
        "charcoal_gold" to R.mipmap.ic_launcher_gold_on_charcoal,
        "green_gold" to R.mipmap.ic_launcher_green_gold,
        "gold_white" to R.mipmap.ic_launcher_gold_white,
        "royal_silver" to R.mipmap.ic_launcher_royal_silver,
        "burgundy_gold" to R.mipmap.ic_launcher_burgundy_gold,
        "teal_gold" to R.mipmap.ic_launcher_teal_gold,
        "warmbrown_beige" to R.mipmap.ic_launcher_warmbrown_beige,
        "lantern" to R.mipmap.ic_launcher_lantern,
        "mono" to R.mipmap.ic_launcher_mono
    )

    /** The two layers of the monochrome icon on their own, so a stray colour can be traced. */
    @Test
    fun theMonochromeLayersOnTheirOwn() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        java.io.File("/tmp/shots").mkdirs()
        for ((name, res) in listOf(
            "layer-bg" to R.drawable.ic_launcher_background_none,
            "layer-fg" to R.drawable.ic_launcher_foreground_silver_on_charcoal
        )) {
            val size = 192
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val d = ContextCompat.getDrawable(ctx, res)!!
            d.setBounds(0, 0, size, size)
            d.draw(Canvas(bitmap))
            java.io.FileOutputStream(java.io.File("/tmp/shots/icon-$name.png")).use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }

    @Test
    fun everyIconUnderBothMasks() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        java.io.File("/tmp/shots").mkdirs()
        val size = 192 // the launcher's largest common size on a xxhdpi screen
        for ((name, res) in icons) {
            for (mask in listOf("circle", "squircle")) {
                // The same function the settings screen uses, so this picture is the picture he sees.
                val bitmap = com.abobakerahmed.rafiq.ui.Ui.iconPreview(ctx, res, size, mask == "squircle")
                java.io.FileOutputStream(java.io.File("/tmp/shots/icon-$name-$mask.png")).use {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            }
        }
    }

    private fun bitmapOf(canvas: Canvas): Bitmap {
        val f = Canvas::class.java.getDeclaredField("mBitmap")
        f.isAccessible = true
        return f.get(canvas) as Bitmap
    }

    @Test
    fun whatTheMonochromeIconIsMadeOf() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val d = ContextCompat.getDrawable(ctx, R.mipmap.ic_launcher_mono)!!
        println("MONO-DIAG drawable=${d.javaClass.name}")
        val plain = androidx.core.graphics.drawable.DrawableCompat.unwrap<android.graphics.drawable.Drawable>(d)
        println("MONO-DIAG plain=${plain.javaClass.name}")
        if (plain is android.graphics.drawable.AdaptiveIconDrawable) {
            println("MONO-DIAG bg=${plain.background?.javaClass?.name} fg=${plain.foreground?.javaClass?.name}")
            for ((n, layer) in listOf("bg" to plain.background, "fg" to plain.foreground)) {
                if (layer == null) continue
                val bm = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
                layer.setBounds(0, 0, 192, 192)
                layer.draw(Canvas(bm))
                var op = 0
                val first = bm.getPixel(96, 96)
                for (y in 0 until 192) for (x in 0 until 192) if (android.graphics.Color.alpha(bm.getPixel(x, y)) > 200) op++
                println("MONO-DIAG layer-$n opaque=$op centre=${Integer.toHexString(first)}")
                java.io.FileOutputStream(java.io.File("/tmp/shots/mono-$n.png")).use {
                    bm.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            }
        }
    }


    @Test
    fun theWholeMarkV21() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val shots = listOf(
            Triple("mark-v12-384", R.mipmap.ic_launcher_charcoal_on_gold, 384),
            Triple("mark-v12-dark-384", R.mipmap.ic_launcher_gold_on_charcoal, 384),
            Triple("mark-v12-48", R.mipmap.ic_launcher_charcoal_on_gold, 48),
            Triple("mark-v12-mono", R.mipmap.ic_launcher_mono, 384)
        )
        for ((name, res, size) in shots) {
            val bmp = com.abobakerahmed.rafiq.ui.Ui.iconPreview(ctx, res, size, false)
            java.io.FileOutputStream(java.io.File("/tmp/shots/$name.png")).use {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }
}
