package de.emilyshub.learning

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.TestClock
import de.emilyshub.data.inMemoryDatabase
import de.emilyshub.learningcore.Rating
import de.emilyshub.learningcore.RoundOptions
import de.emilyshub.learningcore.RoundSession
import de.emilyshub.routines.Routines
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class LearningTest {

    private val database = inMemoryDatabase()
    private val clock = TestClock(Instant.parse("2026-10-23T08:00:00Z"), ZoneId.of("Europe/Berlin"))
    private val learning = Learning({ database }, clock, Dispatchers.Unconfined)
    private val routines = Routines({ database }, clock, Dispatchers.Unconfined)
    private val today = LocalDate.parse("2026-10-23")

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun `subjects can be created, renamed, archived (keeping data but excluded from workloads), and deleted`() = runBlocking {
        val created = learning.createSubject("Physiologie") as SubjectSaveResult.Saved
        assertEquals(SubjectSaveResult.Duplicate, learning.createSubject("physiologie"))
        assertEquals(SubjectSaveResult.Saved(created.id), learning.renameSubject(created.id, "Neurophysiologie"))

        val card = learning.saveCard(
            null,
            LearningCardDraft(created.id, text = "Das Ruhemembranpotenzial beträgt {{c1::-70 mV}}."),
        ) as CardSaveResult.Saved
        assertEquals(1, learning.cardCount(created.id))
        assertEquals(1, learning.observeHomeWorkloads(today).first().size)

        // Archiving keeps data but excludes from active home workloads.
        learning.setSubjectArchived(created.id, true)
        assertTrue(learning.observeHomeWorkloads(today).first().isEmpty())
        assertEquals(1, learning.cardCount(created.id))
        assertNotNull(learning.card(card.id))

        // Unarchiving brings it back.
        learning.setSubjectArchived(created.id, false)
        assertEquals(1, learning.observeHomeWorkloads(today).first().size)

        // Deleting cascades cleanly.
        learning.deleteSubject(created.id)
        assertTrue(learning.observeSubjects().first().isEmpty())
        assertNull(learning.card(card.id))
    }

    @Test
    fun `topics can be created, ticked off, reopened, practised, and deleted without deleting their cards`() = runBlocking {
        val subjectId = (learning.createSubject("Anatomie") as SubjectSaveResult.Saved).id
        val topicId = (learning.createTopic(subjectId, "Herz") as TopicSaveResult.Saved).id
        val cardId = (learning.saveCard(
            null,
            LearningCardDraft(subjectId, topicId = topicId, text = "Die {{c1::Mitralklappe}} liegt zwischen linkem Vorhof und Ventrikel."),
        ) as CardSaveResult.Saved).id

        learning.setTopicDone(topicId, true)
        assertTrue(learning.observeTopics(subjectId).first().single().topic.done)
        learning.setTopicDone(topicId, false)
        assertFalse(learning.observeTopics(subjectId).first().single().topic.done)

        // Practising by topic selects its Teilfragen.
        val round = learning.observeRound(subjectId, LearningSelection.Topic(topicId), today).first()
        assertEquals("Herz", round.topicName)
        assertEquals(1, round.remaining.size)

        // Deleting the topic leaves the card intact without a topic.
        learning.deleteTopic(topicId)
        assertTrue(learning.observeTopics(subjectId).first().isEmpty())
        val card = learning.card(cardId)
        assertNotNull(card)
        assertNull(card?.topicId)
    }

    @Test
    fun `multi-cloze card plans each Teilfrage separately, counts sicher per Teilfrage, and preserves plans on edit`() = runBlocking {
        val subjectId = (learning.createSubject("Pharmakologie") as SubjectSaveResult.Saved).id
        val cardId = (learning.saveCard(
            null,
            LearningCardDraft(
                subjectId = subjectId,
                text = "{{c1::ASS}} hemmt irreversibel {{c2::COX-1}} und {{c3::COX-2}}.",
                note = "Thrombozytenaggregationshemmer",
                source = "Karow",
                edition = "2025",
            ),
        ) as CardSaveResult.Saved).id

        val summary = learning.observeCards(subjectId).first().single()
        assertEquals(3, summary.totalSubquestions)
        assertEquals(0, summary.sureCount)
        assertEquals("Karow", summary.card.source)
        assertEquals("2025", summary.card.edition)

        // Make 2 of 3 Teilfragen "sicher" (interval >= 21 days) via Easy ratings over days.
        val subs = summary.subquestions
        learning.answer(subs[0].id, Rating.Easy)
        learning.answer(subs[1].id, Rating.Easy)
        clock.now = clock.now.plus(java.time.Duration.ofDays(10))
        learning.answer(subs[0].id, Rating.Easy)
        learning.answer(subs[1].id, Rating.Easy)

        val afterPractice = learning.observeCards(subjectId).first().single()
        assertEquals(3, afterPractice.totalSubquestions)
        assertEquals(2, afterPractice.sureCount)
        assertFalse(afterPractice.isAllSure)

        // Editing card preserves existing plans for c1 & c2 and adds c4.
        learning.saveCard(
            cardId,
            LearningCardDraft(
                subjectId = subjectId,
                text = "{{c1::Acetylsalicylsäure}} hemmt {{c2::COX-1}}, {{c3::COX-2}} und {{c4::Thromboxan A2}}.",
                source = "Karow",
                edition = "2025",
            ),
        )
        val afterEdit = learning.observeCards(subjectId).first().single()
        assertEquals(4, afterEdit.totalSubquestions)
        assertEquals(2, afterEdit.sureCount)
    }

    @Test
    fun `generous 10000-char field limit and non-blocking duplicate text hint`() = runBlocking {
        val subjectId = (learning.createSubject("Krankheitslehre") as SubjectSaveResult.Saved).id
        val longText = "A".repeat(9_980) + " {{c1::Antwort}}"
        val first = learning.saveCard(null, LearningCardDraft(subjectId, text = longText))
        assertTrue(first is CardSaveResult.Saved)

        // Duplicate text gives a hint, but saving is NOT blocked.
        assertTrue(learning.hasDuplicateText(subjectId, longText))
        val second = learning.saveCard(null, LearningCardDraft(subjectId, text = longText))
        assertTrue(second is CardSaveResult.Saved)

        // Exceeding 10 000 chars is rejected.
        val tooLong = "B".repeat(10_001) + " {{c1::X}}"
        assertEquals(CardSaveResult.TextTooLong, learning.saveCard(null, LearningCardDraft(subjectId, text = tooLong)))
    }

    @Test
    fun `round supports answer, undo, missed practice, small round of 5, and Schontag (0 new Teilfragen)`() = runBlocking {
        val subjectId = (learning.createSubject("Notfallmedizin", newPerDay = 10) as SubjectSaveResult.Saved).id
        for (i in 1..6) {
            learning.saveCard(null, LearningCardDraft(subjectId, text = "Notfallfrage $i: {{c1::Antwort $i}}."))
        }

        // Home shows 0 due and 6 new.
        val home = learning.observeHomeWorkloads(today).first().single()
        assertEquals(0, home.dueCount)
        assertEquals(6, home.newCount)

        // Small round caps to 5 Teilfragen.
        val session = RoundSession<Long, LearningPrompt, LearningAnswerRecord>(options = RoundOptions.Small)
        val (remSmall, _) = session.view(home.remaining, home.doneToday, LearningPrompt::key, LearningPrompt::demand)
        assertEquals(5, remSmall.size)

        // Answer first item "Again" -> shows up in missed; undo removes it and restores new state.
        val firstSub = home.remaining.first().subquestion
        val record = learning.answer(firstSub.id, Rating.Again, inWorkload = true)!!
        assertEquals(1, learning.observeHomeWorkloads(today).first().single().missedOpenCount)

        learning.undoAnswer(record)
        assertEquals(0, learning.observeHomeWorkloads(today).first().single().missedOpenCount)
        assertEquals(6, learning.observeHomeWorkloads(today).first().single().newCount)

        // Answer first item "Again" again, then practise missed.
        learning.answer(firstSub.id, Rating.Again, inWorkload = true)
        val missedRound = learning.observeRound(subjectId, LearningSelection.Missed, today).first()
        assertEquals(listOf(firstSub.id), missedRound.remaining.map { it.key })

        // Answer second item "Good", then advance to next day with Schontag -> 0 new, due still shown.
        val secondSub = home.remaining[1].subquestion
        learning.answer(secondSub.id, Rating.Good, inWorkload = true)
        clock.now = clock.now.plus(java.time.Duration.ofDays(1))
        val tomorrow = today.plusDays(1)
        routines.rest(tomorrow)

        val restDayHome = learning.observeHomeWorkloads(tomorrow).first().single()
        assertTrue(restDayHome.isRestDay)
        assertEquals(0, restDayHome.newCount)
        assertEquals(1, restDayHome.dueCount) // firstSub was rated Again -> due in 1 day
    }
}
