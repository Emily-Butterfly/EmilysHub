package de.emilyshub.learning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClozeTextTest {

    @Test
    fun `parses numbered clozes with and without hints into separate groups`() {
        val raw = "Der normale arterielle pH liegt bei {{c1::7,35–7,45::Bereich}} und der pCO2 bei {{c2::35–45 mmHg}}."
        val parsed = ClozeText.parse(raw)

        assertEquals(listOf("c1", "c2"), parsed.groups.map { it.key })
        assertEquals(listOf("7,35–7,45"), parsed.groups[0].answers)
        assertEquals(listOf("Bereich"), parsed.groups[0].hints)
        assertEquals(listOf("35–45 mmHg"), parsed.groups[1].answers)
        assertEquals(listOf(null), parsed.groups[1].hints)
        assertEquals("Der normale arterielle pH liegt bei 7,35–7,45 und der pCO2 bei 35–45 mmHg.", parsed.plainText)
    }

    @Test
    fun `groups repeated c1 blanks into a single Teilfrage`() {
        val raw = "{{c1::Sympathikus}} steigert die Herzfrequenz, {{c1::Parasympathikus}} senkt sie."
        val parsed = ClozeText.parse(raw)

        assertEquals(listOf("c1"), parsed.groups.map { it.key })
        assertEquals(listOf("Sympathikus", "Parasympathikus"), parsed.groups.single().answers)
        assertEquals("[...] steigert die Herzfrequenz, [...] senkt sie.", ClozeText.prompt(raw, "c1"))
    }

    @Test
    fun `auto-numbers shorthand clozes without explicit cN prefix`() {
        val raw = "Die {{Niere}} bildet {{Erythropoetin::Hormon}}."
        val parsed = ClozeText.parse(raw)

        assertEquals(listOf("c1", "c2"), parsed.groups.map { it.key })
        assertEquals("Die [...] bildet Erythropoetin.", ClozeText.prompt(raw, "c1"))
        assertEquals("Die Niere bildet [Hormon].", ClozeText.prompt(raw, "c2"))
    }

    @Test
    fun `revealed highlights only active key answers and leaves other clozes plain`() {
        val raw = "{{c1::Natrium}} strömt bei {{c2::Depolarisation}} ein."
        val segments = ClozeText.revealed(raw, "c2")

        assertEquals(
            listOf(
                ClozeSegment.Plain("Natrium strömt bei "),
                ClozeSegment.Answer("Depolarisation"),
                ClozeSegment.Plain(" ein."),
            ),
            segments,
        )
    }

    @Test
    fun `searchText strips cloze markup and appends note, source, and edition`() {
        val text = ClozeText.searchText(
            text = "Bei {{c1::Hyperkaliämie::Elektrolyt}} zeigen sich spitze T-Wellen.",
            note = "EKG-Zeichen",
            source = "Herold Innere Medizin",
            edition = "2025",
        )
        assertEquals("Bei Hyperkaliämie zeigen sich spitze T-Wellen. EKG-Zeichen Herold Innere Medizin 2025", text)
    }

    @Test
    fun `checkTyped compares case- and whitespace-insensitively`() {
        assertTrue(ClozeText.checkTyped("  atp ", listOf("ATP")))
        assertTrue(ClozeText.checkTyped("Fluss", listOf("Fluß")))
        assertFalse(ClozeText.checkTyped("ADP", listOf("ATP")))
        assertFalse(ClozeText.checkTyped("   ", listOf("ATP")))
    }

    @Test
    fun `nextClozeNumber picks first unused index`() {
        assertEquals(1, ClozeText.nextClozeNumber("Noch keine Lücke"))
        assertEquals(2, ClozeText.nextClozeNumber("{{c1::A}}"))
        assertEquals(2, ClozeText.nextClozeNumber("{{c1::A}} und {{c3::C}}"))
    }
}
