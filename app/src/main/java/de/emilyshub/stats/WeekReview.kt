package de.emilyshub.stats

import de.emilyshub.data.InputText
import de.emilyshub.languages.Card
import de.emilyshub.routines.Energy
import de.emilyshub.routines.OccurrenceOutcome
import de.emilyshub.routines.OccurrenceStatus
import java.io.Serializable
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * A week of the Wochenrückblick (SPEC.md §1, §8; #170): from its [monday] to its Sunday, by the calendar, so that a week
 * with the clocks changing is a week all the same.
 */
data class ReviewWeek(val monday: LocalDate) : Serializable {
    init {
        require(monday.dayOfWeek == DayOfWeek.MONDAY) { "A week starts on a Monday" }
    }

    val sunday: LocalDate get() = monday.plusDays(DAYS - 1)

    /** The week after it. */
    val next: ReviewWeek get() = ReviewWeek(monday.plusWeeks(1))

    /** The week before it. */
    val previous: ReviewWeek get() = ReviewWeek(monday.minusWeeks(1))

    /** Whether [date] lies in it. */
    operator fun contains(date: LocalDate): Boolean = !date.isBefore(monday) && !date.isAfter(sunday)

    /** Its first moment in [zone], Monday's midnight. */
    fun start(zone: ZoneId): Instant = monday.atStartOfDay(zone).toInstant()

    /** The first moment after it in [zone], the next Monday's midnight. */
    fun end(zone: ZoneId): Instant = next.start(zone)

    companion object {
        const val DAYS = 7L

        /** From when on Sunday Heute offers the week that ends ([lineOn]). */
        val LINE_FROM: LocalTime = LocalTime.of(16, 0)

        /** The week [date] lies in. */
        fun of(date: LocalDate): ReviewWeek = ReviewWeek(date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))

        /**
         * The week Heute offers to look back on [now] ("Deine Woche"): from Sunday 16:00 the one ending, all Monday the
         * one that ended; none at other times.
         */
        fun lineOn(now: ZonedDateTime): ReviewWeek? {
            val date = now.toLocalDate()
            return when {
                date.dayOfWeek == DayOfWeek.SUNDAY && !now.toLocalTime().isBefore(LINE_FROM) -> of(date)
                date.dayOfWeek == DayOfWeek.MONDAY -> of(date.minusDays(1))
                else -> null
            }
        }
    }
}

/**
 * The Wochenrückblick of a [week] (SPEC.md §1, §8; #170): what was done in it ([done]) and what comes in the next
 * ([coming]). Only numbers and titles, no marks and no comparison with weeks before; what is empty is left out, never
 * "0". Nothing of the Doku, Tracking or Mein Warum is in it.
 */
data class WeekReview(val week: ReviewWeek, val done: DoneInWeek, val coming: ComingWeek) {
    /** Whether there is nothing to show at all. */
    val isEmpty: Boolean get() = done.isEmpty && coming.isEmpty

