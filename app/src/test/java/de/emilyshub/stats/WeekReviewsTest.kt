package de.emilyshub.stats

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.TestApplication
import de.emilyshub.data.Saving
import de.emilyshub.history
import de.emilyshub.languages.Card
import de.emilyshub.languages.CardDraft
import de.emilyshub.languages.ExamDraft
import de.emilyshub.languages.LessonDraft
import de.emilyshub.languages.LessonEditing
import de.emilyshub.languages.Rating
import de.emilyshub.languages.TeacherDraft
import de.emilyshub.languages.TeacherEditing
import de.emilyshub.ledger.BookingDraft
import de.emilyshub.ledger.BookingKind
import de.emilyshub.ledger.SubscriptionDraft
import de.emilyshub.ledger.SubscriptionEditing
import de.emilyshub.ledger.saveNew
import de.emilyshub.routine
import de.emilyshub.routines.Energy
import de.emilyshub.routines.OccurrenceStatus.Done
import de.emilyshub.routines.OccurrenceStatus.Missed
import de.emilyshub.routines.OccurrenceStatus.Rested
import de.emilyshub.routines.OccurrenceStatus.Skipped
import de.emilyshub.todo
import de.emilyshub.todos.Due
import de.emilyshub.wish
import de.emilyshub.wishes.WishStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * The Wochenrückblick (SPEC.md §1, §8; #170): its weeks from Monday to Sunday, also across the clocks changing, when
 * Heute offers it, and what it counts in each area of this week and the next, leaving out what is empty. The test clock
 * stands at Friday, 23 October 2026, 07:00 in Berlin; the clocks go back on Sunday, 25 October.
 */
@RunWith(AndroidJUnit4::class)
class WeekReviewsTest {

    private val app = ApplicationProvider.getApplicationContext<TestApplication>()
    private val berlin = ZoneId.of("Europe/Berlin")
    private val week = ReviewWeek(LocalDate.parse("2026-10-19"))

    @Test
    fun `a week runs from Monday to Sunday, also when the clocks go back, and the next starts on Monday`() {
        assertEquals(week, ReviewWeek.of(LocalDate.parse("2026-10-25")))
        assertEquals(week, ReviewWeek.of(LocalDate.parse("2026-10-19")))
        assertEquals(ReviewWeek(LocalDate.parse("2026-10-26")), ReviewWeek.of(LocalDate.parse("2026-10-26")))
        // Seven days and the hour the clocks went back.
        assertEquals(Duration.ofHours(7 * 24 + 1L), Duration.between(week.start(berlin), week.end(berlin)))
        assertEquals(ReviewWeek(LocalDate.parse("2026-12-28")), ReviewWeek.of(LocalDate.parse("2027-01-03")))
    }

    @Test
    fun `Heute offers the week from Sunday 16_00 to the end of Monday`() {
        fun at(dateTime: String) = ReviewWeek.lineOn(ZonedDateTime.of(java.time.LocalDateTime.parse(dateTime), berlin))

        assertNull(at("2026-10-25T15:59"))
        assertEquals(week, at("2026-10-25T16:00"))
        assertEquals(week, at("2026-10-26T00:30"))
        assertEquals(week, at("2026-10-26T23:59"))
        assertNull(at("2026-10-27T00:00"))
        assertNull(at("2026-10-23T18:00"))
    }

    @Test
    fun `each area counts what was done in the week, and the next week what comes`() = runBlocking {
        val yoga = app.routine("Yoga", "07:30")
        val reading = app.routine("Lesen", "21:00")
        app.history(yoga, "2026-10-19" to Done, "2026-10-20" to Done, "2026-10-21" to Missed, "2026-10-22" to Done)
        app.history(reading, *(15..22).map { "2026-10-$it" to Done }.toTypedArray())
        app.routines.dueOn(LocalDate.parse("2026-10-23")).first()
        app.routines.rest(LocalDate.parse("2026-10-22"))

        val now = app.clock.now
        app.clock.now = Instant.parse("2026-10-16T10:00:00Z")
        app.todos.markDone(app.todo("Letzte Woche"))
        // Ticked off a minute apart, in this order.
        listOf("Müll", "Steuer", "Arzt", "Bank", "Post", "Keller").forEachIndexed { minute, title ->
            app.clock.now = now.plusSeconds(60L * minute)
            app.todos.markDone(app.todo(title))
        }
        app.clock.now = now
        app.todo("Fenster", due = Due.On(LocalDate.parse("2026-10-30")))
        app.todo("Reifen", due = Due.At(LocalDate.parse("2026-10-27"), LocalTime.of(9, 0)))
        app.todo("Später", due = Due.On(LocalDate.parse("2026-11-02")))

        app.wish("Marathon laufen", status = WishStatus.Done, doneOn = LocalDate.parse("2026-10-20"))
        app.wish("Früher erreicht", status = WishStatus.Done, doneOn = LocalDate.parse("2026-10-12"))

        val arabic = (app.languages.createLanguage("Arabisch") as Saving.Saved).id
        val amal = app.languages.saveTeacher(TeacherEditing.New, TeacherDraft("Amal", "", setOf(arabic))) as Saving.Saved
        app.languages.save(LessonEditing.New, LessonDraft(LocalDate.parse("2026-10-21"), "90", arabic, amal.id))
        app.languages.save(LessonEditing.New, LessonDraft(LocalDate.parse("2026-10-12"), "45", arabic, amal.id))
        app.languages.createExam(arabic, ExamDraft("A2", LocalDate.parse("2026-10-29")))
        val book = app.flashcards.create(arabic, CardDraft("kitab", "Buch")) as Saving.Saved
        app.flashcards.answer(book.id, Rating.Good)

        val food = app.ledger.categories().first().first { it.name == "Lebensmittel" }
        app.ledger.saveNew(BookingDraft(BookingKind.Expense, "45,30", LocalDate.parse("2026-10-21"), food.id, "Einkauf"))
        app.ledger.saveNew(BookingDraft(BookingKind.Expense, "10", LocalDate.parse("2026-10-18"), food.id, "Davor"))
        app.subscriptions.save(SubscriptionEditing.New, SubscriptionDraft("Zeitung", cancelBy = LocalDate.parse("2026-10-28")))
        app.subscriptions.save(SubscriptionEditing.New, SubscriptionDraft("Strom", cancelBy = LocalDate.parse("2026-12-31")))

        val review = app.weekReviews.of(week)

        val done = review.done
        // Yoga 3 of 5 (missed on Wednesday, open today), Lesen 4 of 5 (open tonight).
        assertEquals(RoutinesDone(done = 7, of = 10), done.routines)
        assertEquals(RunningStreak("Lesen", 8), done.longestStreak)
        assertEquals(Titled(6, listOf("Müll", "Steuer", "Arzt", "Bank", "Post")), done.todos)
        assertEquals(listOf("Marathon laufen"), done.goals)
        assertEquals(LanguagesInWeek(lessonMinutes = 90, daysPractised = 1, newlySure = 0), done.languages)
        assertEquals(4_530L, done.expensesCents)
        assertEquals(1, done.restDays)

        val coming = review.coming
        assertEquals(Titled(2, listOf("Reifen", "Fenster")), coming.todos)
        assertEquals(listOf(Dated("Zeitung", LocalDate.parse("2026-10-28"))), coming.subscriptions)
        assertEquals(listOf(Dated("A2 · Arabisch", LocalDate.parse("2026-10-29"))), coming.exams)
    }

    @Test
    fun `Energie erledigt adds up the routines done and the to-dos ticked off in the week, not what was skipped or rested`() =
        runBlocking {
            val yoga = app.routine("Yoga", "07:30", energy = Energy.Medium)
            val walk = app.routine("Spaziergang", "17:00", energy = Energy.Heavy)
            val without = app.routine("Ohne", "12:00")
            app.history(yoga, "2026-10-18" to Done, "2026-10-19" to Done, "2026-10-20" to Done, "2026-10-21" to Missed)
            app.history(walk, "2026-10-19" to Skipped, "2026-10-20" to Rested, "2026-10-22" to Done)
            app.history(without, "2026-10-19" to Done)

            val now = app.clock.now
            app.clock.now = Instant.parse("2026-10-16T10:00:00Z")
            app.todos.markDone(app.todo("Letzte Woche", energy = Energy.Heavy))
            app.clock.now = now
            app.todos.markDone(app.todo("Rezept abholen", energy = Energy.Light))
            app.todos.markDone(app.todo("Müll"))
            app.todo("Offen", energy = Energy.Heavy)

            // Yoga 2 + 2, Spaziergang 3, Rezept abholen 1.
            assertEquals(8, app.weekReviews.of(week).done.energy)
        }

    @Test
    fun `a routine done keeps the energy it was done with, so the week stays as it was when its energy changes`() = runBlocking {
        val walk = app.routine("Spaziergang", "17:00", energy = Energy.Heavy)
        val today = LocalDate.parse("2026-10-23")
        app.routines.markDone(app.routines.dueOn(today).first().single().occurrenceId)

        val editing = checkNotNull(app.routines.editing(walk))
        app.routines.update(walk, checkNotNull(editing.original).copy(energy = Energy.Light))

        assertEquals("heavy as it was done", 3, app.weekReviews.of(week).done.energy)
        assertEquals("Heute too names it as done", Energy.Heavy, app.routines.dueOn(today).first().single().energy)
        app.routines.reopen(app.routines.dueOn(today).first().single().occurrenceId)
        assertEquals("open again, it asks what its routine asks now", Energy.Light, app.routines.dueOn(today).first().single().energy)
        assertNull(app.weekReviews.of(week).done.energy)
    }

    @Test
    fun `a week without energy done has no Energie erledigt`() = runBlocking {
        val walk = app.routine("Spaziergang", "17:00", energy = Energy.Heavy)
        val without = app.routine("Ohne", "12:00")
        app.history(walk, "2026-10-19" to Skipped, "2026-10-20" to Rested, "2026-10-21" to Missed)
        app.history(without, "2026-10-19" to Done)
        app.todos.markDone(app.todo("Müll"))

        assertNull(app.weekReviews.of(week).done.energy)
    }

    @Test
    fun `what is empty is left out, not told as nothing`() = runBlocking {
        val review = app.weekReviews.of(ReviewWeek(LocalDate.parse("2026-09-07")))

        assertTrue(review.isEmpty)
        assertEquals(DoneInWeek(), review.done)
        assertEquals(ComingWeek(), review.coming)
    }

    @Test
    fun `a way of a card is newly sure once an answer in the week made it so, not when it was sure before`() {
        val monday = week.monday
        fun prompt(id: Long, lastReview: LocalDate, interval: Int) =
            de.emilyshub.languages.CardPrompt(cardId = id, promptKey = de.emilyshub.languages.CardPrompt.FRONT, lastReview = lastReview, interval = interval)
        fun answer(id: Long, date: String) = CardAnswer(id, reverse = false, at = LocalDate.parse(date).atTime(10, 0).atZone(berlin).toInstant())

        val prompts = listOf(
            prompt(1, monday.plusDays(2), interval = 25),
            prompt(2, monday.plusDays(2), interval = 60),
            prompt(3, monday.plusDays(2), interval = 8),
            prompt(4, monday.minusDays(3), interval = 25),
        )
        val answers = listOf(
            answer(1, "2026-10-11"), answer(1, "2026-10-21"),
            // Sure before: asked a sure interval earlier, answered early in a topic.
            answer(2, "2026-09-20"), answer(2, "2026-10-21"),
            answer(3, "2026-10-13"), answer(3, "2026-10-21"),
            answer(4, "2026-10-16"),
        )

        assertEquals(1, WeekReview.newlySure(week, prompts, answers, berlin))
    }
}
