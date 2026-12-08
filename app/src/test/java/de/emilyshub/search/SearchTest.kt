package de.emilyshub.search

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.TestClock
import de.emilyshub.data.Saving
import de.emilyshub.data.inMemoryDatabase
import de.emilyshub.inbox.Inbox
import de.emilyshub.languages.CardDraft
import de.emilyshub.languages.FakeLessonDocuments
import de.emilyshub.languages.Flashcards
import de.emilyshub.languages.Languages
import de.emilyshub.languages.LessonDraft
import de.emilyshub.languages.LessonEditing
import de.emilyshub.languages.LessonFiles
import de.emilyshub.languages.TeacherDraft
import de.emilyshub.languages.TeacherEditing
import de.emilyshub.languages.testAttachmentStore
import de.emilyshub.ledger.BookingDraft
import de.emilyshub.ledger.BookingKind
import de.emilyshub.ledger.Ledger
import de.emilyshub.ledger.saveNew
import de.emilyshub.notes.NoteDraft
import de.emilyshub.notes.Notes
import de.emilyshub.routines.Repetition
import de.emilyshub.routines.RoutineDraft
import de.emilyshub.routines.Routines
import de.emilyshub.tags.Tags
import de.emilyshub.todos.Due
import de.emilyshub.todos.Recurrence
import de.emilyshub.todos.TodoDraft
import de.emilyshub.todos.TodoEditing
import de.emilyshub.todos.Todos
import de.emilyshub.vault.Vault
import de.emilyshub.wishes.WishDraft
import de.emilyshub.wishes.Wishes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * The search over all areas (SPEC.md §8): routines, to-dos, wishes and notes at once, by their titles, descriptions,
 * the text of notes and tags, in whatever case; what is typed is a value to look for, never part of the query.
 */
@RunWith(AndroidJUnit4::class)
class SearchTest {

    private val database = inMemoryDatabase()
    private val clock = TestClock(Instant.parse("2026-10-23T05:00:00Z"), ZoneId.of("Europe/Berlin"))
    private val search = Search({ database }, Dispatchers.Unconfined)
    private val routines = Routines({ database }, clock, Dispatchers.Unconfined)
    private val todos = Todos({ database }, clock, Dispatchers.Unconfined)
    private val wishes = Wishes({ database }, clock, Dispatchers.Unconfined)
    private val notes = Notes({ database }, clock, Dispatchers.Unconfined)
    private val tags = Tags({ database }, Dispatchers.Unconfined)

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun `all areas are searched at once, by title, description, the text of notes and tags, grouped by area`() = runBlocking {
        val language = tags.create("Sprachen")
        routines.create(routine("Vokabeln", description = "Arabisch üben", tagIds = setOf(language)))
        todos.create(TodoDraft("Wörterbuch kaufen", description = "für Arabisch"))
        wishes.create(WishDraft("Kairo besuchen", tagIds = setOf(language)))
        notes.create(NoteDraft("Verben", "Präsens im Arabischen"))
        notes.create(NoteDraft("Einkauf", "Milch"))

        val found = search.find("arabisch")

        assertEquals(listOf(SearchArea.Routines, SearchArea.Todos, SearchArea.Notes), found.map { it.area })
        assertEquals(listOf("Vokabeln"), titles(found, SearchArea.Routines))
        assertEquals(listOf("Wörterbuch kaufen"), titles(found, SearchArea.Todos))
        assertEquals(emptyList<String>(), titles(found, SearchArea.Wishes))
        assertEquals(listOf("Verben"), titles(found, SearchArea.Notes))
        assertEquals(listOf("Kairo besuchen", "Vokabeln"), search.find("SPRACHEN").flatMap { it.hits }.map { it.title }.sorted())
    }

    @Test
    fun `bookings are found by their description and their category`() = runBlocking {
        val ledger = Ledger({ database }, clock, Dispatchers.Unconfined)
        val categories = ledger.categories().first()
        val food = categories.single { it.name == "Lebensmittel" }.id
        val leisure = categories.single { it.name == "Freizeit" }.id
        ledger.saveNew(BookingDraft(BookingKind.Expense, "45,30", LocalDate.parse("2026-10-03"), food, "Wocheneinkauf Bäckerei"))
        ledger.saveNew(BookingDraft(BookingKind.Expense, "8", LocalDate.parse("2026-10-04"), leisure))

        assertEquals(listOf("Wocheneinkauf Bäckerei"), titles(search.find("bäckerei"), SearchArea.Bookings))
        assertEquals(listOf("Wocheneinkauf Bäckerei"), titles(search.find("lebensmittel"), SearchArea.Bookings))
        // Without a description, by its category.
        assertEquals(listOf("Freizeit"), titles(search.find("freizeit"), SearchArea.Bookings))
    }

