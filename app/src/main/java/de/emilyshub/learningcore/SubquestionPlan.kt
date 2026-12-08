package de.emilyshub.learningcore

import java.io.Serializable
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * The FSRS-6 scheduling state of a single Teilfrage (CONTEXT.md; ADR 0005; #196): its [stability] and [difficulty],
 * the day it was first asked in a daily workload ([firstReview]), the day it was asked last ([lastReview]), the day
 * it is [due], and the [interval] planned last, in days. A new Teilfrage has none of these.
 */
data class SubquestionPlan(
    val stability: Double? = null,
    val difficulty: Double? = null,
    val firstReview: LocalDate? = null,
    val lastReview: LocalDate? = null,
    val due: LocalDate? = null,
    val interval: Int? = null,
) : Serializable {

    /** What FSRS knows of this Teilfrage; none while it is new. */
    val memory: Memory? get() = stability?.let { s -> difficulty?.let { d -> Memory(s, d) } }

    /** Whether this Teilfrage was never asked. */
    val isNew: Boolean get() = memory == null

    /** Whether this Teilfrage is "sicher": planned interval of [SURE_DAYS] or longer. */
    val isSure: Boolean get() = (interval ?: 0) >= SURE_DAYS

    /** Whether this Teilfrage is due on [today]: asked before and due then or earlier. */
    fun dueOn(today: LocalDate): Boolean = due?.let { !it.isAfter(today) } == true

    /**
     * What answering this Teilfrage [rating] on [today] plans: "Nochmal" always makes it due the next day (1 day),
     * whatever FSRS would otherwise give.
     */
    fun plan(rating: Rating, today: LocalDate): Scheduled {
        val days = lastReview?.let { ChronoUnit.DAYS.between(it, today).coerceAtLeast(0) } ?: 0
        val scheduled = Fsrs.review(memory, days, rating)
        return if (rating == Rating.Again) scheduled.copy(interval = 1) else scheduled
    }

    /** The interval in days each rating would give on [today]. */
    fun intervals(today: LocalDate): Map<Rating, Int> = Rating.entries.associateWith { plan(it, today).interval }

    /**
     * Returns the updated plan after answering [rating] on [today]. When [countsAsNew] is false (e.g. practising a
     * topic or exam outside the Tagespensum), [firstReview] is left unset for a new Teilfrage.
     */
    fun answered(rating: Rating, today: LocalDate, countsAsNew: Boolean = true): SubquestionPlan {
        val scheduled = plan(rating, today)
        return SubquestionPlan(
            stability = scheduled.memory.stability,
            difficulty = scheduled.memory.difficulty,
            firstReview = firstReview ?: today.takeIf { countsAsNew && isNew },
            lastReview = today,
            due = today.plusDays(scheduled.interval.toLong()),
            interval = scheduled.interval,
        )
    }

    companion object {
        /** From how long an interval on a Teilfrage is "sicher", in days, as Anki calls a card "mature". */
        const val SURE_DAYS = 21
    }
}
