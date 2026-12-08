package de.emilyshub.languages

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.TestClock
import de.emilyshub.data.Saving
import de.emilyshub.data.inMemoryDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.ZoneId

/**
 * The Protokoll of a language's answers as a file (SPEC.md §15; #178): as `py-fsrs` reads it, each way of a card its own
 * `card_id`, in UTC, and nothing but the answers to that language's cards. Robolectric, for Android's org.json.
 */
@RunWith(AndroidJUnit4::class)
class ReviewLogExportTest {
    private val database = inMemoryDatabase()
    private val clock = TestClock(Instant.parse("2026-11-30T09:00:00Z"), ZoneId.of("Europe/Berlin"))
    private val documents = FakeLessonDocuments()
    private val cards = Flashcards({ database }, clock, documents, Dispatchers.Unconfined)

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun `each answer as py-fsrs writes it, oldest first, each way of a card its own id, in UTC`() {
        val file = JSONObject(
            ReviewLogExport.of(
                "Arabisch",
                listOf(
                    CardReview(id = 2, cardId = 7, at = Instant.parse("2026-11-29T18:30:00Z"), grade = 3, reverse = true, wasDue = true, inWorkload = true),
                    CardReview(id = 1, cardId = 7, at = Instant.parse("2026-11-28T07:05:09.250Z"), grade = 1),
                ),
                at = Instant.parse("2026-11-30T09:00:00Z"),
                zone = ZoneId.of("Europe/Berlin"),
            ),
        )

        assertEquals("py-fsrs ReviewLog", file.getString("format"))
        assertEquals("Arabisch", file.getString("sprache"))
        assertEquals("2026-11-30T09:00:00.000+00:00", file.getString("exportiert"))
        assertEquals("Europe/Berlin", file.getString("zeitzone"))
        val answers = file.getJSONArray("abfragen")
        assertEquals(2, answers.length())
        val first = answers.getJSONObject(0)
        assertEquals(14L, first.getLong("card_id"))
        assertEquals(1, first.getInt("rating"))
        assertEquals("2026-11-28T07:05:09.250+00:00", first.getString("review_datetime"))
        assertTrue(first.isNull("review_duration"))
        assertEquals(listOf(7L, false, false, false), listOf(first.getLong("karte"), first.getBoolean("rueckrichtung"), first.getBoolean("faellig"), first.getBoolean("im_tagespensum")))
        val second = answers.getJSONObject(1)
        assertEquals(15L, second.getLong("card_id"))
        assertEquals(listOf(true, true, true), listOf(second.getBoolean("rueckrichtung"), second.getBoolean("faellig"), second.getBoolean("im_tagespensum")))
        assertEquals(
            "nothing but these keys",
            setOf("card_id", "rating", "review_datetime", "review_duration", "karte", "rueckrichtung", "faellig", "im_tagespensum"),
            first.keys().asSequence().toSet(),
        )
    }

    @Test
    fun `saved, the file holds only the answers to the cards of that language and no text of them`() = runBlocking {
        val languages = database.languages()
        val arabic = languages.insertLanguage(Language(name = "Arabisch"))
        val italian = languages.insertLanguage(Language(name = "Italienisch"))
        assertFalse(cards.hasReviews(arabic))
        assertEquals(ReviewLogSaving.Empty, cards.exportReviews(arabic, "content://leer"))
        assertEquals(emptySet<String>(), documents.written.keys)

        val book = (cards.create(arabic, CardDraft("كتاب", "Buch", note = "geheime Notiz")) as Saving.Saved).id
        val libro = (cards.create(italian, CardDraft("libro", "Buch")) as Saving.Saved).id
        cards.answer(book, Rating.Good)
        cards.answer(libro, Rating.Again)

        assertTrue(cards.hasReviews(arabic))
        assertEquals(ReviewLogSaving.Saved(1), cards.exportReviews(arabic, "content://protokoll"))
        val text = String(documents.written.getValue("content://protokoll"))
        val answers = JSONObject(text).getJSONArray("abfragen")
        assertEquals(1, answers.length())
        assertEquals(book * 2, answers.getJSONObject(0).getLong("card_id"))
        listOf("كتاب", "Buch", "geheime Notiz", "libro", "Italienisch").forEach { assertFalse("no \"$it\" in the file", it in text) }
    }