    @Test
    fun `umlauts are found in whatever case, and every word typed has to be there`() = runBlocking {
        notes.create(NoteDraft("Übungen", "für die Prüfung"))
        notes.create(NoteDraft("Übersicht", "Grammatik"))

        assertEquals(listOf("Übersicht", "Übungen"), titles(search.find("ÜB"), SearchArea.Notes))
        assertEquals(listOf("Übungen"), titles(search.find("übungen prüfung"), SearchArea.Notes))
        assertEquals(emptyList<String>(), titles(search.find("bar"), SearchArea.Notes))
    }

    @Test
    fun `text pasted with its umlauts in two parts is found as it reads, and so is a search typed so`() = runBlocking {
        notes.create(NoteDraft("Abfall", "Mu\u0308ll rausbringen"))
        notes.create(NoteDraft("Altglas", "Flaschen zum Container, auch die Öl\u200Bflasche"))

        assertEquals(listOf("Abfall"), titles(search.find("müll"), SearchArea.Notes))
        assertEquals(listOf("Abfall"), titles(search.find("Mu\u0308ll"), SearchArea.Notes))
        assertEquals(listOf("Altglas"), titles(search.find("ÖL"), SearchArea.Notes))
    }

    @Test
    fun `what is typed is looked for as written, wildcards and quotes too, and nothing typed finds nothing`() = runBlocking {
        notes.create(NoteDraft("Rabatt", "100% sicher"))
        notes.create(NoteDraft("Datei", "name_v2"))
        notes.create(NoteDraft("Sonstiges", "1000 Dinge, name v2"))

        assertEquals(listOf("Rabatt"), titles(search.find("100%"), SearchArea.Notes))
        assertEquals(listOf("Datei"), titles(search.find("_v"), SearchArea.Notes))
        assertEquals(emptyList<SearchGroup>(), search.find("' OR 1=1 --"))
        assertEquals(emptyList<SearchGroup>(), search.find("\\"))
        assertEquals(emptyList<SearchGroup>(), search.find("   "))
    }

    @Test
    fun `characters that print nothing are left out on saving, and a sharp s and ss are found as one another`() = runBlocking {
        notes.create(NoteDraft("Ein\u200Bkauf", "Die Ha\u00ADfer\u2060milch"))
        todos.create(TodoDraft("Straße fegen", description = "Vor dem Haus\uFEFF"))

        assertEquals(listOf("Einkauf"), titles(search.find("einkauf hafermilch"), SearchArea.Notes))
        assertEquals(listOf("Straße fegen"), titles(search.find("STRASSE"), SearchArea.Todos))
        assertEquals(listOf("Straße fegen"), titles(search.find("strasse haus"), SearchArea.Todos))
    }

    @Test
    fun `an area shows at most 50 entries, saying how many more there are`() = runBlocking {
        repeat(53) { notes.create(NoteDraft("Notiz $it")) }

        val group = search.find("notiz").single()

        assertEquals(50 to 3, group.hits.size to group.more)
    }

    @Test
    fun `of a to-do coming again only the one now is found`() = runBlocking {
        val due = Due.On(LocalDate.parse("2026-10-01"))
        val rent = todos.create(TodoDraft("Miete überweisen", due = due, recurrence = Recurrence.Monthly(1)))
        todos.markDone(rent)

        val found = search.find("miete").single().hits.single()

        assertEquals(todos.get(rent)?.nextId, found.id)
    }

    @Test
    fun `lessons are found by their note, their topics and their teacher, newest first, by language and teacher`() = runBlocking {
        val languages = Languages(
            { database }, clock, LessonFiles(Vault(testAttachmentStore(), FakeLessonDocuments(), Dispatchers.Unconfined), Dispatchers.Unconfined), Dispatchers.Unconfined,
        )
        val arabic = (languages.createLanguage("Arabisch") as Saving.Saved).id
        val amal = (languages.saveTeacher(TeacherEditing.New, TeacherDraft("Amal Straße", languageIds = setOf(arabic))) as Saving.Saved).id
        val older = lesson(languages, arabic, amal, "2026-10-01", note = "Wir übten das Präsens")
        val newer = lesson(languages, arabic, amal, "2026-10-20", topics = listOf("Zahlen bis 100"))

        assertEquals(listOf(older), search.find("präsens").lessonIds())
        assertEquals(listOf(newer), search.find("ZAHLEN").lessonIds())
        assertEquals("by the teacher, ß as ss, the newest first", listOf(newer, older), search.find("strasse").lessonIds())
        val pasted = lesson(languages, arabic, amal, "2026-10-21", note = "Mor\u200Bgen\u00ADstunde")
        assertEquals("what prints nothing is left out", listOf(pasted), search.find("morgenstunde").lessonIds())
        repeat(51) { lesson(languages, arabic, amal, "2026-09-01", note = "Wiederholung") }
        val many = search.find("wiederholung").single { it.area == SearchArea.Lessons }
        assertEquals(50 to 1, many.hits.size to many.more)
        val hit = search.find("zahlen").single().hits.single()
        assertEquals(SearchHit(newer, "Arabisch · Amal Straße", LocalDate.parse("2026-10-20")), hit)
    }

