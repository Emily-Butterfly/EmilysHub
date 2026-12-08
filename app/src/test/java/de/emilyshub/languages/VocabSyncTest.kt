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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.ZoneId

/**
 * Taking a Vokabeldatei over (SPEC.md §15, Abgleich; #165): new vocables become cards, the others change theirs, what
 * was planned stays, and no card goes.
 */
@RunWith(AndroidJUnit4::class)
class VocabSyncTest {

    private val database = inMemoryDatabase()
    private val clock = TestClock(Instant.parse("2026-11-24T09:00:00Z"), ZoneId.of("Europe/Berlin"))
    private val languages = Languages(
        { database }, clock, LessonFiles(Vault(testAttachmentStore(), FakeLessonDocuments(), Dispatchers.Unconfined), Dispatchers.Unconfined), Dispatchers.Unconfined,
    )
    private val cards = Flashcards({ database }, clock, FakeLessonDocuments(), Dispatchers.Unconfined)

    private val write = Vocab(1, "كتب", "كتب", "كَتَبَ", "schreiben", "Verb (Form I)", "Basis-Verben", root = "ك-ت-ب")
    private val coffee = Vocab(2, "قهوة", "قهوة", "قَهْوَةٌ", "der Kaffee", "Nomen (f.)", "Essen")

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun `new vocables become new cards with their key, asked both ways as chosen, their topics made`() = runBlocking {
        val arabic = language()

        val plan = cards.reconciliation(arabic, listOf(write, coffee))
        assertEquals(listOf(write, coffee), plan.added)
        assertEquals(listOf("Basis-Verben", "Essen"), plan.newTopics)

        assertEquals(VocabsTaken(created = 2, changed = 0), cards.takeOver(arabic, listOf(write, coffee), leftOut = emptySet(), bothWays = true))
        val made = all(arabic)
        assertEquals(listOf("كتب", "قهوة"), made.map { it.vocabKey })
        assertTrue(made.all { it.bothWays && checkNotNull(database.cards().cardWithPrompts(it.id)).newAnyWay })
        val topics = database.languages().topicsOf(arabic).associate { it.id to it.name }
        assertEquals(listOf("Basis-Verben", "Essen"), made.map { topics[it.topicId] })
        assertEquals("Verb (Form I)" to "ك-ت-ب", made.first().note to made.first().root)

        assertTrue("taken over, it is up to date", cards.reconciliation(arabic, listOf(write, coffee)).upToDate)
    }

    @Test
    fun `a new Fassung changes its cards' fields only, what was planned and all else staying, and leaves out none`() = runBlocking {
        val arabic = language()
        cards.takeOver(arabic, listOf(write, coffee), emptySet(), bothWays = false)
        val writing = all(arabic).first()
        cards.answer(writing.id, Rating.Good)
        cards.save(writing.id, CardDraft.of(checkNotNull(cards.card(writing.id))).copy(transcription = "kataba", example = "كَتَبَ رسالة", bothWays = true))
        val planned = checkNotNull(database.cards().cardWithPrompts(writing.id))

        val newer = write.copy(front = "كَتَبَ / يَكْتُبُ", back = "schreiben, aufschreiben", topic = "Wichtige Verben")
        val plan = cards.reconciliation(arabic, listOf(newer))
        assertEquals(0, plan.unchanged)
        assertEquals(
            listOf(VocabField.Front, VocabField.Back, VocabField.Topic),
            plan.changed.single().fields.map { it.field },
        )
        assertEquals(VocabsTaken(created = 0, changed = 1), cards.takeOver(arabic, listOf(newer), emptySet(), bothWays = false))

        val changed = checkNotNull(database.cards().cardWithPrompts(writing.id))
        assertEquals("كَتَبَ / يَكْتُبُ" to "schreiben, aufschreiben", changed.card.front to changed.card.back)
        assertEquals("Wichtige Verben", database.languages().topic(checkNotNull(changed.card.topicId))?.name)
        assertEquals(
            planned.copy(card = planned.card.copy(front = changed.card.front, back = changed.card.back, topicId = changed.card.topicId)),
            changed,
        )
        assertEquals("the coffee, gone from the file, stays", 2, all(arabic).size)
    }

