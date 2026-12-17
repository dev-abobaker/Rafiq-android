package com.abobakerahmed.rafiq.core

import android.content.Context

data class Verse(val surah: Int, val ayah: Int, val text: String)
data class Surah(
    val index: Int,
    val ayahs: Int,
    val start: Int,
    val nameAr: String,
    val nameTr: String,
    val nameEn: String,
    val revelation: String = ""
)
data class Juz(val index: Int, val surah: Int, val ayah: Int)

/**
 * The Quran text and its Madani page map, both from Tanzil (CC BY 3.0, verbatim only).
 * The 604 page boundaries come from the same metadata, so the reader pages as the printed
 * mushaf does without carrying a second, unlicensed layout file.
 */
object Quran {

    /**
     * The rasm of a verse with everything the printed mushaf draws but does not spell removed, so a
     * word typed plainly finds the verse as written. Dropped: tanween, harakat, shadda, sukun,
     * maddah, the hamza marks above and below, the Quranic pause and annotation signs, the small
     * waw and yeh, tatweel, and the joiners. Every alef goes too, in all its forms (ا آ أ إ ٱ ٰ),
     * because the Uthmani rasm often leaves it out of the writing (الرحمن for الرحمان) and draws it
     * as a small sign above the letter where it does show. Unified: alef maqsura -> yeh,
     * teh marbuta -> heh, hamza on waw -> waw, hamza on yeh -> yeh, bare hamza dropped.
     * Both sides of the comparison pass through here, so the two spellings meet.
     */
    fun plain(text: String): String = buildString {
        for (c in text) {
            when {
                c in '\u064B'..'\u0652' -> Unit
                c in '\u0653'..'\u0655' -> Unit
                c in '\u06D6'..'\u06ED' -> Unit
                c == '\u0670' || c == '\u0640' -> Unit
                c == '\u200C' || c == '\u200D' || c == '\u200E' || c == '\u200F' || c == '\uFEFF' -> Unit
                c == '\u0622' || c == '\u0623' || c == '\u0625' || c == '\u0671' || c == '\u0627' -> Unit
                c == '\u0649' -> append('\u064A')
                c == '\u0629' -> append('\u0647')
                c == '\u0624' -> append('\u0648')
                c == '\u0626' -> append('\u064A')
                c == '\u0621' -> Unit
                c == '\u00A0' -> append(' ')
                else -> append(c)
            }
        }
    }.lowercase().trim()

    /**
     * The closer reading: the marks gone and the alefs kept, so a word typed with its alef only
     * matches a verse that spells the alef too. Searched first, so the looser readings below only
     * run when this one finds nothing.
     */
    fun strict(text: String): String = buildString {
        for (c in text) {
            when {
                c in '\u064B'..'\u0652' -> Unit
                c in '\u0653'..'\u0655' -> Unit
                c in '\u06D6'..'\u06ED' -> Unit
                c == '\u0670' || c == '\u0640' -> Unit
                c == '\u200C' || c == '\u200D' || c == '\u200E' || c == '\u200F' || c == '\uFEFF' -> Unit
                c == '\u0622' || c == '\u0623' || c == '\u0625' || c == '\u0671' || c == '\u0627' -> append('\u0627')
                c == '\u0649' -> append('\u064A')
                c == '\u0629' -> append('\u0647')
                c == '\u0624' -> append('\u0648')
                c == '\u0626' -> append('\u064A')
                c == '\u0621' -> Unit
                c == '\u00A0' -> append(' ')
                else -> append(c)
            }
        }
    }.lowercase().trim()

    /**
     * The same text with waw read as nothing, for the words the Uthmani rasm writes with a waw where
     * the modern spelling has an alef (الصلوة for الصلاة). Only used as a fallback, after the plain
     * comparison has missed, so the closer match always wins.
     */
    fun loose(plain: String): String = plain.replace("\u0648", "")


    @Volatile private var verses: List<Verse>? = null
    @Volatile private var surahs: List<Surah>? = null
    @Volatile private var juzs: List<Juz>? = null
    @Volatile private var pageStarts: List<IntArray>? = null

    fun verses(context: Context): List<Verse> {
        verses?.let { return it }
        val loaded = ArrayList<Verse>(6236)
        context.assets.open("quran_text.tsv").bufferedReader().useLines { lines ->
            for (line in lines) {
                val p = line.split('\t', limit = 3)
                if (p.size < 3) continue
                loaded.add(Verse(p[0].toIntOrNull() ?: continue, p[1].toIntOrNull() ?: continue, p[2]))
            }
        }
        verses = loaded
        return loaded
    }

    /** One ayah, straight from the bundled Tanzil text. */
    fun verse(context: Context, surah: Int, ayah: Int): String =
        verses(context).firstOrNull { it.surah == surah && it.ayah == ayah }?.text ?: ""