    @Test
    fun `cards are found by front, back, transcription, note and example, with their language, Arabic with or without its vowel marks`() =
        runBlocking {
            val languages = Languages(
                { database }, clock, LessonFiles(Vault(testAttachmentStore(), FakeLessonDocuments(), Dispatchers.Unconfined), Dispatchers.Unconfined), Dispatchers.Unconfined,
            )
            val cards = Flashcards({ database }, clock, FakeLessonDocuments(), Dispatchers.Unconfined)
            val arabic = (languages.createLanguage("Arabisch") as Saving.Saved).id
            val book = (cards.create(arabic, CardDraft("كِتَاب", "Buch", "kitāb", "Plural kutub", example = "هذا كِتَابٌ جديد")) as Saving.Saved).id

            assertEquals(listOf(book), search.find("كتاب").cardIds())
            assertEquals(listOf(book), search.find("buch").cardIds())
            assertEquals(listOf(book), search.find("kitāb").cardIds())
            assertEquals(listOf(book), search.find("kutub").cardIds())
            // Its Beispielsatz (#155).
            assertEquals(listOf(book), search.find("جديد").cardIds())
            assertEquals(SearchHit(book, "كِتَاب – Buch · Arabisch"), search.find("buch").single { it.area == SearchArea.Cards }.hits.single())
        }

    @Test
    fun `cards are found by their root, with or without its separators, while their language shows roots`() = runBlocking {
        val languages = Languages(
            { database }, clock, LessonFiles(Vault(testAttachmentStore(), FakeLessonDocuments(), Dispatchers.Unconfined), Dispatchers.Unconfined), Dispatchers.Unconfined,
        )
        val cards = Flashcards({ database }, clock, FakeLessonDocuments(), Dispatchers.Unconfined)
        val arabic = (languages.createLanguage("Arabisch") as Saving.Saved).id
        val hebrew = (languages.createLanguage("Hebräisch") as Saving.Saved).id
        val book = (cards.create(arabic, CardDraft("مَكْتَب", "Schreibtisch", root = "ك-ت-ب")) as Saving.Saved).id
        val lesson = (cards.create(arabic, CardDraft("دَرْس", "Unterricht", root = "drs")) as Saving.Saved).id
        cards.create(hebrew, CardDraft("ספר", "Buch", root = "s-p-r"))

        assertEquals(listOf(book), search.find("كتب").cardIds())
        assertEquals(listOf(book), search.find("ك-ت-ب").cardIds())
        assertEquals(listOf(lesson), search.find("d-r-s").cardIds())
        assertEquals(listOf(lesson), search.find("DRS").cardIds())
        // Hebrew shows no roots until chosen.
        assertTrue(search.find("spr").none { it.area == SearchArea.Cards })
        cards.setRootsShown(hebrew, true)
        assertEquals(1, search.find("s-p-r").cardIds().size)
        assertEquals(1, search.find("spr").cardIds().size)
    }

    @Test
    fun `entries of the inbox are found by their text, in an area of their own, each by its first line`() = runBlocking {
        val inbox = Inbox({ database }, clock, Dispatchers.Unconfined)
        inbox.capture("Einkaufen\nMilch und Brot")
        inbox.capture("Zahnarzt anrufen")
        todos.save(TodoEditing.New, TodoDraft(title = "Brot backen"))

        val found = search.find("brot")

        assertEquals(listOf("Einkaufen"), titles(found, SearchArea.Inbox))
        assertEquals(listOf("Brot backen"), titles(found, SearchArea.Todos))
        assertEquals(inbox.entries().first().last().id, found.single { it.area == SearchArea.Inbox }.hits.single().id)
    }

