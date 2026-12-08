package de.emilyshub

import android.Manifest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.learning.LearningCard
import de.emilyshub.learning.LearningExamDraft
import de.emilyshub.learning.LearningExamSaveResult
import de.emilyshub.learning.LearningReview
import de.emilyshub.learning.LearningSubquestion
import de.emilyshub.learning.SubjectSaveResult
import de.emilyshub.learning.TopicSaveResult
import de.emilyshub.learningcore.Rating
import de.emilyshub.routines.Repetition
import de.emilyshub.routines.RoutineDraft
import de.emilyshub.stats.ReviewWeek
import de.emilyshub.wishes.WishDraft
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * End-to-end UI tests for Lernen integration (#199):
 * Heute top-bar Lernen icon (direct start, menu sorted by most open, hidden on Gestern),
 * routine "Erledigt durch Lernen", wish progress for Lernen exam & sure subquestions,
 * WeekReview calm Lernen line, and Lernen daily limits / "… warten" display.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h915dp")
class LearningIntegrationScreenTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<TestApplication>()
    private val zone = ZoneId.of("Europe/Berlin")
    private val today = LocalDate.of(2026, 10, 23)

    @Before
    fun allowReminders() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        app.settingsDao.values["reminders-asked"] = "yes"
    }

    private suspend fun addDueCards(subjectId: Long, count: Int, prefix: String) {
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
    fun `Heute top-bar Lernen icon starts directly with one subject, shows menu with multiple, and hides on Gestern`() {
        val physio = runBlocking {
            val id = (app.learning.createSubject("Physiologie") as SubjectSaveResult.Saved).id
            addDueCards(id, 5, "P")
            id
        }

        launchApp().use {
            // 1 active subject with open Teilfragen -> icon visible; hidden on Gestern.
            compose.onNodeWithContentDescription("Lernen üben").assertIsDisplayed()
            compose.onNodeWithText("‹ Gestern").performClick()
            compose.onNodeWithContentDescription("Lernen üben").assertDoesNotExist()
            compose.onNodeWithText("Heute ›").performClick()

            // Direct start with 1 subject.
            compose.onNodeWithContentDescription("Lernen üben").performClick()
            compose.onNodeWithText("Physiologie").assertIsDisplayed()
            compose.onNodeWithContentDescription("Zurück").performClick()

            // Add a second subject with fewer open Teilfragen -> menu opens sorted by most open first.
            runBlocking {
                val anat = (app.learning.createSubject("Anatomie") as SubjectSaveResult.Saved).id
                addDueCards(anat, 2, "A")
            }
            compose.onNodeWithContentDescription("Lernen üben").performClick()
            compose.onNodeWithText("Physiologie (5)").assertIsDisplayed()
            compose.onNodeWithText("Anatomie (2)").assertIsDisplayed()
            compose.onNodeWithText("Anatomie (2)").performClick()
            compose.onNodeWithText("Anatomie").assertIsDisplayed()
        }
        assert(physio > 0)
    }

    @Test
    fun `routine shows Erledigt durch Lernen on Heute and wish shows Lernen exam and sure Teilfragen progress`() {
        runBlocking {
            val physio = (app.learning.createSubject("Physiologie") as SubjectSaveResult.Saved).id
            val examId = (app.learning.createExam(physio, LearningExamDraft("Physikum", today.plusDays(30))) as LearningExamSaveResult.Saved).id
            val t1 = (app.learning.createTopic(physio, "Atmung", examId) as TopicSaveResult.Saved).id
            app.learning.createTopic(physio, "Herz", examId)
            app.learning.setTopicDone(t1, done = true)

            val dao = app.testDatabase.learning()
            val cardId = dao.insertCard(
                LearningCard(
                    subjectId = physio,
                    text = "pH {{c1::7,4}}",
                    searchText = "pH 7,4",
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

            app.routines.create(
                RoutineDraft(
                    name = "Physiologie wiederholen",
                    description = "",
                    times = listOf(LocalTime.of(8, 0)),
                    repetition = Repetition.Daily,
                    learningSubjectId = physio,
                ),
            )
            app.wishes.create(
                WishDraft(
                    title = "Physikum schaffen",
                    learningExamId = examId,
                    learningCardsSubjectId = physio,
                    learningCardsCount = "2",
                ),
            )
        }

        launchApp().use {
            // Heute shows routine hint "durch Lernen: Physiologie".
            compose.onNodeWithText("durch Lernen: Physiologie").assertIsDisplayed()

            // Open Ziele under Sonstiges and expand the goal to see Lernen exam & sure Teilfragen parts.
            compose.onNode(hasText("Sonstiges") and hasClickAction()).performClick()
            compose.onNode(hasText("Ziele") and hasClickAction()).performClick()
            compose.onNodeWithText("Physikum schaffen").assertIsDisplayed()
            compose.onNodeWithText("Fortschritt: 50 %").assertIsDisplayed()
            compose.onNodeWithContentDescription("„Physikum schaffen“ aufklappen").performClick()
            compose.onNodeWithText("Prüfung: Physiologie Physikum · 1 von 2 Themen").assertIsDisplayed()
            compose.onNodeWithText("Lernen: Physiologie · 1 von 2 sicher").assertIsDisplayed()
        }
    }

    @Test
    fun `WeekReview shows calm Lernen line and Lernen Home shows waiting count under overall limit`() {
        val week = ReviewWeek.of(today)
        runBlocking {
            val physio = (app.learning.createSubject("Physiologie") as SubjectSaveResult.Saved).id
            addDueCards(physio, 40, "P")
            app.learning.setOverallLimit(20)

            val dao = app.testDatabase.learning()
            val cardId = dao.insertCard(
                LearningCard(
                    subjectId = physio,
                    text = "Sicher {{c1::Ja}}",
                    searchText = "Sicher Ja",
                    createdAt = app.clock.now,
                ),
            )
            val subId = dao.insertSubquestion(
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
                    subquestionId = subId,
                    cardId = cardId,
                    at = week.monday.atTime(10, 0).atZone(zone).toInstant(),
                    grade = Rating.Good.grade,
                ),
            )
        }
        // Sunday 16:30 so "Deine Woche" is shown on Heute.
        app.clock.now = Instant.parse("2026-10-25T15:30:00Z")

        launchApp().use {
            compose.onNodeWithText("Deine Woche").performClick()
            compose.onNodeWithText("Lernen: an 1 Tag geübt · 1 Teilfrage neu sicher").performScrollTo().assertIsDisplayed()
            compose.onNodeWithContentDescription("Zurück").performClick()

            // Navigate to Lernen under Sonstiges -> verify "... warten" and overall limit menu item.
            compose.onNode(hasText("Sonstiges") and hasClickAction()).performClick()
            compose.onNode(hasText("Lernen") and hasClickAction()).performClick()
            compose.onNodeWithText("20 warten", substring = true).assertIsDisplayed()
            compose.onNodeWithContentDescription("Weitere Optionen").performClick()
            compose.onNodeWithText("Höchstens Teilfragen am Tag, alle Fächer: 20").assertIsDisplayed()
        }
    }
}