    @Test
    fun `a card made by hand is found by its front without its vowel marks, keeps its plan and is linked`() = runBlocking {
        val arabic = language()
        val hand = (cards.create(arabic, CardDraft("قَهْوَة", "Kaffee")) as Saving.Saved).id
        cards.answer(hand, Rating.Easy)

        val change = cards.reconciliation(arabic, listOf(coffee)).changed.single()
        assertTrue(change.handMade)
        cards.takeOver(arabic, listOf(coffee), emptySet(), bothWays = true)

        val linked = database.cards().withPromptsOf(arabic).single()
        assertEquals(hand, linked.id)
        assertEquals("قهوة", linked.card.vocabKey)
        assertEquals("asked both ways only as a new card would be", false, linked.card.bothWays)
        assertNotNull(linked.prompt(CardPrompt.FRONT)?.stability)
    }

    @Test
    fun `a vocable given an id finds its card by its writing and keys it by the id from then on`() = runBlocking {
        val arabic = language()
        cards.takeOver(arabic, listOf(write), emptySet(), bothWays = false)

        val withId = write.copy(key = "v0001")
        val plan = cards.reconciliation(arabic, listOf(withId))
        assertEquals(emptyList<FieldChange>(), plan.changed.single().fields)
        cards.takeOver(arabic, listOf(withId), emptySet(), bothWays = false)
        assertEquals(listOf("v0001"), all(arabic).map { it.vocabKey })

        // Its writing changed, the id still finds it.
        val respelled = withId.copy(plain = "كتب٠", front = "كَتَبَ ٠")
        cards.takeOver(arabic, listOf(respelled), emptySet(), bothWays = false)
        assertEquals(listOf("كَتَبَ ٠"), all(arabic).map { it.front })
    }

    @Test
    fun `a card keyed by an id is found by its writing in a file without ids and relinked without losing its plan`() = runBlocking {
        val arabic = language()
        cards.takeOver(arabic, listOf(write.copy(key = "v0001")), emptySet(), bothWays = true)
        val original = all(arabic).single()
        cards.answer(original.id, Rating.Good)
        val planned = checkNotNull(cards.card(original.id))

        val plan = cards.reconciliation(arabic, listOf(write))
        assertEquals(emptyList<Vocab>(), plan.refused)
        assertEquals(emptyList<Vocab>(), plan.added)
        val change = plan.changed.single()
        assertEquals(false, change.handMade)
        assertEquals(emptyList<FieldChange>(), change.fields)

        cards.takeOver(arabic, listOf(write), emptySet(), bothWays = false)
        val relinked = all(arabic).single()
        assertEquals(planned.copy(vocabKey = "كتب"), relinked)
        assertTrue(cards.reconciliation(arabic, listOf(write)).upToDate)
    }

    @Test
    fun `a vocable without an id does not steal a card whose id appears later in the same file`() = runBlocking {
        val arabic = language()
        val withId = write.copy(entry = 2, key = "v1", plain = "كتب١")
        cards.takeOver(arabic, listOf(withId), emptySet(), bothWays = false)

        val unkeyed = write.copy(entry = 1, key = "كتب", plain = "كتب")
        val plan = cards.reconciliation(arabic, listOf(unkeyed, withId))
        assertEquals(listOf(unkeyed), plan.refused)
        assertEquals(1, plan.unchanged)
        assertEquals(emptyList<VocabChange>(), plan.changed)
    }

    @Test
    fun `a front another card has refuses the vocable, the others are taken over`() = runBlocking {
        val arabic = language()
        cards.create(arabic, CardDraft("كَتَبَ", "von Hand", note = "eigene"))
        cards.takeOver(arabic, listOf(write.copy(key = "v1", plain = "كتب١")), emptySet(), bothWays = false)

        val homograph = write.copy(entry = 3, key = "v2", plain = "كتب٢")
        val plan = cards.reconciliation(arabic, listOf(homograph, coffee))
        assertEquals(listOf(homograph), plan.refused)
        assertEquals(listOf(coffee), plan.added)
    }

