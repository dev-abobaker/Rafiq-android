package com.abobakerahmed.rafiq.core

import android.graphics.Bitmap

/**
 * A real blur for the full-screen background: a box blur run twice over a downscaled copy, then
 * scaled back up. It works on every Android version the app supports, and the softening is in the
 * pixels, not a dimming layer on top of them.
 */
object Blur {

    fun of(source: Bitmap, percent: Int): Bitmap {
        val p = percent.coerceIn(0, 100)
        if (p == 0) return source
        val divisor = when {
            p >= 70 -> 8
            p >= 35 -> 6
            else -> 4
        }
        val w = (source.width / divisor).coerceAtLeast(1)
        val h = (source.height / divisor).coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(source, w, h, true)
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        val radius = (p / 100f * 26f / divisor).toInt().coerceIn(1, 8)
        val scratch = IntArray(w * h)
        box(pixels, scratch, w, h, radius)
        box(scratch, pixels, w, h, radius)
        val blurred = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        blurred.setPixels(pixels, 0, w, 0, 0, w, h)
        return Bitmap.createScaledBitmap(blurred, source.width, source.height, true)
    }

    private fun box(src: IntArray, dst: IntArray, w: Int, h: Int, radius: Int) {
        val div = radius * 2 + 1
        val tmp = IntArray(w * h)
        for (y in 0 until h) {
            var a = 0
            var r = 0
            var g = 0
            var b = 0
            for (i in -radius..radius) {
                val c = src[y * w + i.coerceIn(0, w - 1)]
                a += c ushr 24 and 0xFF
                r += c ushr 16 and 0xFF
                g += c ushr 8 and 0xFF
                b += c and 0xFF
            }
            for (x in 0 until w) {
                tmp[y * w + x] = ((a / div) shl 24) or ((r / div) shl 16) or ((g / div) shl 8) or (b / div)
                val add = src[y * w + (x + radius + 1).coerceAtMost(w - 1)]
                val rem = src[y * w + (x - radius).coerceAtLeast(0)]
                a += (add ushr 24 and 0xFF) - (rem ushr 24 and 0xFF)
                r += (add ushr 16 and 0xFF) - (rem ushr 16 and 0xFF)
                g += (add ushr 8 and 0xFF) - (rem ushr 8 and 0xFF)
                b += (add and 0xFF) - (rem and 0xFF)
            }
        }
        for (x in 0 until w) {
            var a = 0
            var r = 0
            var g = 0
            var b = 0
            for (i in -radius..radius) {
                val c = tmp[i.coerceIn(0, h - 1) * w + x]
                a += c ushr 24 and 0xFF
                r += c ushr 16 and 0xFF
                g += c ushr 8 and 0xFF
                b += c and 0xFF
            }
            for (y in 0 until h) {
                dst[y * w + x] = ((a / div) shl 24) or ((r / div) shl 16) or ((g / div) shl 8) or (b / div)
                val add = tmp[(y + radius + 1).coerceAtMost(h - 1) * w + x]
                val rem = tmp[(y - radius).coerceAtLeast(0) * w + x]
                a += (add ushr 24 and 0xFF) - (rem ushr 24 and 0xFF)
                r += (add ushr 16 and 0xFF) - (rem ushr 16 and 0xFF)
                g += (add ushr 8 and 0xFF) - (rem ushr 8 and 0xFF)
                b += (add and 0xFF) - (rem and 0xFF)
            }
        }
    }
}
