package de.emilyshub.languages

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.TestClock
import de.emilyshub.data.Saving
import de.emilyshub.data.inMemoryDatabase
import de.emilyshub.vault.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The Lernstand written into a Vokabeldatei (SPEC.md §15, Abgleich; #173): `status` and `fehler_zaehler` of the vocables
 * with a card set anew, all else in the file as it was, and an Abgleich afterwards changing nothing planned. Robolectric,
 * for Android's org.json.
 */
@RunWith(AndroidJUnit4::class)
class VocabProgressTest {

    private val day = LocalDate.of(2026, 11, 1)

    // -- status and fehler_zaehler of a card --

    @Test
    fun `a card never asked is neu, one asked is in_arbeit, a sure one bekannt`() {
        val base = Card(id = 1, languageId = 1, front = "كتب", back = "schreiben")
        val new = CardWithPrompts(base)
        val asked = CardWithPrompts(base, listOf(CardPrompt(cardId = 1, promptKey = CardPrompt.FRONT, stability = 3.0, difficulty = 5.0, interval = 3, due = day)))
        val sure = CardWithPrompts(base, listOf(CardPrompt(cardId = 1, promptKey = CardPrompt.FRONT, stability = 3.0, difficulty = 5.0, interval = Card.SURE_DAYS, due = day)))

        assertEquals(VocabProgress(VocabStatus.New, 0), VocabProgress.of(new, emptyList()))
        assertEquals(VocabStatus.Learning, VocabProgress.of(asked, listOf(review(1, Rating.Good))).status)
        assertEquals(VocabStatus.Known, VocabProgress.of(sure, listOf(review(1, Rating.Good))).status)
    }

    @Test
    fun `asked both ways, a card is bekannt only once sure both ways, and in_arbeit once asked either way`() {
        val base = Card(id = 1, languageId = 1, front = "كتب", back = "schreiben", bothWays = true)
        val sureFront = CardWithPrompts(
            base,
            listOf(
                CardPrompt(cardId = 1, promptKey = CardPrompt.FRONT, position = 0, stability = 30.0, difficulty = 5.0, interval = 30),
                CardPrompt(cardId = 1, promptKey = CardPrompt.BACK, position = 1),
            ),
        )
        val sureBoth = CardWithPrompts(
            base,
            listOf(
                CardPrompt(cardId = 1, promptKey = CardPrompt.FRONT, position = 0, stability = 30.0, difficulty = 5.0, interval = 30),
                CardPrompt(cardId = 1, promptKey = CardPrompt.BACK, position = 1, stability = 30.0, difficulty = 5.0, interval = 30),
            ),
        )
        val backOnly = CardWithPrompts(
            base,
            listOf(
                CardPrompt(cardId = 1, promptKey = CardPrompt.FRONT, position = 0),
                CardPrompt(cardId = 1, promptKey = CardPrompt.BACK, position = 1, stability = 3.0, difficulty = 5.0, interval = 3),
            ),
        )

        assertEquals(VocabStatus.Learning, VocabProgress.of(sureFront, emptyList()).status)
        assertEquals(VocabStatus.Known, VocabProgress.of(sureBoth, emptyList()).status)
        assertEquals(VocabStatus.Learning, VocabProgress.of(backOnly, emptyList()).status)
    }

    @Test
    fun `the mistakes are the answers Nochmal but the very first of each way`() {
        val card = CardWithPrompts(
            Card(id = 1, languageId = 1, front = "كتب", back = "schreiben", bothWays = true),
            listOf(
                CardPrompt(cardId = 1, promptKey = CardPrompt.FRONT, position = 0, stability = 3.0, difficulty = 5.0, interval = 3),
                CardPrompt(cardId = 1, promptKey = CardPrompt.BACK, position = 1),
            ),
        )
        val reviews = listOf(
            review(1, Rating.Again, minute = 0),
            review(1, Rating.Again, minute = 1, reverse = true),
            review(1, Rating.Again, minute = 2),
            review(1, Rating.Good, minute = 3),
            review(1, Rating.Hard, minute = 4, reverse = true),
            review(1, Rating.Again, minute = 5, reverse = true),
        )

        assertEquals(2, VocabProgress.of(card, reviews.shuffled()).mistakes)
        assertEquals("only the first answer, which does not count", 0, VocabProgress.of(card, reviews.take(1)).mistakes)
    }

    // -- the file --

    @Test
    fun `only status and fehler_zaehler of the vocables with a card change, all else in the file stays as written`() {
        val file = """
            {
              "meta": {"sprache": "Fusha", "gesamt_bekannt": 7, "gesamt_neu": 9, "stand": "2026-11-01"},
              "vokabeln": [
                {"id": "v1", "ar_unvokalisiert": "كتب", "bedeutung": "schreiben", "status": "neu", "fehler_zaehler": 0, "neu_vom_tutor": true},
                {"ar_unvokalisiert": "قهوة", "bedeutung": "der Kaffee", "status": "bekannt", "fehler_zaehler": 5, "notiz": "a\/b"},
                {"ar_unvokalisiert": "بيت", "bedeutung": "das Haus", "status": "neu"},
                {"bedeutung": "unlesbar", "status": "bekannt"}
              ],
              "ende": [1, 2.50, null]
            }
        """.trimIndent()
        val written = write(
            file,
            card(1, "v1", interval = Card.SURE_DAYS) to listOf(review(1, Rating.Again, minute = 0), review(1, Rating.Again, minute = 1), review(1, Rating.Good, minute = 2)),
        )

        val expected = file
            .replace(""""status": "neu", "fehler_zaehler": 0, "neu_vom_tutor"""", """"status": "bekannt", "fehler_zaehler": 1, "neu_vom_tutor"""")
            .replace(""""gesamt_bekannt": 7, "gesamt_neu": 9""", """"gesamt_bekannt": 3, "gesamt_neu": 1""")
        assertEquals(ProgressFile.Written(expected, vocabs = 1), written)
    }

    @Test
    fun `fields a vocable lacks are added at its end, as its others are spaced, and meta without counts stays`() {
        val file = """
            {
              "meta": {"sprache": "Fusha"},
              "vokabeln": [
                {
                  "ar_unvokalisiert": "كتب",
                  "bedeutung": "schreiben"
                },
                {"ar_unvokalisiert": "قهوة", "bedeutung": "der Kaffee", "status": "bekannt"}
              ]
            }
        """.trimIndent()
        val written = write(file, card(1, "كتب") to emptyList(), card(2, "قهوة", interval = 2) to listOf(review(2, Rating.Good)))

        val expected = """
            {
              "meta": {"sprache": "Fusha"},
              "vokabeln": [
                {
                  "ar_unvokalisiert": "كتب",
                  "bedeutung": "schreiben",
                  "status": "neu",
                  "fehler_zaehler": 0
                },
                {"ar_unvokalisiert": "قهوة", "bedeutung": "der Kaffee", "status": "in_arbeit", "fehler_zaehler": 0}
              ]
            }
        """.trimIndent()
        assertEquals(ProgressFile.Written(expected, vocabs = 2), written)
    }

    @Test
    fun `a vocable finds its card by its key as in the Abgleich, by its id before its writing`() {
        val file = """{"vokabeln": [{"id": 61, "ar_unvokalisiert": "قهوة", "bedeutung": "Kaffee"}, {"id": "v2", "ar_unvokalisiert": "كتب", "bedeutung": "schreiben"}]}"""
        val written = write(file, card(1, "61", interval = 2) to emptyList(), card(2, "كتب", interval = Card.SURE_DAYS) to emptyList())

        assertEquals(
            """{"vokabeln": [{"id": 61, "ar_unvokalisiert": "قهوة", "bedeutung": "Kaffee", "status": "in_arbeit", "fehler_zaehler": 0}, """ +
                """{"id": "v2", "ar_unvokalisiert": "كتب", "bedeutung": "schreiben", "status": "bekannt", "fehler_zaehler": 0}]}""",
            (written as ProgressFile.Written).text,
        )
    }

    @Test
    fun `a card made by hand, never taken over, finds its vocable by its writing as in the Abgleich`() {
        val file = """{"vokabeln": [{"id": 7, "ar_unvokalisiert": "كتب", "ar_vokalisiert": "كَتَبَ", "bedeutung": "schreiben"}]}"""
        // Keyed by nothing, its front with its vowel marks.
        val handMade = card(1, "كتب", interval = Card.SURE_DAYS).let { it.copy(card = it.card.copy(front = "كَتَبَ", vocabKey = null)) }

        assertEquals(
            """{"vokabeln": [{"id": 7, "ar_unvokalisiert": "كتب", "ar_vokalisiert": "كَتَبَ", "bedeutung": "schreiben", "status": "bekannt", "fehler_zaehler": 0}]}""",
            (write(file, handMade to emptyList()) as ProgressFile.Written).text,
        )
    }

    @Test
    fun `a card keyed by an id finds its vocable by its writing when the file carries no ids`() {
        val file = """{"vokabeln": [{"ar_unvokalisiert": "كتب", "ar_vokalisiert": "كَتَبَ / يَكْتُبُ", "bedeutung": "schreiben", "status": "neu", "fehler_zaehler": 0}]}"""
        val keyedById = card(1, "v1", interval = Card.SURE_DAYS).let { it.copy(card = it.card.copy(front = "كَتَبَ / يَكْتُبُ")) }

        val written = write(file, keyedById to emptyList()) as ProgressFile.Written
        assertEquals(1, written.vocabs)
        assertEquals(file.replace("\"neu\"", "\"bekannt\""), written.text)
    }

    @Test
    fun `a vocable without an id does not take a card whose id another vocable in the file carries`() {
        val file = """{"vokabeln": [""" +
            """{"ar_unvokalisiert": "كتب", "ar_vokalisiert": "كَتَبَ", "bedeutung": "schreiben", "status": "neu"}, """ +
            """{"id": "v1", "ar_unvokalisiert": "كتب١", "ar_vokalisiert": "كَتَبَ", "bedeutung": "schreiben", "status": "neu"}]}"""
        val keyedById = card(1, "v1", interval = Card.SURE_DAYS).let { it.copy(card = it.card.copy(front = "كَتَبَ")) }

        val written = write(file, keyedById to emptyList()) as ProgressFile.Written
        assertEquals(1, written.vocabs)
        assertEquals(
            """{"vokabeln": [""" +
                """{"ar_unvokalisiert": "كتب", "ar_vokalisiert": "كَتَبَ", "bedeutung": "schreiben", "status": "neu"}, """ +
                """{"id": "v1", "ar_unvokalisiert": "كتب١", "ar_vokalisiert": "كَتَبَ", "bedeutung": "schreiben", "status": "bekannt", "fehler_zaehler": 0}]}""",
            written.text,
        )
    }

    @Test
    fun `a file beginning with a byte-order mark keeps it`() {
        val file = Char(0xFEFF) + """{"vokabeln": [{"ar_unvokalisiert": "كتب", "bedeutung": "schreiben", "status": "bekannt"}]}"""

        assertEquals(file.replace("bekannt", "neu").substringBefore("}"),(write(file, card(1, "كتب") to emptyList()) as ProgressFile.Written).text.substringBefore(", \"fehler"))
    }

    @Test
    fun `a file no vocable of which has a card, or that is no Vokabeldatei, is refused`() {
        assertEquals(ProgressFile.NoneWithCard, write("""{"vokabeln": [{"ar_unvokalisiert": "بيت", "bedeutung": "Haus"}]}""", card(1, "كتب") to emptyList()))
        assertEquals(ProgressFile.Refused(VocabFile.NotVocabFile), write("""{"vokabel": []}"""))
        assertEquals("a Vokabeldatei with no vocable", ProgressFile.Empty, write("""{"vokabeln": []}""", card(1, "كتب") to emptyList()))
        assertEquals(
            "what org.json reads leniently is no JSON to write into",
            ProgressFile.Refused(VocabFile.NotVocabFile),
            write("""{'vokabeln': [{'ar_unvokalisiert': 'كتب', 'bedeutung': 'schreiben'}]}""", card(1, "كتب") to emptyList()),
        )
    }

    // -- an Abgleich afterwards --

    @Test
    fun `the Lernstand written and a file with another status taken over, nothing planned, logged or sure changes`() = runBlocking {
        val database = inMemoryDatabase()
        try {
            val clock = TestClock(Instant.parse("2026-11-30T09:00:00Z"), ZoneId.of("Europe/Berlin"))
            val languages = Languages(
                { database }, clock, LessonFiles(Vault(testAttachmentStore(), FakeLessonDocuments(), Dispatchers.Unconfined), Dispatchers.Unconfined),
                Dispatchers.Unconfined,
            )
            val documents = FakeLessonDocuments()
            val cards = Flashcards({ database }, clock, documents, Dispatchers.Unconfined)
            val arabic = (languages.createLanguage("Arabisch") as Saving.Saved).id
            val file = """{"vokabeln": [{"ar_unvokalisiert": "كتب", "bedeutung": "schreiben", "status": "neu", "fehler_zaehler": 0}]}"""
            val vocabs = (VocabFiles.read(file.toByteArray()) as VocabFile.Read).vocabs
            cards.takeOver(arabic, vocabs, emptySet(), bothWays = true)
            val card = database.cards().of(arabic).single()
            cards.answer(card.id, Rating.Again)
            cards.answer(card.id, Rating.Good)
            val planned = checkNotNull(database.cards().cardWithPrompts(card.id))
            val logged = database.cards().reviewsOf(card.id)

            documents.files["content://alt"] = PickedDocument("vokabeln.json", file.toByteArray())
            val written = cards.vocabProgress(arabic, "content://alt") as ProgressFile.Written
            assertTrue(""""status": "in_arbeit"""" in written.text)

            val tutors = written.text.replace("in_arbeit", "bekannt").replace(""""fehler_zaehler": 0""", """"fehler_zaehler": 9""")
            val again = (VocabFiles.read(tutors.toByteArray()) as VocabFile.Read).vocabs
            assertTrue(cards.reconciliation(arabic, again).upToDate)
            cards.takeOver(arabic, again, emptySet(), bothWays = false)

            assertEquals(planned, database.cards().cardWithPrompts(card.id))
            assertEquals(logged, database.cards().reviewsOf(card.id))
            assertEquals(planned.sure, database.cards().cardWithPrompts(card.id)?.sure)
        } finally {
            database.close()
        }
    }

    @Test
    fun `a new Fassung that cannot be written is not kept`() = runBlocking {
        val database = inMemoryDatabase()
        try {
            val documents = FakeLessonDocuments().apply { failing += "content://neu" }
            val cards = Flashcards({ database }, TestClock(Instant.parse("2026-11-30T09:00:00Z"), ZoneId.of("Europe/Berlin")), documents, Dispatchers.Unconfined)
            val written = ProgressFile.Written("{}", vocabs = 1)

            assertFalse(cards.saveVocabProgress("content://neu", written))
            assertEquals(setOf("content://neu"), documents.discarded)
            assertTrue(cards.saveVocabProgress("content://gut", written))
            assertEquals(setOf("content://neu"), documents.discarded)
        } finally {
            database.close()
        }
    }

    @Test
    fun `audio paths, null audio, and newly assigned ids stay untouched when writing Lernstand`() {
        val file = """
            {
              "meta": {
                "sprache": "Modernes Hocharabisch (Fusha)",
                "gesamt_bekannt": 0,
                "gesamt_neu": 2
              },
              "vokabeln": [
                {
                  "id": "v0039",
                  "ar_unvokalisiert": "كتب",
                  "ar_vokalisiert": "كَتَبَ / يَكْتُبُ",
                  "bedeutung": "schreiben",
                  "status": "neu",
                  "fehler_zaehler": 0,
                  "audio": "audio/v0039.mp3"
                },
                {
                  "id": "v0040",
                  "ar_unvokalisiert": "قهوة",
                  "bedeutung": "der Kaffee",
                  "audio": null
                }
              ]
            }
        """.trimIndent()
        val written = write(
            file,
            // Card still keyed by unvocalised writing before the tutor assigned v0039.
            card(1, "كتب", interval = Card.SURE_DAYS) to listOf(review(1, Rating.Good)),
            card(2, "v0040", interval = 3) to listOf(review(2, Rating.Again, minute = 0), review(2, Rating.Again, minute = 1)),
        ) as ProgressFile.Written

        assertEquals(2, written.vocabs)
        assertTrue(written.text.contains(""""audio": "audio/v0039.mp3""""))
        assertTrue(written.text.contains(""""audio": null"""))
        assertTrue(written.text.contains(""""id": "v0039""""))
        assertTrue(written.text.contains(""""status": "bekannt""""))
        assertTrue(written.text.contains(""""status": "in_arbeit""""))
        assertTrue(written.text.contains(""""fehler_zaehler": 1"""))
        assertTrue(written.text.contains(""""gesamt_bekannt": 1"""))
        assertTrue(written.text.contains(""""gesamt_neu": 0"""))
    }

    private fun card(id: Long, key: String, interval: Int? = null) = CardWithPrompts(
        Card(
            id = id,
            languageId = 1,
            front = key,
            back = "b$id",
            vocabKey = key,
        ),
        listOf(
            CardPrompt(
                cardId = id,
                promptKey = CardPrompt.FRONT,
                position = 0,
                stability = interval?.toDouble(),
                difficulty = interval?.let { 5.0 },
                interval = interval,
            ),
        ),
    )

    private fun review(cardId: Long, rating: Rating, minute: Long = 0, reverse: Boolean = false) =
        CardReview(id = minute + 1, cardId = cardId, at = Instant.parse("2026-11-01T09:00:00Z").plusSeconds(minute * 60), grade = rating.grade, reverse = reverse)

    private fun write(file: String, vararg cards: Pair<CardWithPrompts, List<CardReview>>): ProgressFile =
        VocabProgressFiles.write(file.toByteArray(), cards.map { it.first }, cards.flatMap { it.second })
}
