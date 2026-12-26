package com.abobakerahmed.rafiq

import androidx.test.core.app.ApplicationProvider
import com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The packed tafsir must read back exactly as it was stored. Every ayah of both sources is compared
 * with the text captured before the repack: 12,413 entries, character for character.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class TafsirIdentityTest {

    @Test
    fun everyAyahReadsBackIdentically() {
        RuntimeEnvironment.setQualifiers("+ar-rEG")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dump = JSONObject(
            javaClass.classLoader!!.getResourceAsStream("tafsir-dump.json")!!.bufferedReader().readText()
        )
        var compared = 0
        for (key in dump.keys()) {
            val (source, surahText) = key.split("/")
            val surah = surahText.toInt()
            val sourceEnum = TafsirActivity.Source.entries.first { it.asset == source }
            val pairs = dump.getJSONArray(key)
            for (i in 0 until pairs.length()) {
                val pair = pairs.getJSONArray(i)
                val ayah = pair.getInt(0)
                val expected = pair.getString(1).trim()
                val actual = TafsirActivity.text(ctx, sourceEnum, surah, ayah)
                assertEquals("$key ayah $ayah", expected, actual)
                compared++
            }
        }
        println("TAFSIR compared=$compared")
        assertEquals("every entry compared", 12413, compared)
    }
}
