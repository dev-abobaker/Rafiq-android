package com.abobakerahmed.rafiq

import com.abobakerahmed.rafiq.core.Kashida
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The kashida predicate, against his own example and the letters that must never take one. */
class KashidaTest {

    @Test
    fun hisExample() {
        assertTrue("ي then ر", Kashida.canSit('ي', 'ر'))
        assertFalse("ر does not connect forward", Kashida.canSit('ر', 'ز'))
        assertTrue("م then ن", Kashida.canSit('م', 'ن'))
        assertTrue("ي then ش", Kashida.canSit('ي', 'ش'))
        println("SHOW يرزق -> " + Kashida.apply("يَرْزُقُ", 2))
        println("SHOW من -> " + Kashida.apply("مِن", 1))
        println("SHOW يشاء -> " + Kashida.apply("يَشَآءُ", 2))
    }

    @Test
    fun rightJoiningEndings() {
        println("SHOW يولد -> " + Kashida.apply("يُولَد", 2))
        println("SHOW ولو -> " + Kashida.apply("وَلَو", 2))
        println("SHOW جنة -> " + Kashida.apply("جَنَّة", 2))
        println("SHOW شيء -> " + Kashida.apply("شَيْء", 2))
        for (w in listOf("يُولَد", "وَلَو", "جَنَّة", "شَيْء")) {
            val out = Kashida.apply(w, 4)
            assertFalse("no tatweel at the end: $w", out.endsWith("\u0640"))
            assertTrue("the word survives: $w", Kashida.clean(out) == Kashida.clean(w))
        }
        assertFalse(Kashida.canSit('د', 'ر'))
        assertFalse(Kashida.canSit('و', 'م'))
        assertFalse(Kashida.canSit('ة', 'م'))
        assertFalse(Kashida.canSit('م', 'ء'))
        // «مــا» is a kashida the print uses: ا takes a connection from what precedes it.
        assertTrue(Kashida.canSit('م', 'ا'))
        // but nothing may sit before a word's first letter
        assertFalse(Kashida.canSit(' ', 'م'))
    }

    @Test
    fun marksAndPauseMarks() {
        assertTrue(Kashida.canSit('ي', 'ش'))
        assertTrue(Kashida.isMark('\u064E'))
        assertTrue(Kashida.isPauseMark('\u06D6'))
        assertEquals("يَرْزُقُ", Kashida.apply(Kashida.apply("يَرْزُقُ", 2), 0))
    }
}
