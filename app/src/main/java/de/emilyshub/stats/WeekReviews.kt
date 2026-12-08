package de.emilyshub.stats

import de.emilyshub.data.HubDatabase
import de.emilyshub.data.InputText
import de.emilyshub.ledger.SubscriptionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.LocalDate
import kotlin.coroutines.CoroutineContext

/**
 * The Wochenrückblick (SPEC.md §1, §8; #170) of any week, read from the app's database as it stands, in the clock's time
 * zone. [database] is only called on [io]. It reminds of nothing: there is no notification for it.
 */
class WeekReviews(private val database: () -> HubDatabase, private val clock: Clock, private val io: CoroutineContext = Dispatchers.IO) {
    private val dao get() = database().weekReview()

    /** The week it is today. */
    fun thisWeek(): ReviewWeek = ReviewWeek.of(LocalDate.now(clock))

    /** The review of [week], as [WeekReview.of] has it. */
    suspend fun of(week: ReviewWeek): WeekReview = withContext(io) {
        val zone = clock.zone
        val (from, to) = week.monday to week.sunday
        val coming = week.next
        val prompts = dao.promptsAnsweredLast(from, to)
        val learningSubs = dao.learningSubquestionsAnsweredLast(from, to)
        WeekReview.of(
            week = week,
            zone = zone,
            outcomes = dao.outcomesUntil(to),
            names = dao.routineNames().associate { it.id to it.name },
            todosDone = dao.todosDone(week.start(zone), week.end(zone)),
            routineEnergies = dao.occurrenceEnergiesDone(from, to),
            todoEnergies = dao.todoEnergiesDone(week.start(zone), week.end(zone)),
            goalsReached = dao.goalsReached(from, to),
            lessonMinutes = dao.lessonMinutes(from, to),
            practised = dao.answered(week.start(zone), week.end(zone)),
            prompts = prompts,
            cardReviews = if (prompts.isEmpty()) emptyList() else dao.answersTo(prompts.map { it.cardId }.distinct()),
            expensesCents = dao.expenses(from, to),
            restDays = dao.restDays(from, to),
            todosDue = dao.todosDue(coming.monday, coming.sunday),
            subscriptions = dao.subscriptions().mapNotNull { subscription ->
                // The last day to cancel as it stands as the week begins, whatever its term.
                val status = subscription.statusOn(coming.monday) as? SubscriptionStatus.Due ?: return@mapNotNull null
                Dated(subscription.name, status.lastDay).takeIf { status.lastDay in coming }
            }.sortedWith(compareBy<Dated> { it.date }.thenBy(InputText.byName) { it.name }),
            exams = dao.exams(coming.monday, coming.sunday).map { Dated("${it.name} · ${it.language}", it.date) },
            learningPractised = dao.learningAnswered(week.start(zone), week.end(zone)),
            learningSubquestions = learningSubs,
            learningReviews = if (learningSubs.isEmpty()) emptyList() else dao.learningAnswersTo(learningSubs.map { it.id }.distinct()),
        )
    }
}