    fun surahs(context: Context): List<Surah> {
        surahs?.let { return it }
        val loaded = ArrayList<Surah>(114)
        context.assets.open("quran_suras.tsv").bufferedReader().useLines { lines ->
            for (line in lines) {
                val p = line.split('\t')
                if (p.size < 7) continue
                loaded.add(Surah(p[0].toInt(), p[1].toInt(), p[2].toInt(), p[3], p[4], p[5], p.getOrNull(6) ?: ""))
            }
        }
        surahs = loaded
        return loaded
    }

    /** The reader site's canonical path segment for a surah, e.g. al-mulk. */
    fun slug(context: Context, surah: Int): String {
        if (slugs.isEmpty()) {
            context.assets.open("quran_slugs.tsv").bufferedReader().useLines { lines ->
                for (line in lines) {
                    val p = line.split('\t')
                    if (p.size >= 2) slugs[p[0].toInt()] = p[1].trim()
                }
            }
        }
        return slugs[surah] ?: surah.toString()
    }

    private val slugs = HashMap<Int, String>()

    fun juzs(context: Context): List<Juz> {
        juzs?.let { return it }
        val loaded = ArrayList<Juz>(30)
        context.assets.open("quran_juz.tsv").bufferedReader().useLines { lines ->
            for (line in lines) {
                val p = line.split('\t')
                if (p.size < 3) continue
                loaded.add(Juz(p[0].toInt(), p[1].toInt(), p[2].toInt()))
            }
        }
        juzs = loaded
        return loaded
    }

    /** (page, surah, ayah) for each of the 604 pages, 1-based. */
    fun pageStarts(context: Context): List<IntArray> {
        pageStarts?.let { return it }
        val loaded = ArrayList<IntArray>(604)
        context.assets.open("quran_pages.tsv").bufferedReader().useLines { lines ->
            for (line in lines) {
                val p = line.split('\t')
                if (p.size < 3) continue
                loaded.add(intArrayOf(p[0].toInt(), p[1].toInt(), p[2].toInt()))
            }
        }
        pageStarts = loaded
        return loaded
    }

    fun pageCount(context: Context): Int = pageStarts(context).size

    /** Verses printed on one page: from this page's start up to the next page's start. */
    fun versesForPage(context: Context, page: Int): List<Verse> {
        val starts = pageStarts(context)
        if (page < 1 || page > starts.size) return emptyList()
        val from = starts[page - 1]
        val to = if (page < starts.size) starts[page] else intArrayOf(0, 115, 1)
        val all = verses(context)
        return all.filter { v ->
            val afterFrom = v.surah > from[1] || (v.surah == from[1] && v.ayah >= from[2])
            val beforeTo = v.surah < to[1] || (v.surah == to[1] && v.ayah < to[2])
            afterFrom && beforeTo
        }
    }

    /**
     * The part of [text] left once [prefix] is dropped from its front, or null when the text
     * does not start with it. Diacritics, tatweel and spaces are ignored on both sides.
     */
    fun afterPrefix(text: String, prefix: String): String? {
        if (prefix.isEmpty()) return null
        fun plain(c: Char) = c !in '\u064B'..'\u0652' && c != '\u0670' && c != '\u0640' &&
            c != ' ' && c != '\u00A0'
        val target = prefix.filter { plain(it) }
        if (target.isEmpty()) return null
        var matched = 0
        var lastIndex = -1
        for ((index, c) in text.withIndex()) {
            if (!plain(c)) continue
            if (matched >= target.length) break
            if (c != target[matched]) return null
            matched++
            lastIndex = index
        }
        if (matched != target.length || lastIndex < 0) return null
        return text.substring(lastIndex + 1).trimStart()
    }

    /** The opening basmala exactly as the mushaf prints it. */
    fun basmala(context: Context): String = verse(context, 1, 1)

    fun pageOf(context: Context, surah: Int, ayah: Int): Int {
        var page = 1
        for (s in pageStarts(context)) {
            if (s[1] < surah || (s[1] == surah && s[2] <= ayah)) page = s[0] else break
        }
        return page
    }

    fun surahName(context: Context, index: Int): String {
        val s = surahs(context).firstOrNull { it.index == index } ?: return ""
        return if (Dates.isArabic()) s.nameAr else s.nameTr
    }

    fun juzOf(context: Context, page: Int): Int {
        val start = pageStarts(context).firstOrNull { it[0] == page } ?: return 1
        var juz = 1
        for (j in juzs(context)) {
            if (j.surah < start[1] || (j.surah == start[1] && j.ayah <= start[2])) juz = j.index else break
        }
        return juz
    }
}
