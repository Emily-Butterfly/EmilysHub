package de.emilyshub.today

import de.emilyshub.data.InputText
import de.emilyshub.routines.DueRoutine
import de.emilyshub.routines.Energy
import de.emilyshub.routines.OccurrenceStatus
import de.emilyshub.todos.Due
import de.emilyshub.todos.DueTodo
import java.time.LocalDate
import java.time.LocalDateTime

/** An entry of Heute (SPEC.md §1): an occurrence of a routine, or a to-do. */
sealed interface TodayEntry {
    /** The routine's name, or the to-do's title. */
    val name: String

    /** How much it asks of the day (SPEC.md §1; #183), if anything. */
    val energy: Energy?

    data class OfRoutine(val routine: DueRoutine) : TodayEntry {
        override val name: String get() = routine.name
        override val energy: Energy? get() = routine.energy
    }

    data class OfTodo(val todo: DueTodo) : TodayEntry {
        override val name: String get() = todo.title
        override val energy: Energy? get() = todo.energy
    }
}

/**
 * "Energie heute" (SPEC.md §1; #183): what [entries] ask of [date], added up by [Energy.points] ([Energy.total]): what is
 * open and what is done, and what was missed, but not what was skipped, by hand or by another of its group, nor what
 * rests on a Schontag, nor what was dropped with "Heute nicht" (decided 02.12.2026). Each entry counts for its own day
 * only: a routine for the day of its occurrence, a to-do for the day it is due, so that one overdue or one of the day
 * before still in its time window is not counted again. None while none of those counted has an energy, so that the
 * line is left out.
 */
fun dayEnergy(entries: List<TodayEntry>, date: LocalDate): Int? =
    Energy.total(entries.filter { it.of(date) && !it.skipped && !it.dropped }.mapNotNull { it.energy })

/**
 * The to-dos of the Schontag dialog (SPEC.md §1; #168, #184) in their order: those with an energy first, the heaviest at
 * the top, so that what asks most of the day is seen first; then those without; alike, in the order given.
 */
fun heaviestFirst(todos: List<DueTodo>): List<DueTodo> = todos.sortedByDescending { it.energy?.points ?: 0 }

/**
 * Heute in its order (SPEC.md §1, §5): the overdue to-dos at the very top, the longest overdue first; then the to-dos
 * due on the day without a time; then the routines and the to-dos with a time, by it, a routine first at the same
 * time. A to-do ticked off stays where it was due, one ticked off overdue among those without a time.
 */
fun todayList(routines: List<DueRoutine>, todos: List<DueTodo>, today: LocalDate): List<TodayEntry> {
    val entries = routines.map { TodayEntry.OfRoutine(it) } + todos.map { TodayEntry.OfTodo(it) }
    return entries.sortedWith(
        compareBy<TodayEntry> { it.group(today) }
            .thenBy { it.time() }
            .thenBy { if (it is TodayEntry.OfRoutine) 0 else 1 }
            .thenBy(InputText.byName) { it.name },
    )
}

/**
 * Heute in its blocks (SPEC.md §1, Drei Blöcke): the to-dos [overdue], the longest overdue first; what is still open
 * of the day [upNext], in Heute's order ([todayList]), past its time too, and yesterday's routines whose time window
 * is still open; and what is [past]: done, skipped, missed or dropped, by its time. With them, how far the day is
 * ([stand]).
 */
data class TodayBlocks(
    val overdue: List<TodayEntry.OfTodo>,
    val upNext: List<TodayEntry>,
    val past: List<TodayEntry>,
    val stand: DayStand,
    /** What the day asks of energy, as [dayEnergy] counts it for the day; none without any energy. */
    val energy: Int? = null,
) {
    /** Whether there is nothing on Heute at all. */
    val isEmpty: Boolean get() = overdue.isEmpty() && upNext.isEmpty() && past.isEmpty()

    /** All of Heute's entries, block by block. */
    val all: List<TodayEntry> get() = overdue + upNext + past

    /** What [past] holds, by its status; what a coupled routine did is left out, its row saying so. */
    val summary: PastSummary
        get() = PastSummary(
            done = past.count { it.done },
            skipped = past.count { it is TodayEntry.OfRoutine && it.routine.status == OccurrenceStatus.Skipped && !it.routine.covered },
            missed = past.count { it is TodayEntry.OfRoutine && it.routine.status == OccurrenceStatus.Missed },
            dropped = past.count { it is TodayEntry.OfRoutine && it.routine.status == OccurrenceStatus.Dropped },
            rested = past.count { it is TodayEntry.OfRoutine && it.routine.status == OccurrenceStatus.Rested },
        )
}

