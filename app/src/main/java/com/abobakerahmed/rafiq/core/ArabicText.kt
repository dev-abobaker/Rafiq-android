package com.abobakerahmed.rafiq.core

/**
 * The marks the two reading screens share: the tafsir and the adhkar.
 *
 * The stored tafsir carries a few thousand marks that no letter stands under — the closing of a
 * quoted ayah left a bare sukoon behind — and the Uthmani face draws every mark, including the
 * Quranic ones that the other faces do not have. A mark with no letter under it, or a mark the
 * chosen face cannot draw, is what comes out on the page as a broken dot. Both are handled here, in
 * one place, so the two screens cannot drift apart.
 */
object ArabicText {

    /** A mark that sits on a letter, as opposed to a letter, a digit or a space. */
    private fun isMark(ch: Char): Boolean = when (Character.getType(ch).toByte()) {
        Character.NON_SPACING_MARK, Character.ENCLOSING_MARK, Character.COMBINING_SPACING_MARK -> true
        else -> false
    }

    private fun isLetter(ch: Char): Boolean = Character.isLetter(ch)

    /**
     * A mark with no letter before it belongs to no word: it is the leftover of a quotation mark
     * that was removed from the text long before the text reached the page. Dropped, it simply
     * stops being drawn; nothing else in the sentence changes.
     */
    fun dropOrphans(text: String): String {
        if (text.isEmpty()) return text
        val out = StringBuilder(text.length)
        for (ch in text) {
            if (isMark(ch)) {
                var j = out.length - 1
                while (j >= 0 && isMark(out[j])) j--
                if (j < 0 || !isLetter(out[j])) continue
            }
            out.append(ch)
        }
        return out.toString()
    }

    /**
     * The Quranic marks only the Uthmani face draws, given the standard mark that means the same
     * thing. The Uthmani sukoon (U+06E1) is the sukoon (U+0652); the inverted damma and the fatha
     * with two dots are the damma and the fatha; the small high waqf marks are recitation signs
     * that have no equivalent and are dropped rather than drawn as a broken glyph.
     */
    fun standardMarks(text: String): String {
        if (text.isEmpty()) return text
        val out = StringBuilder(text.length)
        for (ch in text) {
            when (ch) {
                '\u06E1' -> out.append('\u0652')
                '\u0657' -> out.append('\u064F')
                '\u065E' -> out.append('\u064E')
                // The recitation and page marks: the small high jeem and its family, the rub el
                // hizb, and the end-of-ayah ring, which the number's own medallion replaces.
                '\u06D6', '\u06D7', '\u06D8', '\u06D9', '\u06DA', '\u06DB', '\u06DC',
                '\u06DD', '\u06DE', '\u06DF', '\u06E0', '\u06E5', '\u06E6', '\u06E9' -> Unit
                else -> out.append(ch)
            }
        }
        return out.toString()
    }

    /**
     * The two characters the Hafs face cannot draw in place, each handed to the face as the
     * character that draws what it means.
     *
     * U+06DF is not U+0652. It is the small high rounded zero, a Quranic mark in its own right, and
     * the verse files carry it where the printed page carries a sukoon. The Hafs face has no glyph
     * that sits it on its letter: it draws a large dashed circle down on the line instead. So the
     * mark goes over as U+0652, which the same face draws as the sukoon the page shows. That is a
     * different character standing in for a drawing, not the same mark written another way, and it
     * is why this must never be "tidied up" into a normalisation of the stored text.
     *
     * U+060C is the Arabic comma, for which the face carries a placeholder glyph; it goes over as
     * the plain U+002C, which the phone's own fallback face draws as a comma.
     *
     * Display only. This runs where the text is drawn and nowhere else: the stored verse, what the
     * clipboard takes, what a share or an export carries and what the search indexes are all the
     * original characters. No character is added, no word is joined or split, and no other mark is
     * touched.
     */
    private fun faceMarks(text: String): String {
        var out = text
        if (out.indexOf('\u06DF') >= 0) out = out.replace('\u06DF', '\u0652')
        if (out.indexOf('\u060C') >= 0) out = out.replace('\u060C', '\u002C')
        return out
    }

    /** [faceMarks] under the name the drawing code calls it by: what the Hafs face is handed. */
    fun forHafs(text: String): String = faceMarks(text)

    /**
     * The text as the chosen face can draw it: the orphans always go, and the Quranic marks go with
     * them unless the face is the Uthmani one, which is the face they were made for.
     */
    fun forFace(text: String, uthmaniFace: Boolean): String {
        val clean = dropOrphans(text)
        return if (uthmaniFace) faceMarks(clean) else standardMarks(clean)
    }
}
