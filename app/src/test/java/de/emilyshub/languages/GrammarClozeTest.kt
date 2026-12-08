package de.emilyshub.languages

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.emilyshub.data.HubDatabase
import de.emilyshub.data.Saving
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Integration tests for Sprachen grammar cloze cards, Teilfragen in `card_prompts`, Lerndatei sync, and listening
 * target-language settings (#203).
 */
@RunWith(RobolectricTestRunner::class)
class GrammarClozeTest {

    private lateinit var database: HubDatabase
    private lateinit var flashcards: Flashcards
    private var arabicId: Long = 0
    private val zone = ZoneId.of("Europe/Berlin")
    private val today = LocalDate.of(2026, 10, 23)
    private val clock = Clock.fixed(Instant.parse("2026-10-23T08:00:00Z"), zone)

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), HubDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        flashcards = Flashcards(
            database = { database },
            clock = clock,
            documents = FakeLessonDocuments(),
            io = Dispatchers.Unconfined,
        )
        arabicId = runBlocking { database.languages().insertLanguage(Language(name = "Arabisch")) }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `creating a cloze card creates one Teilfrage per blank and schedules them independently`() = runBlocking {
        val saved = flashcards.create(
            arabicId,
            CardDraft(
                front = "قَرَأَ الطَّالِبُ {{c1::الكِتَابَ::Akkusativ}} فِي {{c2::المَكْتَبَةِ::Genitiv}}",
                back = "Direktes Objekt im Akkusativ (-a), nach Präposition فِي im Genitiv (-i).",
                kind = CardKind.Cloze,
                strictMarks = true,
                answerChips = "-u / -a / -i / -un / -an / -in",
            ),
        )
        assertTrue(saved is Saving.Saved)
        val cardId = (saved as Saving.Saved).id

        val withPrompts = checkNotNull(database.cards().cardWithPrompts(cardId))
        assertEquals(CardKind.Cloze, withPrompts.card.kind)
        assertTrue(withPrompts.card.strictMarks)
        assertEquals("-u / -a / -i / -un / -an / -in", withPrompts.card.answerChips)
        assertEquals(listOf("c1", "c2"), withPrompts.subquestions.map { it.promptKey })

        // Geschwister-Regel: at most one new Teilfrage per card per day -> c1 today, c2 tomorrow
        val workload = checkNotNull(flashcards.workloads.of(arabicId, today).first())
        assertEquals(listOf("c1"), workload.remaining.map { it.promptKey })
        assertEquals("قَرَأَ الطَّالِبُ [Akkusativ] فِي المَكْتَبَةِ", workload.remaining.single().question)
        assertEquals("الكِتَابَ", workload.remaining.single().answer)

        // Answer c1 only -> c1 is scheduled, c2 remains new and enters tomorrow's workload
        flashcards.answer(cardId, Rating.Good, promptKey = "c1")
        val after = checkNotNull(database.cards().cardWithPrompts(cardId))
        assertNotNull(after.prompt("c1")?.due)
        assertEquals(null, after.prompt("c2")?.due)
        assertTrue(checkNotNull(flashcards.workloads.of(arabicId, today).first()).remaining.isEmpty())
        val tomorrow = checkNotNull(flashcards.workloads.of(arabicId, today.plusDays(1)).first()).remaining
        assertEquals(listOf("c2"), tomorrow.map { it.promptKey })
        assertEquals("قَرَأَ الطَّالِبُ الكِتَابَ فِي [Genitiv]", tomorrow.single().question)
        assertEquals("المَكْتَبَةِ", tomorrow.single().answer)
    }

    @Test
    fun `editing a cloze card preserves FSRS state on kept blanks and adds or removes changed blanks`() = runBlocking {
        val cardId = (flashcards.create(
            arabicId,
            CardDraft(
                front = "{{c1::أَنَا}} أَقْرَأُ {{c2::الكِتَابَ}}",
                back = "Regel",
                kind = CardKind.Cloze,
                strictMarks = true,
            ),
        ) as Saving.Saved).id
        flashcards.answer(cardId, Rating.Good, promptKey = "c1")
        val c1Before = checkNotNull(database.cards().cardWithPrompts(cardId)?.prompt("c1"))
        assertNotNull(c1Before.due)

        val edited = flashcards.save(
            cardId,
            CardDraft(
                front = "{{c1::أَنَا}} أَقْرَأُ الكِتَابَ {{c3::الجَدِيدَ}}",
                back = "Aktualisierte Regel",
                kind = CardKind.Cloze,
                strictMarks = true,
                answerChips = "-u / -a / -i",
            ),
        )
        assertTrue(edited is Saving.Saved)

        val after = checkNotNull(database.cards().cardWithPrompts(cardId))
        assertEquals(listOf("c1", "c3"), after.prompts.map { it.promptKey })
        assertEquals(c1Before.due, after.prompt("c1")?.due)
        assertEquals(c1Before.stability, after.prompt("c1")?.stability)
        assertEquals(null, after.prompt("c3")?.due)
    }

    @Test
    fun `cloze draft requires at least one blank and allows empty rule back`() {
        val missingBlank = CardDraft(front = "Nur Text ohne Lücke", back = "", kind = CardKind.Cloze)
        assertEquals(setOf(CardProblem.ClozeBlanksMissing), missingBlank.problems)

        val validWithoutBack = CardDraft(front = "هٰذَا {{c1::كِتَابٌ}}", back = "", kind = CardKind.Cloze, strictMarks = true)
        assertEquals(emptySet<CardProblem>(), validWithoutBack.problems)
    }

    @Test
    fun `Lerndatei sync reads, creates, and updates cloze cards with chips and strict marks while keeping FSRS`() = runBlocking {
        val initialJson = """
            {
              "karten": [
                {
                  "id": "gram-001",
                  "typ": "lueckentext",
                  "text": "ذَهَبَ الطَّالِبُ {{c1::إِلَى}} {{c2::المَدْرَسَةِ}}",
                  "regel": "Nach Präposition إِلَى steht der Genitiv.",
                  "thema": "Kasus & Präpositionen",
                  "chips": ["-u", "-a", "-i", "-un", "-an", "-in"]
                }
              ]
            }
        """.trimIndent()
        val parsed = VocabFiles.read(initialJson.toByteArray())
        assertTrue(parsed is VocabFile.Read)
        val vocabs = (parsed as VocabFile.Read).vocabs
        assertEquals(1, vocabs.size)
        assertEquals(CardKind.Cloze, vocabs.single().kind)
        assertTrue(vocabs.single().strictMarks)
        assertEquals("-u / -a / -i / -un / -an / -in", vocabs.single().answerChips)

        val taken = flashcards.takeOver(arabicId, vocabs, leftOut = emptySet(), bothWays = true)
        assertEquals(1, taken.created)
        val created = database.cards().withPromptsOf(arabicId).single()
        assertEquals(CardKind.Cloze, created.card.kind)
        assertFalse(created.card.bothWays)
        assertTrue(created.card.strictMarks)
        assertEquals(listOf("c1", "c2"), created.prompts.map { it.promptKey })

        // Answer c1, then re-sync an updated Lerndatei adding c3 and changing strict_marks
        flashcards.answer(created.id, Rating.Good, promptKey = "c1")
        val c1Due = checkNotNull(database.cards().cardWithPrompts(created.id)?.prompt("c1")?.due)

        val updatedJson = """
            {
              "karten": [
                {
                  "id": "gram-001",
                  "typ": "lueckentext",
                  "text": "ذَهَبَ الطَّالِبُ {{c1::إِلَى}} {{c2::المَدْرَسَةِ}} {{c3::الكَبِيرَةِ}}",
                  "regel": "Präposition + Genitiv + Kongruenz des Adjektivs.",
                  "thema": "Kasus & Präpositionen",
                  "vokalzeichen_streng": true,
                  "chips": "ـُ / ـَ / ـِ"
                }
              ]
            }
        """.trimIndent()
        val updatedVocabs = (VocabFiles.read(updatedJson.toByteArray()) as VocabFile.Read).vocabs
        val taken2 = flashcards.takeOver(arabicId, updatedVocabs, leftOut = emptySet(), bothWays = true)
        assertEquals(0, taken2.created)
        assertEquals(1, taken2.changed)

        val afterSync = database.cards().withPromptsOf(arabicId).single()
        assertEquals(listOf("c1", "c2", "c3"), afterSync.prompts.map { it.promptKey })
        assertEquals(c1Due, afterSync.prompt("c1")?.due)
        assertEquals("ـُ / ـَ / ـِ", afterSync.card.answerChips)
    }

    @Test
    fun `listening input settings update answering flow and VowelMarksHidden leaves cloze intact`() = runBlocking {
        flashcards.setListening(arabicId, listening = true)
        flashcards.setListeningInput(arabicId, target = true, strictMarks = true)
        val ans = flashcards.answering(arabicId).first()
        assertTrue(ans.listening)
        assertTrue(ans.listeningTarget)
        assertTrue(ans.listeningStrictMarks)

        // Turning target off also resets strictMarks
        flashcards.setListeningInput(arabicId, target = false, strictMarks = true)
        val ansOff = flashcards.answering(arabicId).first()
        assertFalse(ansOff.listeningTarget)
        assertFalse(ansOff.listeningStrictMarks)

        // VowelMarksHidden never strips vowel marks from a cloze prompt
        val clozeCard = Card(id = 1, languageId = arabicId, front = "قَرَأَ {{c1::الكِتَابَ}}", back = "", kind = CardKind.Cloze)
        val prompt = Prompt(clozeCard, CardPrompt(cardId = 1, promptKey = "c1", position = 0))
        assertFalse(VowelMarksHidden.Always.hides(prompt))
        assertEquals("قَرَأَ [...]", VowelMarksHidden.Always.question(prompt, uncovered = false))
    }
}
