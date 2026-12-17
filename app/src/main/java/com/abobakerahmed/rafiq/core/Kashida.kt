package com.abobakerahmed.rafiq.core

/**
 * Where a kashida may sit, and the check that it did.
 *
 * A tatweel is legal only in the gap between two base letters that both still join: the letter
 * before it must connect forward, the letter after it must connect backward. It may never sit
 * between ل and ا, because that reads as the لا ligature, and never at either end of a word.
 */
object Kashida {

    const val TATWEEL = '\u0640'

    /** Letters that do not connect to the letter after them. */
    private const val NO_FORWARD = "ءاأإآدذرزوؤةى"

    /** The only letter that takes no connection from the letter before it. */
    private const val NO_BACKWARD = "ء"

    fun isMark(c: Char): Boolean =
        c.code in 0x064B..0x065F || c.code == 0x0670 || c.code in 0x06D6..0x06ED ||
            c.code in 0x08D3..0x08FF

    fun isPauseMark(c: Char): Boolean = c.code in 0x06D6..0x06ED

    /** A base Arabic letter: not a mark, not a space, not punctuation. */
    fun isArabicLetter(c: Char): Boolean = c.code in 0x0621..0x064A && !isMark(c)

    /** The predicate, over the gap between two adjacent base letters. */
    fun canSit(before: Char, after: Char): Boolean {
        if (!isArabicLetter(before) || !isArabicLetter(after)) return false
        if (before == TATWEEL || after == TATWEEL) return false
        if (NO_FORWARD.indexOf(before) >= 0) return false
        if (NO_BACKWARD.indexOf(after) >= 0) return false
        if (before == 'ل' && (after == 'ا' || after == 'أ' || after == 'إ' || after == 'آ')) return false
        return true
    }

    /**
     * The word with any justification tatweel removed. A tatweel that carries a hamza is part of
     * the word's spelling (KFGQPC writes «شَيۡـًٔا» that way) and is kept, or the hamza would be
     * left stranded.
     */
    fun clean(word: String): String {
        if (word.indexOf(TATWEEL) < 0) return word
        val sb = StringBuilder()
        for (i in word.indices) {
            val c = word[i]
            if (c == TATWEEL) {
                val next = word.getOrNull(i + 1)
                val carrier = next == '\u0654' || next == '\u0655' || next == '\u0621'
                if (carrier) sb.append(c)
                continue
            }
            sb.append(c)
        }
        return sb.toString()
    }

    /** Every legal insertion point, as an index into the cleaned word. */
    fun positions(word: String): List<Int> {
        val w = clean(word)
        val letters = w.indices.filter { !isMark(w[it]) }
        val out = ArrayList<Int>()
        for (k in 1 until letters.size) {
            val prev = letters[k - 1]
            val next = letters[k]
            val between = w.substring(prev + 1, next)
            if (between.any { isPauseMark(it) }) continue
            // A gap that already holds a hamza carrier is part of the spelling, not a gap.
            if (between.indexOf(TATWEEL) >= 0) continue
            if (canSit(w[prev], w[next])) out.add(next)
        }
        return out
    }

    /** Faults recorded by [apply] when an insertion had to be undone. */
    val lastViolations = ArrayList<String>()

    /**
     * The word with [count] tatweels, spread over its legal gaps in turn. Each insertion is placed
     * before the following base letter, so every haraka stays on the letter it belongs to.
     */
    fun apply(word: String, count: Int): String {
        var out = clean(word)
        if (count <= 0) return out
        var inserted = 0
        while (inserted < count) {
            // The gaps are recomputed on the string as it stands after every insertion, so a
            // second kashida in the same gap can never be placed by arithmetic that has drifted.
            val spots = positions(out)
            if (spots.isEmpty()) break
            val at = spots[inserted % spots.size]
            out = out.substring(0, at) + TATWEEL + out.substring(at)
            inserted += 1
        }
        val bad = violations(out)
        if (bad.isNotEmpty()) {
            lastViolations.addAll(bad)
            return clean(word)
        }
        return out
    }

    /** Every tatweel in [text] sitting where the rule forbids it, described. */
    fun violations(text: String): List<String> {
        val bad = ArrayList<String>()
        for (i in text.indices) {
            if (text[i] != TATWEEL) continue
            // A tatweel carrying a hamza is part of the word's spelling, not a justification.
            val next = text.getOrNull(i + 1)
            if (next == '\u0654' || next == '\u0655' || next == '\u0621') continue
            val before = previousBase(text, i)
            val after = nextBase(text, i)
            if (before == null || after == null) {
                bad.add("edge: " + describe(text, i))
                continue
            }
            if (!canSit(before, after)) bad.add("between $before and $after: " + describe(text, i))
        }
        return bad
    }

    /** The base letter before this position, looking through any marks and any tatweel chain. */
    private fun previousBase(text: String, at: Int): Char? {
        var i = at - 1
        while (i >= 0) {
            val c = text[i]
            if (c != TATWEEL && !isMark(c)) return c
            i -= 1
        }
        return null
    }

    /** The base letter after this position, looking through any marks and any tatweel chain. */
    private fun nextBase(text: String, at: Int): Char? {
        var i = at + 1
        while (i < text.length) {
            val c = text[i]
            if (c != TATWEEL && !isMark(c)) return c
            i += 1
        }
        return null
    }

    private fun describe(text: String, at: Int): String {
        val from = (at - 6).coerceAtLeast(0)
        val to = (at + 7).coerceAtMost(text.length)
        return text.substring(from, to)
    }
}