    @Test
    fun `Lernen cards are found by plaintext without cloze markup, note, source, edition, and subject name`() = runBlocking {
        val learning = de.emilyshub.learning.Learning({ database }, clock, Dispatchers.Unconfined)
        val physio = (learning.createSubject("Physiologie") as de.emilyshub.learning.SubjectSaveResult.Saved).id
        val cardId = (learning.saveCard(
            null,
            de.emilyshub.learning.LearningCardDraft(
                subjectId = physio,
                text = "Der normale arterielle pH liegt bei {{c1::7,35–7,45::Bereich}}.",
                note = "Säure-Basen-Haushalt",
                source = "Silbernagl",
                edition = "2024",
            ),
        ) as de.emilyshub.learning.CardSaveResult.Saved).id

        // Found by cloze answer text (without {{c1:: markup).
        val byAnswer = search.find("7,35")
        assertEquals(listOf(cardId), byAnswer.single { it.area == SearchArea.Learning }.hits.map { it.id })
        assertTrue(byAnswer.single { it.area == SearchArea.Learning }.hits.single().title.contains("Physiologie"))
        // Cloze syntax itself is stripped from search_text.
        assertTrue(search.find("{{c1::").none { it.area == SearchArea.Learning })
        // Found by note, source, edition, and subject name.
        assertEquals(listOf(cardId), search.find("säure-basen").single { it.area == SearchArea.Learning }.hits.map { it.id })
        assertEquals(listOf(cardId), search.find("silbernagl 2024").single { it.area == SearchArea.Learning }.hits.map { it.id })
        assertEquals(listOf(cardId), search.find("physiologie").single { it.area == SearchArea.Learning }.hits.map { it.id })
    }

    @Test
    fun `Lernen exams and Schlagwörter (card and topic) are found in global search`() = runBlocking {
        val learning = de.emilyshub.learning.Learning({ database }, clock, Dispatchers.Unconfined)
        val physio = (learning.createSubject("Physiologie") as de.emilyshub.learning.SubjectSaveResult.Saved).id
        val examId = (learning.createExam(
            physio,
            de.emilyshub.learning.LearningExamDraft("Klausur Atmung", LocalDate.parse("2026-11-15")),
        ) as de.emilyshub.learning.LearningExamSaveResult.Saved).id
        learning.setExamTaken(examId, taken = true, result = "1,7 bestanden")

        val kwTopic = (learning.createKeyword("Leitsymptom: Dyspnoe") as de.emilyshub.learning.KeywordSaveResult.Saved).id
        val kwCard = (learning.createKeyword("Kernkonzept: Diffusion") as de.emilyshub.learning.KeywordSaveResult.Saved).id
        val topicId = (learning.createTopic(physio, "Gasaustausch", examId = examId, keywordIds = setOf(kwTopic)) as de.emilyshub.learning.TopicSaveResult.Saved).id
        val cardId = (learning.saveCard(
            null,
            de.emilyshub.learning.LearningCardDraft(
                subjectId = physio,
                topicId = topicId,
                text = "O2 diffundiert durch die {{c1::Alveolarmembran}}.",
                keywordIds = setOf(kwCard),
            ),
        ) as de.emilyshub.learning.CardSaveResult.Saved).id

        // Cards found by direct card Schlagwort, inherited topic Schlagwort, and topic name.
        assertEquals(listOf(cardId), search.find("diffusion").single { it.area == SearchArea.Learning }.hits.map { it.id })
        assertEquals(listOf(cardId), search.find("dyspnoe").single { it.area == SearchArea.Learning }.hits.map { it.id })
        assertEquals(listOf(cardId), search.find("gasaustausch").single { it.area == SearchArea.Learning }.hits.map { it.id })

        // Exam found by name, result, and subject name, with date and targetId = subjectId.
        val examHits = search.find("klausur atmung").single { it.area == SearchArea.LearningExams }.hits
        assertEquals(1, examHits.size)
        assertEquals(examId, examHits.single().id)
        assertEquals(physio, examHits.single().targetId)
        assertEquals(LocalDate.parse("2026-11-15"), examHits.single().date)
        assertEquals("Physiologie · Klausur Atmung", examHits.single().title)
        assertEquals(listOf(examId), search.find("bestanden").single { it.area == SearchArea.LearningExams }.hits.map { it.id })
    }

    private fun List<SearchGroup>.cardIds() = single { it.area == SearchArea.Cards }.hits.map { it.id }

    private fun List<SearchGroup>.lessonIds() = single { it.area == SearchArea.Lessons }.hits.map { it.id }

    private suspend fun lesson(languages: Languages, language: Long, teacher: Long, date: String, note: String = "", topics: List<String> = emptyList()) =
        (languages.save(LessonEditing.New, LessonDraft(LocalDate.parse(date), "60", language, teacher, note = note, newTopics = topics)) as Saving.Saved).id

    private fun titles(found: List<SearchGroup>, area: SearchArea) = found.find { it.area == area }?.hits.orEmpty().map { it.title }

    private fun routine(name: String, description: String = "", tagIds: Set<Long> = emptySet()) =
        RoutineDraft(name, description, listOf(LocalTime.of(8, 0)), Repetition.Daily, tagIds = tagIds)
}
