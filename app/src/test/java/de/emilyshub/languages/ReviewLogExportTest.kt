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
}
