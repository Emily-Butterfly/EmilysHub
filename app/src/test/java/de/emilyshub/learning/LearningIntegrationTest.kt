package de.emilyshub.learning

import androidx.test.core.app.ApplicationProvider
import de.emilyshub.TestApplication
import de.emilyshub.data.Saving
import de.emilyshub.languages.CardDraft
import de.emilyshub.learningcore.Rating
import de.emilyshub.learningcore.SubquestionPlan
import de.emilyshub.routines.OccurrenceStatus
import de.emilyshub.routines.Repetition
import de.emilyshub.routines.RoutineDraft
import de.emilyshub.stats.ReviewWeek
import de.emilyshub.wishes.WishDraft
import de.emilyshub.wishes.WishStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class LearningIntegrationTest {
    private lateinit var app: TestApplication
    private val zone = ZoneId.of("Europe/Berlin")
    private val today = LocalDate.of(2026, 10, 23)

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
    }

    private suspend fun addDueCards(subjectId: Long, count: Int, prefix: String = "F") {
        val dao = app.testDatabase.learning()
        repeat(count) { idx ->
            val cardId = dao.insertCard(
                LearningCard(
                    subjectId = subjectId,
                    text = "$prefix$idx {{c1::Antwort$idx}}",
                    searchText = "$prefix$idx Antwort$idx",
                    createdAt = app.clock.now,
                ),
            )
            dao.insertSubquestion(
                LearningSubquestion(
                    cardId = cardId,
                    subquestionKey = "c1",
                    stability = 3.0,
                    difficulty = 5.0,
                    firstReview = today.minusDays(5),
                    lastReview = today.minusDays(5),
                    due = today.minusDays(1),
                    interval = 4,
                ),
            )
        }
    }

    @Test
    fun `proportional overall limit splits backlog across active subjects and stays separate from Sprachen`() {
        runBlocking {
            val physio = (app.learning.createSubject("Physiologie", newPerDay = 10) as SubjectSaveResult.Saved).id
            val anatomie = (app.learning.createSubject("Anatomie", newPerDay = 10) as SubjectSaveResult.Saved).id
            addDueCards(physio, 60, "P")
            addDueCards(anatomie, 30, "A")

            // Set a strict limit in Sprachen — must NOT affect Lernen at all.
            val arabisch = (app.languages.createLanguage("Arabisch") as Saving.Saved).id
            app.flashcards.create(arabisch, CardDraft("كتاب", "Buch"))
            app.flashcards.setOverallLimit(20)
            assertEquals(null, app.learning.observeOverallLimit().first())

            // Without Lernen limit: all 60 + 30 due subquestions are open, 0 waiting.
            val unlimited = app.learning.observeHomeWorkloads(today).first().associateBy { it.subject.id }
            assertEquals(60, unlimited.getValue(physio).remaining.size)
            assertEquals(0, unlimited.getValue(physio).waiting)
            assertEquals(30, unlimited.getValue(anatomie).remaining.size)
            assertEquals(0, unlimited.getValue(anatomie).waiting)

            // Overall Lernen limit = 30 -> 60:30 backlog splits 20:10; 40 and 20 waiting.
            app.learning.setOverallLimit(30)
            assertEquals(30, app.learning.observeOverallLimit().first())
            val limited = app.learning.observeHomeWorkloads(today).first().associateBy { it.subject.id }
            assertEquals(20, limited.getValue(physio).remaining.size)
            assertEquals(40, limited.getValue(physio).waiting)
            assertEquals(10, limited.getValue(anatomie).remaining.size)
            assertEquals(20, limited.getValue(anatomie).waiting)

            // Per-subject limit smaller than share wins (overall 90 -> share 60/30, per-subject 20 caps Physio to 20).
            app.learning.setOverallLimit(90)
            app.learning.setSubjectDailyLimit(physio, 20)
            val perSubjectCapped = app.learning.observeHomeWorkloads(today).first().associateBy { it.subject.id }
            assertEquals(20, perSubjectCapped.getValue(physio).remaining.size)
            assertEquals(40, perSubjectCapped.getValue(physio).waiting)
            assertEquals(30, perSubjectCapped.getValue(anatomie).remaining.size)
            assertEquals(0, perSubjectCapped.getValue(anatomie).waiting)

            // Invalid steps or out-of-range limits are refused.
            assertThrows(IllegalArgumentException::class.java) { runBlocking { app.learning.setSubjectDailyLimit(physio, 25) } }
            assertThrows(IllegalArgumentException::class.java) { runBlocking { app.learning.setSubjectDailyLimit(physio, 510) } }
            assertThrows(IllegalArgumentException::class.java) { runBlocking { app.learning.setOverallLimit(10) } }
            assertThrows(IllegalArgumentException::class.java) { runBlocking { app.learning.setOverallLimit(1_010) } }
        }
    }

    @Test
    fun `observeOpenSubjects sorts active subjects by most open first and then by name`() = runBlocking {
        val b = (app.learning.createSubject("Biochemie", newPerDay = 10) as SubjectSaveResult.Saved).id
        val a = (app.learning.createSubject("Anatomie", newPerDay = 10) as SubjectSaveResult.Saved).id
        val p = (app.learning.createSubject("Physiologie", newPerDay = 10) as SubjectSaveResult.Saved).id
        val empty = (app.learning.createSubject("Leer", newPerDay = 10) as SubjectSaveResult.Saved).id
        addDueCards(b, 5, "B")
        addDueCards(a, 5, "A")
        addDueCards(p, 12, "P")
        assertNotNull(empty)

        val open = app.learning.observeOpenSubjects(today).first()
        assertEquals(listOf(p, a, b), open.map { it.id })
        assertEquals(listOf(12, 5, 5), open.map { it.open })
    }

    @Test
    fun `routine doneByLearning completes once a day when subject Tagespensum is finished and unlinks on archive`() = runBlocking {
        val physio = (app.learning.createSubject("Physiologie", newPerDay = 10) as SubjectSaveResult.Saved).id
        addDueCards(physio, 2, "P")

        val routineId = app.routines.create(
            RoutineDraft(
                name = "Physiologie lernen",
                description = "",
                times = listOf(LocalTime.of(8, 0), LocalTime.of(18, 0)),
                repetition = Repetition.Daily,
                learningSubjectId = physio,
            ),
        )
        // Trigger planning by observing dueOn(today).
        val initial = app.routines.dueOn(today).first().filter { it.routineId == routineId }
        assertEquals(2, initial.size)
        assertEquals(physio, initial[0].learning?.subjectId)

        val subs = app.testDatabase.learning().allSubquestions()
        // First answer: 1 remaining -> routine still open.
        app.learning.answer(subs[0].id, Rating.Good, inWorkload = true)
        val afterFirst = app.routines.dueOn(today).first().filter { it.routineId == routineId }
        assertTrue(afterFirst.all { it.status == OccurrenceStatus.Open })

        // Second answer completes Tagespensum -> earliest occurrence done, second stays open (once per day).
        app.learning.answer(subs[1].id, Rating.Good, inWorkload = true)
        val afterSecond = app.routines.dueOn(today).first().filter { it.routineId == routineId }
        assertEquals(OccurrenceStatus.Done, afterSecond[0].status)
        assertEquals(OccurrenceStatus.Open, afterSecond[1].status)

        // Calling doneByLearning again on the same day does NOT complete the second occurrence.
        app.routines.doneByLearning(physio)
        val afterAgain = app.routines.dueOn(today).first().filter { it.routineId == routineId }
        assertEquals(OccurrenceStatus.Open, afterAgain[1].status)

        // Archiving the subject unlinks the routine.
        app.learning.setSubjectArchived(physio, archived = true)
        assertNull(app.testDatabase.routines().get(routineId)?.learningSubjectId)
    }

    @Test
    fun `wish tracks Lernen exam topics and taken state and settles automatically`() = runBlocking {
        val physio = (app.learning.createSubject("Physiologie") as SubjectSaveResult.Saved).id
        val examId = (app.learning.createExam(physio, LearningExamDraft("Physikum", today.plusDays(30))) as LearningExamSaveResult.Saved).id
        val t1 = (app.learning.createTopic(physio, "Atmung", examId) as TopicSaveResult.Saved).id
        val t2 = (app.learning.createTopic(physio, "Herz", examId) as TopicSaveResult.Saved).id
        assertNotNull(t2)

        val wishId = app.wishes.create(WishDraft(title = "Physikum bestehen", learningExamId = examId))
        val initial = checkNotNull(app.wishes.goal(wishId).first())
        assertEquals(0, initial.percent)
        assertEquals(0, initial.learningExam?.ticked)
        assertEquals(2, initial.learningExam?.topics)

        // Tick 1 of 2 topics -> 50%.
        app.learning.setTopicDone(t1, done = true)
        val half = checkNotNull(app.wishes.goal(wishId).first())
        assertEquals(50, half.percent)
        assertEquals(WishStatus.Open, half.wish.status)

        // Mark exam taken -> 100% and goal auto-settled to Done.
        app.learning.setExamTaken(examId, taken = true, result = "bestanden")
        val done = checkNotNull(app.wishes.goal(wishId).first())
        assertEquals(100, done.percent)
        assertEquals(WishStatus.Done, done.wish.status)

        // Reopen exam -> goal reopens to InProgress.
        app.learning.setExamTaken(examId, taken = false)
        val reopened = checkNotNull(app.wishes.goal(wishId).first())
        assertEquals(WishStatus.InProgress, reopened.wish.status)
    }

    @Test
    fun `wish tracks Lernen sure subquestions target and settles on reaching or undoing`() = runBlocking {
        val physio = (app.learning.createSubject("Physiologie") as SubjectSaveResult.Saved).id
        val dao = app.testDatabase.learning()
        val cardId = dao.insertCard(
            LearningCard(
                subjectId = physio,
                text = "pH {{c1::7,4}} und pCO2 {{c2::40 mmHg}}",
                searchText = "pH 7,4 pCO2 40 mmHg",
                createdAt = app.clock.now,
            ),
        )
        dao.insertSubquestion(
            LearningSubquestion(
                cardId = cardId,
                subquestionKey = "c1",
                stability = 30.0,
                difficulty = 4.0,
                firstReview = today.minusDays(40),
                lastReview = today.minusDays(10),
                due = today.plusDays(15),
                interval = 25,
            ),
        )
        val sub2Id = dao.insertSubquestion(
            LearningSubquestion(
                cardId = cardId,
                subquestionKey = "c2",
                stability = 18.0,
                difficulty = 4.0,
                firstReview = today.minusDays(30),
                lastReview = today.minusDays(18),
                due = today,
                interval = 18,
            ),
        )

        val wishId = app.wishes.create(
            WishDraft(
                title = "Grundlagen sicher",
                learningCardsSubjectId = physio,
                learningCardsCount = "2",
            ),
        )
        val before = checkNotNull(app.wishes.goal(wishId).first())
        assertEquals(1, before.learningCards?.sure)
        assertEquals(2, before.learningCards?.count)
        assertEquals(50, before.percent)
        assertFalse(before.learningCards?.reached == true)

        val record = checkNotNull(app.learning.answer(sub2Id, Rating.Good, inWorkload = true))
        assertTrue((dao.subquestion(sub2Id)?.interval ?: 0) >= SubquestionPlan.SURE_DAYS)
        val reached = checkNotNull(app.wishes.goal(wishId).first())
        assertEquals(2, reached.learningCards?.sure)
        assertEquals(100, reached.percent)
        assertEquals(WishStatus.Done, reached.wish.status)

        // Undo drops sure count back to 1 -> goal reopens to InProgress.
        app.learning.undoAnswer(record)
        val undone = checkNotNull(app.wishes.goal(wishId).first())
        assertEquals(1, undone.learningCards?.sure)
        assertEquals(WishStatus.InProgress, undone.wish.status)
    }

    @Test
    fun `week review includes calm Lernen line with practised days and newly sure subquestions and omits when empty`() = runBlocking {
        val week = ReviewWeek.of(today)
        assertNull(app.weekReviews.of(week).done.learning)

        val physio = (app.learning.createSubject("Physiologie") as SubjectSaveResult.Saved).id
        val dao = app.testDatabase.learning()
        val cardId = dao.insertCard(
            LearningCard(
                subjectId = physio,
                text = "A {{c1::B}} {{c2::C}}",
                searchText = "A B C",
                createdAt = app.clock.now,
            ),
        )
        val sub1 = dao.insertSubquestion(
            LearningSubquestion(
                cardId = cardId,
                subquestionKey = "c1",
                stability = 30.0,
                difficulty = 4.0,
                firstReview = week.monday.minusDays(20),
                lastReview = week.monday,
                due = week.monday.plusDays(25),
                interval = 25,
            ),
        )
        dao.insertReview(
            LearningReview(
                subquestionId = sub1,
                cardId = cardId,
                at = week.monday.minusDays(15).atTime(10, 0).atZone(zone).toInstant(),
                grade = Rating.Good.grade,
            ),
        )
        dao.insertReview(
            LearningReview(
                subquestionId = sub1,
                cardId = cardId,
                at = week.monday.atTime(10, 0).atZone(zone).toInstant(),
                grade = Rating.Good.grade,
            ),
        )
        val sub2 = dao.insertSubquestion(
            LearningSubquestion(
                cardId = cardId,
                subquestionKey = "c2",
                stability = 5.0,
                difficulty = 5.0,
                firstReview = week.monday.plusDays(2),
                lastReview = week.monday.plusDays(2),
                due = week.monday.plusDays(7),
                interval = 5,
            ),
        )
        dao.insertReview(
            LearningReview(
                subquestionId = sub2,
                cardId = cardId,
                at = week.monday.plusDays(2).atTime(14, 0).atZone(zone).toInstant(),
                grade = Rating.Good.grade,
            ),
        )

        val review = app.weekReviews.of(week)
        val learningLine = checkNotNull(review.done.learning)
        assertEquals(2, learningLine.daysPractised)
        assertEquals(1, learningLine.newlySure)
        assertNull(review.done.languages)
    }
}
