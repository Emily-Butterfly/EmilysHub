package de.emilyshub.languages

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.emilyshub.TestApplication
import de.emilyshub.backup.Backup
import de.emilyshub.data.HubDatabase
import de.emilyshub.data.Saving
import de.emilyshub.learningcore.Demand
import de.emilyshub.learningcore.DemandFilter
import de.emilyshub.learningcore.RoundOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Domain and backup tests for optional Sprachen sentence-order Teilfragen derived from `Card.example` (#204).
 */
@RunWith(RobolectricTestRunner::class)
class SentenceOrderTest {

    private lateinit var app: TestApplication
    private lateinit var db: HubDatabase
    private lateinit var flashcards: Flashcards
    private var langId: Long = 0
    private val zone = ZoneId.of("Europe/Berlin")
    private val today = LocalDate.of(2026, 10, 23)
    private val clock = Clock.fixed(Instant.parse("2026-10-23T08:00:00Z"), zone)

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        db = app.database
        flashcards = Flashcards(
            database = { db },
            clock = clock,
            documents = FakeLessonDocuments(),
            io = Dispatchers.Unconfined,
        )
        langId = runBlocking { db.languages().insertLanguage(Language(name = "Arabisch")) }
    }

    @After
    fun tearDown() {
        // TestApplication manages the shared in-memory DB across test lifecycle
    }

    @Test
    fun `enabling orderExample adds order Teilfrage derived from example with Easy demand without duplicating text`() = runBlocking {
        val saved = flashcards.create(
            langId,
            CardDraft(
                front = "كَتَبَ",
                back = "er schrieb",
                example = "كَتَبَ الطَّالِبُ الدَّرْسَ",
                orderExample = true,
            ),
        )
        assertTrue(saved is Saving.Saved)
        val cardId = (saved as Saving.Saved).id

        val withPrompts = checkNotNull(db.cards().cardWithPrompts(cardId))
        assertTrue(withPrompts.hasOrderPrompt)
        assertEquals(listOf(CardPrompt.FRONT, CardPrompt.ORDER), withPrompts.subquestions.map { it.promptKey })

        val orderPrompt = checkNotNull(withPrompts.prompt(CardPrompt.ORDER))
        assertTrue(orderPrompt.isOrder)
        assertEquals(Demand.Easy, orderPrompt.demand)
        assertEquals(listOf("كَتَبَ", "الطَّالِبُ", "الدَّرْسَ"), orderPrompt.sequenceCard?.steps)
        assertEquals("er schrieb", orderPrompt.question)
        assertEquals("كَتَبَ الطَّالِبُ الدَّرْسَ", orderPrompt.answer)

        // EasyOnly round filter picks the Easy sentence-order prompt over the Medium vocab front prompt
        val selection = Workload.ofSelection(withPrompts.prompts, Round(), today)
        val easyRound = PracticeRound(options = RoundOptions(demandFilter = DemandFilter.EasyOnly))
        assertEquals(CardPrompt.ORDER, easyRound.shown(selection)?.promptKey)
    }

    @Test
    fun `clearing example or disabling orderExample removes order prompt while keeping front FSRS plan`() = runBlocking {
        val cardId = (flashcards.create(
            langId,
            CardDraft(
                front = "Buch",
                back = "book",
                example = "Ich lese ein Buch.",
                orderExample = true,
            ),
        ) as Saving.Saved).id
        flashcards.answer(cardId, Rating.Good, promptKey = CardPrompt.FRONT)
        val frontDue = checkNotNull(db.cards().cardWithPrompts(cardId)?.prompt(CardPrompt.FRONT)?.due)

        // Clearing example disables order prompt cleanly
        flashcards.save(
            cardId,
            CardDraft(
                front = "Buch",
                back = "book",
                example = "",
                orderExample = true,
            ),
        )
        val after = checkNotNull(db.cards().cardWithPrompts(cardId))
        assertFalse(after.hasOrderPrompt)
        assertEquals(listOf(CardPrompt.FRONT), after.subquestions.map { it.promptKey })
        assertEquals(frontDue, after.prompt(CardPrompt.FRONT)?.due)
    }

    @Test
    fun `order Teilfrage survives backup round-trip`() = runBlocking {
        val cardId = (flashcards.create(
            langId,
            CardDraft(
                front = "Haus",
                back = "house",
                example = "Das Haus ist groß.",
                orderExample = true,
            ),
        ) as Saving.Saved).id
        flashcards.answer(cardId, Rating.Good, promptKey = CardPrompt.ORDER)
        val orderDue = checkNotNull(db.cards().cardWithPrompts(cardId)?.prompt(CardPrompt.ORDER)?.due)

        app.backups.setPassword("test-passphrase-1234")
        val bytes = ByteArrayOutputStream().also { out -> app.backups.export { out } }.toByteArray()
        db.cards().delete(cardId)
        assertEquals(null, db.cards().cardWithPrompts(cardId))

        val opened = app.backups.open({ ByteArrayInputStream(bytes) }, "test-passphrase-1234") as Backup
        app.backups.restore(opened)
        val restored = checkNotNull(db.cards().cardWithPrompts(cardId))
        assertTrue(restored.hasOrderPrompt)
        assertEquals(orderDue, restored.prompt(CardPrompt.ORDER)?.due)
        assertEquals(listOf("Das", "Haus", "ist", "groß."), restored.prompt(CardPrompt.ORDER)?.sequenceCard?.steps)
    }
}