    @Test
    fun `a new card left out is not made, nor the topic only it named, and a card deleted is offered again`() = runBlocking {
        val arabic = language()
        assertEquals(VocabsTaken(created = 1, changed = 0), cards.takeOver(arabic, listOf(write, coffee), leftOut = setOf(2), bothWays = true))
        assertEquals(listOf("Basis-Verben"), database.languages().topicsOf(arabic).map { it.name })

        cards.delete(all(arabic).single().id)
        assertEquals(listOf(write, coffee), cards.reconciliation(arabic, listOf(write, coffee)).added)
    }

    @Test
    fun `an Abgleich with wurzel has the language show roots, also once they were turned off by hand`() = runBlocking {
        val arabic = language()
        cards.setRootsShown(arabic, false)
        cards.takeOver(arabic, listOf(write.copy(root = "")), emptySet(), bothWays = false)
        assertEquals("without wurzel, it stays as chosen", false, database.languages().language(arabic)?.rootsShown)

        cards.takeOver(arabic, listOf(write.copy(root = "ك-ت-ب")), emptySet(), bothWays = false)
        assertEquals(true, database.languages().language(arabic)?.rootsShown)
    }

    @Test
    fun `the first Abgleich with wurzel moves the root out of the note into its field and has the language show roots`() = runBlocking {
        val persian = (languages.createLanguage("Persisch") as Saving.Saved).id
        assertEquals(false, database.languages().language(persian)?.rootsShown)
        // As an Abgleich before #172 left them: the root in the note.
        val bookKey = Vocab(3, "كتاب", "كتاب", "كِتَاب", "das Buch", root = "ك-ت-ب")
        val own = Vocab(4, "درس", "درس", "دَرْس", "der Unterricht", "Nomen", root = "د-ر-س")
        cards.takeOver(persian, listOf(write.copy(root = ""), bookKey.copy(root = ""), own.copy(root = "")), emptySet(), bothWays = false)
        database.cards().of(persian).forEach { card ->
            val former = listOf(write, bookKey, own).first { it.key == card.vocabKey }.formerNote
            val note = if (card.vocabKey == own.key) "von Hand geändert" else former
            database.cards().update(card.copy(note = note))
        }
        assertEquals(false, database.languages().language(persian)?.rootsShown)

        val plan = cards.reconciliation(persian, listOf(write, bookKey, own))
        val changes = plan.changed.associate { it.vocab.key to it.fields }
        assertEquals(
            listOf(FieldChange(VocabField.Note, "Verb (Form I) · Wurzel ك-ت-ب", "Verb (Form I)"), FieldChange(VocabField.Root, "", "ك-ت-ب")),
            changes["كتب"],
        )
        assertEquals(listOf(FieldChange(VocabField.Note, "Wurzel ك-ت-ب", ""), FieldChange(VocabField.Root, "", "ك-ت-ب")), changes["كتاب"])
        assertEquals(
            listOf(FieldChange(VocabField.Note, "von Hand geändert", "Nomen"), FieldChange(VocabField.Root, "", "د-ر-س")),
            changes["درس"],
        )

        cards.takeOver(persian, listOf(write, bookKey, own), emptySet(), bothWays = false)
        assertEquals(
            listOf("Verb (Form I)" to "ك-ت-ب", "" to "ك-ت-ب", "Nomen" to "د-ر-س"),
            all(persian).map { it.note to it.root },
        )
        assertEquals(true, database.languages().language(persian)?.rootsShown)
        assertTrue(cards.reconciliation(persian, listOf(write, bookKey, own)).upToDate)
    }

    @Test
    fun `a vocable without a root leaves the card's root and the language as they are`() = runBlocking {
        val thai = (languages.createLanguage("Thai") as Saving.Saved).id
        cards.takeOver(thai, listOf(coffee), emptySet(), bothWays = false)
        val card = all(thai).single()
        database.cards().update(card.copy(root = "ق-ه-و"))

        assertTrue(cards.reconciliation(thai, listOf(coffee)).upToDate)
        assertEquals(false, database.languages().language(thai)?.rootsShown)
    }

    private suspend fun language() = (languages.createLanguage("Arabisch") as Saving.Saved).id

    private suspend fun all(languageId: Long) = database.cards().of(languageId).sortedBy { it.id }
}
