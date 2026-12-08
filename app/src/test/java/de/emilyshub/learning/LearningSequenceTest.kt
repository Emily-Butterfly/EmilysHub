package de.emilyshub.learning

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.emilyshub.TestApplication
import de.emilyshub.backup.Backup
import de.emilyshub.data.HubDatabase
import de.emilyshub.learningcore.Demand
import de.emilyshub.learningcore.Rating
import de.emilyshub.learningcore.SequenceCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/**
 * Domain, sync, search, and backup tests for Reihenfolge cards in **Lernen** (#204).
 */
@RunWith(RobolectricTestRunner::class)
class LearningSequenceTest {

    private lateinit var app: TestApplication
    private lateinit var db: HubDatabase
    private lateinit var learning: Learning
    private val zone = ZoneId.of("Europe/Berlin")
    private val clock = Clock.fixed(Instant.parse("2026-10-23T08:00:00Z"), zone)

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        db = app.database
        learning = Learning(
            database = { db },
            clock = clock,
            io = Dispatchers.Unconfined,
        )
    }

    @After
    fun tearDown() {
        // TestApplication manages the shared in-memory DB across test lifecycle
    }

    @Test
    fun `saves sequence card with Easy demand, searchable text, and rejects fewer than two steps`() = runBlocking {
        val subjectId = (learning.createSubject("Physiologie") as SubjectSaveResult.Saved).id

        val rejected = learning.saveCard(
            null,
            LearningCardDraft(
                subjectId = subjectId,
                text = "Zu kurz",
                kind = LearningCard.KIND_SEQUENCE,
                sequenceSteps = listOf("Nur ein Schritt", "   "),
            ),
        )
        assertEquals(CardSaveResult.TooFewSteps, rejected)

        val saved = learning.saveCard(
            null,
            LearningCardDraft(
                subjectId = subjectId,
                text = "Erregungsleitung am Herzen",
                note = "Physiologischer Ablauf",
                source = "Silbernagl",
                edition = "2024",
                kind = LearningCard.KIND_SEQUENCE,
                sequenceSteps = listOf("Sinusknoten", "AV-Knoten", "His-Bündel", "Purkinje-Fasern"),
            ),
        )
        assertTrue(saved is CardSaveResult.Saved)
        val cardId = (saved as CardSaveResult.Saved).id

        val card = checkNotNull(db.learning().card(cardId))
        assertEquals(LearningCard.KIND_SEQUENCE, card.kind)
        val seq = checkNotNull(SequenceCard.parse(card.text))
        assertEquals("Erregungsleitung am Herzen", seq.prompt)
        assertEquals(listOf("Sinusknoten", "AV-Knoten", "His-Bündel", "Purkinje-Fasern"), seq.steps)

        val subs = db.learning().subquestionsOfCard(cardId)
        assertEquals(1, subs.size)
        assertEquals(LearningCard.SEQUENCE_KEY, subs.single().subquestionKey)
        assertEquals(Demand.Easy, subs.single().demand)

        // Global search indexes prompt, steps, note, source
        val hits = db.search().learningCards("%Purkinje%")
        assertEquals(listOf(cardId), hits.map { it.id })
        val hitsByPrompt = db.search().learningCards("%Erregungsleitung%")
        assertEquals(listOf(cardId), hitsByPrompt.map { it.id })
    }

    @Test
    fun `syncs reihenfolge cards from Lerndatei, preserves FSRS plan on update, and survives backup round-trip`() = runBlocking {
        val subjectId = (learning.createSubject("Notfallmedizin") as SubjectSaveResult.Saved).id

        val v1 = """
            {
              "version": 1,
              "karten": [
                {
                  "id": "notfall-xabcde",
                  "typ": "reihenfolge",
                  "text": "xABCDE-Schema",
                  "schritte": ["x – Exsanguination", "A – Airway", "B – Breathing", "C – Circulation"],
                  "thema": "Erstbeurteilung"
                }
              ]
            }
        """.trimIndent()
        val read1 = LearningFiles.read(v1.toByteArray()) as LearningFile.Read
        val applied1 = learning.applySync(subjectId, read1)
        assertEquals(1, applied1.created)

        val card = db.learning().cardsOf(subjectId).single()
        val sub = db.learning().subquestionsOfCard(card.id).single()
        assertEquals(Demand.Easy, sub.demand)
        learning.answer(sub.id, Rating.Good)
        val dueBefore = checkNotNull(db.learning().subquestion(sub.id)?.due)

        // Update steps via Lerndatei v2 -> readable diff, FSRS plan preserved
        val v2 = """
            {
              "version": 1,
              "karten": [
                {
                  "id": "notfall-xabcde",
                  "typ": "reihenfolge",
                  "text": "xABCDE-Schema",
                  "schritte": ["x – Exsanguination", "A – Airway", "B – Breathing", "C – Circulation", "D – Disability", "E – Exposure"],
                  "thema": "Erstbeurteilung"
                }
              ]
            }
        """.trimIndent()
        val read2 = LearningFiles.read(v2.toByteArray()) as LearningFile.Read
        val plan2 = learning.evaluateSync(subjectId, read2)
        assertEquals(1, plan2.changed.size)
        val diff = plan2.changed.single().fields.single { it.field == LearningField.Text }
        assertTrue(diff.new.contains("D – Disability"))

        learning.applySync(subjectId, read2)
        val updatedCard = checkNotNull(db.learning().card(card.id))
        assertEquals(6, SequenceCard.parse(updatedCard.text)?.steps?.size)
        assertEquals(dueBefore, db.learning().subquestion(sub.id)?.due)

        // Encrypted backup export + wipe + restore round-trip
        app.backups.setPassword("test-passphrase-1234")
        val bytes = ByteArrayOutputStream().also { out -> app.backups.export { out } }.toByteArray()
        db.learning().deleteCard(card.id)
        assertTrue(db.learning().cardsOf(subjectId).isEmpty())

        val opened = app.backups.open({ ByteArrayInputStream(bytes) }, "test-passphrase-1234") as Backup
        app.backups.restore(opened)
        val restoredCards = db.learning().cardsOf(subjectId)
        assertEquals(1, restoredCards.size)
        assertEquals(LearningCard.KIND_SEQUENCE, restoredCards.single().kind)
        assertEquals(6, SequenceCard.parse(restoredCards.single().text)?.steps?.size)
        val restoredSub = db.learning().subquestionsOfCard(restoredCards.single().id).single()
        assertEquals(Demand.Easy, restoredSub.demand)
        assertEquals(dueBefore, restoredSub.due)
    }
}