/** How far the day is (SPEC.md §1, Kopfzeile): [done] of [total] entries. */
data class DayStand(val done: Int, val total: Int)

/** What is over on Heute (SPEC.md §1, Schon vorbei), counted by its status, but for what a coupled routine did. */
data class PastSummary(val done: Int, val skipped: Int, val missed: Int, val dropped: Int, val rested: Int = 0)

/**
 * Heute in its blocks ([TodayBlocks]): the overdue to-dos, then what is open, both in Heute's order ([todayList]);
 * then what is over, by its time, a routine first at the same time.
 */
fun todayBlocks(routines: List<DueRoutine>, todos: List<DueTodo>, today: LocalDate): TodayBlocks {
    val list = todayList(routines, todos, today)
    val (open, past) = list.partition { it.open }
    val (overdue, upNext) = open.partition { it is TodayEntry.OfTodo && it.todo.overdue }
    // Today's entries: the to-dos due on days before, open or ticked off today, are not; yesterday's routines still
    // in their time window are, as they are due now. Skipped ones, by hand or by a coupled routine, are not either, nor
    // those resting on a Schontag (#168).
    val counted = list.filter { it.dueToday(today) && !it.skipped }
    return TodayBlocks(
        overdue = overdue.map { it as TodayEntry.OfTodo },
        upNext = upNext,
        past = past.sortedWith(
            compareBy<TodayEntry> { it.time() }
                .thenBy { if (it is TodayEntry.OfRoutine) 0 else 1 }
                .thenBy(InputText.byName) { it.name },
        ),
        stand = DayStand(done = counted.count { it.done }, total = counted.size),
        energy = dayEnergy(list, today),
    )
}

/** Whether it counts for [today]: a routine's occurrence on Heute always, a to-do when due that day. */
private fun TodayEntry.dueToday(today: LocalDate): Boolean = this is TodayEntry.OfRoutine || of(today)

/** Whether it is an entry of [date]: a routine's occurrence of that day, a to-do due that day. */
private fun TodayEntry.of(date: LocalDate): Boolean = when (this) {
    is TodayEntry.OfRoutine -> routine.date == date
    is TodayEntry.OfTodo -> todo.due.date == date
}

/** Dropped for the day with "Heute nicht". */
private val TodayEntry.dropped: Boolean
    get() = this is TodayEntry.OfRoutine && routine.status == OccurrenceStatus.Dropped

/** Still to do: a to-do not ticked off, an occurrence open, and not done by another of its group. */
private val TodayEntry.open: Boolean
    get() = when (this) {
        is TodayEntry.OfRoutine -> routine.status == OccurrenceStatus.Open && !routine.covered
        is TodayEntry.OfTodo -> !todo.done
    }

/** Ticked off. */
private val TodayEntry.done: Boolean
    get() = when (this) {
        is TodayEntry.OfRoutine -> routine.status == OccurrenceStatus.Done
        is TodayEntry.OfTodo -> todo.done
    }

/** Skipped, by hand or by another of its group, or resting on a Schontag (#168). */
private val TodayEntry.skipped: Boolean
    get() = this is TodayEntry.OfRoutine &&
        (routine.status == OccurrenceStatus.Skipped || routine.status == OccurrenceStatus.Rested || routine.covered)

/** Overdue to-dos, then the to-dos of [today] without a time or ticked off overdue, then all with a time on it. */
private fun TodayEntry.group(today: LocalDate): Int = when (this) {
    is TodayEntry.OfRoutine -> TIMED
    is TodayEntry.OfTodo -> {
        val due = todo.due
        when {
            todo.overdue -> OVERDUE
            due is Due.At && due.date == today -> TIMED
            else -> WITHOUT_TIME
        }
    }
}

/** When it is due on the local clock, a day without a time at its start; one due whenever is never on Heute. */
private fun TodayEntry.time(): LocalDateTime = when (this) {
    is TodayEntry.OfRoutine -> routine.dueAt.toLocalDateTime()
    is TodayEntry.OfTodo -> when (val due = todo.due) {
        Due.None -> LocalDateTime.MAX
        is Due.On -> due.date.atStartOfDay()
        is Due.At -> due.date.atTime(due.time)
    }
}

private const val OVERDUE = 0
private const val WITHOUT_TIME = 1
private const val TIMED = 2
