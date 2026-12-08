package de.emilyshub.languages

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * An answer typed in the practice (SPEC.md §15; #153), compared as the search compares: case, spaces at its edges and
 * Arabic vowel marks do not count; of several meanings split by comma or semicolon, one is enough.
 */
class TypedAnswerTest {

    @Test
    fun `case and spaces at the edges do not count, a letter does`() {
        assertEquals(TypedAnswer.Right, TypedAnswer.check("  buch ", "Buch"))
        assertEquals(TypedAnswer.Right, TypedAnswer.check("STRASSE", "Straße"))
        assertEquals(TypedAnswer.Wrong, TypedAnswer.check("Bauch", "Buch"))
        assertEquals(TypedAnswer.Wrong, TypedAnswer.check("Buc", "Buch"))
    }

    @Test
    fun `nothing typed is wrong`() {
        assertEquals(TypedAnswer.Wrong, TypedAnswer.check("", "Buch"))
        assertEquals(TypedAnswer.Wrong, TypedAnswer.check("   ", "Buch"))
    }

    @Test
    fun `Arabic typed without its vowel marks or with others is right but for the marks`() {
        assertEquals(TypedAnswer.Right, TypedAnswer.check("كَتَبَ", "كَتَبَ"))
        assertEquals(TypedAnswer.RightButMarks, TypedAnswer.check("كتب", "كَتَبَ"))
        assertEquals(TypedAnswer.RightButMarks, TypedAnswer.check("كُتُب", "كَتَبَ"))
        assertEquals(TypedAnswer.Wrong, TypedAnswer.check("كتاب", "كَتَبَ"))
    }

    @Test
    fun `of several meanings split by comma or semicolon one is enough, and all of them too`() {
        assertEquals(TypedAnswer.Right, TypedAnswer.check("heft", "Buch, Heft"))
        assertEquals(TypedAnswer.Right, TypedAnswer.check("Buch", "Buch; Heft"))
        assertEquals(TypedAnswer.Right, TypedAnswer.check("Buch, Heft", "Buch, Heft"))
        assertEquals(TypedAnswer.Wrong, TypedAnswer.check("Buch Heft", "Buch, Heft"))
        assertEquals(TypedAnswer.RightButMarks, TypedAnswer.check("كتاب", "كِتَاب، كُتُب; كِتَابٌ"))
    }

    @Test
    fun `a meaning right is right even where another is right but for the marks`() {
        assertEquals(TypedAnswer.Right, TypedAnswer.check("كتب", "كَتَبَ, كتب"))
    }

    @Test
    fun `the stretching tatweel is no vowel mark, and does not count`() {
        assertEquals(TypedAnswer.Right, TypedAnswer.check("كتـاب", "كتاب"))
        assertEquals(TypedAnswer.RightButMarks, TypedAnswer.check("كتـاب", "كِتَاب"))
        assertEquals(TypedAnswer.Right, TypedAnswer.check("كتـابٌ", "كتابٌ", strictMarks = true))
        assertEquals(TypedAnswer.Right, TypedAnswer.check("ـُ", "\u064F", strictMarks = true))
    }

    @Test
    fun `strict marks requires exact Harakat and Shadda and flags missing or wrong marks as error`() {
        // Exact match with Harakāt and Shadda
        assertEquals(TypedAnswer.Right, TypedAnswer.check("الكِتَابُ", "الكِتَابُ", strictMarks = true))
        assertEquals(TypedAnswer.Right, TypedAnswer.check("دَرَّسَ", "دَرَّسَ", strictMarks = true))
        assertEquals(TypedAnswer.Right, TypedAnswer.check("مُدَرِّسٌ", "مُدَرِّسٌ", strictMarks = true))

        // Missing Harakāt -> WrongMarks (not RightButMarks)
        assertEquals(TypedAnswer.WrongMarks, TypedAnswer.check("الكتاب", "الكِتَابُ", strictMarks = true))
        assertEquals(TypedAnswer.WrongMarks, TypedAnswer.check("الكِتَاب", "الكِتَابُ", strictMarks = true))
        assertEquals(TypedAnswer.WrongMarks, TypedAnswer.check("مُدَرِّس", "مُدَرِّسٌ", strictMarks = true))

        // Wrong case ending / Haraka (Akkusativ instead of Nominativ) -> WrongMarks
        assertEquals(TypedAnswer.WrongMarks, TypedAnswer.check("الكِتَابَ", "الكِتَابُ", strictMarks = true))
        assertEquals(TypedAnswer.WrongMarks, TypedAnswer.check("الكِتَابِ", "الكِتَابُ", strictMarks = true))

        // Missing or extra Shadda (Form I vs Form II) -> WrongMarks
        assertEquals(TypedAnswer.WrongMarks, TypedAnswer.check("دَرَسَ", "دَرَّسَ", strictMarks = true))
        assertEquals(TypedAnswer.WrongMarks, TypedAnswer.check("دَرَّسَ", "دَرَسَ", strictMarks = true))

        // Wrong consonant -> Wrong
        assertEquals(TypedAnswer.Wrong, TypedAnswer.check("المَكْتَبُ", "الكِتَابُ", strictMarks = true))
    }

    @Test
    fun `strict marks treats Shadda and vowel mark in either typing order as identical`() {
        val shaddaThenFatha = "دَر\u0651\u064Eسَ"
        val fathaThenShadda = "دَر\u064E\u0651سَ"
        assertEquals(TypedAnswer.Right, TypedAnswer.check(shaddaThenFatha, fathaThenShadda, strictMarks = true))
        assertEquals(TypedAnswer.Right, TypedAnswer.check(fathaThenShadda, shaddaThenFatha, strictMarks = true))
    }

    @Test
    fun `strict marks works for Latin ending chips as well`() {
        assertEquals(TypedAnswer.Right, TypedAnswer.check("-u", "-u", strictMarks = true))
        assertEquals(TypedAnswer.Wrong, TypedAnswer.check("-a", "-u", strictMarks = true))
    }

    @Test
    fun `checkAll checks single and multi-blank cloze answers with strictMarks`() {
        assertEquals(TypedAnswer.Right, TypedAnswer.checkAll("الكِتَابَ", listOf("الكِتَابَ"), strictMarks = true))
        assertEquals(TypedAnswer.WrongMarks, TypedAnswer.checkAll("الكتاب", listOf("الكِتَابَ"), strictMarks = true))
        assertEquals(TypedAnswer.Right, TypedAnswer.checkAll("فِي البَيْتِ", listOf("فِي", "البَيْتِ"), strictMarks = true))
        assertEquals(TypedAnswer.Right, TypedAnswer.checkAll("فِي, البَيْتِ", listOf("فِي", "البَيْتِ"), strictMarks = true))
        assertEquals(TypedAnswer.WrongMarks, TypedAnswer.checkAll("في البيت", listOf("فِي", "البَيْتِ"), strictMarks = true))
        assertEquals(TypedAnswer.Wrong, TypedAnswer.checkAll("", listOf("الكِتَابَ"), strictMarks = true))
    }
}