    @Test
    fun `a file that cannot be written, or once there is nothing to write, is not kept`() = runBlocking {
        val arabic = database.languages().insertLanguage(Language(name = "Arabisch"))
        assertEquals(ReviewLogSaving.Empty, cards.exportReviews(arabic, "content://leer"))
        val book = (cards.create(arabic, CardDraft("كتاب", "Buch")) as Saving.Saved).id
        cards.answer(book, Rating.Good)
        documents.failing += "content://voll"

        assertEquals(ReviewLogSaving.Failed, cards.exportReviews(arabic, "content://voll"))
        assertEquals(setOf("content://leer", "content://voll"), documents.discarded)
        assertEquals(ReviewLogSaving.Saved(1), cards.exportReviews(arabic, "content://protokoll"))
        assertFalse("content://protokoll" in documents.discarded)
    }

    @Test
    fun `non-vocab Teilfragen get distinct py-fsrs card_ids separated from vocab cardId times 2 plus 0 or 1`() = runBlocking {
        val languages = database.languages()
        val arabic = languages.insertLanguage(Language(name = "Arabisch"))
        val book = (cards.create(arabic, CardDraft("كتاب", "Buch", bothWays = true)) as Saving.Saved).id
        val cloze0Id = database.cards().insertPrompt(CardPrompt(cardId = book, promptKey = "cloze:0", position = 2))
        val cloze1Id = database.cards().insertPrompt(CardPrompt(cardId = book, promptKey = "cloze:1", position = 3))

        cards.answer(book, Rating.Good, promptKey = CardPrompt.FRONT)
        cards.answer(book, Rating.Hard, promptKey = CardPrompt.BACK)
        cards.answer(book, Rating.Good, promptKey = "cloze:0")
        cards.answer(book, Rating.Easy, promptKey = "cloze:0")
        cards.answer(book, Rating.Again, promptKey = "cloze:1")

        assertEquals(ReviewLogSaving.Saved(5), cards.exportReviews(arabic, "content://gemischt"))
        val answers = JSONObject(String(documents.written.getValue("content://gemischt"))).getJSONArray("abfragen")
        assertEquals(5, answers.length())

        val front = answers.getJSONObject(0)
        val back = answers.getJSONObject(1)
        val c0First = answers.getJSONObject(2)
        val c0Second = answers.getJSONObject(3)
        val c1 = answers.getJSONObject(4)

        assertEquals(book * 2, front.getLong("card_id"))
        assertFalse(front.has("teilfrage"))
        assertEquals(book * 2 + 1, back.getLong("card_id"))
        assertFalse(back.has("teilfrage"))

        assertEquals(ReviewLogExport.NON_VOCAB_CARD_ID_OFFSET + cloze0Id, c0First.getLong("card_id"))
        assertEquals(c0First.getLong("card_id"), c0Second.getLong("card_id"))
        assertEquals("cloze:0", c0First.getString("teilfrage"))
        assertEquals(ReviewLogExport.NON_VOCAB_CARD_ID_OFFSET + cloze1Id, c1.getLong("card_id"))
        assertEquals("cloze:1", c1.getString("teilfrage"))
        assertTrue(c0First.getLong("card_id") != c1.getLong("card_id"))
        assertTrue(c0First.getLong("card_id") >= ReviewLogExport.NON_VOCAB_CARD_ID_OFFSET)

        // Without promptIds map, fallback IDs are still deterministic, distinct, and separated from vocab IDs.
        val fallbackA = ReviewLogExport.cardIdOf(book, "cloze:0")
        val fallbackB = ReviewLogExport.cardIdOf(book, "cloze:1")
        assertTrue(fallbackA >= ReviewLogExport.NON_VOCAB_CARD_ID_OFFSET)
        assertTrue(fallbackB >= ReviewLogExport.NON_VOCAB_CARD_ID_OFFSET)
        assertTrue(fallbackA != fallbackB)
        assertEquals(fallbackA, ReviewLogExport.cardIdOf(book, "cloze:0"))
        assertEquals(book * 2, ReviewLogExport.cardIdOf(book, CardPrompt.FRONT))
        assertEquals(book * 2 + 1, ReviewLogExport.cardIdOf(book, CardPrompt.BACK))
    }
}
