package de.emilyshub.languages

import de.emilyshub.data.InputText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Wurzel of a card and its Wortfamilie (SPEC.md §15; #172). */
class RootsTest {

    @Test
    fun `Wurzeln are shown of themselves for Arabic, by its German or English name, and not for other languages`() {
        assertTrue(Language(name = "Arabisch").rootsShown)
        assertTrue(Language(name = " arabic ").rootsShown)
        assertFalse(Language(name = "Thai").rootsShown)
        assertFalse(Language(name = "Arabisch", showRoots = false).rootsShown)
        assertTrue(Language(name = "Hebräisch", showRoots = true).rootsShown)
    }

    @Test
    fun `a root reads the same with or without separators and spaces`() {
        assertTrue(Roots.shared("ك-ت-ب", "كتب"))
        assertTrue(Roots.shared("ك ت ب", "ك–ت–ب"))
        assertTrue(Roots.shared("كَتَبَ", "ك.ت.ب"))
        assertTrue(Roots.shared("K-T-B", "ktb"))
        assertFalse(Roots.shared("ك-ت-ب", "ك-ت"))
        assertFalse(Roots.shared("", ""))
        assertFalse(Roots.shared("—", "-"))
    }

    @Test
    fun `several roots of a phrase are split by a slash, and one of them in common is enough`() {
        assertEquals(listOf("كتب", "درس"), Roots.of("ك-ت-ب / د-ر-س"))
        assertEquals(emptyList<String>(), Roots.of(" / - "))
        assertTrue(Roots.shared("ك-ت-ب / د-ر-س", "درس"))
        assertTrue(Roots.shared("ق-ر-أ", "ع-ل-م / ق ر أ"))
        assertFalse(Roots.shared("ك-ت-ب / د-ر-س", "ع-ل-م"))
    }

    @Test
    fun `the Wortfamilie is the other cards of the language with a root in common, by front, five at most`() {
        val write = card(1, "كَتَبَ", "ك-ت-ب")
        val others = listOf(
            card(2, "مَكْتَب", "كتب"),
            card(3, "كِتَاب", "ك ت ب"),
            card(4, "دَرْس", "د-ر-س"),
            card(5, "مَكْتَبَة", "ك-ت-ب / ء-ل-ف"),
            card(6, "كَاتِب", "ك-ت-ب"),
            card(7, "مُكَاتَبَة", "ك-ت-ب"),
            card(8, "كُتَيِّب", "ك-ت-ب"),
            card(9, "بيت", ""),
            card(10, "كتب", "ك-ت-ب", languageId = 2),
        )

        val family = Roots.family(write.root, languageId = 1, except = write.id, cards = listOf(write) + others)

        assertEquals(Roots.FAMILY_MAX, family.size)
        assertFalse("not the card itself", family.any { it.id == write.id })
        assertFalse("nor one of another language", family.any { it.id == 10L })
        val byFront = others.filter { it.id in 2L..8L && it.id != 4L }.sortedWith(compareBy(InputText.byName) { it.front })
        assertEquals(byFront.take(Roots.FAMILY_MAX), family)
        assertEquals(emptyList<Card>(), Roots.family("", languageId = 1, except = null, cards = others))
        assertEquals(listOf(4L), Roots.family("درس", languageId = 1, except = null, cards = others).map { it.id })
    }

    @Test
    fun `the search finds a card by its root, typed with or without separators, only while roots are shown`() {
        val row = CardRow(card(1, "كِتَاب", "ك-ت-ب"), topic = null)
        val plain = CardRow(card(2, "دَرْس", "درس"), topic = null)

        assertTrue(row.matches("كتب", roots = true))
        assertTrue(row.matches("ك-ت-ب", roots = true))
        assertTrue(plain.matches("د-ر-س", roots = true))
        assertTrue(plain.matches("د ر س", roots = true))
        assertFalse(row.matches("ك-ت-ب", roots = false))
        assertFalse(plain.matches("د-ر-س", roots = false))
        assertFalse(row.matches("د-ر-س", roots = true))
    }

    private fun card(id: Long, front: String, root: String, languageId: Long = 1) =
        Card(id = id, languageId = languageId, front = front, back = "b$id", root = root)
}
