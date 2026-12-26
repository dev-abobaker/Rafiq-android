package com.abobakerahmed.rafiq

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Draws the same Arabic date string in each bundled font, to see what the glyphs really look like. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FontDigitsTest {

    @Test
    fun digitsPerFont() {
        java.io.File("/tmp/shots").mkdirs()
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val sample = "١٥ ديسمبر ٢٠٢٦ — ٥ رجب ١٤٤٨ — ١١:٥٠ ص"
        val fonts = listOf(
            "almarai" to ResourcesCompat.getFont(ctx, R.font.readex_pro),
            "amiri" to ResourcesCompat.getFont(ctx, R.font.uthmanic_hafs)
        )
        val width = 1400
        val height = 200 * fonts.size
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 64f
            textAlign = Paint.Align.RIGHT
        }
        fonts.forEachIndexed { index, (_, face) ->
            paint.typeface = face ?: Typeface.DEFAULT
            canvas.drawText(sample, (width - 40).toFloat(), (index * 200 + 120).toFloat(), paint)
        }
        val out = File("/tmp/shots/font-digits.png")
        FileOutputStream(out).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("wrote ${out.absolutePath}")
    }
}