    companion object {
        /** The to-dos named at most, of those done and of those due. */
        const val TITLES = 5

        /**
         * The review of [week] from what [WeekReviews] read: the [outcomes] of the routines' occurrences up to its Sunday
         * and their [names], the [todosDone] in it, by their title, the [energies] of the routines and those of the to-dos
         * done ([todoEnergies]), the [goalsReached], the [lessonMinutes], the [practised]
         * answers to cards and the [cards] with their answers ([cardReviews]), the [expensesCents], the [restDays], and of
         * the next week the [todosDue], the [subscriptions] whose last day to cancel lies in it and the [exams].
         */
        @Suppress("LongParameterList")
        fun of(
            week: ReviewWeek,
            zone: ZoneId,
            outcomes: List<OccurrenceOutcome>,
            names: Map<Long, String>,
            todosDone: List<String>,
            energies: Map<Long, Energy>,
            todoEnergies: List<Energy>,
            goalsReached: List<String>,
            lessonMinutes: Long,
            practised: List<Instant>,
            cards: List<Card>,
            cardReviews: List<CardAnswer>,
            expensesCents: Long,
            restDays: Int,
            todosDue: List<String>,
            subscriptions: List<Dated>,
            exams: List<Dated>,
        ): WeekReview {
            val inWeek = outcomes.filter { it.date in week }
            val due = inWeek.count { it.status in DUE }
            val doneInWeek = inWeek.filter { it.status == OccurrenceStatus.Done }
            val energy = (doneInWeek.mapNotNull { energies[it.routineId] } + todoEnergies).takeIf { it.isNotEmpty() }?.sumOf { it.points }
            val routines = RoutinesDone(done = doneInWeek.size, of = due).takeIf { due > 0 }
            val streak = longestStreak(outcomes.filter { !it.date.isAfter(week.sunday) }, inWeek.map { it.routineId }.toSet(), names)
            val days = practised.map { it.atZone(zone).toLocalDate() }.filter { it in week }.toSet().size
            val languages = LanguagesInWeek(lessonMinutes, days, newlySure(week, cards, cardReviews, zone))
            return WeekReview(
                week,
                DoneInWeek(
                    routines = routines,
                    longestStreak = streak,
                    todos = Titled.of(todosDone),
                    energy = energy,
                    goals = goalsReached,
                    languages = languages.takeIf { !it.isEmpty },
                    expensesCents = expensesCents.takeIf { it > 0 },
                    restDays = restDays,
                ),
                ComingWeek(todos = Titled.of(todosDue), subscriptions = subscriptions, exams = exams),
            )
        }

        /** What counts as due for "34 von 40": all but what was skipped, done by a coupled routine, or rested on a Schontag. */
        private val DUE = setOf(OccurrenceStatus.Done, OccurrenceStatus.Missed, OccurrenceStatus.Dropped, OccurrenceStatus.Open)

        /**
         * The longest streak running at the end of the week, of the routines [due] in it, by their [names]; by name if
         * alike. None without one.
         */
        private fun longestStreak(outcomes: List<OccurrenceOutcome>, due: Set<Long>, names: Map<Long, String>): RunningStreak? =
            outcomes.filter { it.routineId in due }
                .groupBy { it.routineId }
                .mapNotNull { (id, its) ->
                    val days = RoutineHistory(its).streaks().current
                    names[id]?.let { RunningStreak(it, days) }?.takeIf { days > 0 }
                }
                .sortedWith(compareByDescending<RunningStreak> { it.days }.thenBy(InputText.byName) { it.name })
                .firstOrNull()

        /**
         * How many ways of [cards] became sure in [week] (SPEC.md §15): sure now, answered last in it, and asked no longer
         * than a sure interval before that, so that the answer in the week made it so. A way sure before and answered
         * again early does not count; one no longer sure since, in a week gone by, neither.
         */
        internal fun newlySure(week: ReviewWeek, cards: List<Card>, answers: List<CardAnswer>, zone: ZoneId): Int {
            val byWay = answers.groupBy { it.cardId to it.reverse }
            return cards.sumOf { card ->
                listOfNotNull(
                    Way(card.lastReview, card.interval, reverse = false),
                    Way(card.reverseLastReview, card.reverseInterval, reverse = true).takeIf { card.bothWays },
                ).count { way ->
                    val last = way.lastReview ?: return@count false
                    val sure = (way.interval ?: 0) >= Card.SURE_DAYS
                    val before = byWay[card.id to way.reverse].orEmpty().map { it.at.atZone(zone).toLocalDate() }
                        .filter { it.isBefore(last) }.maxOrNull()
                    sure && last in week && (before == null || ChronoUnit.DAYS.between(before, last) < Card.SURE_DAYS)
                }
            }
        }

        private data class Way(val lastReview: LocalDate?, val interval: Int?, val reverse: Boolean)
    }
}

/** An answer to a card, one way, when it was given: what [WeekReview.newlySure] needs of it. */
data class CardAnswer(val cardId: Long, val reverse: Boolean, val at: Instant)

/**
 * What was done in the week: the routines' occurrences done of those due ([routines]), the longest streak running at
 * its end ([longestStreak]), the to-dos ticked off, the [energy] of the routines done and the to-dos ticked off
 * ("Energie erledigt", #184; what was skipped or rested asks nothing, and there is no budget or week before to compare
 * with), the goals reached, the languages, the expenses of the household book, and the Schontage, each none or empty
 * when there was nothing.
 */
data class DoneInWeek(
    val routines: RoutinesDone? = null,
    val longestStreak: RunningStreak? = null,
    val todos: Titled? = null,
    val energy: Int? = null,
    val goals: List<String> = emptyList(),
    val languages: LanguagesInWeek? = null,
    val expensesCents: Long? = null,
    val restDays: Int = 0,
) {
    val isEmpty: Boolean
        get() = routines == null && longestStreak == null && todos == null && energy == null && goals.isEmpty() && languages == null &&
            expensesCents == null && restDays == 0
}

/** What comes in the next week: the to-dos due, the Abos to cancel by a day in it, and the exams. */
data class ComingWeek(val todos: Titled? = null, val subscriptions: List<Dated> = emptyList(), val exams: List<Dated> = emptyList()) {
    val isEmpty: Boolean get() = todos == null && subscriptions.isEmpty() && exams.isEmpty()
}

/** What comes on a [date]: an Abo to cancel by it, or an exam, by its [name]. */
data class Dated(val name: String, val date: LocalDate)

/** "34 von 40": the occurrences [done] of those due, [of]. */
data class RoutinesDone(val done: Int, val of: Int)

/** The routine [name] with the longest streak running, of [days]. */
data class RunningStreak(val name: String, val days: Int)

/** How many there are, [count], and the first [titles] of them, [WeekReview.TITLES] at most. */
data class Titled(val count: Int, val titles: List<String>) {
    companion object {
        /** Of [all], in their order; none without any. */
        fun of(all: List<String>): Titled? = Titled(all.size, all.take(WeekReview.TITLES)).takeIf { all.isNotEmpty() }
    }
}

/** The languages in the week: the [lessonMinutes] taught, the [daysPractised] with cards, and the ways [newlySure]. */
data class LanguagesInWeek(val lessonMinutes: Long, val daysPractised: Int, val newlySure: Int) {
    val isEmpty: Boolean get() = lessonMinutes == 0L && daysPractised == 0 && newlySure == 0
}
