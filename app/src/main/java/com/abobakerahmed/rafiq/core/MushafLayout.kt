package com.abobakerahmed.rafiq.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * One page of the printed Madinah mushaf: its 15 lines, the words that sit on each of them, the
 * surah and basmala lines, the juz and the page number. The data is the KFGQPC V2 (1421H) layout,
 * one small file per page, so a page loads on its own and nothing is recomputed at runtime.
 */
object MushafLayout {

    const val PAGE_COUNT = 604
    const val LINES_PER_PAGE = 15

    /** kind is "text", "surah" or "basmala". A word token of the form "^12" is the end of ayah 12. */
    class Line(val number: Int, val kind: String, val surah: Int, val words: List<String>)

    class Page(val number: Int, val juz: Int, val firstVerse: String, val lines: List<Line>) {
        val firstSurah: Int get() = firstVerse.substringBefore(':').toIntOrNull() ?: 1
    }

    private val cache = HashMap<Int, Page>()

    fun page(context: Context, number: Int): Page? {
        val n = number.coerceIn(1, PAGE_COUNT)
        cache[n]?.let { return it }
        val text = runCatching {
            // Built in the root locale: with an Arabic default locale %03d writes Arabic-Indic
            // digits, the file name misses, and the printed page comes up blank.
            context.assets.open(String.format(java.util.Locale.ROOT, "mushaf/page-%03d.json", n))
                .bufferedReader().use { it.readText() }
        }.getOrNull() ?: return null
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val lines = ArrayList<Line>()
        val array = json.optJSONArray("lines") ?: JSONArray()
        val firstVerse = json.optString("first", "1:1")
        // Only a surah line carries its surah number, so the text lines after it are given the
        // surah that is open at that point; a page that starts mid-surah opens with the page's own.
        var openSurah = firstVerse.substringBefore(':').toIntOrNull() ?: 1
        for (i in 0 until array.length()) {
            val o = array.getJSONObject(i)
            val words = ArrayList<String>()
            val w = o.optJSONArray("w")
            if (w != null) for (j in 0 until w.length()) words.add(w.getString(j))
            val kind = o.optString("k", "text")
            val own = o.optInt("s", 0)
            if (kind == "surah" && own > 0) openSurah = own
            lines.add(Line(o.optInt("n", i + 1), kind, if (own > 0) own else openSurah, words))
        }
        // A surah that starts at the top of a page has no band line in the layout data, so that
        // page would come up without its card. Give it the band the other surahs have.
        val startSurah = firstVerse.substringBefore(':').toIntOrNull() ?: 1
        val startAyah = firstVerse.substringAfter(':', "1").toIntOrNull() ?: 1
        if (startAyah == 1 && lines.none { it.kind == "surah" && it.surah == startSurah }) {
            lines.add(0, Line(0, "surah", startSurah, emptyList()))
        }
        for (i in lines.indices) {
            val line = lines[i]
            lines[i] = Line(i + 1, line.kind, line.surah, line.words)
        }
        val page = Page(json.optInt("p", n), json.optInt("juz", 1), firstVerse, lines)
        cache[n] = page
        return page
    }

    /** Arabic-Indic digits, the way the printed page numbers itself. */
    fun arabicDigits(value: Int): String {
        val sb = StringBuilder()
        for (c in value.toString()) sb.append(if (c in '0'..'9') ('\u0660' + (c - '0')) else c)
        return sb.toString()
    }
}
