package de.emilyshub.stats

import de.emilyshub.routines.OccurrenceOutcome
import de.emilyshub.routines.OccurrenceStatus
import java.time.LocalDate
import java.util.SortedMap
import kotlin.math.roundToInt

/** How a routine's due day ended, as the statistics count it (SPEC.md §8). */
enum class DayOutcome {
    /** Something done and nothing missed: the day counts towards the streak. */
    Done,

    /** All of it skipped: the day neither counts towards the streak nor breaks it. */
    Skipped,

    /** Something missed: the day breaks the streak. */
    Missed,

    /** Something dropped with "Heute nicht" and nothing missed: the day breaks the streak like a missed one. */
    Dropped,

    /** Nothing done or missed yet while something is still open: so far, like a day skipped. */
    Open,

    /**
     * Something done, nothing missed or dropped, but not enough for the rule of the overall streak (#109): the day
     * breaks that streak. Never a routine's own.
     */
    Short,

    /** A Schontag (#168) with nothing done, missed or dropped: like a day paused, it neither counts nor breaks a streak. */
    Rested,
    ;

    companion object {
        /** The outcome of a day whose occurrences ended as [statuses]: one missed decides it, then one dropped, then one done. */
        fun of(statuses: Collection<OccurrenceStatus>): DayOutcome = when {
            OccurrenceStatus.Missed in statuses -> Missed
            OccurrenceStatus.Dropped in statuses -> Dropped
            OccurrenceStatus.Done in statuses -> Done
            OccurrenceStatus.Open in statuses -> Open
            OccurrenceStatus.Rested in statuses -> Rested
            else -> Skipped
        }
    }
}

/** The days done in a row up to now ([current]), and the most there ever were ([longest]). */
data class Streaks(val current: Int, val longest: Int)

/** A streak that was broken (#99): its [days] done in a row, [until] the last of them. */
data class LastStreak(val days: Int, val until: LocalDate)

/** Of the occurrences [counted], done or missed, those [done]; skipped ones and those still open are not counted. */
data class DoneRate(val done: Int, val counted: Int) {
    /**
     * In whole percent, rounded; but 100 only with nothing missed and 0 only with nothing done, so that the rounding
     * never hides either. None while nothing counts.
     */
    val percent: Int?
        get() = when {
            counted == 0 -> null
            else -> (done * PERCENT / counted.toDouble()).roundToInt().coerceIn(
                minimumValue = if (done > 0) 1 else 0,
                maximumValue = if (done < counted) PERCENT - 1 else PERCENT,
            )
        }

    private companion object {
        const val PERCENT = 100
    }
}

/**
 * The statistics of a routine by how its [occurrences] ended (SPEC.md §8). Only the days with an occurrence count: those
 * the routine was due on. Days it was not due, or paused, have none. Over all routines together, it gives the done
 * rates of the statistics; their overall streak is [OverallHistory]'s (#109).
 */
class RoutineHistory(private val occurrences: List<OccurrenceOutcome>) {

    /** How each day with an occurrence ended, by date. */
    val days: SortedMap<LocalDate, DayOutcome> = occurrences
        .groupBy(OccurrenceOutcome::date, OccurrenceOutcome::status)
        .mapValues { (_, statuses) -> DayOutcome.of(statuses) }
        .toSortedMap()

    /** The days done in a row: a day missed breaks the streak, one skipped or still open neither breaks nor counts. */
    fun streaks(): Streaks = streaksOf(days)

    /** While no streak runs, the one before (#99), as [lastStreakOf] has it. */
    fun lastStreak(): LastStreak? = lastStreakOf(days)

    /** How many times it was done: each occurrence done, however many a day. */
    val timesDone: Int get() = occurrences.count { it.status == OccurrenceStatus.Done }

    /** The done rate of the occurrences in the last [period] days up to [today], today included. */
    fun doneRate(today: LocalDate, period: Int): DoneRate {
        val from = today.minusDays(period - 1L)
        val inPeriod = occurrences.filter { !it.date.isBefore(from) && !it.date.isAfter(today) }
        return DoneRate(
            done = inPeriod.count { it.status == OccurrenceStatus.Done },
            counted = inPeriod.count { it.status in COUNTED },
        )
    }

    companion object {
        /** The periods of the done rate, in days (SPEC.md §8). */
        val PERIODS = listOf(7, 30, 90)

        /** What the done rate counts: done ones, and those missed or dropped, which count as not done. */
        private val COUNTED = setOf(OccurrenceStatus.Done, OccurrenceStatus.Missed, OccurrenceStatus.Dropped)
    }
}

/**
 * The days done in a row over [days] by how each ended: a day missed or dropped breaks the streak, one skipped or still
 * open neither breaks nor counts.
 */
fun streaksOf(days: SortedMap<LocalDate, DayOutcome>): Streaks {
    var current = 0
    var longest = 0
    days.values.forEach { outcome ->
        when (outcome) {
            DayOutcome.Done -> longest = maxOf(longest, ++current)
            DayOutcome.Missed, DayOutcome.Dropped, DayOutcome.Short -> current = 0
            DayOutcome.Skipped, DayOutcome.Open, DayOutcome.Rested -> Unit
        }
    }
    return Streaks(current, longest)
}

/** The days done in a row up to now over [days], as [streaksOf] counts them, without the longest. */
fun currentStreakOf(days: SortedMap<LocalDate, DayOutcome>): Int {
    var current = 0
    days.values.forEach { outcome ->
        when (outcome) {
            DayOutcome.Done -> current++
            DayOutcome.Missed, DayOutcome.Dropped, DayOutcome.Short -> current = 0
            DayOutcome.Skipped, DayOutcome.Open, DayOutcome.Rested -> Unit
        }
    }
    return current
}

/**
 * While no streak runs over [days], the one before (#99): the days done in a row before the latest break that ended
 * one, counted as [streaksOf] counts, so skipped and open days neither count nor break it. None while a streak runs, or
 * if there never was one.
 */
fun lastStreakOf(days: SortedMap<LocalDate, DayOutcome>): LastStreak? {
    var running: LastStreak? = null
    var last: LastStreak? = null
    days.forEach { (date, outcome) ->
        when (outcome) {
            DayOutcome.Done -> running = LastStreak(days = (running?.days ?: 0) + 1, until = date)
            DayOutcome.Missed, DayOutcome.Dropped, DayOutcome.Short -> {
                running?.let { last = it }
                running = null
            }
            DayOutcome.Skipped, DayOutcome.Open, DayOutcome.Rested -> Unit
        }
    }
    return if (running == null) last else null
}
