package com.abobakerahmed.rafiq

import com.abobakerahmed.rafiq.core.Quran
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The mushaf search compares the verse with the marks dropped on both sides. These are the cases the
 * user named: every haraka, the tanween, the shadda and the sukun, the tatweel, the maddah, every
 * form of the alef including the small drawn one, the alef the rasm leaves unwritten, the small waw
 * and yeh, the alef maqsura, the teh marbuta and the hamza forms.
 */
class QuranSearchTest {

    private fun same(typed: String, written: String) {
        val needle = Quran.plain(typed)
        val hay = Quran.plain(written)
        assertTrue(
            "typed \"$typed\" ($needle) must find \"$written\" ($hay)",
            hay.contains(needle) || Quran.loose(hay).contains(Quran.loose(needle))
        )
    }

    @Test
    fun harakatAreIgnored() {
        same("الحمد", "ٱلْحَمْدُ")
        same("رب العالمين", "رَبِّ ٱلْعَٰلَمِينَ")
        same("الرحمن الرحيم", "ٱلرَّحْمَٰنِ ٱلرَّحِيمِ")
        same("مالك يوم الدين", "مَٰلِكِ يَوْمِ ٱلدِّينِ")
    }

    @Test
    fun tanweenShaddaSukunTatweelAndMaddahAreIgnored() {
        same("كتابا", "كِتَٰبًا")
        same("انزل", "أُنزِلَ")
        same("الصلاه", "الصَّلَوٰةِ")
        same("الصلاه", "الصـــلاة")
        same("هدي", "هُدًى")
    }

    @Test
    fun theAlefTheRasmLeavesOutStillMatches() {
        same("الرحمان", "ٱلرَّحْمَٰنِ")
        same("القران", "ٱلْقُرْءَانِ")
        same("الصلاه", "الصَّلَوٰةِ")
        same("الزكاه", "ٱلزَّكَوٰةِ")
    }

    @Test
    fun everyAlefFormIsOneAlef() {
        same("ادم", "آدَمُ")
        same("ادم", "أَدَمُ")
        same("اسلام", "إِسْلَام")
        same("الله", "ٱللَّه")
        same("ابراهيم", "إِبْرَٰهِيم")
    }

    @Test
    fun alefMaqsuraAndTehMarbutaUnify() {
        same("موسي", "مُوسَىٰ")
        same("عيسي", "عِيسَى")
        same("رحمه", "رَحْمَة")
        same("جنه", "جَنَّة")
    }

    @Test
    fun hamzaFormsUnify() {
        same("شي", "شَيْء")
        same("مسوول", "مَسْؤُول")
        same("مسيول", "مَسْئُول")
        same("امنوا", "ءَامَنُوا")
    }

    @Test
    fun quranicMarksAndSmallLettersAreIgnored() {
        same("ذلك الكتاب", "ذَٰلِكَ ٱلْكِتَٰبُ ۛ")
        same("لا ريب", "لَا رَيْبَ ۙ")
        same("اولئك", "أُو۟لَٰٓئِكَ")
    }

    @Test
    fun aQueryOfMarksOnlyBecomesEmpty() {
        assertEquals("", Quran.plain("ًٌٍَُِّْ"))
        assertEquals("", Quran.plain("ـ"))
        assertEquals("", Quran.plain("َاَأ"))
    }

    @Test
    fun theCloserReadingKeepsTheAlefApartAndTheLooseOneDoesNot() {
        assertTrue(Quran.strict("قال") != Quran.strict("قل"))
        assertEquals(Quran.plain("قال"), Quran.plain("قل"))
        assertTrue(Quran.strict("الصلاة").contains("ا"))
    }
}
