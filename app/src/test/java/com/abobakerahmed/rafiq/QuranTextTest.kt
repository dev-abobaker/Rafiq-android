package com.abobakerahmed.rafiq

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.Quran
import com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The sacred text rule: what the printed page draws must be the stored text, word for word, with no
 * character added, removed or swapped. This renders pages and compares every drawn word with the
 * verse file.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class QuranTextTest {

    @Test
    fun thePageDrawsTheStoredText() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Prefs(ctx).mushafFace = 1
        java.io.File("/tmp/shots").mkdirs()
        val view = MushafPrintPageView(ctx)
        var compared = 0
        for (pageNo in intArrayOf(1, 2, 3, 50, 200, 604)) {
            // The stored page, straight out of the asset: every word, in order.
            val json = ctx.assets.open(String.format("mushaf/page-%03d.json", pageNo))
                .bufferedReader().use { it.readText() }
            val source = mutableListOf<String>()
            val lines = org.json.JSONObject(json).optJSONArray("lines") ?: org.json.JSONArray()
            for (i in 0 until lines.length()) {
                val w = lines.getJSONObject(i).optJSONArray("w") ?: continue
                for (j in 0 until w.length()) {
                    val word = w.getString(j)
                    if (!word.startsWith("^")) source.add(word)
                }
            }
            view.drawnWords.clear()
            view.pageNumber = pageNo
            view.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(1600, android.view.View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, 1080, 1600)
            val bitmap = Bitmap.createBitmap(1080, 1600, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            if (pageNo == 1 || pageNo == 2) {
                java.io.FileOutputStream(java.io.File("/tmp/shots/quran-page-$pageNo.png")).use {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            }
            val drawn = view.drawnWords.filter { !it.startsWith("^") }
            // The Hafs face gets exactly two substitutions, and this is the whole of what may differ.
            val expected = source.map { com.abobakerahmed.rafiq.core.ArabicText.forHafs(it) }
            var explained = 0
            for (i in source.indices) {
                if (source[i] == expected[i]) continue
                explained++
                org.junit.Assert.assertEquals("only the two Hafs substitutions may differ", source[i]
                    .replace('\u06DF', '\u0652').replace('\u060C', '\u002C'), expected[i])
            }
            println("QURAN page=$pageNo substitutions=$explained")
            println("QURAN page=$pageNo source=${source.size} drawn=${drawn.size} same=${expected == drawn}")
            // Word for word, in order: the drawn run is the stored run, character for character.
            org.junit.Assert.assertEquals("page $pageNo: word count", source.size, drawn.size)
            for (i in source.indices) {
                org.junit.Assert.assertEquals("page $pageNo word $i", expected[i], drawn[i])
            }
            compared += drawn.size
        }
        println("QURAN words compared=$compared")
        org.junit.Assert.assertTrue("nothing was compared", compared > 400)
    }

    /** The substitution map itself: two characters, both meaning the same thing, nothing else. */
    @Test
    fun theHafsMapIsExactlyTwoCharacters() {
        val source = "شَي\u06DF\u0621ًا\u060C ٱلۡحَمۡدُ"
        val drawn = com.abobakerahmed.rafiq.core.ArabicText.forHafs(source)
        println("HAFS in=" + source.map { Integer.toHexString(it.code) } + " out=" + drawn.map { Integer.toHexString(it.code) })
        org.junit.Assert.assertEquals("length", source.length, drawn.length)
        for (i in source.indices) {
            val a = source[i]
            val b = drawn[i]
            if (a == b) continue
            val allowed = (a == '\u06DF' && b == '\u0652') || (a == '\u060C' && b == '\u002C')
            org.junit.Assert.assertTrue("only U+06DF and U+060C may change, saw $a -> $b", allowed)
        }
        org.junit.Assert.assertTrue("the sukoon was substituted", drawn.contains('\u0652'))
        org.junit.Assert.assertFalse("no dashed circle left", drawn.contains('\u06DF'))
    }

    /**
     * The Hafs substitution is drawing only. The stored verse, the clipboard and a share keep the
     * original characters, a face that is not Hafs is never handed the swap, and drawing a verse
     * cannot change what is stored.
     */
    @Test
    fun theHafsSubstitutionStaysInsideTheDrawing() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        fun firstWithMark(): String = ctx.assets.open("quran_text.tsv").bufferedReader()
            .useLines { lines -> lines.first { it.contains('\u06DF') } }
        val parts = firstWithMark().split("\t")
        val surah = parts[0].toInt()
        val ayah = parts[1].toInt()
        val stored = parts[2]

        // 1. Display: the Hafs face is handed the two stand-ins.
        val drawn = com.abobakerahmed.rafiq.core.ArabicText.forHafs(stored)
        org.junit.Assert.assertFalse("no dashed circle is handed to the face", drawn.contains('\u06DF'))
        org.junit.Assert.assertTrue("the sukoon is handed over", drawn.contains('\u0652'))
        org.junit.Assert.assertEquals("no character added or removed", stored.length, drawn.length)

        // 2. Drawing a verse cannot change what is stored.
        org.junit.Assert.assertEquals("the stored verse changed", stored, firstWithMark().split("\t")[2])

        // 3. The stored accessor that the clipboard and the share build their body from is raw.
        val raw = com.abobakerahmed.rafiq.core.Quran.verse(ctx, surah, ayah)
        org.junit.Assert.assertTrue("the stored verse keeps U+06DF", raw.contains('\u06DF'))

        // 4. A face that is not Hafs never gets the comma swap.
        val withComma = "قُلْ\u060C هُوَ"
        org.junit.Assert.assertEquals("Hafs swaps the comma", "قُلْ, هُوَ",
            com.abobakerahmed.rafiq.core.ArabicText.forHafs(withComma))
        org.junit.Assert.assertTrue("another face keeps the comma",
            com.abobakerahmed.rafiq.core.ArabicText.forFace(withComma, uthmaniFace = false).contains('\u060C'))
    }

    /** The clipboard and the share sheet carry the stored verse, not the drawn one. */
    @Test
    fun theCopyAndTheShareCarryTheStoredVerse() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val line = ctx.assets.open("quran_text.tsv").bufferedReader()
            .useLines { lines -> lines.first { it.contains('\u06DF') } }
        val parts = line.split("\t")
        val surah = parts[0].toInt()
        val ayah = parts[1].toInt()
        val raw = com.abobakerahmed.rafiq.core.Quran.verse(ctx, surah, ayah)
        org.junit.Assert.assertTrue("the verse really carries the mark", raw.contains('\u06DF'))

        val act = org.robolectric.Robolectric.buildActivity(
            com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity::class.java,
            com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.intent(ctx, surah, ayah)
        ).setup().get()

        val copy = com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity::class.java
            .getDeclaredMethod("copyVerse").apply { isAccessible = true }
        copy.invoke(act)
        val clip = act.getSystemService(android.content.ClipboardManager::class.java)
            .primaryClip!!.getItemAt(0).text.toString()
        org.junit.Assert.assertEquals("the clipboard carries the stored verse", raw, clip.substringBefore("\n\n"))
        org.junit.Assert.assertTrue("and it keeps U+06DF", clip.contains('\u06DF'))

        val share = com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity::class.java
            .getDeclaredMethod("shareVerse").apply { isAccessible = true }
        share.invoke(act)
        val sent = org.robolectric.Shadows.shadowOf(act).nextStartedActivity
        val inner = sent?.getParcelableExtra(android.content.Intent.EXTRA_INTENT) as? android.content.Intent
        val payload = (sent?.getStringExtra(android.content.Intent.EXTRA_TEXT)
            ?: inner?.getStringExtra(android.content.Intent.EXTRA_TEXT)).orEmpty()
        org.junit.Assert.assertTrue("the share carries the stored verse", payload.startsWith(raw))
        org.junit.Assert.assertTrue("and it keeps U+06DF", payload.contains('\u06DF'))
    }

    /** Page 31 as it is drawn, so the line ends can be measured in pixels. */
    @Test
    fun thePageReachesTheMargin() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Prefs(ctx).mushafFace = 1
        java.io.File("/tmp/shots").mkdirs()
        val view = MushafPrintPageView(ctx)
        for (pageNo in intArrayOf(29, 31, 604)) {
            view.pageNumber = pageNo
            val w = 1080
            val h = 1600
            view.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            if (pageNo == 29 || pageNo == 31 || pageNo == 604) {
                java.io.FileOutputStream(java.io.File("/tmp/shots", "mushaf-page-$pageNo.png")).use {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            }
            val widths = view.lineWidths.filter { it > 0f }
            val maxW = widths.maxOrNull() ?: 0f
            val minW = widths.minOrNull() ?: 0f
            val short = widths.count { it < maxW - 0.5f }
            println("JUSTIFY page=$pageNo lines=${widths.size} min=$minW max=$maxW shortOfMax=$short " +
                "maxGap=" + (view.lineGapRatios.filter { it > 0f }.maxOrNull() ?: 0f))
        }
    }
}
