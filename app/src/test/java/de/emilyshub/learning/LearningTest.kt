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
        assertEquals("Herz", round.selectionTitle)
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

    @Test
    fun `exams can be created, assigned topics, show pace to next exam, practise exam cards, and be marked taken or deleted`() = runBlocking {
        val subjectId = (learning.createSubject("Physiologie") as SubjectSaveResult.Saved).id
        // Exam 1: 21 days from today (2026-10-23 -> 2026-11-13), 5 topics (1 done, 4 open -> ceil(4 / 3) = 2/week).
        val exam1 = (learning.createExam(subjectId, LearningExamDraft("Klausur 1", today.plusDays(21))) as LearningExamSaveResult.Saved).id
        // Exam 2: 5 days from today (within last week -> Total pace).
        val exam2 = (learning.createExam(subjectId, LearningExamDraft("Testat", today.plusDays(5))) as LearningExamSaveResult.Saved).id

        val t1 = (learning.createTopic(subjectId, "Atmung", examId = exam1) as TopicSaveResult.Saved).id
        val t2 = (learning.createTopic(subjectId, "Herz", examId = exam1) as TopicSaveResult.Saved).id
        val t3 = (learning.createTopic(subjectId, "Niere", examId = exam1) as TopicSaveResult.Saved).id
        val t4 = (learning.createTopic(subjectId, "Blut", examId = exam1) as TopicSaveResult.Saved).id
        val t5 = (learning.createTopic(subjectId, "ZNS", examId = exam1) as TopicSaveResult.Saved).id
        learning.setTopicDone(t5, true)
        val tTestat = (learning.createTopic(subjectId, "Membran", examId = exam2) as TopicSaveResult.Saved).id
        val tFree = (learning.createTopic(subjectId, "Ohne Prüfung") as TopicSaveResult.Saved).id

        learning.saveCard(null, LearningCardDraft(subjectId, topicId = t1, text = "pH liegt bei {{c1::7,4}}."))
        learning.saveCard(null, LearningCardDraft(subjectId, topicId = t2, text = "HMV = {{c1::HF * SV}}."))
        learning.saveCard(null, LearningCardDraft(subjectId, topicId = tFree, text = "Freie Karte {{c1::Antwort}}."))

        val plan = learning.observeTopicsPlan(subjectId, today).first()
        // Next exam is exam2 (earliest not taken).
        assertEquals(exam2, plan.next?.exam?.id)
        assertEquals(5L, plan.next?.days)
        assertEquals(1, plan.next?.open)
        assertEquals(1, plan.next?.topics)
        assertEquals(LearningExamPace.Total(1), plan.next?.pace)

        // Exam 1 has 4 open of 5 topics in 21 days (3 weeks) -> ceil(4/3) = 2 topics per week.
        val exam1Group = plan.upcoming.single { it.exam?.exam?.id == exam1 }
        assertEquals(21L, exam1Group.exam?.days)
        assertEquals(4, exam1Group.exam?.open)
        assertEquals(5, exam1Group.exam?.topics)
        assertEquals(LearningExamPace.PerWeek(2), exam1Group.exam?.pace)
        assertEquals(2, exam1Group.exam?.cardCount)

        // "Prüfung üben" selects all active Teilfragen of topics assigned to exam1 (t1 + t2, NOT tFree).
        val examRound = learning.observeRound(subjectId, LearningSelection.Exam(exam1), today).first()
        assertEquals("Klausur 1", examRound.selectionTitle)
        assertEquals(2, examRound.remaining.size)

        // Answering in exam round (inWorkload = false) does not consume daily newPerDay budget.
        learning.setSubjectNewPerDay(subjectId, 1)
        learning.answer(examRound.remaining.first().key, Rating.Good, inWorkload = false)
        val homeAfterExamAnswer = learning.observeHomeWorkloads(today).first().single()
        assertEquals(1, homeAfterExamAnswer.newCount)

        // Mark exam2 taken with result -> exam1 becomes next exam; exam2 moves to taken.
        learning.setExamTaken(exam2, taken = true, result = "1,3 bestanden")
        val planAfterTaken = learning.observeTopicsPlan(subjectId, today).first()
        assertEquals(exam1, planAfterTaken.next?.exam?.id)
        val takenExam = planAfterTaken.taken.single().exam!!
        assertEquals(exam2, takenExam.exam.id)
        assertEquals("1,3 bestanden", takenExam.exam.result)
        assertNull(takenExam.pace)

        // Move topic from exam1 to without exam, then delete exam1 -> remaining topics stay with examId = null.
        learning.moveTopicToExam(t1, null)
        assertNull(database.learning().topic(t1)?.examId)
        learning.deleteExam(exam1)
        assertNull(database.learning().topic(t2)?.examId)
        assertNotNull(database.learning().topic(t2))
        assertEquals(tTestat, planAfterTaken.taken.single().topics.single().topic.id)
    }

    @Test
    fun `Schlagwörter are separate from everyday tags, attach to topics and cards, and practise cross-subject without affecting Tagespensum`() = runBlocking {
        val physio = (learning.createSubject("Physiologie") as SubjectSaveResult.Saved).id
        val klinik = (learning.createSubject("Krankheitslehre") as SubjectSaveResult.Saved).id
        val archivedSubject = (learning.createSubject("Alt-Fach") as SubjectSaveResult.Saved).id
        learning.setSubjectArchived(archivedSubject, true)

        // Create everyday tag and Learning keyword -> strictly separate.
        database.tags().insert(de.emilyshub.tags.Tag(name = "Alltag"))
        val kw = (learning.createKeyword("Leitsymptom: Thoraxschmerz") as KeywordSaveResult.Saved).id
        assertEquals(KeywordSaveResult.Duplicate, learning.createKeyword("leitsymptom: thoraxschmerz"))
        assertEquals(listOf("Alltag"), database.tags().observeAll().first().map { it.name })
        assertEquals(listOf("Leitsymptom: Thoraxschmerz"), learning.observeKeywords().first().map { it.name })

        // Attach Schlagwort to a topic in Physiologie and directly to a card in Krankheitslehre & Alt-Fach.
        val topicPhysio = (learning.createTopic(physio, "Koronarkreislauf") as TopicSaveResult.Saved).id
        learning.setTopicKeywords(topicPhysio, setOf(kw))
        val cPhysio = (learning.saveCard(
            null,
            LearningCardDraft(physio, topicId = topicPhysio, text = "Koronardurchblutung erfolgt primär in der {{c1::Diastole}}."),
        ) as CardSaveResult.Saved).id
        val cKlinik = (learning.saveCard(
            null,
            LearningCardDraft(klinik, text = "Bei {{c1::ACS}} sofort 12-Kanal-EKG.", keywordIds = setOf(kw)),
        ) as CardSaveResult.Saved).id
        learning.saveCard(
            null,
            LearningCardDraft(archivedSubject, text = "Archivierte Karte {{c1::X}}.", keywordIds = setOf(kw)),
        )

        // CardSummary includes inherited topic keywords as well as direct card keywords.
        val physioCardSummary = learning.observeCards(physio).first().single()
        assertEquals(listOf(kw), physioCardSummary.keywords.map { it.id })
        val klinikCardSummary = learning.observeCards(klinik).first().single()
        assertEquals(listOf(kw), klinikCardSummary.keywords.map { it.id })

        // Cross-subject "Schlagwort üben" includes active subjects (Physiologie + Krankheitslehre), excludes archived.
        val kwRound = learning.observeRound(null, LearningSelection.Keyword(kw), today).first()
        assertEquals("Leitsymptom: Thoraxschmerz", kwRound.selectionTitle)
        assertEquals(setOf(cPhysio, cKlinik), kwRound.remaining.map { it.card.id }.toSet())

        // Answering in Schlagwort round (inWorkload = false) does not affect Tagespensum of either subject.
        learning.setSubjectNewPerDay(physio, 1)
        learning.saveCard(null, LearningCardDraft(physio, text = "Zweite Karte {{c1::Y}}."))
        val physioPrompt = kwRound.remaining.first { it.card.id == cPhysio }
        learning.answer(physioPrompt.key, Rating.Good, inWorkload = false)
        assertEquals(1, learning.observeHomeWorkloads(today).first().single { it.subject.id == physio }.newCount)

        // Rename & delete Schlagwort.
        assertEquals(KeywordSaveResult.Saved(kw), learning.renameKeyword(kw, "Thoraxschmerz"))
        assertEquals("Thoraxschmerz", learning.observeKeywords().first().single().name)
        learning.deleteKeyword(kw)
        assertTrue(learning.observeKeywords().first().isEmpty())
        assertTrue(learning.observeCards(klinik).first().single().keywords.isEmpty())
    }

    @Test
    fun `evaluation computes total, sure, due today, stuck, practised days, known rate excluding first answer, and 7-day preview`() = runBlocking {
        val subjectId = (learning.createSubject("Notfallmedizin") as SubjectSaveResult.Saved).id
        val card1 = (learning.saveCard(
            null,
            LearningCardDraft(subjectId, text = "{{c1::ABCDE}}-Schema und {{c2::SAMPLER}}-Anamnese."),
        ) as CardSaveResult.Saved).id
        val card2 = (learning.saveCard(
            null,
            LearningCardDraft(subjectId, text = "Defibrillation bei {{c1::Kammerflimmern}}."),
        ) as CardSaveResult.Saved).id

        val subs1 = database.learning().subquestionsOfCard(card1)
        val subSure = subs1[0]
        val subStuck = subs1[1]
        val subDueTomorrow = database.learning().subquestionsOfCard(card2).single()

        // Make subSure "sicher" (interval >= 21) via Easy ratings.
        learning.answer(subSure.id, Rating.Easy)
        clock.now = clock.now.plus(java.time.Duration.ofDays(1))
        learning.answer(subSure.id, Rating.Easy)
        clock.now = clock.now.plus(java.time.Duration.ofDays(1))
        learning.answer(subSure.id, Rating.Easy)

        // Make subStuck "hakt": 1st answer (excluded from known% and Stuck), then 4x Again -> stuck & due tomorrow.
        learning.answer(subStuck.id, Rating.Good)
        repeat(4) { learning.answer(subStuck.id, Rating.Again) }

        // Answer subDueTomorrow once with Again -> 1st answer (excluded from known%), due tomorrow.
        learning.answer(subDueTomorrow.id, Rating.Again)

        val evalDay = clock.now.atZone(clock.zone).toLocalDate()
        val eval = learning.observeEvaluation(subjectId, evalDay).first()!!

        assertEquals(3, eval.totalSubquestions)
        assertEquals(1, eval.sureSubquestions)
        assertEquals(0, eval.dueTodaySubquestions)
        assertEquals(1, eval.stuckSubquestions)
        // Practised on 3 distinct days, 9 total answers.
        assertEquals(3, eval.practised.total.days)
        assertEquals(9, eval.practised.total.answers)
        // Excluding 1st answer of each of the 3 Teilfragen -> 6 counted answers: 2 Easy (known) + 4 Again = 2/6 = 33%.
        assertEquals(33, eval.practised.total.knownPercent)
        // Preview: subStuck and subDueTomorrow are due tomorrow (+1 day); subSure is due > 7 days out.
        assertEquals(2, eval.preview?.tomorrow)
        assertEquals(2, eval.preview?.nextWeek)

        // Archived subject omits forecast preview.
        learning.setSubjectArchived(subjectId, true)
        assertNull(learning.observeEvaluation(subjectId, evalDay).first()?.preview)
    }

    @Test
    fun `Lerndatei sync performs first import creating topics, keywords, source, edition, and subquestions`() = runBlocking {
        val subjectId = (learning.createSubject("Physiologie") as SubjectSaveResult.Saved).id
        val file = LearningFiles.read(
            """
            {
              "karten": [
                {
                  "id": "phys-01",
                  "text": "Das HZV beträgt {{c1::5 L/min}} bei {{c2::70/min}}.",
                  "notiz": "Ruhewert",
                  "quelle": "Silbernagl S. 190",
                  "stand": "2024-03",
                  "thema": "Herz-Kreislauf",
                  "schlagwoerter": ["Kreislauf", "Leitlinie"],
                  "anspruch": "schwer",
                  "teilfragen": [{ "schluessel": "c1", "anspruch": "leicht" }]
                }
              ]
            }
            """.trimIndent().toByteArray(),
        ) as LearningFile.Read

        val plan = learning.evaluateSync(subjectId, file)
        assertEquals(1, plan.added.size)
        assertTrue(plan.changed.isEmpty())
        assertEquals(0, plan.unchanged)
        assertTrue(plan.missingInFile.isEmpty())
        assertEquals(listOf("Herz-Kreislauf"), plan.newTopics)
        assertEquals(listOf("Kreislauf", "Leitlinie"), plan.newKeywords)

        val applied = learning.applySync(subjectId, file)
        assertEquals(LearningSyncApplied(created = 1, changed = 0, rescheduled = 0, archived = 0, deleted = 0), applied)

        val cards = learning.observeCards(subjectId).first()
        assertEquals(1, cards.size)
        val summary = cards.single()
        assertEquals("phys-01", summary.card.learnKey)
        assertEquals("Silbernagl S. 190", summary.card.source)
        assertEquals("2024-03", summary.card.edition)
        assertEquals("Herz-Kreislauf", summary.topicName)
        assertEquals(listOf("Kreislauf", "Leitlinie"), summary.keywords.map { it.name })
        assertEquals(
            mapOf("c1" to de.emilyshub.learningcore.Demand.Easy, "c2" to de.emilyshub.learningcore.Demand.Hard),
            summary.activeSubquestions.associate { it.subquestionKey to it.demand },
        )

        // Second sync with identical file is completely unchanged.
        val secondPlan = learning.evaluateSync(subjectId, file)
        assertTrue(secondPlan.upToDate)
        assertEquals(1, secondPlan.unchanged)
    }

    @Test
    fun `Lerndatei sync updates card preserving FSRS by default, resets FSRS on Neu einplanen, and deactivates dropped subquestions keeping review log`() = runBlocking {
        val subjectId = (learning.createSubject("Notfallmedizin") as SubjectSaveResult.Saved).id
        val v1 = LearningFiles.read(
            """
            {
              "karten": [
                {
                  "id": "erc-01",
                  "text": "Herzdruckmassage: {{c1::100-120/min}} und {{c2::5-6 cm}} Tiefe.",
                  "quelle": "ERC 2021",
                  "stand": "2021"
                },
                {
                  "id": "erc-02",
                  "text": "Adrenalin i.v. alle {{c1::3-5 min}}.",
                  "quelle": "ERC 2021",
                  "stand": "2021"
                }
              ]
            }
            """.trimIndent().toByteArray(),
        ) as LearningFile.Read
        learning.applySync(subjectId, v1)

        val cards = database.learning().cardsOf(subjectId).associateBy { it.learnKey }
        val card1 = checkNotNull(cards["erc-01"])
        val card2 = checkNotNull(cards["erc-02"])
        val subs1 = database.learning().subquestionsOfCard(card1.id).associateBy { it.subquestionKey }
        val sub1c1 = checkNotNull(subs1["c1"])
        val sub1c2 = checkNotNull(subs1["c2"])
        val sub2c1 = database.learning().subquestionsOfCard(card2.id).single()

        // Answer all three subquestions so they have FSRS plans and review log entries.
        learning.answer(sub1c1.id, Rating.Good)
        learning.answer(sub1c2.id, Rating.Easy)
        learning.answer(sub2c1.id, Rating.Good)
        val c1PlanBefore = checkNotNull(database.learning().subquestion(sub1c1.id)).plan
        assertFalse(c1PlanBefore.isNew)

        // v2: erc-01 drops c2 and updates text/stand (no reschedule); erc-02 updates text with neu_einplanen=true.
        val v2 = LearningFiles.read(
            """
            {
              "karten": [
                {
                  "id": "erc-01",
                  "text": "Herzdruckmassage: Frequenz {{c1::100-120/min}}.",
                  "quelle": "ERC 2025",
                  "stand": "2025"
                },
                {
                  "id": "erc-02",
                  "text": "Adrenalin 1 mg i.v. alle {{c1::3-5 min}} bei nicht-schockbarem Rhythmus.",
                  "quelle": "ERC 2025",
                  "stand": "2025",
                  "neu_einplanen": true
                }
              ]
            }
            """.trimIndent().toByteArray(),
        ) as LearningFile.Read

        val plan = learning.evaluateSync(subjectId, v2)
        assertEquals(0, plan.added.size)
        assertEquals(2, plan.changed.size)
        assertEquals(0, plan.unchanged)

        val change1 = plan.changed.first { it.card.id == card1.id }
        assertEquals(listOf("c2"), change1.droppedSubquestions)
        assertFalse(change1.defaultReschedule)
        assertTrue(change1.fields.any { it.field == LearningField.Source && it.old == "ERC 2021" && it.new == "ERC 2025" })

        val change2 = plan.changed.first { it.card.id == card2.id }
        assertTrue(change2.defaultReschedule)

        // Apply: reschedule only card2.
        val applied = learning.applySync(subjectId, v2, rescheduleCardIds = setOf(card2.id))
        assertEquals(LearningSyncApplied(created = 0, changed = 2, rescheduled = 1, archived = 0, deleted = 0), applied)

        // card1 c1 kept its exact FSRS plan; c2 was deactivated (not deleted!) and its review log is preserved.
        val updatedC1 = checkNotNull(database.learning().subquestion(sub1c1.id))
        assertEquals(c1PlanBefore, updatedC1.plan)
        val updatedC2 = checkNotNull(database.learning().subquestion(sub1c2.id))
        assertFalse(updatedC2.active)
        val reviews = database.learning().observeReviewsOfSubject(subjectId).first()
        assertTrue("Historical review log of dropped subquestion must be preserved", reviews.any { it.subquestionId == sub1c2.id })

        // card2 c1 was rescheduled (plan reset to new), while its historical review log is still preserved.
        val updatedCard2Sub = checkNotNull(database.learning().subquestion(sub2c1.id))
        assertTrue(updatedCard2Sub.plan.isNew)
        assertTrue(reviews.any { it.subquestionId == sub2c1.id })
    }

    @Test
    fun `Lerndatei sync never silently deletes missing cards and supports explicit archive or delete`() = runBlocking {
        val subjectId = (learning.createSubject("Pharmakologie") as SubjectSaveResult.Saved).id
        // Manual card (no learnKey) must never be reported as missing.
        val manualId = (learning.saveCard(
            null,
            LearningCardDraft(subjectId, text = "Manuelle Karte {{c1::Test}}."),
        ) as CardSaveResult.Saved).id

        val v1 = LearningFiles.read(
            """
            {
              "karten": [
                { "id": "ph-1", "text": "ASS hemmt {{c1::COX-1}}." },
                { "id": "ph-2", "text": "Heparin aktiviert {{c1::Antithrombin III}}." },
                { "id": "ph-3", "text": "Metformin hemmt {{c1::Gluconeogenese}}." }
              ]
            }
            """.trimIndent().toByteArray(),
        ) as LearningFile.Read
        learning.applySync(subjectId, v1)

        val byKey = database.learning().cardsOf(subjectId).associateBy { it.learnKey }
        val ph1 = checkNotNull(byKey["ph-1"])
        val ph2 = checkNotNull(byKey["ph-2"])
        val ph3 = checkNotNull(byKey["ph-3"])

        // v2 keeps only ph-1; ph-2 and ph-3 are missing.
        val v2 = LearningFiles.read(
            """
            {
              "karten": [
                { "id": "ph-1", "text": "ASS hemmt {{c1::COX-1}}." }
              ]
            }
            """.trimIndent().toByteArray(),
        ) as LearningFile.Read

        val plan = learning.evaluateSync(subjectId, v2)
        assertEquals(setOf(ph2.id, ph3.id), plan.missingInFile.map { it.id }.toSet())
        assertFalse(plan.missingInFile.any { it.id == manualId })

        // Default apply keeps all missing cards untouched.
        learning.applySync(subjectId, v2)
        assertNotNull(learning.card(ph2.id))
        assertFalse(learning.card(ph2.id)!!.archived)
        assertNotNull(learning.card(ph3.id))

        // Explicit archive on ph-2 and delete on ph-3.
        val applied = learning.applySync(
            subjectId,
            v2,
            missingCardActions = mapOf(
                ph2.id to MissingCardAction.Archive,
                ph3.id to MissingCardAction.Delete,
            ),
        )
        assertEquals(LearningSyncApplied(created = 0, changed = 0, rescheduled = 0, archived = 1, deleted = 1), applied)
        assertTrue(learning.card(ph2.id)!!.archived)
        assertNull(learning.card(ph3.id))
        // Archived card is excluded from active cards list and home workloads.
        assertEquals(setOf(manualId, ph1.id), learning.observeCards(subjectId).first().map { it.card.id }.toSet())

        // Reappearing in v3 unarchives ph-2 automatically.
        val v3 = LearningFiles.read(
            """
            {
              "karten": [
                { "id": "ph-1", "text": "ASS hemmt {{c1::COX-1}}." },
                { "id": "ph-2", "text": "Heparin aktiviert {{c1::Antithrombin III}}." }
              ]
            }
            """.trimIndent().toByteArray(),
        ) as LearningFile.Read
        val plan3 = learning.evaluateSync(subjectId, v3)
        assertEquals(listOf(ph2.id), plan3.changed.map { it.card.id })
        learning.applySync(subjectId, v3)
        assertFalse(learning.card(ph2.id)!!.archived)
    }

    @Test
    fun `generators are scheduled as individual Teilfragen with generator protocol origin and ignored by Lerndatei sync`() = runBlocking {
        val subjectId = (learning.createSubject("Physiologie") as SubjectSaveResult.Saved).id
        val mapSubId = learning.activateGenerator(subjectId, "physio.map")!!
        val nernstSubId = learning.activateGenerator(subjectId, "physio.nernst")!!

        // Idempotent activation returns the same Teilfrage id.
        assertEquals(mapSubId, learning.activateGenerator(subjectId, "physio.map"))

        val status = learning.observeGeneratorStatus(subjectId).first()
        assertEquals(setOf("physio.map", "physio.nernst"), status.keys)
        assertTrue(status.getValue("physio.map").plan.isNew)

        // Appears in daily workload as new Teilfragen.
        val today = LocalDate.parse("2026-10-23")
        val workload = learning.observeHomeWorkloads(today).first().single()
        assertEquals(2, workload.newCount)
        assertTrue(workload.remaining.all { it.isGenerator && it.generatorRule != null })

        // Answering a generator Teilfrage updates FSRS plan and tags lern_protokoll with origin = "generator".
        learning.answer(mapSubId, Rating.Good, inWorkload = true)
        val reviews = database.learning().observeReviewsOfSubject(subjectId).first()
        assertEquals(1, reviews.size)
        assertEquals(LearningReview.ORIGIN_GENERATOR, reviews.single().origin)

        val updatedStatus = learning.observeGeneratorStatus(subjectId).first()
        assertFalse(updatedStatus.getValue("physio.map").plan.isNew)
        assertTrue(updatedStatus.getValue("physio.nernst").plan.isNew)

        // Lerndatei sync does not flag enabled generators as missing cards.
        val file = LearningFiles.read(
            """
            {
              "karten": [
                { "id": "p-1", "text": "Der normale MAP liegt bei {{c1::70–100 mmHg}}." }
              ]
            }
            """.trimIndent().toByteArray(),
        ) as LearningFile.Read
        val syncPlan = learning.evaluateSync(subjectId, file)
        assertTrue(syncPlan.missingInFile.isEmpty())

        // Deactivating archives without deleting historical protocol.
        learning.deactivateGenerator(subjectId, "physio.map")
        assertEquals(setOf("physio.nernst"), learning.observeGeneratorStatus(subjectId).first().keys)
        assertEquals(1, database.learning().observeReviewsOfSubject(subjectId).first().size)
    }

    @Test
    fun `cards can be imported inactive and activated or deactivated per topic and subject`() = runBlocking {
        val subjectId = (learning.createSubject("Pharmakologie") as SubjectSaveResult.Saved).id
        val file = LearningFiles.read(
            """
            {
              "karten": [
                { "id": "p-1", "text": "ASS hemmt {{c1::COX-1}}.", "thema": "Analgetika" },
                { "id": "p-2", "text": "Ibuprofen hemmt {{c1::COX-1/2}}.", "thema": "Analgetika" },
                { "id": "p-3", "text": "Metoprolol blockiert {{c1::β1-Rezeptoren}}.", "thema": "Betablocker" }
              ]
            }
            """.trimIndent().toByteArray(),
        ) as LearningFile.Read

        val applied = learning.applySync(subjectId, file, importAddedInactive = true)
        assertEquals(3, applied.created)

        // All newly imported cards start inactive: excluded from active cards list and workload, counted per topic.
        assertTrue(learning.observeCards(subjectId).first().isEmpty())
        val topicsInitial = learning.observeTopics(subjectId).first().associateBy { it.topic.name }
        assertEquals(0, topicsInitial.getValue("Analgetika").cardCount)
        assertEquals(2, topicsInitial.getValue("Analgetika").inactiveCardCount)
        assertEquals(0, topicsInitial.getValue("Betablocker").cardCount)
        assertEquals(1, topicsInitial.getValue("Betablocker").inactiveCardCount)

        // Activate only Analgetika.
        val analgetikaId = topicsInitial.getValue("Analgetika").topic.id
        learning.setTopicCardsArchived(analgetikaId, archived = false)
        assertEquals(2, learning.observeCards(subjectId).first().size)
        val topicsAfterOne = learning.observeTopics(subjectId).first().associateBy { it.topic.name }
        assertEquals(2, topicsAfterOne.getValue("Analgetika").cardCount)
        assertEquals(0, topicsAfterOne.getValue("Analgetika").inactiveCardCount)
        assertEquals(0, topicsAfterOne.getValue("Betablocker").cardCount)
        assertEquals(1, topicsAfterOne.getValue("Betablocker").inactiveCardCount)

        // Deactivate all cards in the subject again.
        learning.setSubjectCardsArchived(subjectId, archived = true)
        assertTrue(learning.observeCards(subjectId).first().isEmpty())
        val topicsAfterDeactivate = learning.observeTopics(subjectId).first().associateBy { it.topic.name }
        assertEquals(2, topicsAfterDeactivate.getValue("Analgetika").inactiveCardCount)
        assertEquals(1, topicsAfterDeactivate.getValue("Betablocker").inactiveCardCount)

        // Inactive card search observes all inactive cards and allows activating a single card.
        val inactive = learning.observeInactiveCards(subjectId).first()
        assertEquals(3, inactive.size)
        val metoprolol = inactive.single { it.searchable.contains("metoprolol") }
        assertEquals("Betablocker", metoprolol.topicName)
        learning.setCardArchived(metoprolol.id, archived = false)
        assertEquals(2, learning.observeInactiveCards(subjectId).first().size)
        assertEquals(1, learning.observeCards(subjectId).first().size)
    }

    @Test
    fun `subject folders support nesting cycle protection safe deletion and subject pinning`() = runBlocking {
        val klinikId = (learning.createFolder("Klinik") as FolderSaveResult.Saved).id
        val chirurgieId = (learning.createFolder("Chirurgie", parentId = klinikId) as FolderSaveResult.Saved).id

        // Duplicate sibling name is rejected, same name under another parent is allowed.
        assertEquals(FolderSaveResult.Duplicate, learning.createFolder("Chirurgie", parentId = klinikId))
        val vorklinikId = (learning.createFolder("Vorklinik") as FolderSaveResult.Saved).id

        // Moving a folder into itself or a descendant is rejected with Cycle.
        assertEquals(FolderSaveResult.Cycle, learning.moveFolder(klinikId, klinikId))
        assertEquals(FolderSaveResult.Cycle, learning.moveFolder(klinikId, chirurgieId))

        val orthoId = (learning.createSubject("Orthopädie", folderId = chirurgieId) as SubjectSaveResult.Saved).id
        assertEquals(chirurgieId, learning.observeSubject(orthoId).first()?.folderId)

        // Pinning and moving a subject.
        learning.setSubjectPinned(orthoId, true)
        assertTrue(learning.observeSubject(orthoId).first()!!.pinned)
        learning.setSubjectFolder(orthoId, vorklinikId)
        assertEquals(vorklinikId, learning.observeSubject(orthoId).first()?.folderId)
        learning.setSubjectFolder(orthoId, chirurgieId)

        // Deleting Chirurgie lifts Orthopädie up to Klinik without deleting the subject.
        learning.deleteFolder(chirurgieId)
        assertEquals(klinikId, learning.observeSubject(orthoId).first()?.folderId)
        assertEquals(listOf(klinikId, vorklinikId).toSet(), learning.observeFolders().first().map { it.id }.toSet())
    }

    @Test
    fun `forAsked transitions remaining to doneToday in memory and matches observeRound with askedInRound`() = runBlocking {
        val subjectId = (learning.createSubject("Physiologie", newPerDay = 10) as SubjectSaveResult.Saved).id
        val topicId = (learning.createTopic(subjectId, "Herz") as TopicSaveResult.Saved).id
        learning.saveCard(null, LearningCardDraft(subjectId, topicId = topicId, text = "Karte 1 {{c1::A}}."))
        learning.saveCard(null, LearningCardDraft(subjectId, topicId = topicId, text = "Karte 2 {{c1::B}}."))

        val initialRound = learning.observeRound(subjectId, null, today).first()
        assertEquals(2, initialRound.remaining.size)
        val firstKey = initialRound.remaining[0].key
        val secondKey = initialRound.remaining[1].key

        // Before DB re-emission, forAsked immediately moves firstKey from remaining to doneToday.
        val optimistic = initialRound.forAsked(listOf(firstKey))
        assertEquals(listOf(secondKey), optimistic.remaining.map { it.key })
        assertEquals(listOf(firstKey), optimistic.doneToday.map { it.key })

        // After answering in DB, base observeRound + forAsked matches observeRound(..., askedInRound).
        learning.answer(firstKey, Rating.Again, inWorkload = true)
        val afterBase = learning.observeRound(subjectId, null, today).first().forAsked(listOf(firstKey))
        val afterDirect = learning.observeRound(subjectId, null, today, askedInRound = listOf(firstKey)).first()
        assertEquals(afterDirect.remaining.map { it.key }, afterBase.remaining.map { it.key })
        assertEquals(afterDirect.doneToday.map { it.key }, afterBase.doneToday.map { it.key })
        assertEquals(afterDirect.balance, afterBase.balance)
    }
}


