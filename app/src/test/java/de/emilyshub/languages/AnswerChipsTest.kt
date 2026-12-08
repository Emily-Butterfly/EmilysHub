package de.emilyshub.languages

import org.junit.Assert.assertEquals
import org.junit.Test

/** Tests for configurable ending/pattern chips (#203). */
class AnswerChipsTest {

    @Test
    fun `parses slash, comma, semicolon and newline separated chips without duplicates or blanks`() {
        assertEquals(
            listOf("-u", "-a", "-i", "-un", "-an", "-in"),
            AnswerChips.parse("-u / -a / -i / -un / -an / -in"),
        )
        assertEquals(
            listOf("فِي", "مِنْ", "عَلَى"),
            AnswerChips.parse("فِي, مِنْ; عَلَى، فِي\n  "),
        )
        assertEquals(emptyList<String>(), AnswerChips.parse("  / , ; "))
    }

    @Test
    fun `formats chips with slashes`() {
        assertEquals(
            "-u / -a / -i",
            AnswerChips.format(listOf(" -u ", "-a", "-i", "-a", "")),
        )
    }

    @Test
    fun `tapping a normal chip replaces the typed answer`() {
        val chips = listOf("-u", "-a", "-i")
        assertEquals("-u", AnswerChips.applyTap("", "-u", chips))
        assertEquals("-a", AnswerChips.applyTap("-u", "-a", chips))
        assertEquals("-i", AnswerChips.applyTap("something", "-i", chips))
    }

    @Test
    fun `tapping an Arabic vowel mark chip appends the mark to a typed stem or fills standalone`() {
        val chips = AnswerChips.parse(AnswerChips.CASE_ENDINGS_ARABIC)
        // Standalone blank: sets the chip, and tapping another switches it
        assertEquals("ـُ", AnswerChips.applyTap("", "ـُ", chips))
        assertEquals("ـَ", AnswerChips.applyTap("ـُ", "ـَ", chips))
        // After typing a word stem: appends the combining mark without tatweel
        assertEquals("الكِتَابُ", AnswerChips.applyTap("الكِتَاب", "ـُ", chips))
    }
}
