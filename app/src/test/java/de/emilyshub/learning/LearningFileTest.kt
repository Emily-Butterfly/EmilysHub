package de.emilyshub.learning

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.learningcore.Demand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LearningFileTest {

    @Test
    fun `reads valid Lerndatei with cloze cards, source, edition, topic, keywords, demand, and reschedule flag`() {
        val json = """
            {
              "version": 1,
              "karten": [
                {
                  "id": "phys-hzv-01",
                  "typ": "lueckentext",
                  "text": "Das Herzzeitvolumen beträgt {{c1::5 L/min}} bei {{c2::70/min}}.",
                  "notiz": "Ruhewert beim Erwachsenen",
                  "quelle": "Silbernagl S. 190",
                  "stand": "2024-03",
                  "thema": "Herz-Kreislauf",
                  "schlagwoerter": ["Kreislauf", "Leitlinie", "kreislauf"],
                  "neu_einplanen": true,
                  "anspruch": "schwer",
                  "teilfragen": [
                    { "schluessel": "c1", "anspruch": "leicht" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val result = LearningFiles.read(json.toByteArray()) as LearningFile.Read
        assertTrue(result.unreadable.isEmpty())
        assertTrue(result.duplicate.isEmpty())
        assertEquals(1, result.cards.size)

        val card = result.cards.single()
        assertEquals(1, card.entry)
        assertEquals("phys-hzv-01", card.id)
        assertEquals(LearningCard.KIND_CLOZE, card.kind)
        assertEquals("Das Herzzeitvolumen beträgt {{c1::5 L/min}} bei {{c2::70/min}}.", card.text)
        assertEquals("Ruhewert beim Erwachsenen", card.note)
        assertEquals("Silbernagl S. 190", card.source)
        assertEquals("2024-03", card.edition)
        assertEquals("Herz-Kreislauf", card.topic)
        assertEquals(listOf("Kreislauf", "Leitlinie"), card.keywords)
        assertTrue(card.reschedule)
        assertEquals(Demand.Hard, card.demand)
        assertEquals(mapOf("c1" to Demand.Easy), card.subquestionDemands)
    }

    @Test
    fun `refuses files over 5 MB, over 5000 cards, invalid UTF-8, NUL bytes, or non-Lerndatei JSON`() {
        assertEquals(LearningFile.TooLarge, LearningFiles.read(ByteArray(LearningFiles.MAX_BYTES + 1)))
        assertEquals(LearningFile.NotLearningFile, LearningFiles.read(byteArrayOf(0xFF.toByte(), 0xFE.toByte())))
        assertEquals(LearningFile.NotLearningFile, LearningFiles.read("{\"karten\":[]}\u0000".toByteArray()))
        assertEquals(LearningFile.NotLearningFile, LearningFiles.read("not json".toByteArray()))
        assertEquals(LearningFile.NotLearningFile, LearningFiles.read("[]".toByteArray()))
        assertEquals(LearningFile.NotLearningFile, LearningFiles.read("{\"vokabeln\":[]}".toByteArray()))
        assertEquals(LearningFile.NotLearningFile, LearningFiles.read("{\"karten\":\"nope\"}".toByteArray()))

        val tooMany = buildString {
            append("{\"karten\":[")
            repeat(LearningFiles.MAX_CARDS + 1) { i ->
                if (i > 0) append(',')
                append("{\"id\":\"k$i\",\"text\":\"{{c1::a}}\"}")
            }
            append("]}")
        }
        assertEquals(LearningFile.TooMany, LearningFiles.read(tooMany.toByteArray()))
    }

    @Test
    fun `marks entries with missing id, no cloze blanks, oversized fields, wrong types, or unknown card types as unreadable`() {
        val tooLongText = "{{c1::" + "a".repeat(LearningCard.TEXT_MAX) + "}}"
        val tooLongNote = "n".repeat(LearningCard.NOTE_MAX + 1)
        val json = """
            {
              "karten": [
                { "text": "Ohne ID {{c1::x}}" },
                { "id": "no-cloze", "text": "Kein Lückentext" },
                { "id": "too-long-text", "text": "$tooLongText" },
                { "id": "too-long-note", "text": "{{c1::ok}}", "notiz": "$tooLongNote" },
                { "id": "bad-flag", "text": "{{c1::ok}}", "neu_einplanen": "ja" },
                { "id": "future-type", "typ": "unbekannt_typ", "text": "{{c1::ok}}" },
                { "id": "ok-1", "text": "Gültig {{c1::ja}}" }
              ]
            }
        """.trimIndent()

        val result = LearningFiles.read(json.toByteArray()) as LearningFile.Read
        assertEquals(listOf(1, 2, 3, 4, 5, 6), result.unreadable)
        assertEquals(listOf("ok-1"), result.cards.map { it.id })
        assertFalse(result.cards.single().reschedule)
    }

    @Test
    fun `skips all occurrences of duplicate ids case-insensitively and reports them`() {
        val json = """
            {
              "karten": [
                { "id": "dup-1", "text": "Erste {{c1::A}}" },
                { "id": "unique-1", "text": "Einzig {{c1::B}}" },
                { "id": "DUP-1", "text": "Zweite {{c1::C}}" }
              ]
            }
        """.trimIndent()

        val result = LearningFiles.read(json.toByteArray()) as LearningFile.Read
        assertEquals(listOf("unique-1"), result.cards.map { it.id })
        assertEquals(
            listOf(LearningDuplicate(1, "dup-1"), LearningDuplicate(3, "DUP-1")),
            result.duplicate,
        )
    }

    @Test
    fun `reads reihenfolge cards with default Easy demand and rejects fewer than two steps`() {
        val json = """
            {
              "version": 1,
              "karten": [
                {
                  "id": "phys-erregung-01",
                  "typ": "reihenfolge",
                  "text": "Erregungsleitung am Herzen",
                  "schritte": ["Sinusknoten", "AV-Knoten", "His-Bündel", "Tawara-Schenkel", "Purkinje-Fasern"],
                  "quelle": "Silbernagl",
                  "stand": "2024-03",
                  "thema": "Herz"
                },
                {
                  "id": "too-short",
                  "typ": "reihenfolge",
                  "schritte": ["Nur eins"]
                },
                {
                  "id": "blank-step",
                  "typ": "sequence",
                  "schritte": ["A", "  "]
                }
              ]
            }
        """.trimIndent()

        val result = LearningFiles.read(json.toByteArray()) as LearningFile.Read
        assertEquals(listOf(2, 3), result.unreadable)
        assertEquals(1, result.cards.size)

        val card = result.cards.single()
        assertEquals("phys-erregung-01", card.id)
        assertEquals(LearningCard.KIND_SEQUENCE, card.kind)
        assertEquals(Demand.Easy, card.demand)
        val parsed = de.emilyshub.learningcore.SequenceCard.parse(card.text)
        assertEquals("Erregungsleitung am Herzen", parsed?.prompt)
        assertEquals(
            listOf("Sinusknoten", "AV-Knoten", "His-Bündel", "Tawara-Schenkel", "Purkinje-Fasern"),
            parsed?.steps,
        )
    }
}
