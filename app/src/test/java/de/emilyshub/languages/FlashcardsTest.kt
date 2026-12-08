package de.emilyshub.languages

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.TestClock
import de.emilyshub.data.Saving
import de.emilyshub.data.inMemoryDatabase
import de.emilyshub.vault.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * The Vokabeltrainer (SPEC.md §15; #104): cards of a language, unique by their front; the day's workload of cards due
 * and new ones up to a limit; answers planned by FSRS-6 in calendar days, kept and logged; "Nochmal" again in the round.
 */
@RunWith(AndroidJUnit4::class)
class FlashcardsTest {

    private val database = inMemoryDatabase()

    /** Thursday, 12 November 2026, 10:00 in Berlin. */
    private val clock = TestClock(Instant.parse("2026-11-12T09:00:00Z"), ZoneId.of("Europe/Berlin"))
    private val today = LocalDate.parse("2026-11-12")
    private val languages = Languages(
        { database }, clock, LessonFiles(Vault(testAttachmentStore(), FakeLessonDocuments(), Dispatchers.Unconfined), Dispatchers.Unconfined), Dispatchers.Unconfined,
    )
    private val documents = FakeLessonDocuments()
    private val cards = Flashcards({ database }, clock, documents, Dispatchers.Unconfined)

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun `a card needs its front and back, within their lengths, and no other of its language reads the same`() = runBlocking {
        val arabic = language("Arabisch")
        val italian = language("Italienisch")
        card(arabic, "Buch")

        assertEquals(Saving.Refused(setOf(CardProblem.FrontTaken)), cards.create(arabic, CardDraft(" buch ", "kitab")))
        assertEquals(Saving.Refused(setOf(CardProblem.FrontMissing, CardProblem.BackMissing)), cards.create(arabic, CardDraft(" ", "")))
        assertEquals(
            setOf(CardProblem.FrontTooLong, CardProblem.BackTooLong, CardProblem.TranscriptionTooLong, CardProblem.NoteTooLong, CardProblem.ExampleTooLong),
            CardDraft("a".repeat(201), "b".repeat(501), "c".repeat(201), "d".repeat(501), example = "e".repeat(501)).problems,
        )
        assertEquals(emptySet<CardProblem>(), CardDraft("a", "b", example = "e".repeat(500)).problems)
        assertTrue(cards.create(italian, CardDraft("Buch", "libro")) is Saving.Saved)
        val pen = card(arabic, "Stift")
        assertEquals(Saving.Refused(setOf(CardProblem.FrontTaken)), cards.save(pen, CardDraft("BUCH", "qalam")))
        assertEquals(Saving.Saved(pen), cards.save(pen, CardDraft("Stift", "qalam", transcription = "qalam")))
        assertEquals(CardDraft("Stift", "qalam", transcription = "qalam"), cards.card(pen)?.let(CardDraft::of))
    }

    @Test
    fun `an inbox entry is offered as a card to the languages not archived, the last a card was made for first`() = runBlocking {
        assertEquals(emptyList<String>(), cards.cardLanguages().first().map { it.name })
        val italian = language("Italienisch")
        val arabic = language("Arabisch")
        val turkish = language("Türkisch")
        assertEquals(listOf("Arabisch", "Italienisch", "Türkisch"), cards.cardLanguages().first().map { it.name })

        card(arabic, "kitab")
        card(turkish, "kitap")
        assertEquals(listOf("Türkisch", "Arabisch", "Italienisch"), cards.cardLanguages().first().map { it.name })

        languages.setLanguageArchived(turkish, archived = true)
        assertEquals("the last one archived, the others by name", listOf("Arabisch", "Italienisch"), cards.cardLanguages().first().map { it.name })
        languages.setLanguageArchived(arabic, archived = true)
        languages.setLanguageArchived(italian, archived = true)
        assertEquals(emptyList<String>(), cards.cardLanguages().first())
    }

    @Test
    fun `while a front is typed, the editor learns whether another card of the language has it`() = runBlocking {
        val arabic = language("Arabisch")
        val italian = language("Italienisch")
        val book = card(arabic, "Buch")

        assertTrue(cards.frontTaken(arabic, "  BUCH ", except = null))
        assertFalse("the card itself, being changed", cards.frontTaken(arabic, "Buch", except = book))
        assertFalse("another language", cards.frontTaken(italian, "Buch", except = null))
        assertFalse("nothing typed", cards.frontTaken(arabic, " ", except = null))
        assertFalse(cards.frontTaken(arabic, "Bücher", except = null))
    }

    @Test
    fun `a card's topic is one of its language, and a topic deleted leaves its cards without one`() = runBlocking {
        val arabic = language("Arabisch")
        val italian = language("Italienisch")
        val colours = topic(arabic, "Farben")
        val numbers = topic(italian, "Zahlen")

        assertEquals(Saving.Refused(setOf(CardProblem.TopicNotOffered)), cards.create(arabic, CardDraft("rot", "ahmar", topicId = numbers)))
        val red = checkNotNull((cards.create(arabic, CardDraft("rot", "ahmar", topicId = colours)) as Saving.Saved).id)
        languages.deleteTopic(colours)

        assertNull(cards.card(red)?.topicId)
    }

    @Test
    fun `the tab lists the cards by front, with their topic, when each is due and whether it is sure`() = runBlocking {
        val arabic = language("Arabisch")
        val colours = topic(arabic, "Farben")
        cards.create(arabic, CardDraft("rot", "ahmar", topicId = colours))
        card(arabic, "Buch")
        answer("Buch", Rating.Easy)

        val tab = checkNotNull(cards.tab(arabic).first())
        assertEquals(listOf("Buch", "rot"), tab.cards.map { it.card.front })
        assertEquals(listOf(null, "Farben"), tab.cards.map { it.topic?.name })
        assertEquals(today.plusDays(8), tab.cards.first().nextDue)
        assertNull(tab.cards.last().nextDue)
        assertEquals(listOf("Farben"), tab.topics.map { it.name })
        assertEquals(10, tab.newPerDay)
    }

    @Test
    fun `sure from an interval of 21 days on`() {
        val base = Card(languageId = 1, front = "a", back = "b")
        assertFalse(CardWithPrompts(base, listOf(CardPrompt(cardId = 0, promptKey = CardPrompt.FRONT, interval = 20))).sure)
        assertTrue(CardWithPrompts(base, listOf(CardPrompt(cardId = 0, promptKey = CardPrompt.FRONT, interval = 21))).sure)
        assertFalse(CardWithPrompts(base).sure)
    }

    @Test
    fun `the workload is every card due, the longest due first, and new ones up to the limit in the order made`() = runBlocking {
        val arabic = language("Arabisch")
        (1..12).forEach { card(arabic, "neu $it") }
        card(arabic, "alt")
        card(arabic, "älter")
        answer("alt", Rating.Good) // due in 2 days
        answer("älter", Rating.Hard) // due tomorrow
        assertEquals("two new asked today already", 8, workload(arabic).remaining.count { it.new })

        clock.now = berlin("2026-11-15T09:00")

        val due = workload(arabic, LocalDate.parse("2026-11-15"))
        assertEquals(listOf("älter", "alt") + (1..10).map { "neu $it" }, due.remaining.map { it.front })
    }

    @Test
    fun `the limit of new cards is the language's own, from 0 to 50`() = runBlocking {
        val arabic = language("Arabisch")
        (1..12).forEach { card(arabic, "neu $it") }

        cards.setNewPerDay(arabic, 3)
        assertEquals(3, workload(arabic).remaining.size)
        cards.setNewPerDay(arabic, 0)
        assertEquals(0, workload(arabic).remaining.size)
        cards.setNewPerDay(arabic, 80)
        assertEquals("kept within 50", 12, workload(arabic).remaining.size)
        assertEquals(50, cards.tab(arabic).first()?.newPerDay)
    }

    @Test
    fun `an answer plans the card, keeps what FSRS knows of it, and is logged`() = runBlocking {
        val arabic = language("Arabisch")
        val book = card(arabic, "Buch")

        cards.answer(book, Rating.Good)

        val saved = checkNotNull(database.cards().cardWithPrompts(book)?.prompt(CardPrompt.FRONT))
        assertEquals(2.3065, checkNotNull(saved.stability), 0.0001)
        assertEquals(2.1181, checkNotNull(saved.difficulty), 0.0001)
        assertEquals(today, saved.firstReview)
        assertEquals(today, saved.lastReview)
        assertEquals(today.plusDays(2), saved.due)
        assertEquals(2, saved.interval)
        assertEquals(listOf(clock.now to Rating.Good.grade), database.cards().reviewsOf(book).map { it.at to it.grade })
        assertEquals(emptyList<Card>(), workload(arabic).remaining)
    }

    @Test
    fun `the intervals each answer would give, under its button`() = runBlocking {
        val arabic = language("Arabisch")
        val book = card(arabic, "Buch")
        val new = checkNotNull(database.cards().card(book))

        assertEquals(mapOf(Rating.Again to 1, Rating.Hard to 1, Rating.Good to 2, Rating.Easy to 8), cards.intervals(Prompt(new)))
    }

    @Test
    fun `days count by the phone's calendar, so that 23 00 and the next morning are a day apart`() = runBlocking {
        val arabic = language("Arabisch")
        val book = card(arabic, "Buch")
        clock.now = berlin("2026-11-12T23:00")
        cards.answer(book, Rating.Hard) // due the next day
        clock.now = berlin("2026-11-13T06:30")

        val next = LocalDate.parse("2026-11-13")
        assertEquals(listOf("Buch"), workload(arabic, next).remaining.map { it.front })
        cards.answer(book, Rating.Good)

        // As C of the research has it: Schwer, then Gut a day later.
        val front = checkNotNull(database.cards().cardWithPrompts(book)?.prompt(CardPrompt.FRONT))
        assertEquals(4.5460, checkNotNull(front.stability), 0.0001)
        assertEquals(next.plusDays(5), front.due)
    }

    @Test
    fun `Nochmal brings the card again at the end of the round, as an answer of the same day`() = runBlocking {
        val arabic = language("Arabisch")
        card(arabic, "Buch")
        card(arabic, "Stift")
        var round = Round()

        assertEquals("Buch", round.current(workload(arabic))?.front)
        assertEquals(1 to 2, round.position(workload(arabic)))
        round = answerInRound(round, Rating.Again)
        assertEquals("Stift", round.current(workload(arabic))?.front)
        assertEquals(2 to 2, round.position(workload(arabic)))
        round = answerInRound(round, Rating.Good)
        assertEquals("again at the end", "Buch", round.current(workload(arabic))?.front)
        assertEquals(2 to 2, round.position(workload(arabic)))
        round = answerInRound(round, Rating.Good)

        assertNull(round.current(workload(arabic)))
        assertEquals(2, workload(arabic).doneToday.size)
        val book = database.cards().of(arabic).single { it.front == "Buch" }
        assertEquals(listOf(Rating.Again.grade, Rating.Good.grade), database.cards().reviewsOf(book.id).map { it.grade })
    }

    @Test
    fun `a round's balance counts each way asked today by its first answer that day, from the log`() = runBlocking {
        val arabic = language("Arabisch")
        val book = card(arabic, "Buch")
        val pen = card(arabic, "Stift")
        val door = both(arabic, "Tür")
        val house = card(arabic, "Haus")
        val window = card(arabic, "Fenster")
        // Yesterday's "Nochmal" is not today's.
        clock.now = berlin("2026-11-11T20:00")
        cards.answer(house, Rating.Again)
        clock.now = berlin("2026-11-12T10:00")

        cards.answer(book, Rating.Again)
        cards.answer(pen, Rating.Good)
        // Again in the round, known at last: still "Nochmal", as it was not known at first.
        cards.answer(book, Rating.Good)
        // "Nochmal" yesterday, known today.
        cards.answer(house, Rating.Easy)
        cards.answer(door, Rating.Hard, reverse = true)
        // Taken back, an answer counts no more.
        cards.answer(window, Rating.Again)?.let { cards.takeBack(it) }
        cards.answer(window, Rating.Good)

        val asked = listOf(book, pen, house, window).map { PromptKey(it, reverse = false) } + PromptKey(door, reverse = true)
        assertEquals(RoundBalance(known = 4, again = 1), cards.balance(asked, today))
        assertEquals("only the ways asked", RoundBalance(known = 1, again = 1), cards.balance(asked.take(2), today))
    }

    @Test
    fun `a card that hakt is marked on the tab, counted in the evaluation, and told to its editor, its back ticked off no more`() = runBlocking {
        val arabic = language("Arabisch")
        val door = both(arabic, "Tür")
        val book = card(arabic, "Buch")
        // Its back: known at first, then four times not.
        cards.answer(door, Rating.Good, reverse = true)
        repeat(Stuck.AGAIN_LIMIT) { cards.answer(door, Rating.Again, reverse = true) }
        repeat(Stuck.AGAIN_LIMIT) { cards.answer(book, Rating.Again) }

        assertEquals(mapOf("Buch" to false, "Tür" to true), cards.tab(arabic).first()!!.cards.associate { it.card.front to it.stuck })
        assertEquals(1, cards.summary(arabic, today).first().stuck)
        assertTrue(cards.stuck(door))
        assertFalse("its very first does not count", cards.stuck(book))

        // Its back no longer asked, what it learnt that way is gone, and so is the mark.
        cards.save(door, CardDraft("Tür", "Tür?", bothWays = false))
        assertFalse(cards.stuck(door))
        assertEquals(0, cards.summary(arabic, today).first().stuck)
    }

    @Test
    fun `the next language is the other one with the most still open today`() = runBlocking {
        val arabic = language("Arabisch")
        val italian = language("Italienisch")
        val persian = language("Persisch")
        val albanian = language("Albanisch")
        val archived = language("Türkisch")
        card(arabic, "Buch")
        repeat(2) { card(italian, "Wort $it") }
        repeat(3) { card(persian, "Wort $it") }
        repeat(3) { card(albanian, "Wort $it") }
        repeat(5) { card(archived, "Wort $it") }
        languages.setLanguageArchived(archived, true)

        assertEquals("as much open, by name", OpenLanguage(albanian, "Albanisch", 3), cards.workloads.next(arabic, today).first())
        assertEquals(OpenLanguage(persian, "Persisch", 3), cards.workloads.next(albanian, today).first())
        (workload(albanian).remaining + workload(persian).remaining).forEach { cards.answer(it.id, Rating.Good) }
        assertEquals(OpenLanguage(italian, "Italienisch", 2), cards.workloads.next(arabic, today).first())
        workload(italian).remaining.forEach { cards.answer(it.id, Rating.Good) }
        assertEquals("nothing open elsewhere", null, cards.workloads.next(arabic, today).first())
    }

    @Test
    fun `Heute offers the languages with something open today, the most open first, by name if alike`() = runBlocking {
        val arabic = language("Arabisch")
        val italian = language("Italienisch")
        val persian = language("Persisch")
        val albanian = language("Albanisch")
        val archived = language("Türkisch")
        language("Ohne Karten")
        card(arabic, "Buch")
        repeat(2) { card(italian, "Wort $it") }
        repeat(3) { card(persian, "Wort $it") }
        repeat(3) { card(albanian, "Wort $it") }
        repeat(5) { card(archived, "Wort $it") }
        languages.setLanguageArchived(archived, true)

        assertEquals(
            listOf(
                OpenLanguage(albanian, "Albanisch", 3),
                OpenLanguage(persian, "Persisch", 3),
                OpenLanguage(italian, "Italienisch", 2),
                OpenLanguage(arabic, "Arabisch", 1),
            ),
            cards.workloads.open(today).first(),
        )
        workload(arabic).remaining.forEach { cards.answer(it.id, Rating.Good) }
        assertEquals("one done is offered no more", listOf(albanian, persian, italian), cards.workloads.open(today).first().map { it.id })
        (workload(albanian).remaining + workload(persian).remaining + workload(italian).remaining).forEach { cards.answer(it.id, Rating.Good) }
        assertEquals("all done", emptyList<OpenLanguage>(), cards.workloads.open(today).first())
    }

    @Test
    fun `left after Nochmal, the card is due the next day, and Ueben goes on where it was`() = runBlocking {
        val arabic = language("Arabisch")
        card(arabic, "Buch")
        card(arabic, "Stift")
        card(arabic, "Tisch")
        answerInRound(Round(), Rating.Again)
        // The round is left; a new one begins.
        val round = Round()

        assertEquals("Stift", round.current(workload(arabic))?.front)
        assertEquals("goes on at the second", 2 to 3, round.position(workload(arabic)))
        val bookPrompt = checkNotNull(database.cards().withPromptsOf(arabic).single { it.card.front == "Buch" }.prompt(CardPrompt.FRONT))
        assertEquals(today.plusDays(1), bookPrompt.due)
        assertEquals(1, bookPrompt.interval)

        clock.now = berlin("2026-11-13T08:00")
        assertEquals(listOf("Buch"), workload(arabic, LocalDate.parse("2026-11-13")).remaining.filterNot { it.new }.map { it.front })
    }

    @Test
    fun `at midnight the workload of the new day begins`() = runBlocking {
        val arabic = language("Arabisch")
        cards.setNewPerDay(arabic, 1)
        card(arabic, "Buch")
        card(arabic, "Stift")
        clock.now = berlin("2026-11-12T23:59")
        cards.answer(database.cards().of(arabic).single { it.front == "Buch" }.id, Rating.Easy)
        assertEquals(emptyList<Card>(), workload(arabic).remaining)

        clock.now = berlin("2026-11-13T00:00")

        assertEquals(listOf("Stift"), workload(arabic, LocalDate.parse("2026-11-13")).remaining.map { it.front })
        assertEquals(0, workload(arabic, LocalDate.parse("2026-11-13")).doneToday.size)
    }

    @Test
    fun `the cards of an archived language stay, but are neither asked nor counted`() = runBlocking {
        val arabic = language("Arabisch")
        val italian = language("Italienisch")
        card(arabic, "Buch")
        card(italian, "libro")

        languages.setLanguageArchived(arabic, true)

        assertNull(cards.workloads.of(arabic, today).first())
        assertEquals(setOf(italian), cards.workloads.all(today).first().keys)
        assertEquals(listOf("Buch"), cards.tab(arabic).first()?.cards?.map { it.card.front })
    }

    @Test
    fun `a language with cards cannot be deleted, and a card deleted takes its answers along`() = runBlocking {
        val arabic = language("Arabisch")
        val book = card(arabic, "Buch")
        cards.answer(book, Rating.Good)

        assertFalse(languages.deleteLanguage(arabic))
        cards.delete(book)

        assertEquals(emptyList<CardReview>(), database.cards().reviewsOf(book))
        assertTrue(languages.deleteLanguage(arabic))
    }

    @Test
    fun `of cards to make, those whose front the language has, or an earlier one of them, are taken`() = runBlocking {
        val arabic = language("Arabisch")
        card(arabic, "Buch")

        val taken = cards.taken(arabic, listOf(CardDraft("buch", "x"), CardDraft("Stift", "y"), CardDraft("STIFT", "z"), CardDraft("Tür", "w")))

        assertEquals(listOf(true, false, true, false), taken)
    }

    @Test
    fun `cards made at once are new, with the topic chosen, and those taken are counted as skipped`() = runBlocking {
        val arabic = language("Arabisch")
        val colours = topic(arabic, "Farben")
        card(arabic, "rot")

        val made = cards.createAll(arabic, listOf(CardDraft("rot", "ahmar"), CardDraft("blau", "azraq"), CardDraft("grün", "akhdar")), colours)

        assertEquals(CardsMade(created = 2, skipped = 1), made)
        val tab = checkNotNull(cards.tab(arabic).first())
        assertEquals(listOf("blau", "grün", "rot"), tab.cards.map { it.card.front })
        assertEquals(listOf("Farben", "Farben", null), tab.cards.map { it.topic?.name })
        assertTrue(tab.cards.take(2).all { it.newAnyWay })
        assertEquals("they come with the workload", listOf("rot", "blau", "grün"), workload(arabic).remaining.map { it.front })
    }

    @Test
    fun `made at once, all or nothing, and a topic not of the language leaves them without one`() = runBlocking {
        val arabic = language("Arabisch")
        val italian = language("Italienisch")
        val numbers = topic(italian, "Zahlen")

        assertEquals(CardsMade(created = 1, skipped = 0), cards.createAll(arabic, listOf(CardDraft("eins", "wahid")), numbers))
        assertNull(database.cards().of(arabic).single().topicId)
        assertEquals(
            "one that cannot be saved makes none",
            CardsMade(created = 0, skipped = 0),
            cards.createAll(arabic, listOf(CardDraft("zwei", "ithnan"), CardDraft("", "leer")), topicId = null),
        )
        assertEquals(listOf("eins"), database.cards().of(arabic).map { it.front })
    }

    @Test
    fun `a file picked is read as cards, and kept nowhere`() = runBlocking {
        val address = documents.put("vokabeln.txt", "kitab;Buch\nqalam;Stift".toByteArray())

        val read = cards.readFile(address) as CardFile.Read

        assertEquals(listOf("kitab", "qalam"), read.cards.map { it.draft.front })
        assertEquals(CardFile.NotText, cards.readFile("content://test/missing"))
        assertEquals(CardFile.TooLarge, cards.readFile(documents.put("gross.txt", ByteArray(CardImport.FILE_MAX_BYTES + 1) { 'a'.code.toByte() })))
        assertEquals(emptyMap<String, ByteArray>(), documents.written)
    }

    @Test
    fun `each topic counts its cards and those sure, and an exam the sum of its topics`() = runBlocking {
        val arabic = language("Arabisch")
        val exam = (languages.createExam(arabic, ExamDraft("A2", LocalDate.parse("2026-12-20"))) as Saving.Saved).id
        val colours = (languages.createTopic(arabic, "Farben", exam) as Saving.Saved).id
        val numbers = (languages.createTopic(arabic, "Zahlen", exam) as Saving.Saved).id
        topic(arabic, "Leer")
        cards.create(arabic, CardDraft("rot", "ahmar", topicId = colours))
        cards.create(arabic, CardDraft("blau", "azraq", topicId = colours))
        cards.create(arabic, CardDraft("eins", "wahid", topicId = numbers))
        card(arabic, "ohne")
        makeSure("rot")

        val counts = cards.topicCounts(arabic).first()

        assertEquals(mapOf(colours to TopicCards(2, 1), numbers to TopicCards(1, 0)), counts)
        assertEquals(TopicCards(3, 1), TopicCards.sumOf(listOf(colours, numbers), counts))
        assertEquals(TopicCards(0, 0), TopicCards.sumOf(emptyList(), counts))
    }

    @Test
    fun `a topic is practised whole, those due first, then the new, then those due soonest, each once in the round`() = runBlocking {
        val arabic = language("Arabisch")
        val colours = topic(arabic, "Farben")
        listOf("rot", "blau", "grün", "gelb").forEach { cards.create(arabic, CardDraft(it, "$it?", topicId = colours)) }
        card(arabic, "anders")
        answer("rot", Rating.Easy) // due in 8 days
        answer("blau", Rating.Good) // due in 2 days
        answer("grün", Rating.Hard) // due tomorrow
        clock.now = clock.now.plus(1, ChronoUnit.DAYS)
        val today = LocalDate.parse("2026-11-13")

        val ordered = cards.practice(CardSelection.OfTopic(colours), today).first().orEmpty()
        assertEquals(listOf("grün", "gelb", "blau", "rot"), ordered.map { it.front })

        var round = Round()
        val seen = mutableListOf<String>()
        while (true) {
            val workload = Workload.ofSelection(cards.practice(CardSelection.OfTopic(colours), today).first().orEmpty(), round, today)
            val card = round.current(workload) ?: break
            seen += card.front
            cards.answer(card.id, Rating.Good, countsAsNew = false)
            round = round.answered(card, Rating.Good)
        }
        assertEquals("each once, also those not due", listOf("grün", "gelb", "blau", "rot"), seen)
    }

    @Test
    fun `an exam is practised with all the cards of its topics, in the order a topic is, taken or not, not in an archived language`() =
        runBlocking {
            val arabic = language("Arabisch")
            val exam = (languages.createExam(arabic, ExamDraft("A2", LocalDate.parse("2026-12-20"))) as Saving.Saved).id
            val other = (languages.createExam(arabic, ExamDraft("B1", LocalDate.parse("2027-06-20"))) as Saving.Saved).id
            val colours = (languages.createTopic(arabic, "Farben", examId = exam) as Saving.Saved).id
            val food = (languages.createTopic(arabic, "Essen", examId = exam) as Saving.Saved).id
            val later = (languages.createTopic(arabic, "Später", examId = other) as Saving.Saved).id
            listOf("rot" to colours, "brot" to food, "blau" to colours, "reis" to food, "fern" to later)
                .forEach { (front, topic) -> cards.create(arabic, CardDraft(front, "$front?", topicId = topic)) }
            card(arabic, "ohne Thema")
            answer("rot", Rating.Easy) // due in 8 days
            answer("brot", Rating.Hard) // due tomorrow
            answer("blau", Rating.Good) // due in 2 days
            clock.now = clock.now.plus(1, ChronoUnit.DAYS)
            val today = LocalDate.parse("2026-11-13")

            fun fronts() = runBlocking { cards.practice(CardSelection.OfExam(exam), today).first() }?.map { it.front }
            assertEquals("due, then new, then the soonest due", listOf("brot", "reis", "blau", "rot"), fronts())
            assertEquals(listOf("blau", "rot"), cards.practice(CardSelection.OfTopic(colours), today).first()?.map { it.front })

            languages.setExamTaken(exam, taken = true)
            assertEquals("taken, it is practised all the same", listOf("brot", "reis", "blau", "rot"), fronts())

            languages.setLanguageArchived(arabic, true)
            assertEquals("none in an archived language", null, fronts())
            languages.setLanguageArchived(arabic, false)
            languages.deleteExam(exam)
            assertEquals("none once the exam is gone", null, fronts())
        }

    @Test
    fun `a card asked early grows little, and a new one practised in its topic does not count against the new cards of the day`() =
        runBlocking {
            val arabic = language("Arabisch")
            val colours = topic(arabic, "Farben")
            cards.setNewPerDay(arabic, 1)
            cards.create(arabic, CardDraft("rot", "ahmar", topicId = colours))
            card(arabic, "neu")
            answer("rot", Rating.Good) // due in 2 days, through the daily workload, so it counts
            assertEquals(emptyList<Card>(), workload(arabic).remaining)

            // As D of the research has it: Gut, then Gut one day later, early.
            clock.now = clock.now.plus(1, ChronoUnit.DAYS)
            cards.create(arabic, CardDraft("blau", "azraq", topicId = colours))
            cards.answer(database.cards().of(arabic).single { it.front == "blau" }.id, Rating.Good, countsAsNew = false)
            val red = database.cards().withPromptsOf(arabic).single { it.card.front == "rot" }
            val redMemory = checkNotNull(red.prompt(CardPrompt.FRONT)).memory
            cards.answer(red.id, Rating.Good, countsAsNew = false)

            // Asked a day early, as FSRS-6 reckons it: less than on the day it was due.
            val early = Fsrs.review(redMemory, 1, Rating.Good).memory.stability
            assertEquals(early, checkNotNull(database.cards().cardWithPrompts(red.id)?.prompt(CardPrompt.FRONT)?.stability), 0.0001)
            assertTrue(early < Fsrs.review(redMemory, 2, Rating.Good).memory.stability)
            assertEquals("blau counts not, so neu is still the one new today", listOf("neu"), workload(arabic, LocalDate.parse("2026-11-13")).remaining.map { it.front })
        }

    @Test
    fun `a new card first asked in its topic never counts against the new cards of a day, also once due`() = runBlocking {
        val arabic = language("Arabisch")
        val colours = topic(arabic, "Farben")
        cards.setNewPerDay(arabic, 1)
        cards.create(arabic, CardDraft("rot", "ahmar", topicId = colours))
        card(arabic, "neu 1")
        card(arabic, "neu 2")
        val red = database.cards().of(arabic).single { it.front == "rot" }.id
        cards.answer(red, Rating.Hard, countsAsNew = false) // due tomorrow
        clock.now = clock.now.plus(1, ChronoUnit.DAYS)
        val tomorrow = LocalDate.parse("2026-11-13")
        cards.answer(red, Rating.Good) // in the day's workload now

        assertEquals("still one new card that day", listOf("neu 1"), workload(arabic, tomorrow).remaining.map { it.front })
    }

    @Test
    fun `a topic practised goes on where it was, those asked today counting as asked`() = runBlocking {
        val arabic = language("Arabisch")
        val colours = topic(arabic, "Farben")
        listOf("rot", "blau", "grün").forEach { cards.create(arabic, CardDraft(it, "$it?", topicId = colours)) }
        val first = checkNotNull(cards.practice(CardSelection.OfTopic(colours), today).first()).first()
        cards.answer(first.id, Rating.Good, countsAsNew = false)

        // Left, and taken up again.
        val workload = Workload.ofSelection(cards.practice(CardSelection.OfTopic(colours), today).first().orEmpty(), Round(), today)

        assertEquals(listOf("blau", "grün"), workload.remaining.map { it.front })
        assertEquals(2 to 3, Round().position(workload))
    }

    @Test
    fun `practising a topic only once, the day's practice is the first no more`() = runBlocking {
        val arabic = language("Arabisch")
        val colours = topic(arabic, "Farben")
        cards.create(arabic, CardDraft("rot", "ahmar", topicId = colours))
        card(arabic, "neu")
        cards.answer(database.cards().of(arabic).single { it.front == "rot" }.id, Rating.Good, countsAsNew = false)
        clock.now = clock.now.plus(1, ChronoUnit.DAYS)

        assertFalse(workload(arabic, LocalDate.parse("2026-11-13")).firstTime)
    }

    @Test
    fun `the cards of the tab are searched in all their fields, Arabic with or without vowel marks`() {
        val row = CardRow(Card(languageId = 1, front = "كِتَاب", back = "Buch", transcription = "kitāb", note = "Plural kutub", example = "هذا كِتَابٌ جديد"), topic = null)

        listOf("كتاب", "buch", "KITĀB", "kutub", "plural kut", "جديد", "").forEach { assertTrue(it, row.matches(it)) }
        listOf("Stift", "buch stift").forEach { assertFalse(it, row.matches(it)) }
    }

    @Test
    fun `the evaluation counts the language's cards, those sure, and those due today`() = runBlocking {
        val arabic = language("Arabisch")
        card(arabic, "kitab")
        card(arabic, "qalam")
        card(arabic, "bab")
        makeSure("kitab")
        val now = clock.now.atZone(clock.zone).toLocalDate()

        val summary = cards.summary(arabic, now).first()
        assertEquals("the two new ones due", listOf(3, 1, 2, 0), with(summary) { listOf(total, sure, dueToday, stuck) })
        assertEquals("the sure one is due later", DuePreview(tomorrow = 0, nextWeek = 0), summary.preview)
        languages.setLanguageArchived(arabic, true)
        assertEquals("no preview for an archived language", null, cards.summary(arabic, now).first().preview)
    }

    @Test
    fun `a card asked both ways comes from its front first and from its back the next day, never both on one day`() = runBlocking {
        val arabic = language("Arabisch")
        val book = both(arabic, "Buch")

        assertEquals(listOf(book to false), workload(arabic).remaining.map { it.id to it.reverse })
        cards.answer(book, Rating.Good) // due in 2 days from its front
        assertEquals("not from its back the same day", emptyList<Prompt>(), workload(arabic).remaining)

        clock.now = berlin("2026-11-13T10:00")
        val tomorrow = LocalDate.parse("2026-11-13")
        assertEquals(listOf(book to true), workload(arabic, tomorrow).remaining.map { it.id to it.reverse })
        cards.answer(book, Rating.Good, reverse = true) // due in 2 days from its back

        val saved = checkNotNull(database.cards().cardWithPrompts(book))
        assertEquals(LocalDate.parse("2026-11-14"), saved.prompt(CardPrompt.FRONT)?.due)
        assertEquals("planned on its own", LocalDate.parse("2026-11-15"), saved.prompt(CardPrompt.BACK)?.due)
        assertEquals(tomorrow, saved.prompt(CardPrompt.BACK)?.firstReview)
        assertEquals(listOf(false, true), database.cards().reviewsOf(book).map { it.reverse })
        assertEquals(LocalDate.parse("2026-11-14"), cards.tab(arabic).first()!!.cards.single().nextDue)
    }

    @Test
    fun `the back of a card counts as a new card of the day, and of two due on one day only one comes`() = runBlocking {
        val arabic = language("Arabisch")
        cards.setNewPerDay(arabic, 1)
        val book = both(arabic, "Buch")
        card(arabic, "Stift")
        cards.answer(book, Rating.Hard) // due tomorrow from its front

        clock.now = berlin("2026-11-13T10:00")
        val tomorrow = LocalDate.parse("2026-11-13")
        // Due from its front, so its back waits; the one new card of the day is Stift.
        assertEquals(listOf("Buch" to false, "Stift" to false), workload(arabic, tomorrow).remaining.map { it.front to it.reverse })
        cards.answer(book, Rating.Hard) // due the next day again

        clock.now = berlin("2026-11-14T10:00")
        val third = LocalDate.parse("2026-11-14")
        // Not due from its front; its back new, taking the one new card of the day before Stift.
        assertEquals(listOf("Buch" to true), workload(arabic, third).remaining.map { it.front to it.reverse })
        cards.answer(book, Rating.Hard, reverse = true)

        // Due both ways on one day: from its front only, its back the next day.
        val prompts = database.cards().promptsOf(book)
        prompts.forEach { database.cards().updatePrompt(it.copy(due = LocalDate.parse("2026-11-20"))) }
        clock.now = berlin("2026-11-20T10:00")
        val later = LocalDate.parse("2026-11-20")
        assertEquals(listOf("Buch" to false, "Stift" to false), workload(arabic, later).remaining.map { it.front to it.reverse })
    }

    @Test
    fun `the workload counts what is due and what is new apart, each way of a card for itself`() = runBlocking {
        val arabic = language("Arabisch")
        val pen = both(arabic, "Stift")
        val book = both(arabic, "Buch")
        card(arabic, "Tür")
        both(arabic, "Haus")
        cards.answer(pen, Rating.Hard) // due tomorrow from its front
        cards.answer(book, Rating.Good) // due in 2 days from its front

        clock.now = berlin("2026-11-13T10:00")
        val tomorrow = LocalDate.parse("2026-11-13")
        // Stift due from its front, so its back waits; Buch new from its back, Tür and Haus from their front.
        val workload = workload(arabic, tomorrow)
        assertEquals(listOf("Stift" to false, "Buch" to true, "Tür" to false, "Haus" to false), workload.remaining.map { it.front to it.reverse })
        assertEquals(1 to 3, workload.dueCount to workload.newCount)

        cards.answer(pen, Rating.Good)
        cards.answer(book, Rating.Good, reverse = true)
        assertEquals("only what is still open", 0 to 2, workload(arabic, tomorrow).let { it.dueCount to it.newCount })
    }

    @Test
    fun `an answer taken back plans the card as it was and deletes just its entry in the log`() = runBlocking {
        val arabic = language("Arabisch")
        val book = card(arabic, "Buch")
        cards.answer(book, Rating.Hard) // due tomorrow
        val before = checkNotNull(database.cards().cardWithPrompts(book))

        clock.now = berlin("2026-11-13T10:00")
        val answered = checkNotNull(cards.answer(book, Rating.Easy))
        cards.takeBack(answered)

        assertEquals(before, database.cards().cardWithPrompts(book))
        assertEquals(1, database.cards().reviewsOf(book).size)
        assertEquals("due again", listOf("Buch"), workload(arabic, LocalDate.parse("2026-11-13")).remaining.map { it.front })
    }

    @Test
    fun `a new card's answer taken back makes it new again, not counting against the new cards of the day`() = runBlocking {
        val arabic = language("Arabisch")
        cards.setNewPerDay(arabic, 1)
        val book = card(arabic, "Buch")
        card(arabic, "Stift")
        val answered = checkNotNull(cards.answer(book, Rating.Good))
        assertEquals("the one new card of the day asked", emptyList<Prompt>(), workload(arabic).remaining)

        cards.takeBack(answered)

        val saved = checkNotNull(database.cards().cardWithPrompts(book)?.prompt(CardPrompt.FRONT))
        assertTrue(saved.new)
        assertNull(saved.firstReview)
        assertEquals(listOf("Buch"), workload(arabic).remaining.map { it.front })
        assertEquals(emptyList<CardReview>(), database.cards().reviewsOf(book))
    }

    @Test
    fun `an answer to a card's back taken back leaves its front as it was`() = runBlocking {
        val arabic = language("Arabisch")
        val book = both(arabic, "Buch")
        cards.answer(book, Rating.Good) // its front, due in 2 days
        val front = checkNotNull(database.cards().cardWithPrompts(book))

        clock.now = berlin("2026-11-13T10:00")
        val answered = checkNotNull(cards.answer(book, Rating.Good, reverse = true))
        cards.takeBack(answered)

        assertEquals(front, database.cards().cardWithPrompts(book))
        assertEquals(listOf(false), database.cards().reviewsOf(book).map { it.reverse })
    }

    @Test
    fun `a topic practised asks a card one way a day`() = runBlocking {
        val arabic = language("Arabisch")
        val colours = topic(arabic, "Farben")
        cards.create(arabic, CardDraft("rot", "ahmar", topicId = colours, bothWays = true))

        var round = Round()
        val seen = mutableListOf<Pair<String, Boolean>>()
        while (true) {
            val workload = Workload.ofSelection(cards.practice(CardSelection.OfTopic(colours), today).first().orEmpty(), round, today)
            val prompt = round.current(workload) ?: break
            seen += prompt.question to prompt.reverse
            cards.answer(prompt.id, Rating.Good, countsAsNew = false, reverse = prompt.reverse)
            round = round.answered(prompt, Rating.Good)
        }
        assertEquals(listOf("rot" to false), seen)

        clock.now = berlin("2026-11-13T10:00")
        val tomorrow = LocalDate.parse("2026-11-13")
        val next = Round().current(Workload.ofSelection(cards.practice(CardSelection.OfTopic(colours), tomorrow).first().orEmpty(), Round(), tomorrow))
        assertEquals("ahmar" to true, next?.question to next?.reverse)
        assertEquals("rot", next?.answer)
    }

    @Test
    fun `a card asked both ways is sure only both ways, and ticked off its back is forgotten`() = runBlocking {
        val base = Card(languageId = 1, front = "a", back = "b", bothWays = true)
        val frontSure = CardPrompt(cardId = 0, promptKey = CardPrompt.FRONT, position = 0, interval = 30)
        val backSure = CardPrompt(cardId = 0, promptKey = CardPrompt.BACK, position = 1, interval = 30)
        assertTrue(CardWithPrompts(base, listOf(frontSure, backSure)).sure)
        assertFalse(CardWithPrompts(base, listOf(frontSure, backSure.copy(interval = 20))).sure)
        assertFalse(CardWithPrompts(base, listOf(frontSure, backSure.copy(interval = null))).sure)
        assertTrue(CardWithPrompts(base.copy(bothWays = false), listOf(frontSure)).sure)

        val arabic = language("Arabisch")
        val book = both(arabic, "Buch")
        val prompts = database.cards().promptsOf(book)
        database.cards().updatePrompt(prompts.single { !it.isReverse }.copy(interval = 30))
        database.cards().updatePrompt(prompts.single { it.isReverse }.copy(interval = 10, due = today))
        assertEquals(0, database.cards().sureCount(arabic))
        assertEquals(Saving.Saved(book), cards.save(book, CardDraft("Buch", "Buch?", bothWays = false)))
        val saved = checkNotNull(database.cards().cardWithPrompts(book))
        assertFalse(saved.card.bothWays)
        assertNull(saved.prompt(CardPrompt.BACK))
        assertEquals(30, saved.prompt(CardPrompt.FRONT)?.interval)
        assertEquals(1, database.cards().sureCount(arabic))
    }

    @Test
    fun `ticking off a card's back forgets its answers that way and may do the day's workload`() = runBlocking {
        val done = mutableListOf<Long>()
        val told = Flashcards({ database }, clock, documents, Dispatchers.Unconfined, Workloads({ database }, clock, Dispatchers.Unconfined, onDone = { done += it }))
        val arabic = language("Arabisch")
        val book = both(arabic, "Buch")
        told.answer(book, Rating.Good)
        clock.now = berlin("2026-11-13T10:00")
        told.answer(book, Rating.Good, reverse = true)
        assertEquals(listOf(false, true), database.cards().reviewsOf(book).map { it.reverse })

        // The next day its back is due, and nothing else.
        val prompts = database.cards().promptsOf(book)
        database.cards().updatePrompt(prompts.single { !it.isReverse }.copy(due = LocalDate.parse("2026-11-20")))
        database.cards().updatePrompt(prompts.single { it.isReverse }.copy(due = LocalDate.parse("2026-11-14")))
        clock.now = berlin("2026-11-14T10:00")
        assertEquals(listOf(true), workload(arabic, LocalDate.parse("2026-11-14")).remaining.map { it.reverse })

        // Each answer before did its day's workload.
        done.clear()
        told.save(book, CardDraft("Buch", "Buch?", bothWays = false))
        assertEquals(listOf(false), database.cards().reviewsOf(book).map { it.reverse })
        assertEquals("the workload is done with it", listOf(arabic), done)
    }

    @Test
    fun `cards made many at once are asked both ways if ticked`() = runBlocking {
        val arabic = language("Arabisch")
        cards.createAll(arabic, listOf(CardDraft("rot", "ahmar"), CardDraft("blau", "azraq")), topicId = null, bothWays = true)
        assertEquals(listOf(true, true), database.cards().of(arabic).map { it.bothWays })
    }

    /** Asks the card [front] until it is sure, the days going by as it is due. */
    private suspend fun makeSure(front: String) {
        repeat(5) {
            val card = database.cards().observeAllWithPrompts().first().single { it.card.front == front }
            if (card.sure) return
            card.nextDue?.let { due -> clock.now = due.atTime(10, 0).atZone(clock.zone).toInstant() }
            cards.answer(card.id, Rating.Easy)
        }
    }

    private suspend fun answer(front: String, rating: Rating) =
        cards.answer(database.cards().of(languageOf(front)).single { it.front == front }.id, rating)

    private suspend fun languageOf(front: String) = database.cards().observeAll().first().single { it.front == front }.languageId

    /** Answers the card the [round] shows of the only language, and returns the round after it. */
    private suspend fun answerInRound(round: Round, rating: Rating): Round {
        val language = database.languages().languages().first { !it.archived }.id
        val card = checkNotNull(round.current(workload(language)))
        cards.answer(card.id, rating, reverse = card.reverse)
        return round.answered(card, rating)
    }

    private suspend fun workload(languageId: Long, on: LocalDate = today): Workload = checkNotNull(cards.workloads.of(languageId, on).first())

    private suspend fun language(name: String) = (languages.createLanguage(name) as Saving.Saved).id

    private suspend fun topic(languageId: Long, name: String) = (languages.createTopic(languageId, name) as Saving.Saved).id

    private suspend fun card(languageId: Long, front: String) = (cards.create(languageId, CardDraft(front, "$front?")) as Saving.Saved).id

    private suspend fun both(languageId: Long, front: String) = (cards.create(languageId, CardDraft(front, "$front?", bothWays = true)) as Saving.Saved).id

    private fun berlin(time: String): Instant = LocalDateTime.parse(time).atZone(clock.zone).toInstant()
}
